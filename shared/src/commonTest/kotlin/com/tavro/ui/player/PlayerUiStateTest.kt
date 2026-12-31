// Expert P round4 (sascio): K2 guard tests — PlayerUiState defaults and
// side-panel enums pinned verbatim from :app (PlayerViewModel.kt:185-272,
// PlayerSidePanel.kt:93-112); QualityConflict from :core
// BandwidthEstimator.kt:243-248. kotlin-test only. Compile UNVERIFIED.
package com.tavro.ui.player

import com.tavro.core.model.MediaType
import com.tavro.core.network.QualityConflict
import com.tavro.player.DialogueBoostLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerUiStateTest {

    @Test
    fun defaultsMatchAppViewModel() {
        val s = PlayerUiState()
        assertTrue(s.isLoading)
        assertFalse(s.isBuffering)
        assertNull(s.errorMessage)
        assertNull(s.userError)
        assertEquals(MediaType.MOVIE, s.mediaType)
        assertEquals("", s.mediaTitle)
        assertEquals("Universal", s.providerName)
        assertFalse(s.isPlaying)
        assertEquals(0L, s.currentPositionMs)
        assertEquals(0L, s.durationMs)
        assertTrue(s.availableServers.isEmpty())
        assertNull(s.selectedServer)
        assertEquals(1.0f, s.playbackSpeed)
        assertTrue(s.controlsVisible)
        assertEquals(10, s.seekIntervalSeconds)
        assertEquals(18, s.subtitleSizeSp)
        assertEquals("WHITE", s.subtitleColor)
        assertTrue(s.subtitleOutline)
        assertEquals(1, s.selectedSeasonForSelector)
        assertEquals(85, s.skipIntroSeconds)
        assertEquals(90, s.skipOutroSeconds)
        assertEquals("Skip Intro", s.skipIntroLabel)
        assertEquals(10, s.upNextCountdownSeconds)
        assertNull(s.failoverNotice)
        assertNull(s.qualityConflictNotice)
        assertFalse(s.isP2pStream)
        assertFalse(s.isLiveStream)
    }

    @Test
    fun autoOptionDefaultsPinned() {
        val s = PlayerUiState()
        assertEquals("auto", s.selectedQuality.id)
        assertEquals("Auto (Adaptive)", s.selectedQuality.label)
        assertTrue(s.selectedQuality.isAuto)
        assertEquals(listOf(s.selectedQuality), s.availableQualities)
        assertEquals("off", s.selectedSubtitle.id)
        assertEquals("Off", s.selectedSubtitle.label)
        assertEquals("auto", s.selectedAudioTrack.id)
        assertEquals("Auto (Default)", s.selectedAudioTrack.label)
        assertTrue(s.selectedAudioTrack.isAuto)
    }

    @Test
    fun enumDefaultsRebindToLandedDeclarations() {
        val s = PlayerUiState()
        assertEquals(DialogueBoostLevel.OFF, s.dialogueBoostLevel)
        assertEquals(0, s.dialogueBoostLevel.gainDb) // app gainMb = gainDb * 100
        assertEquals(SleepTimerOption.OFF, s.selectedSleepTimer)
        assertEquals(AspectRatioMode.FIT, s.aspectRatioMode)
        assertEquals(VideoDecoderMode.AUTO, s.videoDecoderMode)
        assertEquals(AudioDecoderMode.AUTO, s.audioDecoderMode)
        assertEquals(PlayerSidePanelType.NONE, s.activeSidePanel)
    }

    @Test
    fun sidePanelEnumsVerbatim() {
        assertEquals(
            listOf(
                "NONE", "SPEED", "AUDIO_SUBTITLES", "AUDIO", "SUBTITLES",
                "SETTINGS", "SLEEP_TIMER", "SOURCES", "VIDEO_QUALITY"
            ),
            PlayerSidePanelType.entries.map { it.name }
        )
        assertEquals(
            listOf(
                "Audio & Subtitles", "Video Quality", "Stream Sources",
                "Speed", "Sleep Timer"
            ),
            SidePanelTab.entries.map { it.label }
        )
    }

    @Test
    fun qualityConflictFieldsPinned() {
        val q = QualityConflict(
            requestedQuality = "2160p",
            recommendedQuality = "1080p",
            requiredBitrateBps = 20_000_000L,
            estimatedBitrateBps = 8_000_000L
        )
        assertEquals("2160p", q.requestedQuality)
        assertEquals("1080p", q.recommendedQuality)
        assertEquals(20_000_000L, q.requiredBitrateBps)
        assertEquals(8_000_000L, q.estimatedBitrateBps)
        assertEquals(q, PlayerUiState(qualityConflictNotice = q).qualityConflictNotice)
    }
}
