package com.tavro.ui.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIgnitionMotionTest {

    @Test
    fun `tokens enforce bounded launch hold and staggered portal touch unlock`() {
        assertTrue(AppIgnitionTokens.AwakenFloorMs in 500L..900L)
        assertTrue(AppIgnitionTokens.NonHomeHoldFloorMs in 280L..500L)
        assertTrue(AppIgnitionTokens.PortalZoomDurationMs in 380..600)
        assertTrue(AppIgnitionTokens.PortalHeaderRevealMs > 0L)
        assertTrue(AppIgnitionTokens.PortalHeaderRevealMs < AppIgnitionTokens.PortalTouchUnlockMs)
        assertTrue(AppIgnitionTokens.PortalTouchUnlockMs < AppIgnitionTokens.PortalZoomDurationMs.toLong())
        assertTrue(AppIgnitionTokens.HomeRevealInitialScale in 0.95f..0.985f)
    }

    @Test
    fun `slow network stages precede bounded timeout recovery`() {
        assertTrue(AppIgnitionTokens.SlowNetworkIndicatorDelayMs >= 2000L)
        assertTrue(AppIgnitionTokens.SlowNetworkStageTwoMs > AppIgnitionTokens.SlowNetworkIndicatorDelayMs)
        assertTrue(AppIgnitionTokens.OpticalHoldSafetyCeilingMs > AppIgnitionTokens.SlowNetworkStageTwoMs)
        assertTrue(AppIgnitionTokens.OpticalHoldSafetyCeilingMs <= 10000L)
        assertTrue(AppIgnitionTokens.SlowNetworkIndicatorFadeMs > 0)
    }

    @Test
    fun `normal reveal curve stays bounded and monotonic`() {
        assertRevealCurve(isLowEnd = false)
    }

    @Test
    fun `low end reveal curve stays bounded and monotonic`() {
        assertRevealCurve(isLowEnd = true)
        assertTrue(AppIgnitionTokens.LowEndExitDurationMs < AppIgnitionTokens.PortalZoomDurationMs)
    }

    private fun assertRevealCurve(isLowEnd: Boolean) {
        assertEquals(0f, computeHomeRevealProgress(-1f, isLowEnd), 0.0001f)
        assertEquals(0f, computeHomeRevealProgress(0.04f, isLowEnd), 0.0001f)
        assertTrue(computeHomeRevealProgress(0.5f, isLowEnd) in 0.01f..0.999f)
        var previous = 0f
        for (step in 1..100) {
            val current = computeHomeRevealProgress(step / 100f, isLowEnd)
            assertTrue(current in 0f..1f)
            assertTrue(current >= previous - 0.0001f)
            previous = current
        }
        assertEquals(1f, computeHomeRevealProgress(1f, isLowEnd), 0.0001f)
        assertEquals(1f, computeHomeRevealProgress(2f, isLowEnd), 0.0001f)
    }

    @Test
    fun `reduced motion exit is shorter than ordinary portal animation`() {
        assertTrue(AppIgnitionTokens.ReduceMotionHoldMs < AppIgnitionTokens.AwakenFloorMs)
        assertTrue(AppIgnitionTokens.ReduceMotionFadeMs in 1 until AppIgnitionTokens.PortalZoomDurationMs)
        assertTrue(AppIgnitionTokens.NonHomeExitDurationMs in 1 until AppIgnitionTokens.PortalZoomDurationMs)
    }

    @Test
    fun `approved play cutout geometry stays inside the mark viewbox`() {
        assertTrue(AppIgnitionTokens.HOLE_HALF_W > 0f)
        assertTrue(AppIgnitionTokens.HOLE_HALF_H > 0f)
        assertTrue(AppIgnitionTokens.HOLE_CX - AppIgnitionTokens.HOLE_HALF_W > AppIgnitionTokens.VB_X)
        assertTrue(AppIgnitionTokens.HOLE_CX + AppIgnitionTokens.HOLE_HALF_W < AppIgnitionTokens.VB_X + AppIgnitionTokens.VB_W)
        assertTrue(AppIgnitionTokens.HOLE_CY - AppIgnitionTokens.HOLE_HALF_H > AppIgnitionTokens.VB_Y)
        assertTrue(AppIgnitionTokens.HOLE_CY + AppIgnitionTokens.HOLE_HALF_H < AppIgnitionTokens.VB_Y + AppIgnitionTokens.VB_H)
        assertTrue(AppIgnitionTokens.PLAY_PATH_DATA.count { it == 'M' } == 2)
    }

    @Test
    fun `retry and destination signals clear on new launch`() {
        AppLaunchCoordinator.reset()
        try {
            AppLaunchCoordinator.notifyDestinationMode(LaunchDestinationMode.HOME)
            AppLaunchCoordinator.requestCatalogRetry()
            AppLaunchCoordinator.requestCatalogRetry()
            assertEquals(2, AppLaunchCoordinator.retryRequestCount.value)
            assertFalse(AppLaunchCoordinator.isHomeDataReady.value)
            AppLaunchCoordinator.notifyHomeDataReady()
            assertTrue(AppLaunchCoordinator.isHomeDataReady.value)
            AppLaunchCoordinator.reset()
            assertEquals(0, AppLaunchCoordinator.retryRequestCount.value)
            assertEquals(LaunchDestinationMode.UNKNOWN, AppLaunchCoordinator.destinationMode.value)
            assertFalse(AppLaunchCoordinator.isHomeDataReady.value)
            assertFalse(AppLaunchCoordinator.hasCompletedInitialLaunch)
        } finally {
            AppLaunchCoordinator.reset()
        }
    }

    @Test
    fun `AppLaunchCoordinator snapshot reveal fractions stay synchronized without stale state`() {
        AppLaunchCoordinator.reset()
        assertTrue(AppLaunchCoordinator.isIgnitionActive.value)
        assertFalse(AppLaunchCoordinator.isHeaderRevealReady.value)
        assertEquals(0f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        assertEquals(0f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)
        assertEquals(0f, AppLaunchCoordinator.headerRevealFraction.floatValue, 0.0001f)

        AppLaunchCoordinator.updateHomeRevealProgress(-0.1f)
        assertEquals(0f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        AppLaunchCoordinator.updateHomeRevealProgress(1.1f)
        assertEquals(1f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)
        AppLaunchCoordinator.updateHomeRevealProgress(0.55f)
        assertEquals(0.55f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        assertEquals(0.55f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)

        AppLaunchCoordinator.notifyHeaderRevealReady()
        assertTrue(AppLaunchCoordinator.isHeaderRevealReady.value)
        assertEquals(1f, AppLaunchCoordinator.headerRevealFraction.floatValue, 0.0001f)

        AppLaunchCoordinator.notifyIgnitionFinished()
        assertFalse(AppLaunchCoordinator.isIgnitionActive.value)
        assertTrue(AppLaunchCoordinator.isHeaderRevealReady.value)
        assertEquals(1f, AppLaunchCoordinator.homeRevealProgress.value, 0.0001f)
        assertEquals(1f, AppLaunchCoordinator.homeRevealFraction.floatValue, 0.0001f)
        assertTrue(AppLaunchCoordinator.hasCompletedInitialLaunch)
        AppLaunchCoordinator.reset()
    }
}
