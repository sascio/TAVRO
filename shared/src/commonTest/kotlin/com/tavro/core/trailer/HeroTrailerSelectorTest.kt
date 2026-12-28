package com.tavro.core.trailer

import com.tavro.core.model.MediaTrailer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Common-code version of the Android HeroTrailerSelectorTest cases, so the
 * same selection behaviour is verified on iOS simulator and Android.
 */
class HeroTrailerSelectorTest {

    private fun trailer(id: String, type: String?) = MediaTrailer(
        id = id,
        url = "https://www.youtube.com/watch?v=$id",
        title = id,
        type = type,
        youtubeKey = id,
    )

    @Test
    fun selectsTrueTrailerBeforeTeaser() {
        val trailers = listOf(
            trailer(id = "teaser12345", type = "Teaser"),
            trailer(id = "official123", type = "Trailer"),
        )
        assertEquals("official123", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun keepsSourceOrderWithinSameTier() {
        val trailers = listOf(
            trailer(id = "first123456", type = "Trailer"),
            trailer(id = "second12345", type = "Trailer"),
        )
        assertEquals("first123456", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun fallsBackToTeaserWhenNoTrailer() {
        val trailers = listOf(
            trailer(id = "clip1234567", type = "Clip"),
            trailer(id = "teaser12345", type = "Teaser"),
        )
        assertEquals("teaser12345", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun filtersOutNonYouTubeTrailers() {
        val trailers = listOf(
            MediaTrailer(id = "vimeo", url = "https://vimeo.com/123", title = "vimeo", type = "Trailer"),
            trailer(id = "youtube1234", type = "Teaser"),
        )
        assertEquals("youtube1234", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun returnsNullForEmptyOrUnsupported() {
        assertNull(selectHeroTrailer(emptyList()))
        assertNull(
            selectHeroTrailer(
                listOf(MediaTrailer(id = "direct", url = "https://cdn.example.com/t.mp4", title = "direct")),
            ),
        )
    }

    @Test
    fun orderedIdsKeepEveryCandidateTrailerTierFirst() {
        val trailers = listOf(
            trailer(id = "teaser12345", type = "Teaser"),
            trailer(id = "official123", type = "Trailer"),
            trailer(id = "second12345", type = "Trailer"),
        )
        assertEquals(
            listOf("official123", "second12345", "teaser12345"),
            orderedHeroTrailerIds(trailers),
        )
    }

    @Test
    fun malformedYoutubeKeyDoesNotBlockOthers() {
        val trailers = listOf(
            MediaTrailer(
                id = "broken",
                url = "https://example.com/not-youtube",
                title = "broken",
                type = "Trailer",
                youtubeKey = "not-a-real-key!!",
            ),
            trailer(id = "youtube1234", type = "Teaser"),
        )
        assertEquals("youtube1234", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun youtubeIdParsesWatchShortsEmbedAndShortLinks() {
        assertEquals("dQw4w9WgXcQ", TrailerPreviewPolicy.youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", TrailerPreviewPolicy.youtubeId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", TrailerPreviewPolicy.youtubeId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", TrailerPreviewPolicy.youtubeId("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", TrailerPreviewPolicy.youtubeId("dQw4w9WgXcQ"))
    }

    @Test
    fun youtubeIdRejectsHttpUserInfoAndWrongPorts() {
        assertNull(TrailerPreviewPolicy.youtubeId("http://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(TrailerPreviewPolicy.youtubeId("https://user@www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(TrailerPreviewPolicy.youtubeId("https://www.youtube.com:8443/watch?v=dQw4w9WgXcQ"))
        assertEquals(
            "dQw4w9WgXcQ",
            TrailerPreviewPolicy.youtubeId("https://www.youtube.com:443/watch?v=dQw4w9WgXcQ"),
        )
    }

    @Test
    fun directMediaUrlAcceptsOnlyExplicitHttpsMedia() {
        assertEquals(
            "https://cdn.example.com/trailer.mp4",
            TrailerPreviewPolicy.directMediaUrl("https://cdn.example.com/trailer.mp4"),
        )
        assertNull(TrailerPreviewPolicy.directMediaUrl("http://cdn.example.com/trailer.mp4"))
        assertNull(TrailerPreviewPolicy.directMediaUrl("https://www.youtube.com/trailer.mp4"))
        assertNull(TrailerPreviewPolicy.directMediaUrl("https://localhost/trailer.mp4"))
        assertNull(TrailerPreviewPolicy.directMediaUrl("https://192.168.1.5/trailer.mp4"))
        assertNull(TrailerPreviewPolicy.directMediaUrl("https://cdn.example.com/page.html"))
    }
}
