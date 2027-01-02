// Expert AO round10 (sascio): player controls/gestures slice, part 3 —
// pure decision logic lifted out of :app PlayerGestureOverlay
// (PlayerGestures.kt L110-805) so the Android pointerInput actual and
// a future iOS actual share one tested implementation instead of
// re-deriving constants. Base head b663ec4.
//
// Every constant/rule is verbatim from :app (line refs inline); nothing
// invented. Platform effects stay out: AudioManager IPC, window
// brightness writes, haptics, Animatable/coroutine sequencing — callers
// feed timestamps/positions in and act on the returned decisions.
// PlayerMotionMath already owns wave/volume-IPC/pinch-hysteresis math;
// this file owns what was inline in the overlay body.
// No Compose, no delegates. Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.tanh

/** Vertical drag target (:app PlayerGestures L100 DragMode). */
enum class PlayerDragMode { NONE, BRIGHTNESS, VOLUME }

/**
 * Double-tap seek accumulation (Section 4.1, :app L271-286 + L366-372).
 * Same-sign taps accumulate seekIntervalSeconds each; a sign flip
 * resets the accumulator and restarts tapCount at 1. [displaySeconds]
 * is the frozen HUD value — it is NOT mutated during exit fade, only
 * by [onTap] and [reset] (cleanup after fade, :app L366-372).
 */
class DoubleTapSeekAccumulator {
    var accumulatedSeconds: Int = 0
        private set
    var displaySeconds: Int = 0
        private set
    var currentSign: Int = 0
        private set
    var tapCount: Int = 0
        private set

    val isOngoing: Boolean get() = accumulatedSeconds != 0

    /** "+30s" / "-10s" / "" when idle (:app L168-171). */
    val displayString: String
        get() = if (displaySeconds == 0) ""
        else "${if (displaySeconds > 0) "+" else "-"}${abs(displaySeconds)}s"

    /**
     * Register one double-tap. Returns the seek delta in ms to dispatch
     * (sigma * interval, :app L286) — accumulation is HUD-only, each tap
     * seeks immediately.
     */
    fun onTap(sigma: Int, seekIntervalSeconds: Int): Long {
        require(sigma == 1 || sigma == -1) { "sigma must be +1/-1" }
        if (currentSign != 0 && currentSign != sigma) {
            accumulatedSeconds = 0
            tapCount = 1
        } else {
            tapCount += 1
        }
        currentSign = sigma
        accumulatedSeconds += sigma * seekIntervalSeconds
        displaySeconds = accumulatedSeconds
        return sigma * seekIntervalSeconds * 1000L
    }

    /** Cleanup reset after exit fade completes (:app L369-372). */
    fun reset() {
        accumulatedSeconds = 0
        displaySeconds = 0
        tapCount = 0
        currentSign = 0
    }
}

object PlayerGestureLogic {
    /** Edge guard: touches within 24dp of either side are ignored (L398). */
    const val EDGE_GUARD_DP: Float = 24f

    /** Hold-to-2x arms after 300ms press, controls hidden only (L418). */
    const val HOLD_2X_DELAY_MS: Long = 300L

    /** Double-tap window + single-tap deferral, both 300ms (L538/L552). */
    const val DOUBLE_TAP_WINDOW_MS: Long = 300L

    fun isInEdgeGuard(xPx: Float, widthPx: Float, edgeGuardPx: Float): Boolean =
        xPx < edgeGuardPx || xPx > (widthPx - edgeGuardPx)

    /** Left third = brightness zone, right third = volume zone (L403-406). */
    fun dragModeForStartX(xPx: Float, widthPx: Float): PlayerDragMode = when {
        xPx < widthPx / 3f -> PlayerDragMode.BRIGHTNESS
        xPx > widthPx * 2f / 3f -> PlayerDragMode.VOLUME
        else -> PlayerDragMode.NONE
    }

    /** Seek sign from tapped half (L527/L542): left -1, right +1. */
    fun seekSigmaForTapX(xPx: Float, widthPx: Float): Int =
        if (xPx < widthPx * 0.5f) -1 else 1

    /**
     * Vertical-drag initiation (L592): controls hidden, no pinch/hold,
     * started in a drag zone, moved past 2.5x touchSlop vertically and
     * dominantly vertical (dy > 1.8 * dx).
     */
    fun shouldInitiateDrag(
        controlsVisible: Boolean,
        isPinchActive: Boolean,
        isHold2xActive: Boolean,
        zone: PlayerDragMode,
        totalDeltaXPx: Float,
        totalDeltaYPx: Float,
        touchSlopPx: Float,
    ): Boolean {
        val minVerticalDragSlop = touchSlopPx * 2.5f
        return !controlsVisible && !isPinchActive && !isHold2xActive &&
            zone != PlayerDragMode.NONE &&
            totalDeltaYPx > minVerticalDragSlop &&
            totalDeltaYPx > totalDeltaXPx * 1.8f
    }

    /** Finger moved past hold slop (2.5x touchSlop) cancels hold-2x (L581). */
    fun movedBeyondHoldSlop(distancePx: Float, touchSlopPx: Float): Boolean =
        distancePx > touchSlopPx * 2.5f

    /** Drag delta as fraction of 90% screen height, up = positive (L622). */
    fun dragDeltaFraction(dragAmountYPx: Float, screenHeightPx: Float): Float =
        -dragAmountYPx / (screenHeightPx * 0.9f)

    /** Double-tap test: within window and 2x touchSlop of last tap (L538-539). */
    fun isDoubleTap(
        nowMs: Long,
        lastTapTimeMs: Long,
        distanceFromLastTapPx: Float,
        touchSlopPx: Float,
    ): Boolean =
        (nowMs - lastTapTimeMs < DOUBLE_TAP_WINDOW_MS) &&
            (distanceFromLastTapPx < touchSlopPx * 2)

    /**
     * HUD end-stop haptic (L252-265): fire once when percentage first
     * reaches 0 or 100; re-arm when it leaves the end stop. Returns
     * (shouldHaptic, newLastThreshold).
     */
    fun hudThresholdHaptic(percentage: Int, lastThreshold: Int): Pair<Boolean, Int> {
        val clamped = percentage.coerceIn(0, 100)
        val threshold = when (clamped) {
            0 -> 0
            100 -> 100
            else -> -1
        }
        return when {
            threshold != -1 && threshold != lastThreshold -> true to threshold
            threshold == -1 -> false to -1
            else -> false to lastThreshold
        }
    }

    /** Seek text pop amplitude S(n) = min(0.32, 0.18 + 0.035 ln n) (L340). */
    fun seekTextPopAmplitude(tapCount: Int): Float =
        minOf(0.32f, 0.18f + 0.035f * ln(tapCount.toFloat()))

    /**
     * Pinch surface scale while squeezing IN from ZOOM (L466-477):
     * dock at 1.0 with a 0.015 tanh undershoot below, rubber-band above
     * fillScale by DELTA_S_MAX. FIT-start uses
     * PlayerMotionMath.rubberBandedVideoScale instead (unchanged).
     */
    fun pinchZoomOutSurfaceScale(rawScale: Float, fillScale: Float): Float = when {
        rawScale < 1.0f -> 1.0f - 0.015f * tanh((1.0f - rawScale) / 0.15f)
        rawScale > fillScale ->
            fillScale + PlayerMotionMath.DELTA_S_MAX * tanh((rawScale - fillScale) / 0.35f)
        else -> rawScale
    }

    /** Pinch badge label (L461/L493/L239): literal until resources land. */
    fun pinchBadgeLabel(mode: AspectRatioMode): String =
        if (mode == AspectRatioMode.ZOOM) "Fill Screen" else "Fit to Screen"
}
