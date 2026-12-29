package com.tavro.ui.settings

import com.tavro.ui.settings.pages.filterLowercaseSearchIndex
import com.tavro.ui.settings.pages.lowercaseSearchIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Behaviour pins for the precomputed lowercase search index used by
 * the plugins and catalog-regions settings searches: field-wise
 * contains, exactly as the per-keystroke lowercase form behaved
 * (a query spanning two fields must not match).
 */
class SettingsSearchIndexPerfPinTest {

    private data class Item(val id: String, val fields: List<String>)

    private val index = listOf(
        Item("a", listOf("Alpha Plugin", "Movies and Series", "alpha", "movie")),
        Item("b", listOf("Beta", "Anime Only", "beta", "anime")),
        Item("c", listOf("Gamma", "movies", "gamma", "series"))
    ).lowercaseSearchIndex { it.fields }

    @Test
    fun filter_matchesAnyFieldCaseInsensitivelyViaLowercaseQuery() {
        assertEquals(listOf("a", "c"), index.filterLowercaseSearchIndex("movies").map { it.id })
        assertEquals(listOf("b"), index.filterLowercaseSearchIndex("anime").map { it.id })
        assertEquals(listOf("a"), index.filterLowercaseSearchIndex("alpha").map { it.id })
    }

    @Test
    fun filter_querySpanningFieldsDoesNotMatch() {
        // "pluginmovies" spans name+description of item a; the old
        // field-wise form never matched it, and neither does this.
        assertEquals(emptyList<String>(), index.filterLowercaseSearchIndex("pluginmovies").map { it.id })
        assertEquals(emptyList<String>(), index.filterLowercaseSearchIndex("zzz").map { it.id })
    }
}
