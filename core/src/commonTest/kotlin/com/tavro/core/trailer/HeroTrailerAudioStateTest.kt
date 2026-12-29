package com.tavro.core.trailer

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeroTrailerAudioStateTest {

    @AfterTest
    fun resetState() {
        // Singleton state must not leak between tests.
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, true)
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Details, true)
    }

    @Test
    fun toggleFlipsOnlyThatSurface() {
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, true)
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Details, true)

        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Home)

        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
    }

    @Test
    fun applyStartMutedSetsValue() {
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Details, false)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Details, true)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
    }

    @Test
    fun trailerPlaybackSourceDefaultsAudioToNull() {
        val source = TrailerPlaybackSource(videoUrl = "https://example.com/v.mp4")
        assertEquals("https://example.com/v.mp4", source.videoUrl)
        assertEquals(null, source.audioUrl)
    }
}
