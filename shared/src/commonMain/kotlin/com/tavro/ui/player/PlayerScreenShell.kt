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
// Expert BU round18 (sascio): remaining landed HUD layers now compose
// in the shell in app z-order — Layer 5 gradients + Layer 6 top bar
// (app L818-862), Layer 8 bottom controls (app L934-997, direct
// PlayerBottomControls; the app wrapper's high-frequency progress-flow
// leaf collection stays caller work, positions come from uiState),
// Layer 9.5 unlock circle (app L999-1010), Layer 10 pinch/quality
// badge (app L864-871/L1012-1020) and Layer 12 resume snackbar (app
// L1143-1156); derivations in PlayerShellLayerLogic. The [controls]
// slot now only carries gestures, sheets and the side-panel (gesture
// HUD state is not in PlayerUiState — not invented). All new callbacks
// are defaulted (nullable where the landed child hides its affordance
// on null) ONLY for source compatibility — the screen caller MUST wire
// them, otherwise visible top/bottom buttons are dead; onBack,
// onToggleEpisodeSelector, scrub and panel-open callbacks especially.
// Caller-owned state forwarded as params: showRemainingTime (app local
// state), showUnlockButton (gesture-raised in app), isPipSupported
// (platform). Top-bar audio/subtitles and bottom audio/subtitles are
// distinct params because :app opens different panels from each
// (AUDIO_SUBTITLES vs AUDIO). Window-inset/cutout padding and the
// overlay-lift animation stay out until window wiring lands, matching
// the existing shell overlays.
// Expert BY round19 (sascio): the [controls] slot's remaining children
// now have named homes at their app z-positions. Gesture HUD renders
// from caller-resolved PlayerGestureHudState (verbatim mirror of the
// app overlay registers; pointerInput/AudioManager/brightness/haptics
// stay platform) directly above the surface — app Layer 2 position
// (L640-675), below gradients/top bar, so the 2x pill sits under the
// top bar exactly as in :app; isHolding2x/controlsVisible come from
// uiState (app L643-644). Episode selector (app Layer 10.5, L1022),
// side-panel (Layer 11, L1043) and cast/TV sheets (Layer 14, L1251)
// are caller-resolved slots: their composables are not landed in
// common yet (side-panel/sheets carry R.drawable/LocalConfiguration/
// cast-platform deps), so the shell fixes only their z-position and
// hands them uiState — no state or callbacks invented for them. All
// new params defaulted (empty HUD state renders nothing except the
// app-faithful 2x pill while isFastForwarding2x), placed before
// [controls] so trailing-lambda call sites keep compiling; [controls]
// itself is retained for source compatibility as a generic slot at
// its existing position. Window/immersive/brightness/PiP platform
// effects and R.string labels stay platform/app work (K8).
// Expert CW round25 (sascio): dedicated [gestureMatrix] slot Layer 2
// position par (surface ke baad, HUD assembly se pehle — app L640-675
// matrix wahi hai, HUD children uske andar the). Generic [controls]
// slot Layer 8 ke upar hai; fillMaxSize gesture matrix wahan lagane
// se top/bottom/center buttons ke touches swallow hote, isliye matrix
// controls slot me NAHI jata. Defaulted empty sirf source compat ke
// liye — screen caller MUST supply kare (CallerAssembly patch karta
// hai), warna tap/pinch/drag/hold kuch kaam nahi karega. Matrix kuch
// render nahi karta; HUD snapshot gestureHudState se hi aata hai.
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import com.tavro.player.TavroPlayer
import dev.chrisbanes.haze.hazeSource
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
    // Top-bar callbacks (app L841-861): defaulted for source
    // compatibility only — caller must wire (see header). Nullable
    // where the landed child hides its affordance on null.
    onBack: () -> Unit = {},
    onToggleLock: (() -> Unit)? = null,
    onServerClick: () -> Unit = {},
    onToggleEpisodeSelector: () -> Unit = {},
    onTopAudioSubtitlesClick: () -> Unit = {},
    onCastClick: (() -> Unit)? = null,
    onOverflowClick: () -> Unit = {},
    isPipSupported: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
    // Bottom-controls callbacks (app L960-996), same rule. The bottom
    // next-episode button reuses [onNextEpisode] above (app wires both
    // to playNextEpisode); cast reuses [onCastClick] (app opens the
    // same cast sheet from top bar and bottom dock).
    showRemainingTime: Boolean = true,
    onToggleRemainingTime: () -> Unit = {},
    onScrubStart: (positionMs: Long) -> Unit = {},
    onScrubProgress: (positionMs: Long) -> Unit = {},
    onScrubEnd: (positionMs: Long) -> Unit = {},
    onOpenEpisodes: (() -> Unit)? = null,
    onOpenSources: (() -> Unit)? = null,
    onSelectServer: ((ServerSourceOption) -> Unit)? = null,
    onOpenSpeed: () -> Unit = {},
    onOpenAudioSubtitles: () -> Unit = {},
    onOpenQuality: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onOpenSubtitles: (() -> Unit)? = null,
    onOpenExternalPlayer: (() -> Unit)? = null,
    onCycleAspectRatio: (() -> Unit)? = null,
    onSelectAspectRatio: ((AspectRatioMode) -> Unit)? = null,
    onSelectVideoDecoderMode: ((VideoDecoderMode) -> Unit)? = null,
    onSelectSpeed: ((Float) -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    // Unlock / HUD-toast / resume callbacks (app L999-1020/L1143-1152).
    showUnlockButton: Boolean = false,
    onUnlocked: () -> Unit = {},
    onDismissHudToast: () -> Unit = {},
    onStartOver: () -> Unit = {},
    // Gesture HUD snapshot (app overlay registers, caller-resolved)
    // and caller-resolved slots at app z-positions (see BY header):
    // episode selector Layer 10.5, side-panel Layer 11, sheets
    // Layer 14. Defaulted empty for source compatibility only — the
    // screen caller MUST supply side-panel/sheets content, otherwise
    // panel-open callbacks above open nothing.
    gestureHudState: PlayerGestureHudState = PlayerGestureHudState(),
    gestureMatrix: @Composable BoxScope.(PlayerUiState) -> Unit = {},
    episodeSelector: @Composable BoxScope.(PlayerUiState) -> Unit = {},
    sidePanel: @Composable BoxScope.(PlayerUiState) -> Unit = {},
    sheets: @Composable BoxScope.(PlayerUiState) -> Unit = {},
    controls: @Composable BoxScope.(PlayerUiState) -> Unit = {},
    // Expert DA round26: host-owned joins jo pehle kahin apply nahi
    // hote the — pinch/ZOOM surface scale (app L622-627, PiP me host
    // 1f bhejta hai), PiP par gesture matrix+HUD gate (app L640
    // !isInPip; HUD app me overlay ke andar tha), haze source capture
    // (app L564-567, host keepHazeSource + LocalPlayerHazeState deta
    // hai). Defaulted sirf source compat — host MUST supply.
    surfaceScale: Float = 1f,
    isInPip: Boolean = false,
    keepHazeSource: Boolean = false,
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
    // Layer derivations, verbatim app L864-888 / L996.
    val activeHudToast = playerActiveHudToast(
        isEpisodeOverlayActive = isEpisodeOverlayActive,
        isFastForwarding2x = uiState.isFastForwarding2x,
        hasFailoverNotice = uiState.failoverNotice != null,
        pinchAspectToast = uiState.pinchAspectToast,
        qualityIndicatorToast = uiState.qualityIndicatorToast,
    )
    val isSkipOverlayVisible =
        (uiState.showSkipIntro || uiState.showSkipOutro) &&
            !uiState.isScreenLocked && !uiState.isLiveStream &&
            !isEpisodeOverlayActive
    val hideRightQuickPills = playerHideRightQuickPills(
        isSkipOverlayVisible = isSkipOverlayVisible,
        showUpNextCard = uiState.showUpNextCard,
        isLiveStream = uiState.isLiveStream,
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Surface first: actual attaches during apply, overlays compose
        // above it (HeroTrailerPlayer attach-before-load precedent).
        // DA: haze source wrapper + clip/scale app L564-567/L619-627
        // verbatim (backdrop/dim layers abhi shell me nahi, host
        // header census dekho).
        val hazeState = LocalPlayerHazeState.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (keepHazeSource && hazeState != null) {
                        Modifier.hazeSource(state = hazeState)
                    } else {
                        Modifier
                    }
                )
        ) {
            PlayerSurface(
                player,
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer {
                        scaleX = surfaceScale
                        scaleY = surfaceScale
                    },
            )
        }

        // Layer 2 gesture matrix (app L640-675, CW header): pointer
        // only, controls ke neeche taaki buttons touches pehle lein.
        // DA: PiP me matrix+HUD band (app L640).
        if (!isInPip) gestureMatrix(uiState)

        // Layer 2 HUD children (app L666-795 inside the gesture
        // overlay): ripple halves, brightness/volume capsule, 2x
        // pill. The pointerInput matrix stays platform (BY header).
        if (!isInPip) {
            PlayerGestureHudAssembly(
                state = gestureHudState,
                isHolding2x = uiState.isFastForwarding2x,
                controlsVisible = uiState.controlsVisible,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Layer 5: top & bottom soft gradients (app L819-826).
        PlayerTopGradient(
            visible = showHud,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        PlayerBottomGradient(
            visible = showHud,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Layer 6: top bar (app L829-862). onServerClick is not wired
        // in :app either (child default); forwarded for the caller.
        PlayerTopBar(
            visible = showHud,
            isScrubbing = uiState.isScrubbing,
            title = uiState.mediaTitle,
            subtitle = uiState.episodeTitle,
            isTvSeries = isMultiEpisode,
            isLiveStream = uiState.isLiveStream,
            seasonNumber = uiState.seasonNumber,
            episodeNumber = uiState.episodeNumber,
            isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
            isOfflinePlayback = uiState.isOfflinePlayback,
            selectedServer = uiState.selectedServer,
            isScreenLocked = uiState.isScreenLocked,
            onToggleLock = onToggleLock,
            onServerClick = onServerClick,
            onToggleEpisodeSelector = onToggleEpisodeSelector,
            onAudioSubtitlesClick = onTopAudioSubtitlesClick,
            onCastClick = onCastClick ?: {},
            onOverflowClick = onOverflowClick,
            isPipSupported = isPipSupported,
            onEnterPip = onEnterPip,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Layer 7/7.5: center cluster + standalone buffering spinner
        // (+ P2P badge slots), below the Layer 8 bottom controls.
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

        // Layer 8: bottom controls (app L934-997). Positions come from
        // uiState; the app wrapper's progress-flow leaf collection is
        // caller work (see header). selectedQuality is non-null in
        // state, nullable in the child — forwarded as-is.
        PlayerBottomControls(
            visible = showHud,
            isScrubbing = uiState.isScrubbing,
            currentPositionMs = uiState.currentPositionMs,
            durationMs = uiState.durationMs,
            bufferedPositionMs = uiState.bufferedPositionMs,
            scrubPositionMs = uiState.scrubPositionMs,
            playbackSpeed = uiState.playbackSpeed,
            isTvSeries = isMultiEpisode,
            isLiveStream = uiState.isLiveStream,
            hasNextEpisode = uiState.hasNextEpisode,
            mediaTitle = uiState.mediaTitle,
            episodeTitle = uiState.episodeTitle,
            seasonNumber = uiState.seasonNumber,
            episodeNumber = uiState.episodeNumber,
            serverName = uiState.selectedServer?.serverName,
            logoUrl = uiState.logoUrl,
            genres = uiState.genres,
            rating = uiState.rating,
            contentRating = uiState.contentRating,
            showRemainingTime = showRemainingTime,
            aspectRatioMode = uiState.aspectRatioMode,
            videoDecoderMode = uiState.videoDecoderMode,
            activeVideoDecoderName = uiState.activeVideoDecoderName,
            selectedServer = uiState.selectedServer,
            selectedQuality = uiState.selectedQuality,
            availableServers = uiState.availableServers,
            activeSidePanel = uiState.activeSidePanel,
            isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
            sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
            onToggleRemainingTime = onToggleRemainingTime,
            onScrubStart = onScrubStart,
            onScrubProgress = onScrubProgress,
            onScrubEnd = onScrubEnd,
            onOpenEpisodes = onOpenEpisodes,
            onOpenSources = onOpenSources,
            onSelectServer = onSelectServer,
            onOpenSpeed = onOpenSpeed,
            onOpenAudioSubtitles = onOpenAudioSubtitles,
            onOpenQuality = onOpenQuality,
            onOpenAudio = onOpenAudio,
            onOpenSubtitles = onOpenSubtitles,
            onOpenExternalPlayer = onOpenExternalPlayer,
            onEnterPip = onEnterPip,
            onOpenCast = onCastClick,
            onCycleAspectRatio = onCycleAspectRatio,
            onSelectAspectRatio = onSelectAspectRatio,
            onSelectVideoDecoderMode = onSelectVideoDecoderMode,
            onSelectSpeed = onSelectSpeed,
            onLockScreen = onLockScreen,
            onOpenSettings = onOpenSettings,
            onNextEpisode = onNextEpisode,
            subtitlesActive = playerSubtitlesActive(
                selectedSubtitleId = uiState.selectedSubtitle.id,
                selectedSubtitleLabel = uiState.selectedSubtitle.label,
            ),
            hideRightQuickPills = hideRightQuickPills,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Generic [controls] slot, retained for source compatibility;
        // gestures (CW Layer 2 slot)/sheets/side-panel named homes me.
        controls(uiState)

        // Layer 9.5: unlock circle (app L999-1010); cutout inset stays
        // with window wiring, start padding kept.
        PlayerUnlockCircle(
            visible = uiState.isScreenLocked && showUnlockButton,
            onUnlocked = onUnlocked,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = Dimens.spacing24),
        )

        // Layer 10: pinch aspect / quality HUD badge (app L1012-1020).
        PinchAspectBadge(
            label = activeHudToast,
            controlsVisible = showHud,
            onDismissed = onDismissHudToast,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Layer 10.5 episode selector + Layer 11 side-panel
        // (caller-resolved slots, app L1022/L1043 z-position).
        episodeSelector(uiState)
        sidePanel(uiState)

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
            visible = isSkipOverlayVisible,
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

        // Layer 12: resume notice snackbar (app L1143-1156); inset and
        // overlay-lift stay with window wiring (see header).
        ResumeNoticeSnackbar(
            resumeNotice = if (isEpisodeOverlayActive) {
                null
            } else {
                uiState.resumeNotice
            },
            onStartOver = onStartOver,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = Dimens.spacing24, bottom = Dimens.spacing24),
        )

        // Layer 14 cast/TV sheets (caller-resolved slot, app L1251
        // z-position, topmost).
        sheets(uiState)
    }
}
