// Expert AO round10 (sascio): pins the pure gesture/controls logic
// extracted from :app PlayerGestures/PlayerControls so the Android
// actual wiring cannot drift from shipped behaviour. kotlin-test only.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerGestureLogicTest {

    @Test
    fun formatTimecodeMatchesAppOutput() {
        assertEquals("00:00", formatTimecode(0))
        assertEquals("00:00", formatTimecode(-5_000))
        assertEquals("01:05", formatTimecode(65_000))
        assertEquals("59:59", formatTimecode(3_599_000))
        assertEquals("1:00:00", formatTimecode(3_600_000))
        assertEquals("0:01:05", formatTimecode(65_000, forceHours = true))
        assertEquals("12:34:56", formatTimecode(45_296_000))
    }

    @Test
    fun accumulatorAccumulatesSameSignAndDispatchesPerTap() {
        val acc = DoubleTapSeekAccumulator()
        assertEquals(10_000L, acc.onTap(1, 10))
        assertEquals(10_000L, acc.onTap(1, 10))
        assertEquals(20, acc.displaySeconds)
        assertEquals("+20s", acc.displayString)
        assertEquals(2, acc.tapCount)
        assertTrue(acc.isOngoing)
    }

    @Test
    fun accumulatorSignFlipResets() {
        val acc = DoubleTapSeekAccumulator()
        acc.onTap(1, 10)
        acc.onTap(1, 10)
        assertEquals(-10_000L, acc.onTap(-1, 10))
        assertEquals(-10, acc.displaySeconds)
        assertEquals("-10s", acc.displayString)
        assertEquals(1, acc.tapCount)
        acc.reset()
        assertEquals("", acc.displayString)
        assertFalse(acc.isOngoing)
        assertEquals(0, acc.currentSign)
    }

    @Test
    fun zonesEdgeGuardAndSigma() {
        // width 900: thirds at 300/600, half at 450
        assertEquals(PlayerDragMode.BRIGHTNESS, PlayerGestureLogic.dragModeForStartX(100f, 900f))
        assertEquals(PlayerDragMode.NONE, PlayerGestureLogic.dragModeForStartX(450f, 900f))
        assertEquals(PlayerDragMode.VOLUME, PlayerGestureLogic.dragModeForStartX(800f, 900f))
        assertTrue(PlayerGestureLogic.isInEdgeGuard(10f, 900f, 24f))
        assertTrue(PlayerGestureLogic.isInEdgeGuard(890f, 900f, 24f))
        assertFalse(PlayerGestureLogic.isInEdgeGuard(450f, 900f, 24f))
        assertEquals(-1, PlayerGestureLogic.seekSigmaForTapX(449f, 900f))
        assertEquals(1, PlayerGestureLogic.seekSigmaForTapX(450f, 900f))
    }

    @Test
    fun dragInitiationRules() {
        // slop 10 -> min vertical 25; dy=100, dx=10 initiates
        assertTrue(
            PlayerGestureLogic.shouldInitiateDrag(
                controlsVisible = false, isPinchActive = false, isHold2xActive = false,
                zone = PlayerDragMode.VOLUME,
                totalDeltaXPx = 10f, totalDeltaYPx = 100f, touchSlopPx = 10f,
            ),
        )
        // controls visible blocks (app: sliders only with controls hidden)
        assertFalse(
            PlayerGestureLogic.shouldInitiateDrag(
                controlsVisible = true, isPinchActive = false, isHold2xActive = false,
                zone = PlayerDragMode.VOLUME,
                totalDeltaXPx = 10f, totalDeltaYPx = 100f, touchSlopPx = 10f,
            ),
        )
        // diagonal drag (dy not > 1.8dx) and centre zone both block
        assertFalse(
            PlayerGestureLogic.shouldInitiateDrag(
                controlsVisible = false, isPinchActive = false, isHold2xActive = false,
                zone = PlayerDragMode.BRIGHTNESS,
                totalDeltaXPx = 60f, totalDeltaYPx = 100f, touchSlopPx = 10f,
            ),
        )
        assertFalse(
            PlayerGestureLogic.shouldInitiateDrag(
                controlsVisible = false, isPinchActive = false, isHold2xActive = false,
                zone = PlayerDragMode.NONE,
                totalDeltaXPx = 0f, totalDeltaYPx = 100f, touchSlopPx = 10f,
            ),
        )
        assertTrue(PlayerGestureLogic.movedBeyondHoldSlop(26f, 10f))
        assertFalse(PlayerGestureLogic.movedBeyondHoldSlop(25f, 10f))
    }

    @Test
    fun dragFractionAndDoubleTapWindow() {
        // drag up 90px on 1000px height = +0.1
        assertEquals(0.1f, PlayerGestureLogic.dragDeltaFraction(-90f, 1000f), 0.0001f)
        assertTrue(PlayerGestureLogic.isDoubleTap(1000L, 800L, 15f, 10f))
        assertFalse(PlayerGestureLogic.isDoubleTap(1200L, 800L, 15f, 10f))
        assertFalse(PlayerGestureLogic.isDoubleTap(1000L, 800L, 25f, 10f))
    }

    @Test
    fun hudEndStopHapticFiresOnceAndRearms() {
        assertEquals(true to 100, PlayerGestureLogic.hudThresholdHaptic(100, -1))
        assertEquals(false to 100, PlayerGestureLogic.hudThresholdHaptic(100, 100))
        assertEquals(false to -1, PlayerGestureLogic.hudThresholdHaptic(80, 100))
        assertEquals(true to 0, PlayerGestureLogic.hudThresholdHaptic(0, -1))
        assertEquals(true to 100, PlayerGestureLogic.hudThresholdHaptic(140, -1))
    }

    @Test
    fun pinchZoomOutScaleDocksAndRubberBands() {
        // inside [1, fill] passes through
        assertEquals(1.1f, PlayerGestureLogic.pinchZoomOutSurfaceScale(1.1f, 1.28f), 0.0001f)
        // below 1: tiny undershoot only, never collapses
        val under = PlayerGestureLogic.pinchZoomOutSurfaceScale(0.5f, 1.28f)
        assertTrue(under < 1.0f && under > 0.98f)
        // above fill: overshoot capped by DELTA_S_MAX
        val over = PlayerGestureLogic.pinchZoomOutSurfaceScale(2.0f, 1.28f)
        assertTrue(over > 1.28f && over <= 1.28f + PlayerMotionMath.DELTA_S_MAX)
        assertEquals("Fill Screen", PlayerGestureLogic.pinchBadgeLabel(AspectRatioMode.ZOOM))
        assertEquals("Fit to Screen", PlayerGestureLogic.pinchBadgeLabel(AspectRatioMode.FIT))
    }

    @Test
    fun seekTextPopAmplitudeGrowsAndCaps() {
        assertEquals(0.18f, PlayerGestureLogic.seekTextPopAmplitude(1), 0.0001f)
        assertTrue(PlayerGestureLogic.seekTextPopAmplitude(4) > PlayerGestureLogic.seekTextPopAmplitude(2))
        assertEquals(0.32f, PlayerGestureLogic.seekTextPopAmplitude(1000), 0.0001f)
    }
}
