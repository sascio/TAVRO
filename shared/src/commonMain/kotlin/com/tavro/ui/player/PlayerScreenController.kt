// Expert AK round9 (sascio): K7 player-screen wiring slice — the session
// facade that finally connects the landed K5 transport (expert AC, big6)
// and K6 load/failover (expert AG, big7) controllers to ONE PlayerUiState.
//
// Why this exists: AG's seam note — PlayerLoadController already takes a
// shared MutableStateFlow<PlayerUiState>, but PlayerTransportController
// created its own, so a screen observing either flow would miss the other
// controller's writes (failover pill vs position/playing). This facade owns
// the single flow and hands it to both (transport via the AK optional
// sharedUiState param staged alongside; load via its existing param).
//
// Scope is wiring only: no new playback policy. Transport commands stay on
// [transport], load/failover on [load]; this class adds only the joins a
// screen/ViewModel would otherwise hand-roll:
//  - engine event routing (ErrorOccurred -> K6 failover, Ended -> K5
//    END_OF_EPISODE sleep consumption, everything else -> state sync),
//  - screen-owned field updates (skip/up-next/toast visibility) through
//    [updateUiState] so the shell never needs the mutable flow itself.
// PlayerViewModel class itself is still LAST (K8 wiring/device gate);
// stream-resolution/scrobble ports, stall timers, scoring, quality
// selection and the 720p cap stay held exactly as AC/AG left them
// (resolver-side, sascio decision pending). GiftModels/StreamModels/entry
// install/DI S6a/secret migration/draft_* untouched.
// Delegate-free plain class: no Compose, no delegated properties.
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.player.PlayerEvent
import com.tavro.player.TavroPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PlayerScreenController(
    private val player: TavroPlayer,
    initialState: PlayerUiState = PlayerUiState(),
) {
    private val _uiState = MutableStateFlow(initialState)

    /** The one state flow the screen observes; both controllers write it. */
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val transport: PlayerTransportController =
        PlayerTransportController(player, sharedUiState = _uiState)

    val load: PlayerLoadController = PlayerLoadController(player, _uiState)

    /**
     * Route one engine event. Returns the failover outcome for
     * [PlayerEvent.ErrorOccurred] (caller logging/tests), null otherwise.
     * Error routing goes through K6 policy untouched: smart failover off
     * still settles terminal, on still burns the current server first.
     */
    fun onPlayerEvent(event: PlayerEvent): PlayerLoadResult? = when (event) {
        is PlayerEvent.ErrorOccurred -> {
            val result = load.onEngineError(event.error)
            transport.syncFromEngine()
            result
        }
        PlayerEvent.Ended -> {
            transport.onPlaybackEnded()
            transport.syncFromEngine()
            null
        }
        PlayerEvent.FirstFrameRendered,
        PlayerEvent.TracksChanged,
        PlayerEvent.PreviewCapReached,
        is PlayerEvent.PictureInPictureChanged -> {
            transport.syncFromEngine()
            null
        }
    }

    /** Periodic engine pull for the screen ticker; timers stay caller's. */
    fun syncFromEngine() = transport.syncFromEngine()

    /**
     * Screen-owned PlayerUiState fields (showSkipIntro/showUpNextCard/
     * toastMessage/...) without exposing the mutable flow. Engine- and
     * load-owned fields should go through [transport]/[load] instead.
     */
    fun updateUiState(transform: (PlayerUiState) -> PlayerUiState) {
        _uiState.update(transform)
    }

    fun dismissToast() = updateUiState { it.copy(toastMessage = null) }

    fun dismissSkipIntro() = updateUiState {
        it.copy(showSkipIntro = false, showSkipOutro = false)
    }

    fun dismissUpNext() = updateUiState { it.copy(showUpNextCard = false) }
}
