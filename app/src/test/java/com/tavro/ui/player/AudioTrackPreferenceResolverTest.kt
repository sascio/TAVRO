package com.tavro.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Actual track-selection decisions for Preferred Audio Language — validates
 * the pure resolver the player applies when tracks are detected (playback
 * start, source change, episode change, player recreation all re-run it).
 *
 * Documented fallback: no preference → keep current; preference with no
 * matching track → keep current (never a random language); manual session
 * picks are applied by the caller before the resolver runs.
 */
class AudioTrackPreferenceResolverTest {

    private fun track(
        id: String,
        language: String?,
        isAuto: Boolean = false,
    ) = AudioTrackOption(
        id = id,
        label = language ?: "Default",
        language = language,
        isoCode = language ?: "en",
        isAuto = isAuto,
    )

    @Test
    fun malayalamPreference_selectsMalayalamTrackFromIso6392Metadata() {
        val detected = listOf(
            track("a1", "en"),
            track("a2", "mal"), // ISO 639-2/T as Media3 often reports
            track("a3", "ta"),
        )
        val chosen = AudioTrackPreferenceResolver.resolve("ml", detected)
        assertEquals("a2", chosen?.id)
    }

    @Test
    fun malayalamPreference_selectsRegionalVariantTrack() {
        val detected = listOf(
            track("a1", "en"),
            track("a2", "mal-IN"),
        )
        assertEquals("a2", AudioTrackPreferenceResolver.resolve("ml", detected)?.id)
        assertEquals("a2", AudioTrackPreferenceResolver.resolve("ml-IN", detected)?.id)
    }

    @Test
    fun noPreference_keepsCurrentSelection() {
        val detected = listOf(track("a1", "en"), track("a2", "ml"))
        assertNull(AudioTrackPreferenceResolver.resolve("", detected))
        assertNull(AudioTrackPreferenceResolver.resolve(null, detected))
    }

    @Test
    fun preferenceWithoutMatchingTrack_neverPicksRandomLanguage() {
        val detected = listOf(track("a1", "en"), track("a2", "ta"))
        // Malayalam unavailable → documented fallback = keep current, NOT the
        // first/random track.
        assertNull(AudioTrackPreferenceResolver.resolve("ml", detected))
    }

    @Test
    fun autoTracksAreNeverAutoSelected() {
        val detected = listOf(track("auto", "en", isAuto = true), track("m", "ml", isAuto = true))
        assertNull(AudioTrackPreferenceResolver.resolve("ml", detected))
    }

    @Test
    fun tamilAndEnglishPreferencesKeepWorking() {
        val detected = listOf(track("a1", "eng"), track("a2", "tam"), track("a3", "mal"))
        assertEquals("a2", AudioTrackPreferenceResolver.resolve("ta", detected)?.id)
        assertEquals("a1", AudioTrackPreferenceResolver.resolve("en", detected)?.id)
        assertEquals("a3", AudioTrackPreferenceResolver.resolve("ml", detected)?.id)
    }

    @Test
    fun exactMatchBeatsPrimarySubtagMatch() {
        val detected = listOf(track("a1", "mal"), track("a2", "ml-IN"))
        // "ml-IN" is an exact match for the "ml-IN" preference.
        assertEquals("a2", AudioTrackPreferenceResolver.resolve("ml-IN", detected)?.id)
    }
}
