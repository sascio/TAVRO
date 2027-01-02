package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Expert DR round30: pure seams of SearchScreenAssembly only (pane
 * derivation, filter-label mapping, filter->rank->group pipeline,
 * discovery filtering). No composition, no caller state.
 */
class SearchScreenAssemblyTest {

    private fun item(
        id: String,
        title: String = "Title $id",
        type: MediaType = MediaType.MOVIE,
        year: Int? = 2026,
        genres: List<String> = emptyList(),
    ) = MediaItem(
        id = id,
        title = title,
        url = "",
        posterUrl = null,
        type = type,
        year = year,
        genres = genres,
    )

    @Test
    fun paneDerivationCoversEveryState() {
        // Error wins over everything.
        assertEquals(
            SearchPane.ERROR,
            searchPaneFor("dune", isLoading = true, hasError = true, 3, 3),
        )
        // Blank query: discovery, unless loading with nothing to show.
        assertEquals(SearchPane.DISCOVERY, searchPaneFor("", false, false, 0, 0))
        assertEquals(SearchPane.DISCOVERY, searchPaneFor("  ", true, false, 0, 2))
        assertEquals(SearchPane.LOADING, searchPaneFor("", true, false, 0, 0))
        // Non-blank: loading only before first rows; stale rows stay.
        assertEquals(SearchPane.LOADING, searchPaneFor("dune", true, false, 0, 0))
        assertEquals(SearchPane.RESULTS, searchPaneFor("dune", true, false, 2, 0))
        assertEquals(SearchPane.RESULTS, searchPaneFor("dune", false, false, 2, 0))
        assertEquals(SearchPane.EMPTY, searchPaneFor("dune", false, false, 0, 5))
    }

    @Test
    fun typeFilterLabelInvertsSectionTitlesOnly() {
        assertEquals(MediaType.MOVIE, searchTypeForFilterLabel("Movies"))
        assertEquals(MediaType.TV_SERIES, searchTypeForFilterLabel("Series"))
        assertEquals(MediaType.ANIME, searchTypeForFilterLabel("Anime"))
        assertEquals(MediaType.LIVE_TV, searchTypeForFilterLabel("Live TV"))
        assertNull(searchTypeForFilterLabel(null))
        assertNull(searchTypeForFilterLabel("All types"))
        assertNull(searchTypeForFilterLabel("All"))
        assertNull(searchTypeForFilterLabel("Documentaries"))
    }

    @Test
    fun pipelineFiltersBeforeRankingHero() {
        val items = listOf(
            item("movie", title = "Dune", type = MediaType.MOVIE),
            item("series", title = "Dune: Prophecy", type = MediaType.TV_SERIES),
            item("anime", title = "Dune Anime", type = MediaType.ANIME),
        )
        val rows = buildSearchScreenRows(
            items, "dune", null,
            SearchFilterSelection(typeLabel = "Series"),
        )
        val entries = rows.filter { !it.isHeader }
        assertEquals(listOf("series"), entries.map { it.item!!.id })
        assertEquals(0, entries.single().entryIndex)
        // Single-type after filtering: no section header.
        assertTrue(rows.none { it.isHeader })
    }

    @Test
    fun pipelineGroupsRankedMixedResults() {
        val items = listOf(
            item("other", title = "Dune Buggy", type = MediaType.TV_SERIES),
            item("exact", title = "Dune", type = MediaType.MOVIE),
        )
        val rows = buildSearchScreenRows(
            items, "dune", null, SearchFilterSelection(),
        )
        val entries = rows.filter { !it.isHeader }
        assertEquals("exact", entries.first().item!!.id)
        assertEquals(0, entries.first().entryIndex)
        assertEquals(2, entries.size)
        assertTrue(rows.any { it.isHeader && it.title == "Movies" })
        assertTrue(rows.any { it.isHeader && it.title == "Series" })
    }

    @Test
    fun discoveryFiltersWithoutReRanking() {
        val trending = listOf(
            item("a", type = MediaType.MOVIE, genres = listOf("Action")),
            item("b", type = MediaType.TV_SERIES, genres = listOf("Drama")),
            item("c", type = MediaType.MOVIE, genres = listOf("Comedy")),
        )
        // Caller trending order preserved within the filtered subset.
        assertEquals(
            listOf("a", "c"),
            searchDiscoveryItems(
                trending, SearchFilterSelection(typeLabel = "Movies"),
            ).map { it.id },
        )
        assertEquals(
            listOf("a", "b", "c"),
            searchDiscoveryItems(
                trending,
                SearchFilterSelection(
                    typeLabel = "All types",
                    genre = "All genres",
                    year = "Any year",
                ),
            ).map { it.id },
        )
    }
}
