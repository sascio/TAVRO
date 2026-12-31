// Expert DA round26 (sascio): player screen HOST assembly — census ke
// baad bacha sabse bada safe join. Base head d8ccd1a (PR #40
// kmp/shared-integration draft). Compile/device UNVERIFIED; CI gate
// lead ke paas. Push/repo/board edit nahi.
//
// Census @d8ccd1a (plain reading): common screen stack complete hai
// (shell+caller assembly+gesture matrix+sheets/side-panel/episode
// slots, ~16.7kL shared player) lekin uska KOI caller nahi — app
// PlayerScreen (1717L) + PlayerViewModel (7534L, Media3) abhi bhi
// asal screen hai. Bache joins: (1) ye host state/effects, (2) VM
// actions/seams/bundle binds, (3) platform seams actuals (gesture
// brightness/volume, PiP, cast, immersive/brightness-restore,
// lifecycle/load/exit), (4) shell me abhi nahi: Layer-0 backdrop,
// paused dim, subtitle cue layer, Layer-4 error screen, (5) engine
// data-source lane app-only (sequential/disguised-HLS/etc, androidMain
// Media3 migration alag rounds). Ye file (1) band karti hai; baaki
// caller-resolved params se explicit hain, kuch invent nahi.
//
// App mirror (PlayerScreen.kt @d8ccd1a):
//  - Hoisted locals verbatim: showUnlockButton+unlockDismissJob
//    (L125-126, trigger L205-209: show, cancel purana, 3500ms baad
//    hide), sheetsVisibility (L127-129 ka CO model), showRemainingTime
//    (L130, default true), gestureHud snapshot (CW), player/
//    playPause FocusRequesters (L131/L195), isPinchGestureInProgress
//    + videoSurfaceScale (L168-172).
//  - fillScale pure helper: app L158-167 formula verbatim, lekin dims
//    caller deta hai (video size engine se, screen size platform se) —
//    yahan LocalConfiguration/displayMetrics nahi. Screen aspect
//    max/min (landscape-normalized) app verbatim pin hai.
//  - Aspect spring effect L174-193 verbatim (pinch ke dauraan skip,
//    0.005 threshold, stiffness 650, zoom-out NoBouncy warna 0.82).
//  - Focus effects: initial request (L221-223), TV+controlsVisible
//    100ms playPause (L225-232, try/catch verbatim), focus-restore
//    (L234-238, CS playerShouldRestorePlayerFocus se). PiP-close
//    effect L240-245. Back: PlatformBackHandler -> CS
//    executePlayerBack (app L210-217/L249-251; TV preselected clear
//    NAHI hota, CS header wala farq yahan bhi).
//  - Haze: rememberHazeState + LocalPlayerHazeState provider
//    (L392-393), anyPlayerOverlayVisible derivation L531-547
//    verbatim (pure helper), keepHazeSource 340ms tail L548-558.
//    Shell surface wrapper hazeSource capture karta hai (DA patch).
//  - D-pad/key handling L400-528: classification common Key se,
//    decision pure (playerKeyDecision, test pins). Do farq: native
//    keyCode fallback nahi (common Key wahi keys deta hai; headset
//    hook common me pin nahi kiya — caller chahe to alag seam), aur
//    repeatCount native hai isliye REQUIRED seam keyRepeatCount
//    (Android caller nativeEvent repeat, iOS 0). Multiplier
//    >=10:4x >=5:2x, base step max(seekInterval,5s) verbatim.
//    showControls/hideControls/play/pause PlayerScreenActions me
//    nahi hain isliye alag REQUIRED PlayerHostKeyActions bundle.
//  - Wraps (data-class copy, DA patches): actions.onShowUnlockButton
//    = host trigger + caller ka (caller consciously no-op bind kar
//    sakta hai); onUnlocked = caller ka (MUST setScreenLocked(false)
//    bind kare, app L1001-1004) + host hide/cancel. Gesture
//    onPinchScaleChanged/onPinchGestureActiveChanged host surface
//    scale/pinch flag set karke caller ko bhi forward; locked tap =
//    trigger + caller. Surface scale shell tak jata hai, PiP me 1f
//    (app L622). Pehle ye scale kahin apply hi nahi hota tha.
//  - Caller ke paas bacha (params me explicit): VM binds (actions/
//    gestureActions/keyActions/sheetsBundle), gesture platform seams
//    actuals, handoffContext+tvCompanionSheet, isInPip/isPipSupported/
//    onEnterPip platform state, video/screen dims, load/lifecycle/
//    immersive/brightness-restore effects (host ke bahar lagao).
//
// Wiring example (screen caller):
//   PlayerScreenHostAssembly(
//       player = player, uiState = uiState,
//       actions = PlayerScreenActions(...),       // VM binds, sab required
//       sheetsBundle = PlayerSheetsBundle(...),
//       handoffContext = { buildHandoffContext() },
//       onPlaybackHandedOffToTv = { pause() },
//       tvCompanionSheet = { handoff, preselected, onDismiss -> ... },
//       gestureSeams = PlayerGesturePlatformSeams(...),
//       gestureActions = PlayerGestureActions(...),
//       keyActions = PlayerHostKeyActions(...),
//       keyRepeatCount = { it.nativeKeyEvent.repeatCount }, // androidMain caller
//       isInPip = isInPip, isPipSupported = isPipSupported,
//       onEnterPip = { enterPip() },
//       videoWidth = videoWidth, videoHeight = videoHeight,
//       screenWidthPx = screenW, screenHeightPx = screenH,
//   )
//
// No android/LocalContext/getInstance/Media3 imports; sab commonMain,
// Media3 androidMain me hi rehta hai. 720p: kuch nahi. Held:
// GiftModels/StreamModels/entry install/DI S6a/secret migration/
// draft_* untouched. PR77: naya file, koi app copy exclude nahi; app
// PlayerScreen wiring round me is host se replace hoga.
package com.tavro.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.tavro.data.tv.TvDevice
import com.tavro.data.tv.TvHandoffPayload
import com.tavro.player.TavroPlayer
import com.tavro.ui.components.PlatformBackHandler
import com.tavro.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** App fillScale (L158-167) verbatim; dims caller-resolved (header). */
fun playerFillScale(
    videoWidth: Int,
    videoHeight: Int,
    screenWidthPx: Float,
    screenHeightPx: Float,
): Float {
    val screenAspect = if (screenHeightPx > 0f) {
        max(screenWidthPx, screenHeightPx) / min(screenWidthPx, screenHeightPx)
    } else {
        16f / 9f
    }
    val videoAspect = if (videoWidth > 0 && videoHeight > 0) {
        videoWidth.toFloat() / videoHeight.toFloat()
    } else {
        16f / 9f
    }
    return if (videoAspect > 0f && screenAspect > 0f) {
        max(screenAspect / videoAspect, videoAspect / screenAspect)
            .coerceIn(1.08f, 2.2f)
    } else {
        1.28f
    }
}

/** App anyPlayerOverlayVisible (L531-547) verbatim, haze tail ke liye. */
fun playerAnyOverlayVisible(
    uiState: PlayerUiState,
    isInPip: Boolean,
    showUnlockButton: Boolean,
): Boolean {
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
    return !isInPip && (
        (uiState.controlsVisible && !uiState.isScreenLocked) ||
            isEpisodeOverlayActive ||
            uiState.activeSidePanel != PlayerSidePanelType.NONE ||
            uiState.isBuffering ||
            uiState.isLoading ||
            showUnlockButton ||
            uiState.isFastForwarding2x ||
            uiState.showSkipIntro ||
            uiState.showSkipOutro ||
            uiState.showUpNextCard ||
            uiState.resumeNotice != null ||
            uiState.failoverNotice != null ||
            !uiState.pinchAspectToast.isNullOrBlank() ||
            !uiState.qualityIndicatorToast.isNullOrBlank()
        )
}

/** Key actions jo PlayerScreenActions me nahi hain, sab REQUIRED. */
class PlayerHostKeyActions(
    val showControls: () -> Unit,
    val hideControls: () -> Unit,
    val play: () -> Unit,
    val pause: () -> Unit,
)

/** App key handler (L400-528) ka decision, pure. */
enum class PlayerKeyAction {
    NONE,
    BACK,
    SHOW_UNLOCK,
    SEEK_LEFT,
    SEEK_RIGHT,
    SHOW_CONTROLS,
    HIDE_CONTROLS,
    TOGGLE_PLAY_PAUSE,
    PLAY,
    PAUSE,
    NEXT_EPISODE,
    PREV_EPISODE,
}

data class PlayerKeyDecision(
    val consumed: Boolean,
    val action: PlayerKeyAction = PlayerKeyAction.NONE,
    val seekDeltaMs: Long = 0L,
)

fun playerKeyDecision(
    key: Key,
    isDown: Boolean,
    isUp: Boolean,
    repeatCount: Int,
    uiState: PlayerUiState,
): PlayerKeyDecision {
    val isSeekLeft = key == Key.DirectionLeft
    val isSeekRight = key == Key.DirectionRight
    val isUpKey = key == Key.DirectionUp
    val isDownKey = key == Key.DirectionDown
    val isPlayPauseKey = key == Key.DirectionCenter ||
        key == Key.Enter ||
        key == Key.NumPadEnter ||
        key == Key.Spacebar ||
        key == Key.MediaPlayPause
    val isMediaPlay = key == Key.MediaPlay
    val isMediaPause = key == Key.MediaPause
    val isMediaStop = key == Key.MediaStop
    val isFastForward = key == Key.MediaFastForward
    val isRewind = key == Key.MediaRewind
    val isNextKey = key == Key.MediaNext
    val isPrevKey = key == Key.MediaPrevious
    val isBackOrEscape = key == Key.Escape || key == Key.Back

    val isKnown = isSeekLeft || isSeekRight || isUpKey || isDownKey ||
        isPlayPauseKey || isMediaPlay || isMediaPause || isMediaStop ||
        isFastForward || isRewind || isNextKey || isPrevKey ||
        isBackOrEscape

    if (isUp) return PlayerKeyDecision(consumed = isKnown)
    if (!isDown) return PlayerKeyDecision(consumed = false)

    if (isBackOrEscape) {
        return PlayerKeyDecision(true, PlayerKeyAction.BACK)
    }

    if (uiState.isScreenLocked) {
        val lockedKey = isSeekLeft || isSeekRight || isUpKey ||
            isDownKey || isPlayPauseKey || isMediaPlay || isMediaPause ||
            isMediaStop || isFastForward || isRewind || isNextKey ||
            isPrevKey
        return if (lockedKey) {
            PlayerKeyDecision(true, PlayerKeyAction.SHOW_UNLOCK)
        } else {
            PlayerKeyDecision(consumed = false)
        }
    }

    val baseStepMs = (uiState.seekIntervalSeconds * 1000L)
        .coerceAtLeast(5000L)
    val multiplier = when {
        repeatCount >= 10 -> 4L
        repeatCount >= 5 -> 2L
        else -> 1L
    }
    val seekDeltaMs = baseStepMs * multiplier

    return when {
        isSeekLeft -> PlayerKeyDecision(
            true, PlayerKeyAction.SEEK_LEFT, seekDeltaMs,
        )
        isSeekRight -> PlayerKeyDecision(
            true, PlayerKeyAction.SEEK_RIGHT, seekDeltaMs,
        )
        isUpKey -> PlayerKeyDecision(true, PlayerKeyAction.SHOW_CONTROLS)
        isDownKey -> if (uiState.controlsVisible) {
            PlayerKeyDecision(true, PlayerKeyAction.HIDE_CONTROLS)
        } else {
            PlayerKeyDecision(consumed = false)
        }
        isPlayPauseKey ->
            PlayerKeyDecision(true, PlayerKeyAction.TOGGLE_PLAY_PAUSE)
        isMediaPlay -> PlayerKeyDecision(true, PlayerKeyAction.PLAY)
        isMediaPause || isMediaStop ->
            PlayerKeyDecision(true, PlayerKeyAction.PAUSE)
        isFastForward -> PlayerKeyDecision(
            true, PlayerKeyAction.SEEK_RIGHT, baseStepMs,
        )
        isRewind -> PlayerKeyDecision(
            true, PlayerKeyAction.SEEK_LEFT, baseStepMs,
        )
        // App: next/prev key consumed hota hai chahe episode ho ya na
        // ho (L515-526); gate execute me hai.
        isNextKey -> PlayerKeyDecision(true, PlayerKeyAction.NEXT_EPISODE)
        isPrevKey -> PlayerKeyDecision(true, PlayerKeyAction.PREV_EPISODE)
        else -> PlayerKeyDecision(consumed = false)
    }
}

/**
 * Screen host: hoisted state/effects/keys/haze ke saath poora
 * PlayerScreenCallerAssembly. Dekho file header census, wiring
 * example aur caller-side bache kaam ke liye.
 */
@Composable
fun PlayerScreenHostAssembly(
    player: TavroPlayer,
    uiState: PlayerUiState,
    actions: PlayerScreenActions,
    sheetsBundle: PlayerSheetsBundle,
    handoffContext: () -> TvHandoffPayload?,
    onPlaybackHandedOffToTv: (() -> Unit)? = null,
    tvCompanionSheet: @Composable (
        handoffContext: TvHandoffPayload?,
        preselectedTv: TvDevice?,
        onDismiss: () -> Unit,
    ) -> Unit,
    gestureSeams: PlayerGesturePlatformSeams,
    gestureActions: PlayerGestureActions,
    keyActions: PlayerHostKeyActions,
    /** Native repeat count seam, REQUIRED (file header). */
    keyRepeatCount: (KeyEvent) -> Int,
    isInPip: Boolean,
    isPipSupported: Boolean,
    onEnterPip: () -> Unit,
    videoWidth: Int,
    videoHeight: Int,
    screenWidthPx: Float,
    screenHeightPx: Float,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()

    var showUnlockButton by remember { mutableStateOf(false) }
    var unlockDismissJob by remember { mutableStateOf<Job?>(null) }
    var sheetsVisibility by remember {
        mutableStateOf(PlayerSheetsVisibility())
    }
    var showRemainingTime by remember { mutableStateOf(true) }
    var gestureHudState by remember { mutableStateOf(PlayerGestureHudState()) }
    val playerFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val windowDimensions = rememberWindowDimensions()

    val fillScale = playerFillScale(
        videoWidth = videoWidth,
        videoHeight = videoHeight,
        screenWidthPx = screenWidthPx,
        screenHeightPx = screenHeightPx,
    )

    var isPinchGestureInProgress by remember { mutableStateOf(false) }
    var videoSurfaceScale by remember {
        mutableFloatStateOf(
            if (uiState.aspectRatioMode == AspectRatioMode.ZOOM) {
                fillScale
            } else {
                1.0f
            }
        )
    }

    // App triggerShowUnlockButton (L205-209) verbatim.
    fun triggerShowUnlockButton() {
        showUnlockButton = true
        unlockDismissJob?.cancel()
        unlockDismissJob = coroutineScope.launch {
            delay(3500L)
            showUnlockButton = false
        }
    }

    val wrappedActions = remember(actions) {
        actions.copy(
            onShowUnlockButton = {
                triggerShowUnlockButton()
                actions.onShowUnlockButton()
            },
            onUnlocked = {
                actions.onUnlocked()
                unlockDismissJob?.cancel()
                showUnlockButton = false
            },
        )
    }
    val wrappedGestureActions = remember(gestureActions) {
        gestureActions.copy(
            onPinchScaleChanged = { scale ->
                videoSurfaceScale = scale
                gestureActions.onPinchScaleChanged(scale)
            },
            onPinchGestureActiveChanged = { active ->
                isPinchGestureInProgress = active
                gestureActions.onPinchGestureActiveChanged(active)
            },
            onLockedScreenTap = {
                triggerShowUnlockButton()
                gestureActions.onLockedScreenTap()
            },
        )
    }

    // App aspect spring (L174-193) verbatim.
    LaunchedEffect(uiState.aspectRatioMode, fillScale) {
        if (!isPinchGestureInProgress) {
            val targetScale = when (uiState.aspectRatioMode) {
                AspectRatioMode.ZOOM -> fillScale
                else -> 1.0f
            }
            if (abs(videoSurfaceScale - targetScale) > 0.005f) {
                val isZoomingOut = targetScale <= 1.01f
                val anim = Animatable(videoSurfaceScale)
                anim.animateTo(
                    targetValue = targetScale,
                    animationSpec = if (isZoomingOut) {
                        spring<Float>(
                            stiffness = 650f,
                            dampingRatio = Spring.DampingRatioNoBouncy,
                        )
                    } else {
                        spring<Float>(stiffness = 650f, dampingRatio = 0.82f)
                    }
                ) {
                    videoSurfaceScale = this.value
                }
            } else {
                videoSurfaceScale = targetScale
            }
        }
    }

    LaunchedEffect(Unit) {
        playerFocusRequester.requestFocus()
    }

    LaunchedEffect(windowDimensions.isTV, uiState.controlsVisible) {
        if (windowDimensions.isTV && uiState.controlsVisible) {
            delay(100L)
            try {
                playPauseFocusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(
        sheetsVisibility,
        uiState.activeSidePanel,
        uiState.isEpisodeSelectorOpen,
    ) {
        if (playerShouldRestorePlayerFocus(sheetsVisibility, uiState)) {
            playerFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(isInPip) {
        if (isInPip) {
            wrappedActions.closeSidePanel()
            wrappedActions.setEpisodeSelectorOpen(false)
        }
    }

    PlatformBackHandler {
        executePlayerBack(
            visibility = sheetsVisibility,
            uiState = uiState,
            onVisibilityChange = { sheetsVisibility = it },
            actions = wrappedActions,
        )
    }

    // Haze (app L392-393/L531-558).
    val playerHazeState = rememberHazeState()
    val anyOverlayVisible = playerAnyOverlayVisible(
        uiState = uiState,
        isInPip = isInPip,
        showUnlockButton = showUnlockButton,
    )
    var keepPlayerHazeSource by remember {
        mutableStateOf(anyOverlayVisible)
    }
    LaunchedEffect(anyOverlayVisible) {
        if (anyOverlayVisible) {
            keepPlayerHazeSource = true
        } else {
            // Keep Haze alive through HUD fade-out transition, then
            // disable during clean fullscreen playback (app L554).
            delay(340L)
            keepPlayerHazeSource = false
        }
    }

    CompositionLocalProvider(LocalPlayerHazeState provides playerHazeState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(playerFocusRequester)
                .focusable()
                .onKeyEvent { event ->
                    val decision = playerKeyDecision(
                        key = event.key,
                        isDown = event.type == KeyEventType.KeyDown,
                        isUp = event.type == KeyEventType.KeyUp,
                        repeatCount = keyRepeatCount(event),
                        uiState = uiState,
                    )
                    when (decision.action) {
                        PlayerKeyAction.NONE -> Unit
                        PlayerKeyAction.BACK -> executePlayerBack(
                            visibility = sheetsVisibility,
                            uiState = uiState,
                            onVisibilityChange = { sheetsVisibility = it },
                            actions = wrappedActions,
                        )
                        PlayerKeyAction.SHOW_UNLOCK ->
                            triggerShowUnlockButton()
                        PlayerKeyAction.SEEK_LEFT -> {
                            wrappedActions.onSeekRelative(
                                -decision.seekDeltaMs
                            )
                            keyActions.showControls()
                        }
                        PlayerKeyAction.SEEK_RIGHT -> {
                            wrappedActions.onSeekRelative(
                                decision.seekDeltaMs
                            )
                            keyActions.showControls()
                        }
                        PlayerKeyAction.SHOW_CONTROLS -> {
                            if (!uiState.controlsVisible) {
                                keyActions.showControls()
                            }
                        }
                        PlayerKeyAction.HIDE_CONTROLS ->
                            keyActions.hideControls()
                        PlayerKeyAction.TOGGLE_PLAY_PAUSE ->
                            wrappedActions.onTogglePlayPause()
                        PlayerKeyAction.PLAY -> keyActions.play()
                        PlayerKeyAction.PAUSE -> keyActions.pause()
                        PlayerKeyAction.NEXT_EPISODE -> {
                            if (uiState.hasNextEpisode) {
                                wrappedActions.onNextEpisode()
                            }
                        }
                        PlayerKeyAction.PREV_EPISODE -> {
                            if (uiState.hasPrevEpisode) {
                                wrappedActions.onPreviousEpisode()
                            }
                        }
                    }
                    decision.consumed
                }
        ) {
            PlayerScreenCallerAssembly(
                player = player,
                uiState = uiState,
                actions = wrappedActions,
                sheetsBundle = sheetsBundle,
                sheetsVisibility = sheetsVisibility,
                onSheetsVisibilityChange = { sheetsVisibility = it },
                handoffContext = handoffContext,
                onPlaybackHandedOffToTv = onPlaybackHandedOffToTv,
                tvCompanionSheet = tvCompanionSheet,
                gestureHudState = gestureHudState,
                onGestureHudStateChange = { gestureHudState = it },
                gestureFillScale = fillScale,
                gestureSeams = gestureSeams,
                gestureActions = wrappedGestureActions,
                showRemainingTime = showRemainingTime,
                onToggleRemainingTime = {
                    showRemainingTime = !showRemainingTime
                },
                showUnlockButton = showUnlockButton,
                isPipSupported = isPipSupported,
                onEnterPip = onEnterPip,
                playPauseFocusRequester = playPauseFocusRequester,
                surfaceScale = if (isInPip) 1.0f else videoSurfaceScale,
                isInPip = isInPip,
                keepHazeSource = keepPlayerHazeSource,
            )
        }
    }
}
