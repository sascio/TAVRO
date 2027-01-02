// Expert K round3 (sascio): guard tests for slice K1 PlayerUiModels.
// Pins :app PlayerViewModel defaults so the extraction cannot drift.
// kotlin-test only (commonTest deps already declared). Compile UNVERIFIED.
package com.tavro.ui.player

import com.tavro.core.model.StreamSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerUiModelsTest {

    @Test
    fun sleepTimerMinutesAndLabelsPinned() {
        assertEquals(
            listOf(0, 15, 30, 45, 60, -1),
            SleepTimerOption.entries.map { it.minutes },
        )
        assertEquals("End of Episode", SleepTimerOption.END_OF_EPISODE.label)
    }

    @Test
    fun serverHealthColorsPinned() {
        assertEquals(0xFF4CAF50, ServerHealthCategory.EXCELLENT.colorHex)
        assertEquals(0xFFF44336, ServerHealthCategory.UNWATCHABLE.colorHex)
    }

    @Test
    fun serverSourceLabelDefaultsFromNameAndResolution() {
        val source = StreamSource(url = "https://example.invalid/stream")
        assertEquals(
            "Server A (1080p)",
            ServerSourceOption(
                id = "a",
                serverName = "Server A",
                resolutionLabel = "1080p",
                streamSource = source,
            ).label,
        )
        assertEquals(
            "Server A",
            ServerSourceOption(
                id = "a",
                serverName = "Server A",
                resolutionLabel = "",
                streamSource = source,
            ).label,
        )
        val option = ServerSourceOption(id = "a", serverName = "Server A", streamSource = source)
        assertEquals("Auto", option.resolutionLabel)
        assertNull(option.latencyMs)
        assertFalse(option.isCached)
        assertFalse(option.isTorrent)
        assertTrue(option.addonNames.isEmpty())
    }

    @Test
    fun qualitySubtitleAudioDefaultsPinned() {
        val quality = VideoQualityOption(id = "auto", label = "Auto (Adaptive)", isAuto = true)
        assertEquals(-1, quality.groupIndex)
        assertEquals(-1, quality.trackIndex)
        assertNull(quality.linkedServerId)
        assertFalse(quality.isServerSwitch)

        val subtitle = SubtitleOption(id = "off", label = "Off")
        assertNull(subtitle.language)
        assertNull(subtitle.url)
        assertTrue(subtitle.headers.isEmpty())

        val audio = AudioTrackOption()
        assertEquals("en", audio.isoCode)
        assertEquals("Default", audio.displayName)
        assertEquals("hi", AudioTrackOption(language = "hi").isoCode)
        assertEquals("Hindi", AudioTrackOption(label = "Hindi", language = "hi").displayName)
    }

    @Test
    fun progressAndFormatInfoDefaultsPinned() {
        assertEquals(PlaybackProgressState(0L, 0L, 0L), PlaybackProgressState())
        assertFalse(MediaFormatInfo().hasAnyBadge)
        assertFalse(MediaFormatInfo(resolutionBadge = " ").hasAnyBadge)
        assertTrue(MediaFormatInfo(resolutionBadge = "4K").hasAnyBadge)
        assertTrue(MediaFormatInfo(audioBadge = "DOLBY ATMOS").hasAnyBadge)
    }
}
