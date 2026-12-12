package com.tavro.core.util

import com.tavro.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for `/search/multi` media classification: TV-shaped anime
 * (animation genre + Japanese) becomes ANIME so search results, filters, and
 * matching agree with the Home anime catalogs — without ever retyping anime
 * movies (movie endpoint) or Western animation.
 */
class SearchMediaTypeClassificationTest {

    @Test
    fun tvAnimeWithJapaneseOriginIsTypedAnime() {
        assertEquals(
            MediaType.ANIME,
            TmdbBridge.classifySearchMediaType(
                mediaTypeStr = "tv",
                hasTvShape = true,
                genreIds = listOf(16, 18),
                originalLanguage = "ja",
            ),
        )
        // media_type may be absent but shape keys present
        assertEquals(
            MediaType.ANIME,
            TmdbBridge.classifySearchMediaType(
                mediaTypeStr = null,
                hasTvShape = true,
                genreIds = listOf(16, 35),
                originalLanguage = "JA",
            ),
        )
    }

    @Test
    fun westernAnimationTvStaysTvSeries() {
        assertEquals(
            MediaType.TV_SERIES,
            TmdbBridge.classifySearchMediaType(
                mediaTypeStr = "tv",
                hasTvShape = true,
                genreIds = listOf(16, 35),
                originalLanguage = "en",
            ),
        )
    }

    @Test
    fun animeMoviesStayMoviesForMovieEndpointResolution() {
        assertEquals(
            MediaType.MOVIE,
            TmdbBridge.classifySearchMediaType(
                mediaTypeStr = "movie",
                hasTvShape = false,
                genreIds = listOf(16, 14),
                originalLanguage = "ja",
            ),
        )
    }

    @Test
    fun plainTvAndMoviesKeepTheirTypes() {
        assertEquals(
            MediaType.TV_SERIES,
            TmdbBridge.classifySearchMediaType("tv", true, listOf(18), "en"),
        )
        assertEquals(
            MediaType.MOVIE,
            TmdbBridge.classifySearchMediaType("movie", false, listOf(28), "en"),
        )
        assertEquals(
            MediaType.MOVIE,
            TmdbBridge.classifySearchMediaType(null, false, emptyList(), null),
        )
    }

    @Test
    fun japaneseLiveActionTvIsNotAnime() {
        // Japanese drama without animation genre must not be retyped
        assertEquals(
            MediaType.TV_SERIES,
            TmdbBridge.classifySearchMediaType("tv", true, listOf(18), "ja"),
        )
    }
}
