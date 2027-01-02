// Expert BE round14 (sascio): pins PlayerUnlockPinchResumeLogic to
// :app PlayerUnlockCircle/PinchAspectBadge semantics. kotlin-test
// only. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerUnlockPinchResumeLogicTest {

    @Test
    fun unlockDelayMatchesApp() {
        assertEquals(150L, PlayerUnlockDelayMs)
    }

    @Test
    fun qualityLabelsHoldLongerThanAspectLabels() {
        assertEquals(2400L, playerPinchBadgeHoldMs("4K"))
        assertEquals(2400L, playerPinchBadgeHoldMs("1080p"))
        assertEquals(2400L, playerPinchBadgeHoldMs("720p HD"))
        assertEquals(2400L, playerPinchBadgeHoldMs("auto"))
        assertEquals(2400L, playerPinchBadgeHoldMs("SD 480"))
        assertEquals(
            PlayerMotionMath.BADGE_DEBOUNCE_HOLD_MS,
            playerPinchBadgeHoldMs("Fit")
        )
        assertEquals(
            PlayerMotionMath.BADGE_DEBOUNCE_HOLD_MS,
            playerPinchBadgeHoldMs("16:9")
        )
        // 2K/1440/480/ADAPTIVE are NOT in the app hold list.
        assertEquals(
            PlayerMotionMath.BADGE_DEBOUNCE_HOLD_MS,
            playerPinchBadgeHoldMs("2K")
        )
        assertEquals(
            PlayerMotionMath.BADGE_DEBOUNCE_HOLD_MS,
            playerPinchBadgeHoldMs("Adaptive")
        )
    }

    @Test
    fun aspectKindsClassifyInAppOrder() {
        assertEquals(PlayerPinchBadgeKind.ASPECT_FIT, playerPinchBadgeKind("Fit"))
        assertEquals(PlayerPinchBadgeKind.ASPECT_FILL, playerPinchBadgeKind("Fill"))
        assertEquals(PlayerPinchBadgeKind.ASPECT_FILL, playerPinchBadgeKind("Zoom"))
        assertEquals(
            PlayerPinchBadgeKind.ASPECT_16_9,
            playerPinchBadgeKind(" 16:9 ")
        )
        assertEquals(
            PlayerPinchBadgeKind.ASPECT_STRETCH,
            playerPinchBadgeKind("stretch")
        )
    }

    @Test
    fun qualityKindsClassifyInAppOrder() {
        assertEquals(PlayerPinchBadgeKind.QUALITY_4K, playerPinchBadgeKind("4K"))
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_4K,
            playerPinchBadgeKind("2160p")
        )
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_2K,
            playerPinchBadgeKind("1440p")
        )
        assertEquals(PlayerPinchBadgeKind.QUALITY_2K, playerPinchBadgeKind("2K"))
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_FHD,
            playerPinchBadgeKind("1080p")
        )
        // FHD contains HD but the FHD branch comes first.
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_FHD,
            playerPinchBadgeKind("FHD")
        )
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_HD,
            playerPinchBadgeKind("720p")
        )
        assertEquals(PlayerPinchBadgeKind.QUALITY_HD, playerPinchBadgeKind("HD"))
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_SD,
            playerPinchBadgeKind("480p")
        )
        assertEquals(PlayerPinchBadgeKind.QUALITY_SD, playerPinchBadgeKind("SD"))
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_ALL,
            playerPinchBadgeKind("Auto")
        )
        assertEquals(
            PlayerPinchBadgeKind.QUALITY_ALL,
            playerPinchBadgeKind("Adaptive")
        )
        assertEquals(
            PlayerPinchBadgeKind.ASPECT_GENERIC,
            playerPinchBadgeKind("Original")
        )
    }

    @Test
    fun badgeVisibleNeedsAlphaAndLabel() {
        assertTrue(playerPinchBadgeVisible(0.5f, "Fit"))
        assertFalse(playerPinchBadgeVisible(0.01f, "Fit"))
        assertFalse(playerPinchBadgeVisible(0f, "Fit"))
        assertFalse(playerPinchBadgeVisible(0.5f, null))
        assertFalse(playerPinchBadgeVisible(0.5f, "  "))
    }
}
