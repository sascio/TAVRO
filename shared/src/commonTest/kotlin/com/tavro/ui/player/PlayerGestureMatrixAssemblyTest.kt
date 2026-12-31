// Expert CW round25 (sascio): gesture matrix pure-helper pins.
// Compile UNVERIFIED; CI gate lead ke paas.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerGestureMatrixAssemblyTest {

    // App PlayerScreen L641 verbatim.
    @Test
    fun gesturesPausedWhenEpisodeOverlayActive() {
        assertTrue(playerIsGesturesPaused(true, PlayerSidePanelType.NONE))
    }

    @Test
    fun gesturesPausedWhenSidePanelOpen() {
        assertTrue(playerIsGesturesPaused(false, PlayerSidePanelType.AUDIO))
        assertTrue(playerIsGesturesPaused(false, PlayerSidePanelType.SETTINGS))
    }

    @Test
    fun gesturesActiveWhenNothingOpen() {
        assertFalse(playerIsGesturesPaused(false, PlayerSidePanelType.NONE))
    }

    // App PlayerBrightnessHelper L17-18 range.
    @Test
    fun brightnessClampRange() {
        assertEquals(0.01f, PlayerGestureBrightness.clamp(0f))
        assertEquals(0.01f, PlayerGestureBrightness.clamp(-0.5f))
        assertEquals(1.0f, PlayerGestureBrightness.clamp(1.5f))
        assertEquals(0.5f, PlayerGestureBrightness.clamp(0.5f))
    }

    // App L612/L638 round percent (volume trunc se alag, neeche pin).
    @Test
    fun brightnessPercentRounds() {
        assertEquals(1, PlayerGestureBrightness.percent(0f))
        assertEquals(50, PlayerGestureBrightness.percent(0.5f))
        assertEquals(51, PlayerGestureBrightness.percent(0.505f))
        assertEquals(100, PlayerGestureBrightness.percent(1f))
    }

    // App L618/L655 trunc percent.
    @Test
    fun volumePercentTruncates() {
        assertEquals(0, playerVolumePercent(0f, 15))
        assertEquals(50, playerVolumePercent(7.5f, 15))
        assertEquals(99, playerVolumePercent(14.9f, 15))
        assertEquals(100, playerVolumePercent(15f, 15))
    }

    @Test
    fun volumePercentMaxGuarded() {
        assertEquals(0, playerVolumePercent(0f, 0))
    }
}
