// Expert AG round8 (sascio): K6 load/failover guard tests against the
// landed FakeTavroPlayer. kotlin-test only. Compile UNVERIFIED; CI gate.
package com.tavro.ui.player

import com.tavro.core.model.DrmConfig
import com.tavro.core.model.StreamContainer
import com.tavro.core.model.StreamSource
import com.tavro.player.DrmScheme
import com.tavro.player.FakeTavroPlayer
import com.tavro.player.PlayerContainer
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorKind
import com.tavro.ui.util.UserError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerLoadControllerTest {

    private fun option(
        id: String,
        health: ServerHealthCategory? = null,
        drm: DrmConfig? = null,
    ): ServerSourceOption = ServerSourceOption(
        id = id,
        serverName = "Server-$id",
        resolutionLabel = "1080p",
        streamSource = StreamSource(
            url = "https://example.invalid/$id.m3u8",
            serverName = "Server-$id",
            container = StreamContainer.HLS,
            headers = mapOf("Referer" to "https://example.invalid/"),
            drm = drm,
        ),
        healthCategory = health,
    )

    private fun setup(
        servers: List<ServerSourceOption>,
        smartFailover: Boolean = true,
        searching: Boolean = false,
    ): Triple<FakeTavroPlayer, MutableStateFlow<PlayerUiState>, PlayerLoadController> {
        val player = FakeTavroPlayer()
        val state = MutableStateFlow(
            PlayerUiState(
                availableServers = servers,
                smartFailoverEnabled = smartFailover,
                isSearchingStreams = searching,
            ),
        )
        return Triple(player, state, PlayerLoadController(player, state))
    }

    @Test
    fun explicitSelectLoadsAndToastsWithoutPill() {
        val a = option("a")
        val (player, state, controller) = setup(listOf(a))
        val result = controller.selectServer(a, startPositionMs = 42_000L)
        assertEquals(PlayerLoadResult.Loaded("a"), result)
        assertEquals("a", state.value.selectedServer?.id)
        assertEquals("Switched to Server-a", state.value.toastMessage)
        assertNull(state.value.failoverNotice)
        val request = player.loadRequests.single()
        assertEquals(PlayerContainer.HLS, request.container)
        assertEquals(42_000L, request.startPositionMs)
        assertEquals("https://example.invalid/", request.headers["Referer"])
    }

    @Test
    fun engineErrorFailsOverToNextServerWithPillAndResumePosition() {
        val a = option("a")
        val b = option("b")
        val (player, state, controller) = setup(listOf(a, b))
        controller.selectServer(a)
        state.value = state.value.copy(currentPositionMs = 90_000L)
        val result = controller.onEngineError(
            PlayerError(PlayerErrorKind.NETWORK, "boom"),
        )
        assertEquals(PlayerLoadResult.Loaded("b"), result)
        assertEquals(setOf("a"), controller.failedServers)
        assertEquals("Server-b", state.value.failoverNotice?.serverName)
        assertEquals(90_000L, player.loadRequests.last().startPositionMs)
        assertNull(state.value.userError)
    }

    @Test
    fun unwatchableCandidateSortedLast() {
        val a = option("a")
        val bad = option("bad", health = ServerHealthCategory.UNWATCHABLE)
        val ok = option("ok", health = ServerHealthCategory.POOR)
        val (_, state, controller) = setup(listOf(a, bad, ok))
        controller.selectServer(a)
        assertEquals(
            PlayerLoadResult.Loaded("ok"),
            controller.onEngineError(PlayerError(PlayerErrorKind.HTTP, "500", 500)),
        )
        assertEquals("ok", state.value.selectedServer?.id)
    }

    @Test
    fun smartFailoverOffIsTerminal() {
        val a = option("a")
        val b = option("b")
        val (player, state, controller) = setup(listOf(a, b), smartFailover = false)
        controller.selectServer(a)
        val result = controller.onEngineError(
            PlayerError(PlayerErrorKind.NETWORK, "boom"),
        )
        assertEquals(PlayerLoadResult.TerminalError, result)
        assertIs<UserError.SourceUnavailable>(state.value.userError)
        assertEquals(1, player.loadRequests.size)
    }

    @Test
    fun noCandidateWhileSearchingWaitsThenLoadsOnArrival() {
        val a = option("a")
        val (_, state, controller) = setup(listOf(a), searching = true)
        controller.selectServer(a)
        val result = controller.onEngineError(
            PlayerError(PlayerErrorKind.NETWORK, "boom"),
        )
        assertEquals(PlayerLoadResult.WaitingForSources, result)
        assertTrue(state.value.isLoading)
        assertNull(state.value.userError)
        val arrived = controller.onServersUpdated(listOf(a, option("b")), false)
        assertEquals(PlayerLoadResult.Loaded("b"), arrived)
    }

    @Test
    fun noCandidateAndNotSearchingIsTerminal() {
        val a = option("a")
        val (_, state, controller) = setup(listOf(a))
        controller.selectServer(a)
        assertEquals(
            PlayerLoadResult.TerminalError,
            controller.triggerFailover(),
        )
        assertIs<UserError.SourceUnavailable>(state.value.userError)
    }

    @Test
    fun synchronousDrmRejectionBurnsCandidateInstantly() {
        // FakeTavroPlayer defaults: fairPlay = false, so this load is
        // rejected synchronously and failover must walk to the next server.
        val a = option("a")
        val drmOnly = option("drm", drm = DrmConfig(scheme = "fairplay"))
        val b = option("b")
        val (player, state, controller) = setup(listOf(a, drmOnly, b))
        controller.selectServer(a)
        val result = controller.onEngineError(
            PlayerError(PlayerErrorKind.NETWORK, "boom"),
        )
        assertEquals(PlayerLoadResult.Loaded("b"), result)
        assertEquals(setOf("a", "drm"), controller.failedServers)
        assertEquals(DrmScheme.FAIRPLAY, player.loadRequests[1].drm?.scheme)
        assertEquals("b", state.value.selectedServer?.id)
    }

    @Test
    fun explicitReselectClearsFailedAndClearFailedResets() {
        val a = option("a")
        val b = option("b")
        val (_, _, controller) = setup(listOf(a, b))
        controller.selectServer(a)
        controller.onEngineError(PlayerError(PlayerErrorKind.NETWORK, "boom"))
        assertEquals(setOf("a"), controller.failedServers)
        controller.selectServer(a)
        assertTrue(controller.failedServers.isEmpty())
        controller.onEngineError(PlayerError(PlayerErrorKind.NETWORK, "boom"))
        assertEquals(setOf("a"), controller.failedServers)
        controller.clearFailedServers()
        assertTrue(controller.failedServers.isEmpty())
    }

    @Test
    fun requestMappingKeepsUnknownDrmRawScheme() {
        val source = StreamSource(
            url = "https://example.invalid/x.mp4",
            container = StreamContainer.MP4,
            drm = DrmConfig(scheme = "custom-x", licenseUrl = "https://example.invalid/lic"),
        )
        val request = source.toPlaybackRequest(startPositionMs = -5L)
        assertEquals(PlayerContainer.MP4, request.container)
        assertEquals(DrmScheme.UNKNOWN, request.drm?.scheme)
        assertEquals("custom-x", request.drm?.rawScheme)
        assertEquals(0L, request.startPositionMs)
    }
}
