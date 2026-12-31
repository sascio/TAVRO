// Expert AK round9 (sascio): K7 wiring guard tests — one shared
// PlayerUiState across transport + load, engine-event routing, screen-owned
// dismissals. Against landed FakeTavroPlayer, kotlin-test only.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.core.model.StreamContainer
import com.tavro.core.model.StreamSource
import com.tavro.player.FakeTavroPlayer
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorKind
import com.tavro.player.PlayerEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerScreenControllerTest {

    private fun option(id: String): ServerSourceOption = ServerSourceOption(
        id = id,
        serverName = "Server-$id",
        resolutionLabel = "1080p",
        streamSource = StreamSource(
            url = "https://example.invalid/$id.m3u8",
            serverName = "Server-$id",
            container = StreamContainer.HLS,
        ),
    )

    private fun setup(
        smartFailover: Boolean = true,
    ): Pair<FakeTavroPlayer, PlayerScreenController> {
        val player = FakeTavroPlayer()
        val controller = PlayerScreenController(
            player,
            PlayerUiState(
                availableServers = listOf(option("a"), option("b")),
                smartFailoverEnabled = smartFailover,
            ),
        )
        return player to controller
    }

    @Test
    fun transportAndLoadWriteTheSameStateFlow() {
        val (_, controller) = setup()
        controller.load.selectServer(option("a"))
        // Load-owned write visible through the screen flow and transport.
        assertEquals("a", controller.uiState.value.selectedServer?.id)
        assertEquals("Switched to Server-a", controller.transport.uiState.value.toastMessage)
        controller.transport.setControlsVisible(false)
        // Transport-owned write visible through the same screen flow.
        assertFalse(controller.uiState.value.controlsVisible)
        assertEquals("a", controller.uiState.value.selectedServer?.id)
    }

    @Test
    fun errorEventRoutesToFailoverWithPill() {
        val (player, controller) = setup()
        controller.load.selectServer(option("a"))
        val result = controller.onPlayerEvent(
            PlayerEvent.ErrorOccurred(PlayerError(PlayerErrorKind.NETWORK, "boom")),
        )
        assertEquals(PlayerLoadResult.Loaded("b"), result)
        assertEquals("b", controller.uiState.value.selectedServer?.id)
        assertEquals("Server-b", controller.uiState.value.failoverNotice?.serverName)
        assertEquals(2, player.loadRequests.size)
    }

    @Test
    fun errorEventWithSmartFailoverOffIsTerminal() {
        val (_, controller) = setup(smartFailover = false)
        controller.load.selectServer(option("a"))
        val result = controller.onPlayerEvent(
            PlayerEvent.ErrorOccurred(PlayerError(PlayerErrorKind.NETWORK, "boom")),
        )
        assertEquals(PlayerLoadResult.TerminalError, result)
        assertEquals("a", controller.uiState.value.selectedServer?.id)
    }

    @Test
    fun endedEventConsumesEndOfEpisodeSleepTimer() {
        val (_, controller) = setup()
        controller.transport.selectSleepTimer(SleepTimerOption.END_OF_EPISODE)
        assertNull(controller.onPlayerEvent(PlayerEvent.Ended))
        assertEquals(
            SleepTimerOption.OFF,
            controller.uiState.value.selectedSleepTimer,
        )
    }

    @Test
    fun screenOwnedDismissalsClearOnlyTheirFields() {
        val (_, controller) = setup()
        controller.updateUiState {
            it.copy(
                toastMessage = "hi",
                showSkipIntro = true,
                showSkipOutro = true,
                showUpNextCard = true,
            )
        }
        controller.dismissToast()
        controller.dismissSkipIntro()
        controller.dismissUpNext()
        val state = controller.uiState.value
        assertNull(state.toastMessage)
        assertFalse(state.showSkipIntro)
        assertFalse(state.showSkipOutro)
        assertFalse(state.showUpNextCard)
        assertTrue(state.availableServers.isNotEmpty())
    }
}
