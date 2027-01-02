// Expert BU round18 (sascio): pins app PlayerScreen layer derivations
// (L864-871 / L887-888 / L996) as staged in PlayerShellLayerLogic.
// kotlin-test only.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerShellLayerLogicTest {

    @Test
    fun hudToastYieldsToOverlayHoldAndFailover() {
        assertNull(
            playerActiveHudToast(
                isEpisodeOverlayActive = true,
                isFastForwarding2x = false,
                hasFailoverNotice = false,
                pinchAspectToast = "Fit",
                qualityIndicatorToast = "1080p",
            )
        )
        assertNull(
            playerActiveHudToast(
                isEpisodeOverlayActive = false,
                isFastForwarding2x = true,
                hasFailoverNotice = false,
                pinchAspectToast = "Fit",
                qualityIndicatorToast = null,
            )
        )
        assertNull(
            playerActiveHudToast(
                isEpisodeOverlayActive = false,
                isFastForwarding2x = false,
                hasFailoverNotice = true,
                pinchAspectToast = null,
                qualityIndicatorToast = "1080p",
            )
        )
    }

    @Test
    fun hudToastPinchWinsOverQualityAndBlankIsAbsent() {
        assertEquals(
            "Fit",
            playerActiveHudToast(
                isEpisodeOverlayActive = false,
                isFastForwarding2x = false,
                hasFailoverNotice = false,
                pinchAspectToast = "Fit",
                qualityIndicatorToast = "1080p",
            )
        )
        assertEquals(
            "1080p",
            playerActiveHudToast(
                isEpisodeOverlayActive = false,
                isFastForwarding2x = false,
                hasFailoverNotice = false,
                pinchAspectToast = "  ",
                qualityIndicatorToast = "1080p",
            )
        )
        assertNull(
            playerActiveHudToast(
                isEpisodeOverlayActive = false,
                isFastForwarding2x = false,
                hasFailoverNotice = false,
                pinchAspectToast = null,
                qualityIndicatorToast = "",
            )
        )
    }

    @Test
    fun hideRightQuickPillsOnSkipOrUpNextButNotLiveUpNext() {
        assertTrue(
            playerHideRightQuickPills(
                isSkipOverlayVisible = true,
                showUpNextCard = false,
                isLiveStream = false,
            )
        )
        assertTrue(
            playerHideRightQuickPills(
                isSkipOverlayVisible = false,
                showUpNextCard = true,
                isLiveStream = false,
            )
        )
        assertFalse(
            playerHideRightQuickPills(
                isSkipOverlayVisible = false,
                showUpNextCard = true,
                isLiveStream = true,
            )
        )
        assertFalse(
            playerHideRightQuickPills(
                isSkipOverlayVisible = false,
                showUpNextCard = false,
                isLiveStream = false,
            )
        )
    }

    @Test
    fun subtitlesActiveUnlessOffByIdOrLabel() {
        assertTrue(playerSubtitlesActive("en", "English"))
        assertFalse(playerSubtitlesActive("off", "English"))
        assertFalse(playerSubtitlesActive("en", "Off"))
        assertFalse(playerSubtitlesActive("en", "off"))
        assertFalse(playerSubtitlesActive("off", "Off"))
    }
}
