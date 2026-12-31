// Expert AK round9 (sascio): K7 player-screen wiring slice — common
// PlayerScreen shell over the landed pieces only: PlayerSurface (expect/
// actual, G1), FailoverPill, SkipIntroOverlay, NextEpisodeCountdownOverlay
// (all landed by head 4f37eff), driven by K2 PlayerUiState.
//
// Layer/visibility rules mirror :app PlayerScreen at 4f37eff, simplified to
// what the landed state can honestly drive:
//  - FailoverPill top-center, hidden while hold-for-2x (app L1159);
//    episode-overlay suppression is the caller's controls slot concern.
//  - Skip intro/outro bottom-end, visible only when not screen-locked and
//    not live (app L879); outro wins the label/isOutro flag (app L878).
//    Compact-landscape top-end docking + overlay lift math stay in :app
//    until window-dimension wiring lands — not invented here.
//  - Up-next countdown bottom-end, hidden on live streams (app L1128),
//    title from upNextEpisode (landed EpisodeItem.title).
// Controls/gestures/sheets/side-panel children (PlayerControls 2680L etc.)
// are NOT landed yet, so they arrive through the [controls] slot instead of
// being faked; cast/TV sheets, window/immersive/brightness/PiP platform
// effects and R.string labels stay platform/app work (K7 child batches/K8).
// No LocalContext/getInstance/media3/android imports. Stateless: caller
// collects PlayerScreenController.uiState and passes the value in, so no
// delegated properties and no delegate-operator import trap.
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.tavro.player.TavroPlayer
import com.tavro.ui.theme.Dimens

@Composable
fun PlayerScreenShell(
    player: TavroPlayer,
    uiState: PlayerUiState,
    onSkipIntro: () -> Unit,
    onSkipOutro: () -> Unit,
    onDismissSkip: () -> Unit,
    onPlayNextEpisode: () -> Unit,
    onCancelUpNext: () -> Unit,
    onDismissFailoverNotice: () -> Unit,
    modifier: Modifier = Modifier,
    controls: @Composable BoxScope.(PlayerUiState) -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Surface first: actual attaches during apply, overlays compose
        // above it (HeroTrailerPlayer attach-before-load precedent).
        PlayerSurface(player, Modifier.fillMaxSize())

        controls(uiState)

        FailoverPill(
            notice = if (uiState.isFastForwarding2x) null else uiState.failoverNotice,
            controlsVisible = uiState.controlsVisible,
            onDismiss = onDismissFailoverNotice,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        val isOutro = uiState.showSkipOutro
        SkipIntroOverlay(
            visible = (uiState.showSkipIntro || uiState.showSkipOutro) &&
                !uiState.isScreenLocked && !uiState.isLiveStream,
            isOutro = isOutro,
            skipLabel = if (isOutro) "Skip Outro" else uiState.skipIntroLabel,
            onSkip = { if (isOutro) onSkipOutro() else onSkipIntro() },
            onDismiss = onDismissSkip,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Dimens.spacing24, bottom = Dimens.spacing24),
        )

        NextEpisodeCountdownOverlay(
            visible = uiState.showUpNextCard && !uiState.isLiveStream,
            nextEpisodeTitle = uiState.upNextEpisode?.title
                ?: uiState.episodeTitle
                ?: "",
            countdownSeconds = uiState.upNextCountdownSeconds,
            onPlayNow = onPlayNextEpisode,
            onCancel = onCancelUpNext,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Dimens.spacing24, bottom = Dimens.spacing24),
        )
    }
}
