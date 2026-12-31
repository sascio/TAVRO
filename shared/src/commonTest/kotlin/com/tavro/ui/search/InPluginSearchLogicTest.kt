package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// TAVRO expert GE round48 FZ#4 (sascio). Compile UNVERIFIED.
// Pure derivations only; composable wiring needs harness/device.
// Expected values are shipped InPluginSearchOverlay behaviour.

class InPluginSearchLogicTest {

    private fun item(
        id: String,
        posterUrl: String? = null,
        backdropUrl: String? = null,
        type: MediaType = MediaType.MOVIE
    ) = MediaItem(
        id = id,
        title = "Title $id",
        url = "https://example.com/$id",
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        type = type
    )

    @Test
    fun bodyPriorityMatchesShippedOrder() {
        // Loading wins over error/results; error wins over empty/prompt.
        assertEquals(
            PluginSearchBody.LOADING,
            pluginSearchBody(isLoading = true, hasError = true, query = "x", resultCount = 3)
        )
        assertEquals(
            PluginSearchBody.ERROR,
            pluginSearchBody(isLoading = false, hasError = true, query = "", resultCount = 0)
        )
        assertEquals(
            PluginSearchBody.EMPTY_RESULTS,
            pluginSearchBody(isLoading = false, hasError = false, query = "x", resultCount = 0)
        )
        assertEquals(
            PluginSearchBody.PROMPT,
            pluginSearchBody(isLoading = false, hasError = false, query = "", resultCount = 0)
        )
        assertEquals(
            PluginSearchBody.RESULTS,
            pluginSearchBody(isLoading = false, hasError = false, query = "x", resultCount = 1)
        )
    }

    @Test
    fun whitespaceQueryIsEmptyResultsNotPrompt() {
        // Shipped quirk: " " isNotEmpty, so no-results branch, not prompt.
        assertEquals(
            PluginSearchBody.EMPTY_RESULTS,
            pluginSearchBody(isLoading = false, hasError = false, query = " ", resultCount = 0)
        )
        // ...but it never runs a search.
        assertFalse(shouldRunPluginSearch(" "))
        assertFalse(shouldRunPluginSearch(""))
        assertTrue(shouldRunPluginSearch(" dune "))
    }

    @Test
    fun queryNormalizationAndDebounce() {
        assertEquals("dune", normalizedPluginSearchQuery("  dune  "))
        assertEquals(300L, pluginSearchDebounceMs(immediate = false))
        assertEquals(0L, pluginSearchDebounceMs(immediate = true))
        assertEquals(300L, PLUGIN_SEARCH_DEBOUNCE_MS)
    }

    @Test
    fun clearGateAndDismissGuard() {
        assertFalse(pluginSearchClearVisible(""))
        assertTrue(pluginSearchClearVisible(" "))
        assertTrue(canStartPluginSearchDismiss(isDismissing = false))
        assertFalse(canStartPluginSearchDismiss(isDismissing = true))
    }

    @Test
    fun entranceAlphaAndSlide() {
        assertEquals(1f, pluginSearchInitialAlpha(reduceMotion = true))
        assertEquals(0f, pluginSearchInitialAlpha(reduceMotion = false))
        assertEquals(1f, pluginSearchSlideFraction(0f))
        assertEquals(0f, pluginSearchSlideFraction(1f))
        assertEquals(0.5f, pluginSearchSlideFraction(0.5f))
    }

    @Test
    fun placeholderAndEmptyMessageVerbatim() {
        assertEquals("Search in CineHub...", pluginSearchPlaceholder("CineHub"))
        assertEquals(
            "No matches found for \"dune\" in CineHub.",
            pluginSearchEmptyMessage("dune", "CineHub")
        )
    }

    @Test
    fun typeLabelsVerbatim() {
        assertEquals("Movie", pluginSearchTypeLabel(MediaType.MOVIE))
        assertEquals("Series", pluginSearchTypeLabel(MediaType.TV_SERIES))
        assertEquals("Anime", pluginSearchTypeLabel(MediaType.ANIME))
        assertEquals("Live TV", pluginSearchTypeLabel(MediaType.LIVE_TV))
    }

    @Test
    fun posterFallbackChain() {
        assertEquals(
            "poster",
            pluginSearchPosterUrl(item("1", posterUrl = "poster", backdropUrl = "backdrop"))
        )
        assertEquals(
            "backdrop",
            pluginSearchPosterUrl(item("2", posterUrl = null, backdropUrl = "backdrop"))
        )
        assertNull(pluginSearchPosterUrl(item("3")))
    }

    @Test
    fun distinctKeepsFirstOccurrence() {
        val results = listOf(
            item("a", posterUrl = "first"),
            item("b"),
            item("a", posterUrl = "second")
        )
        val distinct = distinctPluginSearchResults(results)
        assertEquals(listOf("a", "b"), distinct.map { it.id })
        assertEquals("first", distinct.first().posterUrl)
        assertTrue(distinctPluginSearchResults(emptyList()).isEmpty())
    }

    @Test
    fun gridConstantsMatchShippedCallSite() {
        assertEquals(3, PLUGIN_SEARCH_GRID_MIN_COLS)
        assertEquals(6, PLUGIN_SEARCH_GRID_MAX_COLS)
    }
}
