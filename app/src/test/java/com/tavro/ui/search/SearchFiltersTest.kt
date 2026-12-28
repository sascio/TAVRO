package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFiltersTest {

    private fun item(
        id: String,
        type: MediaType,
        year: Int? = 2026,
        genres: List<String> = emptyList()
    ) = MediaItem(
        id = id,
        title = "Title $id",
        url = "",
        posterUrl = null,
        type = type,
        year = year,
        genres = genres
    )

    private val mixed = listOf(
        item("movie1", MediaType.MOVIE, genres = listOf("Action")),
        item("series1", MediaType.TV_SERIES, genres = listOf("Drama")),
        item("anime1", MediaType.ANIME, genres = listOf("Animation")),
        item("live1", MediaType.LIVE_TV, year = null)
    )

    @Test
    fun categoryFilterShowsOnlyThatCategory() {
        assertEquals(
            listOf("series1"),
            applySearchFilters(mixed, MediaType.TV_SERIES, null, null).map { it.id }
        )
        assertEquals(
            listOf("anime1"),
            applySearchFilters(mixed, MediaType.ANIME, null, null).map { it.id }
        )
        assertEquals(
            listOf("live1"),
            applySearchFilters(mixed, MediaType.LIVE_TV, null, null).map { it.id }
        )
        assertEquals(
            listOf("movie1"),
            applySearchFilters(mixed, MediaType.MOVIE, null, null).map { it.id }
        )
        assertEquals(4, applySearchFilters(mixed, null, null, null).size)
    }

    @Test
    fun genreAndYearCombineWithCategory() {
        val items = listOf(
            item("a", MediaType.TV_SERIES, year = 2025, genres = listOf("Action & Adventure")),
            item("b", MediaType.TV_SERIES, year = 2024, genres = listOf("Action & Adventure")),
            item("c", MediaType.TV_SERIES, year = 2025, genres = listOf("Comedy")),
            item("d", MediaType.MOVIE, year = 2025, genres = listOf("Action"))
        )
        assertEquals(
            listOf("a"),
            applySearchFilters(items, MediaType.TV_SERIES, "Action", "2025").map { it.id }
        )
        assertEquals(
            listOf("b"),
            applySearchFilters(items, MediaType.TV_SERIES, "Action", "2020s").map { it.id }
                .filter { it == "b" }
        )
    }

    @Test
    fun yearDecadesAndClassic() {
        assertTrue(matchesSearchYear(2015, "2010s"))
        assertTrue(matchesSearchYear(2005, "2000s"))
        assertTrue(matchesSearchYear(1995, "1990s"))
        assertTrue(matchesSearchYear(1980, "Classic"))
        assertTrue(!matchesSearchYear(null, "2026"))
        assertTrue(matchesSearchYear(2026, "2026"))
    }

    @Test
    fun animationGenreMatchesAnimeType() {
        assertTrue(matchesSearchGenre(item("x", MediaType.ANIME), "Animation"))
        // Missing genre metadata is not treated as a mismatch.
        assertTrue(matchesSearchGenre(item("y", MediaType.MOVIE), "Horror"))
        assertTrue(
            !matchesSearchGenre(
                item("z", MediaType.MOVIE, genres = listOf("Comedy")),
                "Horror"
            )
        )
    }
}
