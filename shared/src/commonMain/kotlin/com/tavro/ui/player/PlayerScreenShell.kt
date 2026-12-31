// Expert AK round9 (sascio): K7 player-screen wiring slice — common
// PlayerScreen shell over the landed pieces only: PlayerSurface (expect/
// actual, G1), FailoverPill, SkipIntroOverlay, NextEpisodeCountdownOverlay
// (all landed by head 4f37eff), driven by K2 PlayerUiState.
//
// Layer/visibility rules mirror :app PlayerScreen at 4f37eff, simplified to
// what the landed state can honestly drive:
//  - FailoverPill top-center, hidden while hold-for-2x (app L1159);
//    episode-overlay suppression added by BQ below.
//  - Skip intro/outro bottom-end, visible only when not screen-locked and
//    not live (app L879); outro wins the label/isOutro flag (app L878).
//    Compact-landscape top-end docking + overlay lift math stay in :app
//    until window-dimension wiring lands — not invented here.
//  - Up-next countdown bottom-end, hidden on live streams (app L1128),
//    title from upNextEpisode (landed EpisodeItem.title).
// Expert BQ round17 (sascio): BM PlayerCenterAssembly (landed Big15)
// now composes directly above the surface (app Layer 7/7.5, before the
// Layer 8 bottom controls), so the [controls] slot only carries the
// still-unlanded children (top/bottom bars, gestures, sheets,
// side-panel). The screen-layer derivations BM kept caller-resolved
// (isMultiEpisode / isEpisodeOverlayActive / showHud, app L530-532 /
// L818) are now derived here verbatim from PlayerUiState fields —
// every input already lives in common state, nothing invented; see
// PlayerHudDerivationLogic. With the overlay flag in hand, the AK
// simplifications it blocked are also closed verbatim: FailoverPill
// notice + skip-intro/outro + up-next hide while the episode overlay
// is active (app L880 / L1128 / L1159) and FailoverPill receives
// showHud (app L1160), not raw controlsVisible. New center callbacks
// are defaulted no-ops ONLY for source compatibility (no landed
// caller; named-arg + trailing-[controls]-lambda call sites keep
// compiling) — the screen caller MUST wire all four, otherwise the
// visible cluster buttons are dead. onTryAnotherSource /
// playPauseFocusRequester forward BM's optional seams untouched.
// Cast/TV sheets, window/immersive/brightness/PiP platform effects
// and R.string labels stay platform/app work (K7 child batches/K8).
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
import androidx.compose.ui.focus.FocusRequester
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
    // Center-cluster callbacks (app L900-905): defaulted for source
    // compatibility only — caller must wire all four (see header).
    onPreviousEpisode: () -> Unit = {},
    onNextEpisode: () -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onSeekRelative: (deltaMs: Long) -> Unit = {},
    onTryAnotherSource: (() -> Unit)? = null,
    playPauseFocusRequester: FocusRequester? = null,
    controls: @Composable BoxScope.(PlayerUiState) -> Unit = {},
) {
    // Screen-layer derivations, verbatim app L530-532 / L818.
    val isMultiEpisode = playerIsMultiEpisode(
        mediaType = uiState.mediaType,
        seasonNumber = uiState.seasonNumber,
        hasAvailableEpisodes = uiState.availableEpisodes.isNotEmpty(),
    )
    val isEpisodeOverlayActive = playerIsEpisodeOverlayActive(
        isMultiEpisode = isMultiEpisode,
        isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
        isScreenLocked = uiState.isScreenLocked,
    )
    val showHud = playerShowHud(
        controlsVisible = uiState.controlsVisible,
        isScreenLocked = uiState.isScreenLocked,
        isEpisodeOverlayActive = isEpisodeOverlayActive,
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Surface first: actual attaches during apply, overlays compose
        // above it (HeroTrailerPlayer attach-before-load precedent).
        PlayerSurface(player, Modifier.fillMaxSize())

        // Layer 7/7.5: center cluster + standalone buffering spinner
        // (+ P2P badge slots), below the [controls] children that
        // carry app Layer 8 bottom controls.
        PlayerCenterAssembly(
            uiState = uiState,
            showHud = showHud,
            isMultiEpisode = isMultiEpisode,
            isEpisodeOverlayActive = isEpisodeOverlayActive,
            onPreviousEpisode = onPreviousEpisode,
            onNextEpisode = onNextEpisode,
            onTogglePlayPause = onTogglePlayPause,
            onSeekRelative = onSeekRelative,
            onTryAnotherSource = onTryAnotherSource,
            playPauseFocusRequester = playPauseFocusRequester,
        )

        controls(uiState)

        FailoverPill(
            notice = if (uiState.isFastForwarding2x || isEpisodeOverlayActive) {
                null
            } else {
                uiState.failoverNotice
            },
            controlsVisible = showHud,
            onDismiss = onDismissFailoverNotice,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        val isOutro = uiState.showSkipOutro
        SkipIntroOverlay(
            visible = (uiState.showSkipIntro || uiState.showSkipOutro) &&
                !uiState.isScreenLocked && !uiState.isLiveStream &&
                !isEpisodeOverlayActive,
            isOutro = isOutro,
            skipLabel = if (isOutro) "Skip Outro" else uiState.skipIntroLabel,
            onSkip = { if (isOutro) onSkipOutro() else onSkipIntro() },
            onDismiss = onDismissSkip,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Dimens.spacing24, bottom = Dimens.spacing24),
        )

        NextEpisodeCountdownOverlay(
            visible = uiState.showUpNextCard && !uiState.isLiveStream &&
                !isEpisodeOverlayActive,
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
