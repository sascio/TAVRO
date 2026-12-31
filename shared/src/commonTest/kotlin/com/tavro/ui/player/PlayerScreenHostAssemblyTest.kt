// Expert DA round26 (sascio): host pure-logic pins — fillScale
// (app PlayerScreen L158-167), overlay-visible derivation
// (L531-547), D-pad/key decision (L400-528). Compile UNVERIFIED;
// CI gate lead ke paas.
package com.tavro.ui.player

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerScreenHostAssemblyTest {

    // fillScale

    @Test
    fun fillScaleClampsToMinimumForMatchingAspects() {
        // 16:9 video on 16:9 screen: ratio 1.0, app floor 1.08.
        assertEquals(
            1.08f,
            playerFillScale(1920, 1080, 1920f, 1080f),
        )
    }

    @Test
    fun fillScaleUsesLandscapeNormalizedScreenAspect() {
        // Portrait dims bhi max/min se landscape aspect dete hain
        // (app verbatim): 1080x1920 screen == 1920x1080 screen.
        assertEquals(
            playerFillScale(1920, 1080, 1920f, 1080f),
            playerFillScale(1920, 1080, 1080f, 1920f),
        )
    }

    @Test
    fun fillScaleClampsToMaximum() {
        // Bahut chauda video, square-ish screen: app cap 2.2.
        assertEquals(
            2.2f,
            playerFillScale(3840, 800, 1000f, 1000f),
        )
    }

    @Test
    fun fillScaleDefaultsWhenVideoSizeUnknown() {
        // Video 0x0 -> 16:9 assume; screen 16:9 -> floor.
        assertEquals(
            1.08f,
            playerFillScale(0, 0, 1920f, 1080f),
        )
    }

    // overlay-visible

    @Test
    fun overlayVisibleWhenControlsShown() {
        assertTrue(
            playerAnyOverlayVisible(
                PlayerUiState(
                    controlsVisible = true,
                    isLoading = false,
                ),
                isInPip = false,
                showUnlockButton = false,
            )
        )
    }

    @Test
    fun overlayHiddenInPipAndCleanPlayback() {
        val clean = PlayerUiState(
            controlsVisible = false,
            isLoading = false,
            isBuffering = false,
        )
        assertFalse(
            playerAnyOverlayVisible(clean, isInPip = false, false)
        )
        assertFalse(
            playerAnyOverlayVisible(
                clean.copy(controlsVisible = true),
                isInPip = true,
                showUnlockButton = false,
            )
        )
    }

    @Test
    fun overlayVisibleForUnlockButtonAndToasts() {
        val clean = PlayerUiState(
            controlsVisible = false,
            isLoading = false,
        )
        assertTrue(
            playerAnyOverlayVisible(clean, isInPip = false, true)
        )
        assertTrue(
            playerAnyOverlayVisible(
                clean.copy(pinchAspectToast = "Zoom"),
                isInPip = false,
                showUnlockButton = false,
            )
        )
        // Blank toast overlay nahi hai (app isNullOrBlank).
        assertFalse(
            playerAnyOverlayVisible(
                clean.copy(pinchAspectToast = " "),
                isInPip = false,
                showUnlockButton = false,
            )
        )
    }

    // key decision

    private fun decision(
        key: Key,
        isDown: Boolean = true,
        isUp: Boolean = false,
        repeatCount: Int = 0,
        uiState: PlayerUiState = PlayerUiState(),
    ): PlayerKeyDecision = playerKeyDecision(
        key = key,
        isDown = isDown,
        isUp = isUp,
        repeatCount = repeatCount,
        uiState = uiState,
    )

    @Test
    fun keyUpConsumesOnlyKnownKeys() {
        assertTrue(
            decision(Key.DirectionLeft, isDown = false, isUp = true)
                .consumed
        )
        assertFalse(
            decision(Key.A, isDown = false, isUp = true).consumed
        )
        assertEquals(
            PlayerKeyAction.NONE,
            decision(Key.DirectionLeft, isDown = false, isUp = true)
                .action,
        )
    }

    @Test
    fun backAndEscapeAlwaysBackEvenWhenLocked() {
        val locked = PlayerUiState(isScreenLocked = true)
        assertEquals(
            PlayerKeyAction.BACK,
            decision(Key.Back, uiState = locked).action,
        )
        assertEquals(
            PlayerKeyAction.BACK,
            decision(Key.Escape).action,
        )
    }

    @Test
    fun lockedKeysShowUnlockOnly() {
        val locked = PlayerUiState(isScreenLocked = true)
        assertEquals(
            PlayerKeyAction.SHOW_UNLOCK,
            decision(Key.DirectionRight, uiState = locked).action,
        )
        assertFalse(decision(Key.A, uiState = locked).consumed)
    }

    @Test
    fun seekStepFloorAndRepeatMultipliers() {
        // seekInterval 3s -> base floor 5s (app coerceAtLeast).
        val state = PlayerUiState(seekIntervalSeconds = 3)
        assertEquals(
            5000L,
            decision(Key.DirectionRight, uiState = state).seekDeltaMs,
        )
        assertEquals(
            10000L,
            decision(
                Key.DirectionRight,
                repeatCount = 5,
                uiState = state,
            ).seekDeltaMs,
        )
        assertEquals(
            20000L,
            decision(
                Key.DirectionLeft,
                repeatCount = 10,
                uiState = state,
            ).seekDeltaMs,
        )
        // Fast-forward hamesha base step, multiplier nahi (app L504).
        assertEquals(
            5000L,
            decision(
                Key.MediaFastForward,
                repeatCount = 10,
                uiState = state,
            ).seekDeltaMs,
        )
    }

    @Test
    fun downKeyOnlyConsumedWhenControlsVisible() {
        assertEquals(
            PlayerKeyAction.HIDE_CONTROLS,
            decision(
                Key.DirectionDown,
                uiState = PlayerUiState(controlsVisible = true),
            ).action,
        )
        assertFalse(
            decision(
                Key.DirectionDown,
                uiState = PlayerUiState(controlsVisible = false),
            ).consumed
        )
    }

    @Test
    fun nextPrevConsumedEvenWithoutEpisode() {
        // App quirk pin: gate execute me hai, consume hamesha.
        assertTrue(decision(Key.MediaNext).consumed)
        assertEquals(
            PlayerKeyAction.PREV_EPISODE,
            decision(Key.MediaPrevious).action,
        )
    }
}
