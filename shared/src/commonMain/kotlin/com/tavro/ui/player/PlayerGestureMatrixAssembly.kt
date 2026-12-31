// Expert CW round25 (sascio): gesture matrix common assembly —
// :app PlayerGestureOverlay (PlayerGestures.kt L110-805 @1a1092e) ka
// pointerInput matrix commonMain me, platform effects caller-resolved
// seams se. Base head 1a1092e (PR #40 kmp/shared-integration draft).
// Compile/device UNVERIFIED; CI gate lead ke paas.
//
// Kya yahan hai / kya nahi:
//  - Matrix pura: edge guard, hold-to-2x (300ms, controls hidden),
//    double-tap seek accumulation + ripple registers, pinch hysteresis
//    + rubber-band + settling spring, brightness/volume vertical drag,
//    locked-screen tap. Constants/decisions landed PlayerGestureLogic
//    + PlayerMotionMath se (AO), dobara derive nahi.
//  - HUD children yahan NAHI render hote: shell pehle se
//    PlayerGestureHudAssembly ko gestureHudState snapshot se render
//    karta hai (BY). Ye assembly registers own karke har recomposition
//    par snapshot [onHudStateChange] se emit karti hai; screen caller
//    state hoist karke wahi snapshot CallerAssembly ko feed kare.
//    Double-render trap band.
//  - Platform seams sab REQUIRED, koi default nahi (dead-seam trap
//    band, CS precedent): brightness read (window override warna
//    system fraction, app L601-610), brightness apply (window write,
//    app L633-637), brightness-adjusted persist callback (app
//    L658-668 caller), volume max/read/apply (AudioManager IPC,
//    dispatcher + try/catch caller ke applyVolume me, app
//    L553-555/L649-651), nowMs (common me wall clock nahi).
//    Haptics LocalHapticFeedback common hai (landed precedent
//    AppTabRow/GlassDropdownRow), seam nahi chahiye.
//  - Size: app LocalConfiguration screen dp use karta tha (L138-139);
//    common me onSizeChanged se box size (fillMaxSize slot, barabar
//    hona chahiye; insets par farq pad sakta hai — device proof me
//    check). pointerInput keys app-verbatim: size/paused/locked.
//  - Do conscious deviations, app stale-capture quirk fix:
//    currentAspectRatioMode aur seekIntervalSeconds
//    rememberUpdatedState se padhe jate hain. App me dono pointerInput
//    closure me capture the aur keys me nahi the, matlab aspect cycle
//    ke baad pinch start-mode stale reh sakta tha. Lead chahe to
//    revert kar sakta hai, behaviour farq sirf wahi hai.
//  - ⚠️ App quirk PIN kiya hai, fix nahi: onBrightnessAdjusted sirf
//    finally me `isDragging && mode == BRIGHTNESS` par fire hota hai
//    (app L664-666), lekin normal release pehle isDragging=false aur
//    mode=NONE kar deta hai (L560-561) — matlab normal drag-end par
//    persist callback fire NAHI hota, sirf gesture cancel par hota
//    hai. Plain reading; sascio/lead decide kare fix chahiye ya nahi,
//    yahan chup-chaap behaviour nahi badla.
//  - isHolding2x param nahi hai: app me wo sirf 2x pill ke liye tha
//    (L746), pill shell HUD assembly me uiState se render hota hai.
//
// Shell fit: signature BoxScope slot jaisi hai (uiState pehla param),
// LEKIN controls slot me mat lagao — wo Layer 8 bottom controls ke
// UPAR hai, fillMaxSize matrix top/bottom/center buttons ke touches
// swallow kar lega (app matrix Layer 2 hai, controls ke NEECHE).
// Isi round shell patch me dedicated gestureMatrix slot Layer 2
// position par joda hai (surface ke baad, HUD assembly se pehle);
// CallerAssembly patch wahi wire karta hai. controls slot compat ke
// liye khaali rehta hai.
//
// Wiring example (screen caller; seams/actions bundle remember karke
// rakho, har recomposition naya bundle mat banao):
//   var gestureHud by remember { mutableStateOf(PlayerGestureHudState()) }
//   PlayerScreenCallerAssembly(
//       ...,
//       gestureHudState = gestureHud,
//       onGestureHudStateChange = { gestureHud = it },
//       gestureFillScale = fillScale,          // app L163-165 caller math
//       gestureSeams = PlayerGesturePlatformSeams(
//           readBrightnessFraction = { windowOverrideOrSystem() },
//           applyBrightness = { setWindowBrightness(it) },
//           onBrightnessAdjusted = { persistBrightness(it) },
//           maxVolume = { audioMaxVolume() },
//           readVolume = { audioVolume() },
//           applyVolume = { dispatchVolumeIpc(it) },
//           nowMs = { wallClockMs() },
//       ),
//       gestureActions = PlayerGestureActions(
//           onHold2xStart = { viewModel.onHold2xStart() },
//           onHold2xEnd = { viewModel.onHold2xEnd() },
//           onSingleTap = { viewModel.toggleControls() },
//           onDoubleTapSeek = { viewModel.seekRelative(it) },
//           onPinchAspect = { mode, label ->
//               viewModel.triggerPinchAspect(mode, label) },
//           onPinchBadgeLabel = { viewModel.showPinchBadge(it) },
//           onPinchScaleChanged = { videoSurfaceScale = it },
//           onPinchGestureActiveChanged = { pinchInProgress = it },
//           onLockedScreenTap = { triggerShowUnlockButton() },
//       ),
//   )
//
// No android/LocalContext/getInstance/Media3 imports; sab commonMain,
// Media3 androidMain me hi. 720p: kuch nahi. Held:
// GiftModels/StreamModels/entry install/DI S6a/secret
// migration/draft_* untouched.
// PR77 combine: naya file, koi app copy exclude nahi; app
// PlayerGestures wiring round me isse replace hoga (HUD leaves pehle
// se PlayerGestureHud.kt me landed hain).
package com.tavro.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.LocalReduceMotion
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Brightness override range, app PlayerBrightnessHelper L17-18
 * verbatim (helper khud platform hai, constants common).
 */
object PlayerGestureBrightness {
    const val MIN_OVERRIDE_BRIGHTNESS: Float = 0.01f
    const val MAX_OVERRIDE_BRIGHTNESS: Float = 1.0f

    fun clamp(fraction: Float): Float =
        fraction.coerceIn(MIN_OVERRIDE_BRIGHTNESS, MAX_OVERRIDE_BRIGHTNESS)

    /** HUD percent (app L612/L638: round, volume wala trunc se alag). */
    fun percent(fraction: Float): Int = (clamp(fraction) * 100).roundToInt()
}

/** Volume HUD percent (app L618/L655 verbatim trunc, round nahi). */
fun playerVolumePercent(volumeAcc: Float, maxVolume: Int): Int =
    ((volumeAcc / maxVolume.coerceAtLeast(1)) * 100).toInt()

/** App L641 verbatim: episode overlay ya side-panel khula = paused. */
fun playerIsGesturesPaused(
    isEpisodeOverlayActive: Boolean,
    activeSidePanel: PlayerSidePanelType,
): Boolean =
    isEpisodeOverlayActive || activeSidePanel != PlayerSidePanelType.NONE

/**
 * Caller-resolved platform seams, sab REQUIRED (file header).
 * applyVolume me IPC dispatch ka dispatcher/try-catch caller rakhe;
 * readBrightnessFraction window override warna system fraction de.
 */
class PlayerGesturePlatformSeams(
    val readBrightnessFraction: () -> Float,
    val applyBrightness: (Float) -> Unit,
    val onBrightnessAdjusted: (Float) -> Unit,
    val maxVolume: () -> Int,
    val readVolume: () -> Int,
    val applyVolume: (Int) -> Unit,
    val nowMs: () -> Long,
)

/** Gesture actions, sab REQUIRED — app PlayerScreen L649-657 binds. */
data class PlayerGestureActions(
    val onHold2xStart: () -> Unit,
    val onHold2xEnd: () -> Unit,
    val onSingleTap: () -> Unit,
    val onDoubleTapSeek: (deltaMs: Long) -> Unit,
    val onPinchAspect: (mode: AspectRatioMode, label: String) -> Unit,
    val onPinchBadgeLabel: (label: String) -> Unit,
    val onPinchScaleChanged: (scale: Float) -> Unit,
    val onPinchGestureActiveChanged: (Boolean) -> Unit,
    val onLockedScreenTap: () -> Unit,
)

/**
 * Gesture matrix (pointer only, kuch render nahi karta — HUD shell
 * ka hai, file header). [fillScale] caller math hai (app L163-165:
 * video/screen aspect se), yahan invent nahi.
 */
@Composable
fun PlayerGestureMatrixAssembly(
    uiState: PlayerUiState,
    fillScale: Float,
    seams: PlayerGesturePlatformSeams,
    actions: PlayerGestureActions,
    onHudStateChange: (PlayerGestureHudState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val screenWidthPx = boxSize.width.toFloat()
    val screenHeightPx = boxSize.height.toFloat()

    // App L142 remember{} verbatim: pehli composition par ek baar.
    val maxVolume = remember { seams.maxVolume().coerceAtLeast(1) }

    // HUD registers (app L145-149), snapshot BY model me emit hota hai.
    var hudVisible by remember { mutableStateOf(false) }
    var isVolumeHud by remember { mutableStateOf(false) }
    var hudPercentage by remember { mutableIntStateOf(50) }
    var hudDismissJob by remember { mutableStateOf<Job?>(null) }
    var lastHapticThreshold by remember { mutableIntStateOf(-1) }

    // Double-tap seek registers (app L152-162). Landed
    // DoubleTapSeekAccumulator nahi use kiya: snapshot emit ke liye
    // ye registers compose state hone chahiye, accumulator plain vars
    // hai — values/formulas wahi hain.
    var internalAccumSeconds by remember { mutableIntStateOf(0) }
    var displayFrozenSeconds by remember { mutableIntStateOf(0) }
    var currentSign by remember { mutableIntStateOf(0) }
    var tapCount by remember { mutableIntStateOf(0) }
    var rippleAnchor by remember { mutableStateOf(Offset.Zero) }
    val waveProgress = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(0f) }
    val textScale = remember { Animatable(1.0f) }
    var holdTimerJob by remember { mutableStateOf<Job?>(null) }
    var exitAnimJob by remember { mutableStateOf<Job?>(null) }
    var textBounceJob by remember { mutableStateOf<Job?>(null) }

    // Updated-state reads (app L175-186; aspect/seekInterval deviation
    // file header me).
    val currentControlsVisible by rememberUpdatedState(uiState.controlsVisible)
    val currentAspectRatioMode by rememberUpdatedState(uiState.aspectRatioMode)
    val currentSeekIntervalSeconds by rememberUpdatedState(uiState.seekIntervalSeconds)
    val currentFillScale by rememberUpdatedState(fillScale)
    val currentSeams by rememberUpdatedState(seams)
    val currentActions by rememberUpdatedState(actions)

    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapOffset by remember { mutableStateOf(Offset.Zero) }
    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

    // Volume IPC rate limiter registers (app L189-190).
    var lastSentVolume by remember { mutableIntStateOf(-1) }
    var lastIpcTimeMs by remember { mutableLongStateOf(0L) }

    // Drag tracking (app L193-195), landed PlayerDragMode (AO).
    var currentDragMode by remember { mutableStateOf(PlayerDragMode.NONE) }
    var dragVolumeAcc by remember { mutableFloatStateOf(0f) }
    var dragBrightnessAcc by remember { mutableFloatStateOf(0.5f) }

    // Pinch registers (app L198-204).
    var initialPinchDist by remember { mutableFloatStateOf(-1f) }
    var activePinchStartMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var pendingPinchMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var isPinchActive by remember { mutableStateOf(false) }
    var justFinishedPinch by remember { mutableStateOf(false) }
    var interactiveSurfaceScale by remember { mutableFloatStateOf(1.0f) }

    val isMultiEpisode = playerIsMultiEpisode(
        mediaType = uiState.mediaType,
        seasonNumber = uiState.seasonNumber,
        hasAvailableEpisodes = uiState.availableEpisodes.isNotEmpty(),
    )
    val isGesturesPaused = playerIsGesturesPaused(
        isEpisodeOverlayActive = playerIsEpisodeOverlayActive(
            isMultiEpisode = isMultiEpisode,
            isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
            isScreenLocked = uiState.isScreenLocked,
        ),
        activeSidePanel = uiState.activeSidePanel,
    )
    val isScreenLocked = uiState.isScreenLocked

    // Snapshot emit: Animatable values composition me padhe jate hain,
    // isliye animation ke har frame recomposition + emit hota hai —
    // shell HUD ko wahi chahiye. Barabar snapshot par caller state
    // write no-op hai (structural equality), loop nahi banta.
    val hudSnapshot = PlayerGestureHudState(
        hudVisible = hudVisible,
        isVolumeHud = isVolumeHud,
        hudPercentage = hudPercentage,
        lastHapticThreshold = lastHapticThreshold,
        displayFrozenSeconds = displayFrozenSeconds,
        currentSign = currentSign,
        rippleAnchor = rippleAnchor,
        waveProgress = waveProgress.value,
        overlayAlpha = overlayAlpha.value,
        textScale = textScale.value,
    )
    val currentOnHudStateChange by rememberUpdatedState(onHudStateChange)
    SideEffect { currentOnHudStateChange(hudSnapshot) }

    fun handlePinchRelease() {
        if (!isPinchActive) return
        isPinchActive = false
        initialPinchDist = -1f
        justFinishedPinch = true
        scope.launch {
            delay(350L)
            justFinishedPinch = false
        }
        val finalMode = pendingPinchMode
        val targetScale = if (finalMode == AspectRatioMode.ZOOM) currentFillScale else 1.0f
        val isZoomingOut = finalMode == AspectRatioMode.FIT

        // App L220-230 verbatim spring choices.
        val springSpec = if (isZoomingOut) {
            spring<Float>(
                stiffness = 650f,
                dampingRatio = Spring.DampingRatioNoBouncy,
            )
        } else {
            spring<Float>(
                stiffness = 650f,
                dampingRatio = 0.82f,
            )
        }

        scope.launch {
            if (reduceMotion) {
                interactiveSurfaceScale = targetScale
            } else {
                val anim = Animatable(interactiveSurfaceScale)
                anim.animateTo(
                    targetValue = targetScale,
                    animationSpec = springSpec,
                ) {
                    interactiveSurfaceScale = this.value
                    currentActions.onPinchScaleChanged(this.value)
                }
            }
            currentActions.onPinchAspect(
                finalMode,
                PlayerGestureLogic.pinchBadgeLabel(finalMode),
            )
            currentActions.onPinchScaleChanged(targetScale)
            currentActions.onPinchGestureActiveChanged(false)
        }
    }

    fun triggerHud(isVol: Boolean, percent: Int) {
        isVolumeHud = isVol
        val clamped = percent.coerceIn(0, 100)
        hudPercentage = clamped
        hudVisible = true
        hudDismissJob?.cancel()
        hudDismissJob = scope.launch {
            delay(PlayerTokens.HudIdleTimeoutMs)
            hudVisible = false
        }
        // End-stop haptic decision landed logic se (AO), app L261-271.
        val (shouldHaptic, newThreshold) =
            PlayerGestureLogic.hudThresholdHaptic(clamped, lastHapticThreshold)
        lastHapticThreshold = newThreshold
        if (shouldHaptic) {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            } catch (_: Exception) {
            }
        }
    }

    fun handleDoubleTapSeek(sigma: Int, tapPos: Offset) {
        holdTimerJob?.cancel()
        exitAnimJob?.cancel()

        if (currentSign != 0 && currentSign != sigma) {
            internalAccumSeconds = 0
            tapCount = 1
        } else {
            tapCount += 1
        }
        currentSign = sigma
        internalAccumSeconds += (sigma * currentSeekIntervalSeconds)
        displayFrozenSeconds = internalAccumSeconds

        try {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } catch (_: Exception) {
        }
        currentActions.onDoubleTapSeek(sigma * currentSeekIntervalSeconds * 1000L)

        if (tapCount == 1) {
            rippleAnchor = tapPos
            scope.launch {
                overlayAlpha.snapTo(1.0f)
                if (reduceMotion) {
                    waveProgress.snapTo(1.0f)
                } else {
                    waveProgress.snapTo(0.0f)
                    waveProgress.animateTo(
                        targetValue = 1.0f,
                        animationSpec = tween(
                            durationMillis = PlayerMotionMath.T_WAVE_MS.toInt(),
                            easing = PlayerTokens.EaseOut,
                        ),
                    )
                }
            }
        } else {
            val tauCurr = waveProgress.value
            val tauNew = PlayerMotionMath.reanchorWaveProgress(tauCurr)
            rippleAnchor = PlayerMotionMath.smoothAnchorCenter(rippleAnchor, tapPos)
            val speedFactor = PlayerMotionMath.wavePropagationSpeedFactor(tapCount)
            val remainingMs = ((PlayerMotionMath.T_WAVE_MS * (1.0f - tauNew)) / speedFactor)
                .toLong().coerceIn(120L, 550L)

            scope.launch {
                overlayAlpha.snapTo(1.0f)
                if (reduceMotion) {
                    waveProgress.snapTo(1.0f)
                } else {
                    waveProgress.snapTo(tauNew)
                    waveProgress.animateTo(
                        targetValue = 1.0f,
                        animationSpec = tween(
                            durationMillis = remainingMs.toInt(),
                            easing = PlayerTokens.EaseOut,
                        ),
                    )
                }
            }
        }

        // Text scale pop impulse S(n), app L339-352.
        textBounceJob?.cancel()
        textBounceJob = scope.launch {
            if (reduceMotion) {
                textScale.snapTo(1.0f)
            } else {
                val sAmp = PlayerGestureLogic.seekTextPopAmplitude(tapCount)
                textScale.snapTo(1.0f + sAmp)
                textScale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = spring(
                        dampingRatio = PlayerMotionMath.TEXT_BOUNCE_ZETA,
                        stiffness = PlayerMotionMath.TEXT_BOUNCE_K,
                    ),
                )
            }
        }

        // Hold timer: 650ms before exit fade; displayFrozenSeconds
        // fade ke dauran mutate NAHI hota (app L354-374).
        holdTimerJob = scope.launch {
            delay(PlayerMotionMath.HOLD_WINDOW_MS)
            exitAnimJob = launch {
                overlayAlpha.animateTo(
                    targetValue = 0.0f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) {
                            PlayerTokens.ReduceMotionFadeOutMs
                        } else {
                            PlayerMotionMath.T_FADE_MS.toInt()
                        },
                        easing = PlayerTokens.EaseIn,
                    ),
                )
                internalAccumSeconds = 0
                displayFrozenSeconds = 0
                tapCount = 0
                currentSign = 0
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(boxSize, isGesturesPaused, isScreenLocked) {
                if (isGesturesPaused) return@pointerInput
                if (screenWidthPx <= 0f || screenHeightPx <= 0f) return@pointerInput

                if (isScreenLocked) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                currentActions.onLockedScreenTap()
                                break
                            }
                        }
                    }
                    return@pointerInput
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val edgeGuardPx = PlayerGestureLogic.EDGE_GUARD_DP.dp.toPx()
                    if (PlayerGestureLogic.isInEdgeGuard(startPos.x, screenWidthPx, edgeGuardPx)) {
                        return@awaitEachGesture
                    }

                    val dragZone = PlayerGestureLogic.dragModeForStartX(
                        startPos.x,
                        screenWidthPx,
                    )
                    val touchSlop = viewConfiguration.touchSlop
                    var isDragging = false
                    var isHold2xActive = false
                    var hasMovedBeyondHoldSlop = false
                    var lastY = startPos.y

                    var holdJob: Job? = null
                    if (!currentControlsVisible) {
                        holdJob = scope.launch {
                            delay(PlayerGestureLogic.HOLD_2X_DELAY_MS)
                            if (!isDragging && !isPinchActive && !hasMovedBeyondHoldSlop) {
                                isHold2xActive = true
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } catch (_: Exception) {
                                }
                                currentActions.onHold2xStart()
                            }
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()

                            // 1. Two-finger pinch (app L431-499).
                            val pressedPointers = event.changes.filter { it.pressed }
                            if (pressedPointers.size >= 2) {
                                holdJob?.cancel()
                                if (isHold2xActive) {
                                    isHold2xActive = false
                                    currentActions.onHold2xEnd()
                                }
                                val p0 = pressedPointers[0].position
                                val p1 = pressedPointers[1].position
                                val dist = (p0 - p1).getDistance()

                                pressedPointers[0].consume()
                                pressedPointers[1].consume()

                                if (!isPinchActive) {
                                    if (abs(dist - initialPinchDist) > touchSlop ||
                                        initialPinchDist <= 0f
                                    ) {
                                        initialPinchDist = dist
                                        activePinchStartMode = currentAspectRatioMode
                                        pendingPinchMode = activePinchStartMode
                                        isPinchActive = true
                                        currentActions.onPinchGestureActiveChanged(true)
                                        val startScale =
                                            if (activePinchStartMode == AspectRatioMode.ZOOM) {
                                                currentFillScale
                                            } else {
                                                1.0f
                                            }
                                        interactiveSurfaceScale = startScale
                                        currentActions.onPinchScaleChanged(startScale)
                                        currentActions.onPinchBadgeLabel(
                                            PlayerGestureLogic.pinchBadgeLabel(
                                                activePinchStartMode,
                                            ),
                                        )
                                    }
                                } else {
                                    val r = if (initialPinchDist > 0f) {
                                        dist / initialPinchDist
                                    } else {
                                        1.0f
                                    }
                                    val startScale =
                                        if (activePinchStartMode == AspectRatioMode.ZOOM) {
                                            currentFillScale
                                        } else {
                                            1.0f
                                        }
                                    val rawScale = startScale * r
                                    val surfaceScale =
                                        if (activePinchStartMode == AspectRatioMode.ZOOM) {
                                            PlayerGestureLogic.pinchZoomOutSurfaceScale(
                                                rawScale = rawScale,
                                                fillScale = currentFillScale,
                                            )
                                        } else {
                                            PlayerMotionMath.rubberBandedVideoScale(
                                                pinchRatio = r,
                                                committedScale = startScale,
                                                sFit = 1.0f,
                                                sFill = currentFillScale,
                                            )
                                        }
                                    interactiveSurfaceScale = surfaceScale
                                    currentActions.onPinchScaleChanged(surfaceScale)

                                    val targetMode = PlayerMotionMath.evaluatePinchHysteresis(
                                        startMode = activePinchStartMode,
                                        surfaceScale = surfaceScale,
                                        pinchRatio = r,
                                        sFit = 1.0f,
                                        sFill = currentFillScale,
                                    )

                                    if (targetMode != pendingPinchMode) {
                                        pendingPinchMode = targetMode
                                        try {
                                            haptic.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                        } catch (_: Exception) {
                                        }
                                        currentActions.onPinchBadgeLabel(
                                            PlayerGestureLogic.pinchBadgeLabel(targetMode),
                                        )
                                    }
                                }
                            } else if (isPinchActive) {
                                handlePinchRelease()
                                break
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            // Pointer release (app L503-564).
                            if (!change.pressed) {
                                holdJob?.cancel()

                                if (isHold2xActive) {
                                    isHold2xActive = false
                                    try {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    } catch (_: Exception) {
                                    }
                                    currentActions.onHold2xEnd()
                                    change.consume()
                                    break
                                }

                                if (isPinchActive) {
                                    handlePinchRelease()
                                    break
                                }

                                if (!isDragging && !justFinishedPinch) {
                                    val now = currentSeams.nowMs()
                                    val sigma = PlayerGestureLogic.seekSigmaForTapX(
                                        change.position.x,
                                        screenWidthPx,
                                    )

                                    val isOngoingSeek = overlayAlpha.value > 0.05f ||
                                        internalAccumSeconds != 0
                                    if (isOngoingSeek) {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
                                        handleDoubleTapSeek(sigma, change.position)
                                    } else if (!currentControlsVisible) {
                                        val isDoubleTap = PlayerGestureLogic.isDoubleTap(
                                            nowMs = now,
                                            lastTapTimeMs = lastTapTime,
                                            distanceFromLastTapPx =
                                                (change.position - lastTapOffset).getDistance(),
                                            touchSlopPx = touchSlop,
                                        )

                                        if (isDoubleTap) {
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = null
                                            lastTapTime = 0L
                                            handleDoubleTapSeek(sigma, change.position)
                                        } else {
                                            lastTapTime = now
                                            lastTapOffset = change.position
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = scope.launch {
                                                delay(PlayerGestureLogic.DOUBLE_TAP_WINDOW_MS)
                                                currentActions.onSingleTap()
                                            }
                                        }
                                    } else {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
                                        lastTapTime = 0L
                                        currentActions.onSingleTap()
                                    }
                                } else {
                                    // Terminal volume flush (app L547-559).
                                    if (currentDragMode == PlayerDragMode.VOLUME) {
                                        val finalVol = dragVolumeAcc.roundToInt()
                                            .coerceIn(0, maxVolume)
                                        val now = currentSeams.nowMs()
                                        if (PlayerMotionMath.shouldDispatchVolumeIpc(
                                                finalVol,
                                                lastSentVolume,
                                                now,
                                                lastIpcTimeMs,
                                                maxVolume,
                                                isGestureRelease = true,
                                            )
                                        ) {
                                            lastSentVolume = finalVol
                                            lastIpcTimeMs = now
                                            currentSeams.applyVolume(finalVol)
                                        }
                                    }
                                    currentDragMode = PlayerDragMode.NONE
                                    isDragging = false
                                }
                                break
                            }

                            // Hold-2x lock: drift kabhi cancel/slider nahi
                            // karta (app L566-570).
                            if (isHold2xActive) {
                                change.consume()
                                continue
                            }

                            if (!isDragging &&
                                PlayerGestureLogic.movedBeyondHoldSlop(
                                    (change.position - startPos).getDistance(),
                                    touchSlop,
                                )
                            ) {
                                hasMovedBeyondHoldSlop = true
                                holdJob?.cancel()
                            }

                            val totalDeltaX = abs(change.position.x - startPos.x)
                            val totalDeltaY = abs(change.position.y - startPos.y)

                            if (!isDragging && PlayerGestureLogic.shouldInitiateDrag(
                                    controlsVisible = currentControlsVisible,
                                    isPinchActive = isPinchActive,
                                    isHold2xActive = isHold2xActive,
                                    zone = dragZone,
                                    totalDeltaXPx = totalDeltaX,
                                    totalDeltaYPx = totalDeltaY,
                                    touchSlopPx = touchSlop,
                                )
                            ) {
                                holdJob?.cancel()
                                isDragging = true
                                currentDragMode = dragZone

                                if (currentDragMode == PlayerDragMode.BRIGHTNESS) {
                                    dragBrightnessAcc = PlayerGestureBrightness.clamp(
                                        currentSeams.readBrightnessFraction(),
                                    )
                                    triggerHud(
                                        false,
                                        PlayerGestureBrightness.percent(dragBrightnessAcc),
                                    )
                                } else {
                                    val curVol = currentSeams.readVolume()
                                    dragVolumeAcc = curVol.toFloat()
                                    lastSentVolume = curVol
                                    lastIpcTimeMs = currentSeams.nowMs()
                                    triggerHud(
                                        true,
                                        playerVolumePercent(dragVolumeAcc, maxVolume),
                                    )
                                }
                                lastY = change.position.y
                            }

                            if (isDragging) {
                                change.consume()
                                val dragAmount = change.position.y - lastY
                                lastY = change.position.y
                                val deltaFraction = PlayerGestureLogic.dragDeltaFraction(
                                    dragAmount,
                                    screenHeightPx,
                                )

                                if (currentDragMode == PlayerDragMode.BRIGHTNESS) {
                                    dragBrightnessAcc = PlayerGestureBrightness.clamp(
                                        dragBrightnessAcc + deltaFraction,
                                    )
                                    currentSeams.applyBrightness(dragBrightnessAcc)
                                    triggerHud(
                                        false,
                                        PlayerGestureBrightness.percent(dragBrightnessAcc),
                                    )
                                } else if (currentDragMode == PlayerDragMode.VOLUME) {
                                    val deltaVol = deltaFraction * maxVolume
                                    dragVolumeAcc = (dragVolumeAcc + deltaVol)
                                        .coerceIn(0f, maxVolume.toFloat())
                                    val targetVolInt = dragVolumeAcc.roundToInt()
                                        .coerceIn(0, maxVolume)
                                    val now = currentSeams.nowMs()

                                    if (PlayerMotionMath.shouldDispatchVolumeIpc(
                                            targetVolInt,
                                            lastSentVolume,
                                            now,
                                            lastIpcTimeMs,
                                            maxVolume,
                                            isGestureRelease = false,
                                        )
                                    ) {
                                        lastSentVolume = targetVolInt
                                        lastIpcTimeMs = now
                                        currentSeams.applyVolume(targetVolInt)
                                    }

                                    triggerHud(
                                        true,
                                        playerVolumePercent(dragVolumeAcc, maxVolume),
                                    )
                                }
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        // ⚠️ App quirk pin (file header): normal release
                        // par isDragging pehle false ho chuka hota hai,
                        // ye sirf cancel path par fire hota hai.
                        if (isDragging && currentDragMode == PlayerDragMode.BRIGHTNESS) {
                            currentSeams.onBrightnessAdjusted(dragBrightnessAcc)
                        }
                        if (isHold2xActive) {
                            isHold2xActive = false
                            currentActions.onHold2xEnd()
                        }
                    }
                }
            },
    )
}
