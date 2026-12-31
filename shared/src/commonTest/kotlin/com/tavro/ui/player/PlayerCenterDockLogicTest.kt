// Expert AW round12 (sascio): pins PlayerCenterDockLogic against the
// :app PlayerControls.kt / PlayerTokens.kt inline semantics it was
// extracted from. kotlin-test only. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerCenterDockLogicTest {

    @Test
    fun episodeNavHiddenForLive() {
        assertFalse(playerCenterHasEpisodeNav(true, true, true))
        assertTrue(playerCenterHasEpisodeNav(false, true, false))
        assertTrue(playerCenterHasEpisodeNav(false, false, true))
        assertFalse(playerCenterHasEpisodeNav(false, false, false))
    }

    @Test
    fun centerGaps() {
        assertEquals(20, playerCenterGapDp(isPortrait = true, hasEpisodeNav = true))
        assertEquals(20, playerCenterGapDp(isPortrait = true, hasEpisodeNav = false))
        assertEquals(32, playerCenterGapDp(isPortrait = false, hasEpisodeNav = true))
        assertEquals(44, playerCenterGapDp(isPortrait = false, hasEpisodeNav = false))
        assertEquals(26, playerCenterEpisodeNavGapDp(isPortrait = true))
        assertEquals(40, playerCenterEpisodeNavGapDp(isPortrait = false))
    }

    @Test
    fun seekBucketOnlyFiveAndThirtyDedicated() {
        assertEquals(5, playerSeekIntervalBucketSeconds(5))
        assertEquals(30, playerSeekIntervalBucketSeconds(30))
        assertEquals(10, playerSeekIntervalBucketSeconds(10))
        assertEquals(10, playerSeekIntervalBucketSeconds(15))
        assertEquals(10, playerSeekIntervalBucketSeconds(0))
    }

    @Test
    fun dockTimecodeClampsAndHours() {
        val zero = playerDockTimecode(currentPositionMs = 0L, durationMs = 0L)
        assertEquals(1L, zero.effectiveDurationMs)
        assertEquals(1L, zero.remainingMs)
        assertFalse(zero.hasHours)

        val pastEnd = playerDockTimecode(currentPositionMs = 90_000L, durationMs = 60_000L)
        assertEquals(60_000L, pastEnd.effectiveDurationMs)
        assertEquals(0L, pastEnd.remainingMs)
        assertFalse(pastEnd.hasHours)

        val movie = playerDockTimecode(currentPositionMs = 1_800_000L, durationMs = 7_200_000L)
        assertEquals(5_400_000L, movie.remainingMs)
        assertTrue(movie.hasHours)
    }

    private fun quality(
        label: String,
        height: Int? = null,
        id: String = "q",
        isAuto: Boolean = false
    ) = VideoQualityOption(id = id, label = label, height = height, isAuto = isAuto)

    @Test
    fun qualityAutoAndNull() {
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.AUTO, "Auto", "Auto (Adaptive)"),
            playerQualityBadge(null)
        )
        assertEquals(PlayerQualityTier.AUTO, playerQualityBadge(quality("Auto", isAuto = true)).tier)
        assertEquals(PlayerQualityTier.AUTO, playerQualityBadge(quality("Auto", height = 0, id = "auto")).tier)
        // Auto WITH a height falls through to the height tiers (app behaviour).
        assertEquals(
            PlayerQualityTier.HD_720,
            playerQualityBadge(quality("Auto", height = 720, isAuto = true)).tier
        )
    }

    @Test
    fun qualityHeightTiers() {
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.UHD_4K, "4K", "4K Ultra HD"),
            playerQualityBadge(quality("2160p", height = 2160))
        )
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.QHD_2K, "1440p", "1440p Quad HD"),
            playerQualityBadge(quality("1440p", height = 1440))
        )
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.FHD_1080, "1080p", "1080p Full HD"),
            playerQualityBadge(quality("1080p", height = 1080))
        )
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.HD_720, "720p", "720p HD"),
            playerQualityBadge(quality("720p", height = 720))
        )
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.SD_480, "480p", "480p SD"),
            playerQualityBadge(quality("480p", height = 480))
        )
        // Shipped tiers are >= thresholds, not exact heights: 900
        // clears the 720 threshold and badges as HD, not OTHER.
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.HD_720, "720p", "720p HD"),
            playerQualityBadge(quality("900p", height = 900))
        )
        // OTHER is only the 481..719 gap (above SD, below the HD
        // threshold): height display, no tier label.
        assertEquals(
            PlayerQualityBadge(PlayerQualityTier.OTHER, "600p", "600p"),
            playerQualityBadge(quality("600p", height = 600))
        )
    }

    @Test
    fun qualityLabelTokensWhenNoHeight() {
        assertEquals(PlayerQualityTier.UHD_4K, playerQualityBadge(quality("4K UHD")).tier)
        assertEquals(PlayerQualityTier.QHD_2K, playerQualityBadge(quality("QHD")).tier)
        assertEquals(PlayerQualityTier.FHD_1080, playerQualityBadge(quality("1080p HDR")).tier)
        assertEquals(PlayerQualityTier.HD_720, playerQualityBadge(quality("HD")).tier)
        assertEquals(PlayerQualityTier.SD_480, playerQualityBadge(quality("360p")).tier)
        // Height wins over a contradicting label.
        assertEquals(
            PlayerQualityTier.HD_720,
            playerQualityBadge(quality("4K", height = 720)).tier
        )
    }

    @Test
    fun qualityNoiseTokensDoNotMatch() {
        // "hdr"/"hdrip" are stripped before token match, so no HD tier;
        // OTHER short label is take(8), full title keeps the whole label.
        val badge = playerQualityBadge(quality("HDRip LongLabel"))
        assertEquals(PlayerQualityTier.OTHER, badge.tier)
        assertEquals("HDRip Lo", badge.label)
        assertEquals("HDRip LongLabel", badge.fullTitle)
    }
}
