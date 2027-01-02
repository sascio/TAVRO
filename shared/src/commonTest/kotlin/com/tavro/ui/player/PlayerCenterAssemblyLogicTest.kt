// Expert BM round16 (sascio): pins app PlayerScreen Layer 7 / 7.5
// visibility + landscape lift rules. kotlin-test only.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerCenterAssemblyLogicTest {

    @Test
    fun centerClusterNeedsHudAndUnlocked() {
        assertTrue(playerCenterClusterVisible(showHud = true, isScreenLocked = false))
        assertFalse(playerCenterClusterVisible(showHud = false, isScreenLocked = false))
        assertFalse(playerCenterClusterVisible(showHud = true, isScreenLocked = true))
        assertFalse(playerCenterClusterVisible(showHud = false, isScreenLocked = true))
    }

    @Test
    fun standaloneBufferingOnlyWhenHudHiddenAndStalled() {
        assertTrue(
            playerStandaloneBufferingVisible(
                showHud = false,
                isEpisodeOverlayActive = false,
                isBuffering = true,
                isLoading = false,
                isScreenLocked = false,
            )
        )
        assertTrue(
            playerStandaloneBufferingVisible(
                showHud = false,
                isEpisodeOverlayActive = false,
                isBuffering = false,
                isLoading = true,
                isScreenLocked = false,
            )
        )
        // HUD up: center cluster owns buffering, no standalone spinner.
        assertFalse(
            playerStandaloneBufferingVisible(
                showHud = true,
                isEpisodeOverlayActive = false,
                isBuffering = true,
                isLoading = true,
                isScreenLocked = false,
            )
        )
        // Not stalled, episode overlay up, or locked: hidden.
        assertFalse(
            playerStandaloneBufferingVisible(
                showHud = false,
                isEpisodeOverlayActive = false,
                isBuffering = false,
                isLoading = false,
                isScreenLocked = false,
            )
        )
        assertFalse(
            playerStandaloneBufferingVisible(
                showHud = false,
                isEpisodeOverlayActive = true,
                isBuffering = true,
                isLoading = false,
                isScreenLocked = false,
            )
        )
        assertFalse(
            playerStandaloneBufferingVisible(
                showHud = false,
                isEpisodeOverlayActive = false,
                isBuffering = true,
                isLoading = false,
                isScreenLocked = true,
            )
        )
    }

    @Test
    fun landscapeLiftIsMinus14Dp() {
        assertEquals(-14, playerCenterTranslationYDp(isLandscape = true))
        assertEquals(0, playerCenterTranslationYDp(isLandscape = false))
    }
}
