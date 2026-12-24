// Ported from StreamBridge (sascio/MyBridge, GPL-3.0) trailer playback system.
// Adapted to TAVRO's arena-branch MediaTrailer model; see TRAILER_PORT.md.
package com.tavro.core.trailer

import com.tavro.core.model.MediaTrailer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeroTrailerSelectorTest {

    @Test
    fun `selects true YouTube trailer before teaser`() {
        val trailers = listOf(
            trailer(id = "teaser12345", type = "Teaser"),
            trailer(id = "official123", type = "Trailer"),
        )

        assertEquals("official123", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun `keeps source order within the same tier`() {
        val trailers = listOf(
            trailer(id = "first123456", type = "Trailer"),
            trailer(id = "second12345", type = "Trailer"),
        )

        assertEquals("first123456", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun `falls back to teaser when no trailer exists`() {
        val trailers = listOf(
            trailer(id = "clip1234567", type = "Clip"),
            trailer(id = "teaser12345", type = "Teaser"),
        )

        assertEquals("teaser12345", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun `filters out non YouTube trailers`() {
        val trailers = listOf(
            MediaTrailer(id = "vimeo", url = "https://vimeo.com/123", title = "vimeo", type = "Trailer"),
            trailer(id = "youtube1234", type = "Teaser"),
        )

        assertEquals("youtube1234", selectHeroTrailer(trailers)?.id)
    }

    @Test
    fun `returns null for empty or unsupported trailer lists`() {
        assertNull(selectHeroTrailer(emptyList()))
        assertNull(
            selectHeroTrailer(
                listOf(MediaTrailer(id = "direct", url = "https://cdn.example.com/t.mp4", title = "direct")),
            ),
        )
    }

    @Test
    fun `ordered ids keep every candidate for fallback, trailer tier first`() {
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
    fun `malformed youtube key does not block other trailers`() {
        val trailers = listOf(
            MediaTrailer(
                id = "broken",
                url = "https://example.com/not-youtube",
                title = "broken",
                type = "Trailer",
                youtubeKey = "not-a-real-key",
            ),
            trailer(id = "official123", type = "Teaser"),
        )

        assertEquals(listOf("official123"), orderedHeroTrailerIds(trailers))
    }

    @Test
    fun `embed and shorts urls are playable candidates`() {
        val trailers = listOf(
            MediaTrailer(
                id = "embed",
                url = "https://www.youtube.com/embed/embed123456",
                title = "embed",
                type = "Trailer",
            ),
        )

        assertEquals(listOf("embed123456"), orderedHeroTrailerIds(trailers))
    }

    @Test
    fun `fallback url id is appended once at the end`() {
        val trailers = listOf(trailer(id = "official123", type = "Trailer"))

        assertEquals(
            listOf("official123", "fallback123"),
            orderedHeroTrailerIds(trailers, "https://youtu.be/fallback123"),
        )
        assertEquals(
            listOf("official123"),
            orderedHeroTrailerIds(trailers, "https://youtu.be/official123"),
        )
    }

    private fun trailer(
        id: String,
        type: String = "Trailer",
    ): MediaTrailer =
        MediaTrailer(
            id = id,
            url = "https://www.youtube.com/watch?v=$id",
            title = id,
            type = type,
            youtubeKey = id,
        )
}
