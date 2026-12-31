// Expert BY round19 (sascio): pins PlayerGestureHudState to the :app
// PlayerGestureOverlay registers it mirrors (PlayerGestures.kt
// L145-167/L251-272/L666-703 at ab0f8ce). kotlin-test only.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerGestureHudStateTest {

    @Test
    fun defaultsMirrorAppRegisters() {
        val state = PlayerGestureHudState()
        assertFalse(state.hudVisible)
        assertFalse(state.isVolumeHud)
        assertEquals(50, state.hudPercentage)
        assertEquals(-1, state.lastHapticThreshold)
        assertEquals(0, state.displayFrozenSeconds)
        assertEquals(0, state.currentSign)
        assertEquals(Offset.Zero, state.rippleAnchor)
        assertEquals(0f, state.waveProgress)
        assertEquals(0f, state.overlayAlpha)
        assertEquals(1.0f, state.textScale)
        assertEquals("", state.displayString)
        assertFalse(state.isBackwardRippleVisible)
        assertFalse(state.isForwardRippleVisible)
    }

    @Test
    fun displayStringMirrorsFrozenSeconds() {
        assertEquals(
            "+30s",
            PlayerGestureHudState(displayFrozenSeconds = 30).displayString,
        )
        assertEquals(
            "-10s",
            PlayerGestureHudState(displayFrozenSeconds = -10).displayString,
        )
    }

    @Test
    fun rippleGatesNeedAlphaAndSign() {
        val forward = PlayerGestureHudState(currentSign = 1, overlayAlpha = 0.5f)
        assertTrue(forward.isForwardRippleVisible)
        assertFalse(forward.isBackwardRippleVisible)

        val backward = PlayerGestureHudState(currentSign = -1, overlayAlpha = 0.5f)
        assertTrue(backward.isBackwardRippleVisible)
        assertFalse(backward.isForwardRippleVisible)

        // App gate is strict > 0.001f; at/below it nothing renders.
        assertFalse(
            PlayerGestureHudState(currentSign = 1, overlayAlpha = 0.001f)
                .isForwardRippleVisible,
        )
        assertFalse(
            PlayerGestureHudState(currentSign = 0, overlayAlpha = 1f)
                .isForwardRippleVisible,
        )
    }

    @Test
    fun triggerHudClampsAndShows() {
        val shown = PlayerGestureHudState().triggerHud(isVolume = true, percentage = 140)
        assertTrue(shown.hudVisible)
        assertTrue(shown.isVolumeHud)
        assertEquals(100, shown.hudPercentage)

        val brightness = shown.triggerHud(isVolume = false, percentage = -5)
        assertFalse(brightness.isVolumeHud)
        assertEquals(0, brightness.hudPercentage)
        assertTrue(brightness.hudVisible)
    }

    @Test
    fun dismissHudOnlyHides() {
        val dismissed = PlayerGestureHudState(
            hudVisible = true,
            isVolumeHud = true,
            hudPercentage = 80,
        ).dismissHud()
        assertFalse(dismissed.hudVisible)
        assertTrue(dismissed.isVolumeHud)
        assertEquals(80, dismissed.hudPercentage)
    }
}
