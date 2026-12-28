package com.tavro.core.util

import com.tavro.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbSearchBrowseTest {

    @Test
    fun seriesBrowseUsesTvEndpointNotMovie() {
        val path = TmdbBridge.searchBrowseDiscoverPath(MediaType.TV_SERIES)
        assertTrue(path.startsWith("/discover/tv?"))
    }

    @Test
    fun animeBrowseIsJapaneseAnimationOnTvEndpoint() {
        val path = TmdbBridge.searchBrowseDiscoverPath(MediaType.ANIME, genre = "Action", year = "2025")
        assertTrue(path.startsWith("/discover/tv?"))
        assertTrue(path.contains("with_genres=16,10759"))
        assertTrue(path.contains("with_original_language=ja"))
        assertTrue(path.contains("first_air_date.gte=2025-01-01"))
    }

    @Test
    fun movieBrowseGenreAndDecade() {
        val path = TmdbBridge.searchBrowseDiscoverPath(MediaType.MOVIE, genre = "Horror", year = "2010s")
        assertTrue(path.startsWith("/discover/movie?"))
        assertTrue(path.contains("with_genres=27"))
        assertTrue(path.contains("primary_release_date.gte=2010-01-01"))
        assertTrue(path.contains("primary_release_date.lte=2019-12-31"))
    }

    @Test
    fun genreIdsDifferPerEndpoint() {
        assertEquals(28, TmdbBridge.searchBrowseGenreId("Action", isTv = false))
        assertEquals(10759, TmdbBridge.searchBrowseGenreId("Action", isTv = true))
        assertEquals(878, TmdbBridge.searchBrowseGenreId("Sci-Fi", isTv = false))
        assertEquals(10765, TmdbBridge.searchBrowseGenreId("Sci-Fi", isTv = true))
        assertEquals(null, TmdbBridge.searchBrowseGenreId("All genres", isTv = false))
    }
}
