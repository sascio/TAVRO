package com.tavro.ui.components

import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaTrailer
import com.tavro.core.model.MediaType
import com.tavro.core.trailer.TrailerPreviewSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

// Hero next batch (sascio, 2026-12-31). Compile UNVERIFIED.
// resolveArtworkTrailer is pure logic over landed models/policy/selector,
// so commonTest can drive it without a Compose harness. The composable
// wiring itself is not covered here.

class AutomaticTrailerPreviewTest {

    private fun detail(
        trailers: List<MediaTrailer> = emptyList(),
        trailerUrl: String? = null,
    ) = MediaDetail(
        id = "1",
        title = "Title",
        url = "https://example.com/title/1",
        posterUrl = null,
        backdropUrl = null,
        type = MediaType.MOVIE,
        year = null,
        synopsis = null,
        trailerUrl = trailerUrl,
        trailers = trailers,
    )

    private fun trailer(
        id: String,
        url: String,
        type: String? = "Trailer",
        youtubeKey: String? = null,
    ) = MediaTrailer(id = id, url = url, title = "Trailer $id", type = type, youtubeKey = youtubeKey)

    @Test
    fun youtubeTrailerIsPrimaryAndDirectUrlIsFallback() {
        val source = resolveArtworkTrailer(
            detail(
                trailers = listOf(
                    trailer("direct", "https://cdn.example.com/hero.mp4"),
                    trailer("yt", "https://www.youtube.com/watch?v=abcdefghijk"),
                )
            )
        )
        val youtube = assertIs<TrailerPreviewSource.YouTube>(source)
        assertEquals("abcdefghijk", youtube.videoId)
        assertEquals(listOf("https://cdn.example.com/hero.mp4"), youtube.fallbackDirectUrls)
    }

    @Test
    fun laterYoutubeCandidatesBecomeFallbackIds() {
        val source = resolveArtworkTrailer(
            detail(
                trailers = listOf(
                    trailer("teaser", "https://www.youtube.com/watch?v=teaser12345", type = "Teaser"),
                    trailer("main", "https://www.youtube.com/watch?v=abcdefghijk"),
                )
            )
        )
        val youtube = assertIs<TrailerPreviewSource.YouTube>(source)
        assertEquals("abcdefghijk", youtube.videoId)
        assertEquals(listOf("teaser12345"), youtube.fallbackVideoIds)
    }

    @Test
    fun directOnlyDetailResolvesDirectWithFallbacks() {
        val source = resolveArtworkTrailer(
            detail(
                trailers = listOf(
                    trailer("a", "https://cdn.example.com/a.mp4"),
                    trailer("b", "https://cdn.example.com/b.m3u8"),
                )
            )
        )
        val direct = assertIs<TrailerPreviewSource.Direct>(source)
        assertEquals("https://cdn.example.com/a.mp4", direct.url)
        assertEquals(listOf("https://cdn.example.com/b.m3u8"), direct.fallbackUrls)
    }

    @Test
    fun trailerUrlFallbackIsUsedWhenNoTrailersListed() {
        val source = resolveArtworkTrailer(
            detail(trailerUrl = "https://www.youtube.com/watch?v=abcdefghijk")
        )
        val youtube = assertIs<TrailerPreviewSource.YouTube>(source)
        assertEquals("abcdefghijk", youtube.videoId)
    }

    @Test
    fun noPlayableTrailerResolvesNull() {
        assertNull(resolveArtworkTrailer(detail()))
        assertNull(
            resolveArtworkTrailer(
                detail(trailers = listOf(trailer("x", "https://example.com/watch/1")))
            )
        )
    }
}
