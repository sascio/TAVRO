// Player caller wiring slice 1 (the owner, 2027-01-02): thin entry host
// that plays one caller-supplied stream through the real MAIN engine,
// surface and screen controller, transport-only controls. No policy
// port, sheets, cast, DI or held-item contact (StreamModels/720p held;
// existing ServerSourceOption consumed as-is).
package com.tavro.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tavro.player.PlaybackMode
import com.tavro.player.PlayerEvent
import com.tavro.player.TavroPlayer
import com.tavro.player.TavroPlayerFactory
import kotlinx.coroutines.delay

/** Load/event sequencing, plain logic so commonTest can drive it. */
class PlayerEntryLogic(
    private val controller: PlayerScreenController,
) {
    private var loadedServerId: String? = null

    /** Issue the load once per server id; repeat calls are no-ops. */
    fun start(server: ServerSourceOption) {
        if (loadedServerId == server.id) return
        loadedServerId = server.id
        controller.load.onServersUpdated(listOf(server), isSearchingStreams = false)
        controller.load.selectServer(server, isUserExplicit = false)
    }

    fun onEvent(event: PlayerEvent) {
        controller.onPlayerEvent(event)
    }

    fun tick() {
        controller.syncFromEngine()
    }

    fun stop() {
        controller.transport.pause()
        loadedServerId = null
    }
}

@Composable
fun PlayerEntryHost(
    factory: TavroPlayerFactory,
    server: ServerSourceOption,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val player: TavroPlayer = rememberTavroPlayer(factory, PlaybackMode.MAIN)
    val controller = remember(player) { PlayerScreenController(player) }
    val logic = remember(controller) { PlayerEntryLogic(controller) }
    val state by controller.uiState.collectAsState()

    LaunchedEffect(player, logic) {
        player.events.collect { logic.onEvent(it) }
    }
    LaunchedEffect(logic) {
        while (true) {
            logic.tick()
            delay(500)
        }
    }
    DisposableEffect(server.id, logic) {
        logic.start(server)
        onDispose { logic.stop() }
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        PlayerSurface(player, Modifier.fillMaxSize())
        Text(
            text = if (state.isPlaying) "Pause" else "Play",
            color = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .clickable { controller.transport.togglePlayPause() }
                .padding(24.dp),
        )
        Text(
            text = "Back",
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .clickable { onBack() }
                .padding(16.dp),
        )
        state.errorMessage?.let { message ->
            Text(
                text = message,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }
    }
}
