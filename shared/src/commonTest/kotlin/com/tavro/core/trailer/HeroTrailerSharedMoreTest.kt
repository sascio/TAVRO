package com.tavro.core.trailer

import com.tavro.core.model.MediaTrailer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Hero selector cases the first spike file missed (fallback URL handling,
 * de-duplication, type tiers, key-vs-url precedence) plus the audio state
 * singleton, which had no tests on Android either. Every audio test
 * restores the muted default so test order cannot leak state.
 */
class HeroTrailerSharedMoreTest {

    private fun trailer(id: String, type: String?) = MediaTrailer(
        id = id,
        url = "https://www.youtube.com/watch?v=$id",
        title = id,
        type = type,
        youtubeKey = id,
    )

    @Test
    fun fallbackUrlIdIsAppendedOnceAtTheEnd() {
        val trailers = listOf(trailer(id = "official123", type = "Trailer"))
        assertEquals(
            listOf("official123", "fallback123"),
            orderedHeroTrailerIds(trailers, "https://youtu.be/fallback123"),
        )
        // Already present: not duplicated.
        assertEquals(
            listOf("official123"),
            orderedHeroTrailerIds(trailers, "https://youtu.be/official123"),
        )
        // Unusable fallback is ignored, not fatal.
        assertEquals(
            listOf("official123"),
            orderedHeroTrailerIds(trailers, "https://example.com/not-youtube"),
        )
        assertEquals(listOf("fallback123"), orderedHeroTrailerIds(emptyList(), "fallback123"))
    }

    @Test
    fun embedAndShortsUrlsArePlayableCandidates() {
        val trailers = listOf(
            MediaTrailer(
                id = "embed",
                url = "https://www.youtube.com/embed/embed123456",
                title = "embed",
                type = "Trailer",
            ),
            MediaTrailer(
                id = "shorts",
                url = "https://www.youtube.com/shorts/shorts12345",
                title = "shorts",
                type = "Teaser",
            ),
        )
        assertEquals(listOf("embed123456", "shorts12345"), orderedHeroTrailerIds(trailers))
    }

    @Test
    fun duplicateVideoIdsKeepFirstOccurrenceOnly() {
        // Same video listed as teaser first and trailer second: the first
        // occurrence is the one kept, so it ranks at teaser tier.
        val trailers = listOf(
            trailer(id = "samevideo12", type = "Teaser"),
            trailer(id = "samevideo12", type = "Trailer"),
            trailer(id = "othervideo1", type = "Trailer"),
        )
        assertEquals(listOf("othervideo1", "samevideo12"), orderedHeroTrailerIds(trailers))
        assertEquals(2, orderedHeroTrailers(trailers).size)
    }

    @Test
    fun typeTiersAreCaseInsensitiveAndUntypedBeatsClip() {
        val trailers = listOf(
            trailer(id = "clip1234567", type = "Clip"),
            trailer(id = "untyped1234", type = null),
            trailer(id = "blank123456", type = "  "),
            trailer(id = "teaser12345", type = "TEASER"),
            trailer(id = "trailer1234", type = "trailer"),
        )
        assertEquals(
            listOf("trailer1234", "teaser12345", "untyped1234", "blank123456", "clip1234567"),
            orderedHeroTrailerIds(trailers),
        )
    }

    @Test
    fun youtubeKeyWinsOverUrlAndInvalidKeyFallsBackToUrl() {
        val keyWins = MediaTrailer(
            id = "a",
            url = "https://www.youtube.com/watch?v=urlvideo123",
            title = "a",
            type = "Trailer",
            youtubeKey = "keyvideo123",
        )
        assertEquals("keyvideo123", keyWins.youtubeVideoId())
        val keyBroken = keyWins.copy(youtubeKey = "not-a-real-key!!")
        assertEquals("urlvideo123", keyBroken.youtubeVideoId())
        val keyOnly = MediaTrailer(
            id = "b",
            url = "",
            title = "b",
            type = "Trailer",
            youtubeKey = "keyvideo123",
        )
        assertEquals("keyvideo123", keyOnly.youtubeVideoId())
    }

    @Test
    fun audioStateDefaultsMutedAndSurfacesAreIndependent() {
        // Pristine default: hero trailers never autoplay with sound.
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)

        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Home)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
        // Toggling home must not unmute details, and vice versa.
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)

        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Details, muted = false)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)

        // Restore defaults for any test that runs after this one.
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, muted = true)
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Details, muted = true)
    }

    @Test
    fun audioToggleTwiceReturnsToMuted() {
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, muted = true)
        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Home)
        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Home)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
    }
}
