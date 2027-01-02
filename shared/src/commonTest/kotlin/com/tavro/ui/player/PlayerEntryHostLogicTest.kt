// Player caller wiring slice 1 guard tests (the owner, 2027-01-02).
package com.tavro.ui.player

import com.tavro.core.model.StreamContainer
import com.tavro.core.model.StreamSource
import com.tavro.player.FakeTavroPlayer
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorKind
import com.tavro.player.PlayerEvent
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerEntryHostLogicTest {

    private fun option(id: String): ServerSourceOption = ServerSourceOption(
        id = id,
        serverName = "Server-$id",
        streamSource = StreamSource(
            url = "https://example.invalid/$id.m3u8",
            serverName = "Server-$id",
            container = StreamContainer.HLS,
        ),
    )

    @Test
    fun startLoadsOncePerServer() {
        val player = FakeTavroPlayer()
        val logic = PlayerEntryLogic(PlayerScreenController(player))
        logic.start(option("a"))
        logic.start(option("a"))
        assertEquals(1, player.loadRequests.size)
    }

    @Test
    fun errorEventWithSingleServerIsTerminal() {
        val player = FakeTavroPlayer()
        val controller = PlayerScreenController(player)
        val logic = PlayerEntryLogic(controller)
        logic.start(option("a"))
        logic.onEvent(
            PlayerEvent.ErrorOccurred(PlayerError(PlayerErrorKind.NETWORK, "boom")),
        )
        assertEquals("a", controller.uiState.value.selectedServer?.id)
        assertEquals(1, player.loadRequests.size)
    }

    @Test
    fun stopThenStartReloads() {
        val player = FakeTavroPlayer()
        val logic = PlayerEntryLogic(PlayerScreenController(player))
        logic.start(option("a"))
        logic.stop()
        logic.start(option("a"))
        assertEquals(2, player.loadRequests.size)
    }
}
