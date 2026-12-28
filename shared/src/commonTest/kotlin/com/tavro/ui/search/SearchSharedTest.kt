package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Common-code version of the Android search filter/ranking/group cases.
 */
class SearchSharedTest {

    private fun item(
        id: String,
        title: String = "Title $id",
        type: MediaType,
        year: Int? = 2026,
        genres: List<String> = emptyList(),
        rating: String? = null,
        posterUrl: String? = null,
    ) = MediaItem(
        id = id,
        title = title,
        url = "",
        posterUrl = posterUrl,
        type = type,
        year = year,
        rating = rating,
        genres = genres,
    )

    private val mixed = listOf(
        item("movie1", type = MediaType.MOVIE, genres = listOf("Action")),
        item("series1", type = MediaType.TV_SERIES, genres = listOf("Drama")),
        item("anime1", type = MediaType.ANIME, genres = listOf("Animation")),
        item("live1", type = MediaType.LIVE_TV, year = null),
    )

    @Test
    fun categoryFilterShowsOnlyThatCategory() {
        assertEquals(
            listOf("series1"),
            applySearchFilters(mixed, MediaType.TV_SERIES, null, null).map { it.id },
        )
        assertEquals(
            listOf("anime1"),
            applySearchFilters(mixed, MediaType.ANIME, null, null).map { it.id },
        )
        assertEquals(
            listOf("live1"),
            applySearchFilters(mixed, MediaType.LIVE_TV, null, null).map { it.id },
        )
        assertEquals(4, applySearchFilters(mixed, null, null, null).size)
    }

    @Test
    fun genreAndYearCombineWithCategory() {
        val items = listOf(
            item("a", type = MediaType.TV_SERIES, year = 2025, genres = listOf("Action & Adventure")),
            item("b", type = MediaType.TV_SERIES, year = 2024, genres = listOf("Action & Adventure")),
            item("c", type = MediaType.TV_SERIES, year = 2025, genres = listOf("Comedy")),
            item("d", type = MediaType.MOVIE, year = 2025, genres = listOf("Action")),
        )
        assertEquals(
            listOf("a"),
            applySearchFilters(items, MediaType.TV_SERIES, "Action", "2025").map { it.id },
        )
        assertEquals(
            listOf("a", "b"),
            applySearchFilters(items, MediaType.TV_SERIES, "Action", null).map { it.id },
        )
    }

    @Test
    fun rankingPutsExactMatchFirst() {
        val items = listOf(
            item("other", title = "Dune Buggy Adventures", type = MediaType.MOVIE, rating = "9.0", posterUrl = "p"),
            item("exact", title = "Dune", type = MediaType.MOVIE),
            item("sequel", title = "Dune: Part Two", type = MediaType.MOVIE, rating = "8.5", posterUrl = "p"),
        )
        val ranked = rankSearchResultsBestMatch(items, "dune")
        assertEquals("exact", ranked.first().id)
        assertEquals(3, ranked.size)
    }

    @Test
    fun groupingKeepsEveryItemOnceWithHeaders() {
        val rows = buildSearchResultRows(mixed)
        val entries = rows.filter { !it.isHeader }
        assertEquals(4, entries.size)
        assertEquals(mixed.map { it.id }.toSet(), entries.map { it.item!!.id }.toSet())
        assertEquals(0, entries.first().entryIndex)
        assertTrue(rows.any { it.isHeader && it.title == "Movies" })
        assertTrue(rows.any { it.isHeader && it.title == "Live TV" })
    }

    @Test
    fun singleTypeResultsHaveNoHeaders() {
        val rows = buildSearchResultRows(listOf(mixed[0]))
        assertEquals(1, rows.size)
        assertTrue(rows.none { it.isHeader })
    }
}
