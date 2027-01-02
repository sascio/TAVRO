package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.ui.util.UserError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pins the shipped SearchViewModel pure branches; compile UNVERIFIED. */
class SearchViewModelDerivationTest {

    private fun item(
        id: String,
        title: String = "Title $id",
        type: MediaType = MediaType.MOVIE,
        year: Int? = 2026,
        rating: String? = null,
        altTitles: List<String> = emptyList(),
    ) = MediaItem(
        id = id,
        title = title,
        url = "",
        posterUrl = null,
        type = type,
        year = year,
        rating = rating,
        altTitles = altTitles,
    )

    @Test
    fun filterSentinelsAreExactMatchOnly() {
        assertNull(normalizeSearchGenreFilter("All genres"))
        assertNull(normalizeSearchGenreFilter("All"))
        assertEquals(" all ", normalizeSearchGenreFilter(" all "))
        assertEquals("Drama", normalizeSearchGenreFilter("Drama"))
        assertNull(normalizeSearchYearFilter("Any year"))
        assertNull(normalizeSearchYearFilter("All"))
        assertEquals("2024", normalizeSearchYearFilter("2024"))
        assertNull(normalizeSearchGenreFilter(null))
    }

    @Test
    fun browseFilterAndKey() {
        assertFalse(hasActiveBrowseFilter(null, null, null))
        assertFalse(hasActiveBrowseFilter(null, "  ", ""))
        assertTrue(hasActiveBrowseFilter(MediaType.ANIME, null, null))
        assertTrue(hasActiveBrowseFilter(null, "Drama", null))
        assertEquals("ANIME|Drama|null", searchBrowseKey(MediaType.ANIME, "Drama", null))
        assertEquals("null|null|null", searchBrowseKey(null, null, null))
        assertTrue(isCurrentSearchBrowseKey("MOVIE|null|2024", MediaType.MOVIE, null, "2024"))
        assertFalse(isCurrentSearchBrowseKey("MOVIE|null|2024", MediaType.ANIME, null, "2024"))
        assertTrue(shouldRefreshLocalMatchesOnFilterChange("dune", isResultsActive = false))
        assertFalse(shouldRefreshLocalMatchesOnFilterChange("dune", isResultsActive = true))
        assertFalse(shouldRefreshLocalMatchesOnFilterChange(" ", isResultsActive = false))
    }

    @Test
    fun availableProvidersDropBlankPlaceholderAndDisabled() {
        assertEquals(
            listOf("Alpha", "Beta"),
            deriveAvailableProviders(
                pluginNames = listOf("Alpha", "", "  ", "No Provider", "beta-off", "Beta"),
                disabledNames = listOf("BETA-OFF"),
            ),
        )
        // Duplicate names survive, as shipped.
        assertEquals(
            listOf("Alpha", "Alpha"),
            deriveAvailableProviders(listOf("Alpha", "Alpha"), emptyList()),
        )
    }

    @Test
    fun recentThresholdAndSubmitDecisions() {
        assertNull(recentSearchToRecord(" a "))
        assertEquals("ab", recentSearchToRecord(" ab "))
        assertEquals(
            SearchSubmitDecision.ClearQueryAndBack,
            decideSearchSubmit("   "),
        )
        // 1-char submits but records no recent.
        assertEquals(
            SearchSubmitDecision.Launch("a", null),
            decideSearchSubmit(" a "),
        )
        assertEquals(
            SearchSubmitDecision.Launch("dune", "dune"),
            decideSearchSubmit(" dune "),
        )
        assertEquals(SearchRetryDecision.Resubmit("dune"), decideSearchRetry(" dune "))
        assertEquals(SearchRetryDecision.LoadTrending, decideSearchRetry(" "))
    }

    @Test
    fun queryChangeMatrix() {
        assertEquals(
            SearchQueryChangeDecision.Blank(showEmptyResults = true),
            decideSearchQueryChange("", isResultsActive = true),
        )
        assertEquals(
            SearchQueryChangeDecision.Blank(showEmptyResults = false),
            decideSearchQueryChange("  ", isResultsActive = false),
        )
        assertEquals(
            SearchQueryChangeDecision.RefreshLocal("dune"),
            decideSearchQueryChange(" dune ", isResultsActive = false),
        )
        assertEquals(
            SearchQueryChangeDecision.ClearLocalOnly,
            decideSearchQueryChange("d", isResultsActive = false),
        )
        assertEquals(
            SearchQueryChangeDecision.ClearLocalOnly,
            decideSearchQueryChange("dune", isResultsActive = true),
        )
    }

    @Test
    fun localMatchesMergeOrderDedupeFilterAndCap() {
        val catalog = listOf(item("1", title = "Dune"))
        val browse = listOf(
            item("1", title = "Dune"), // dup (type,id): catalog wins
            item("2", title = "Dune Part Two", type = MediaType.TV_SERIES),
            item("3", title = "Other"),
        )
        val trending = listOf(item("4", title = "Dune Messiah"))
        val all = deriveLocalMatches(catalog, browse, trending, "dune", null, null, null)
        assertEquals(setOf("1", "2", "4"), all.map { it.id }.toSet())
        // Filter guard drops the series hit.
        val movies = deriveLocalMatches(
            catalog, browse, trending, "dune", MediaType.MOVIE, null, null,
        )
        assertEquals(setOf("1", "4"), movies.map { it.id }.toSet())
        // Cap honoured.
        val many = (1..12).map { item("$it", title = "Dune $it") }
        assertEquals(
            8,
            deriveLocalMatches(many, emptyList(), emptyList(), "dune", null, null, null).size,
        )
    }

    @Test
    fun trendingDecisions() {
        val cached = listOf(item("1"))
        assertEquals(
            SearchTrendingDecision.Skip,
            decideSearchTrendingLoad("dune", isResultsActive = true, cached),
        )
        assertEquals(
            SearchTrendingDecision.ShowCached(cached),
            decideSearchTrendingLoad("dune", isResultsActive = false, cached),
        )
        assertEquals(
            SearchTrendingDecision.Fetch,
            decideSearchTrendingLoad("", isResultsActive = false, emptyList()),
        )
        assertTrue(shouldApplyTrendingResult("", isResultsActive = true))
        assertTrue(shouldApplyTrendingResult("dune", isResultsActive = false))
        assertFalse(shouldApplyTrendingResult("dune", isResultsActive = true))
        assertEquals(
            SearchUiState.Trending(cached, isLoading = false),
            deriveTrendingFailureState(cached, UserError.Offline),
        )
        assertEquals(
            SearchUiState.Error(UserError.Offline, ""),
            deriveTrendingFailureState(emptyList(), UserError.Offline),
        )
        assertEquals(
            SearchUiState.Trending(emptyList(), isLoading = true),
            initialSearchUiState,
        )
    }

    @Test
    fun globalSnapshotMapping() {
        val hit = item("1")
        // Items win even while refining / tmdbFailed; expand gated off.
        val refining = deriveGlobalSearchSnapshot(
            "dune",
            SearchProgressSnapshot(
                items = listOf(hit), isRefining = true,
                tmdbFailed = true, correctedQuery = "Dune",
            ),
        )
        assertEquals(SearchUiState.Results("dune", listOf(hit)), refining.uiState)
        assertFalse(refining.canExpandSearch)
        assertEquals("Dune", refining.correctedQuery)
        // Finished primary pass offers expand unless deep already used.
        assertTrue(
            deriveGlobalSearchSnapshot(
                "dune",
                SearchProgressSnapshot(listOf(hit), isRefining = false),
            ).canExpandSearch,
        )
        assertFalse(
            deriveGlobalSearchSnapshot(
                "dune",
                SearchProgressSnapshot(
                    listOf(hit), isRefining = false, usedDeepCatalog = true,
                ),
            ).canExpandSearch,
        )
        // Failed canonical leg, no filler: retryable error, not Empty.
        assertEquals(
            SearchUiState.Error(UserError.SourceUnavailable, ""),
            deriveGlobalSearchSnapshot(
                "dune",
                SearchProgressSnapshot(emptyList(), isRefining = false, tmdbFailed = true),
            ).uiState,
        )
        // Still refining with nothing: keep current state.
        assertNull(
            deriveGlobalSearchSnapshot(
                "dune",
                SearchProgressSnapshot(emptyList(), isRefining = true, tmdbFailed = true),
            ).uiState,
        )
        assertEquals(
            SearchUiState.Empty("dune"),
            deriveGlobalSearchSnapshot(
                "dune",
                SearchProgressSnapshot(emptyList(), isRefining = false),
            ).uiState,
        )
    }

    @Test
    fun reuseAndStartState() {
        val results = SearchUiState.Results("dune", listOf(item("1")))
        assertTrue(shouldReuseCompletedSearchResults(results, "dune"))
        assertFalse(shouldReuseCompletedSearchResults(results, "other"))
        assertFalse(
            shouldReuseCompletedSearchResults(
                SearchUiState.Results("dune", emptyList()), "dune",
            ),
        )
        assertFalse(shouldReuseCompletedSearchResults(SearchUiState.Empty("dune"), "dune"))
        assertNull(deriveGlobalSearchStartState(results))
        assertEquals(
            SearchUiState.Searching,
            deriveGlobalSearchStartState(SearchUiState.Empty("dune")),
        )
    }

    @Test
    fun deepExpandDerivation() {
        assertEquals("Dune", deriveExpandSearchQuery(" Dune ", "dun", "du"))
        assertEquals("dun", deriveExpandSearchQuery("  ", "dun", "du"))
        assertEquals("du", deriveExpandSearchQuery(null, "", " du "))
        assertTrue(canExpandSearchDeeper("dune", canExpandSearch = true))
        assertFalse(canExpandSearchDeeper("", canExpandSearch = true))
        assertFalse(canExpandSearchDeeper("dune", canExpandSearch = false))

        val existing = SearchUiState.Results("dun", listOf(item("1")))
        // Empty finished deep pass never blanks existing Results.
        val kept = deriveDeepSearchSnapshot(
            activeQuery = "Dune", submittedQuery = "dun",
            currentState = existing,
            snapshot = SearchProgressSnapshot(emptyList(), isRefining = false),
        )
        assertNull(kept.uiState)
        assertFalse(kept.canExpandSearch)
        assertFalse(kept.updateCorrectedQuery)
        // Without Results it becomes Empty under the submitted query.
        assertEquals(
            SearchUiState.Empty("dun"),
            deriveDeepSearchSnapshot(
                "Dune", "dun", SearchUiState.Searching,
                SearchProgressSnapshot(emptyList(), isRefining = false),
            ).uiState,
        )
        // Deep hits also display under the submitted query.
        assertEquals(
            SearchUiState.Results("dun", listOf(item("2"))),
            deriveDeepSearchSnapshot(
                "Dune", "dun", existing,
                SearchProgressSnapshot(listOf(item("2")), isRefining = true),
            ).uiState,
        )
    }

    @Test
    fun resetTransitionsDifferAsShipped() {
        val backBlank = deriveBackToSearchTransition("")
        assertEquals(SearchResetFollowUp.LOAD_TRENDING, backBlank.followUp)
        assertTrue(backBlank.alsoRefreshBrowse)
        assertNull(backBlank.currentQuery)
        assertEquals(false, backBlank.isResultsActive)
        assertEquals(
            SearchResetFollowUp.NONE,
            deriveBackToSearchTransition("dune").followUp,
        )
        assertEquals("", clearQueryAndBackTransition.currentQuery)
        assertEquals("", clearQueryAndBackTransition.submittedQuery)
        assertEquals(false, clearQueryAndBackTransition.isResultsActive)
        val clearActive = deriveClearQueryTransition(isResultsActive = true)
        assertEquals(SearchResetFollowUp.SHOW_EMPTY_RESULTS, clearActive.followUp)
        assertNull(clearActive.isResultsActive) // pane stays active
        assertEquals(
            SearchResetFollowUp.LOAD_TRENDING,
            deriveClearQueryTransition(isResultsActive = false).followUp,
        )
    }

    @Test
    fun sortComparatorsVerbatim() {
        val items = listOf(
            item("a", title = "banana", year = 2020, rating = "7.5"),
            item("b", title = "Apple", year = null, rating = "bad"),
            item("c", title = "cherry", year = 2024, rating = "9.0"),
        )
        assertEquals(
            listOf("c", "a", "b"),
            sortSearchResults(items, SearchSortOption.RATING, "", null).map { it.id },
        )
        assertEquals(
            listOf("c", "a", "b"),
            sortSearchResults(items, SearchSortOption.NEWEST, "", null).map { it.id },
        )
        assertEquals(
            listOf("b", "a", "c"),
            sortSearchResults(items, SearchSortOption.A_TO_Z, "", null).map { it.id },
        )
        assertEquals(
            listOf("BEST_MATCH", "RATING", "NEWEST", "A_TO_Z"),
            SearchSortOption.entries.map { it.name },
        )
    }
}
