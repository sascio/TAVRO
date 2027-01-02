// Expert BM round16 (sascio): player center assembly — wires the
// landed PlayerCenterCluster + BufferingSpinner [below] slots to the
// BI P2pSwarmTelemetryBadge, mirroring :app PlayerScreen Layer 7 /
// 7.5 (L890-935) and PlayerControls badge branches (L797-807 center
// cluster, L979-988 standalone spinner) at head 4e80bf2 (Big14: BI
// badge landed). Landed files are NOT edited: the slot design from
// AO/AW/BI stays intact, this assembly is the slot caller BI named.
// Seams, all caller-resolved / landed common:
//  - State: K2 PlayerUiState (same package) already carries
//    isP2pStream/p2pPhaseLabel/p2pPeers/p2pSeeds/p2pDownloadSpeed;
//    no p2p parser/model moved, no core.p2p import. [formatSpeed]
//    forwards to the badge seam, default formatP2pSpeedLabel.
//  - showHud / isMultiEpisode / isEpisodeOverlayActive are passed in
//    (app derives them at L530-532/L818 from mediaType, selector and
//    lock state owned by the screen layer, not re-derived here).
//  - Callbacks (episode nav, play/pause, seek, try-another-source)
//    and playPauseFocusRequester are the caller's; no ViewModel,
//    no LocalContext/getInstance, no android/media3 imports.
//  - Landscape lift: app LocalConfiguration width>height ->
//    rememberWindowDimensions().widthDp>heightDp (landed expect,
//    AW precedent); LocalDensity is commonMain (AppTabRow precedent).
//  - Common BufferingSpinner dropped app isStartup/onTryAnotherSource
//    params earlier (AO); nothing to forward there.
// Badge gaps verbatim: 16dp under the center cluster (slot invoked
// only while its buffering spinner shows, matching app
// showBufferingSpinner && isP2p), Dimens.spacing12 under the
// standalone spinner. Intended call site: PlayerScreenShell
// [controls] slot (BoxScope receiver), above the surface layer.
// No delegates (no getValue/setValue imports). Unwired.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.rememberWindowDimensions

@Composable
fun BoxScope.PlayerCenterAssembly(
    uiState: PlayerUiState,
    showHud: Boolean,
    isMultiEpisode: Boolean,
    isEpisodeOverlayActive: Boolean,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekRelative: (deltaMs: Long) -> Unit,
    onTryAnotherSource: (() -> Unit)? = null,
    playPauseFocusRequester: FocusRequester? = null,
    formatSpeed: (Long) -> String = ::formatP2pSpeedLabel,
) {
    val windowDimensions = rememberWindowDimensions()
    val isLandscapePlayer = windowDimensions.widthDp > windowDimensions.heightDp
    val density = LocalDensity.current

    // Layer 7: center cluster, optically centered in landscape.
    PlayerCenterCluster(
        visible = playerCenterClusterVisible(showHud, uiState.isScreenLocked),
        isScrubbing = uiState.isScrubbing,
        isPlaying = uiState.isPlaying,
        isLoading = uiState.isLoading,
        isBuffering = uiState.isBuffering,
        seekIntervalSeconds = uiState.seekIntervalSeconds,
        isLiveStream = uiState.isLiveStream,
        hasPreviousEpisode = isMultiEpisode && uiState.hasPrevEpisode,
        hasNextEpisode = isMultiEpisode && uiState.hasNextEpisode,
        onPreviousEpisode = onPreviousEpisode,
        onNextEpisode = onNextEpisode,
        onTogglePlayPause = onTogglePlayPause,
        onSeekRelative = onSeekRelative,
        onTryAnotherSource = onTryAnotherSource,
        playPauseFocusRequester = playPauseFocusRequester,
        modifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                translationY = with(density) {
                    playerCenterTranslationYDp(isLandscapePlayer).dp.toPx()
                }
            },
        below = {
            // Invoked only while the cluster buffering spinner shows.
            if (uiState.isP2pStream) {
                P2pBadgeBelow(uiState, gap = 16.dp, formatSpeed = formatSpeed)
            }
        },
    )

    // Layer 7.5: standalone glass buffering spinner, HUD hidden.
    if (
        playerStandaloneBufferingVisible(
            showHud = showHud,
            isEpisodeOverlayActive = isEpisodeOverlayActive,
            isBuffering = uiState.isBuffering,
            isLoading = uiState.isLoading,
            isScreenLocked = uiState.isScreenLocked,
        )
    ) {
        BufferingSpinner(
            modifier = Modifier.align(Alignment.Center),
            below = {
                if (uiState.isP2pStream) {
                    P2pBadgeBelow(
                        uiState,
                        gap = Dimens.spacing12,
                        formatSpeed = formatSpeed,
                    )
                }
            },
        )
    }
}

/** Gap + badge exactly as :app composed it under both spinners. */
@Composable
private fun P2pBadgeBelow(
    uiState: PlayerUiState,
    gap: Dp,
    formatSpeed: (Long) -> String,
) {
    Spacer(modifier = Modifier.height(gap))
    P2pSwarmTelemetryBadge(
        phaseLabel = uiState.p2pPhaseLabel,
        peers = uiState.p2pPeers,
        seeds = uiState.p2pSeeds,
        downloadSpeed = uiState.p2pDownloadSpeed,
        formatSpeed = formatSpeed,
    )
}
