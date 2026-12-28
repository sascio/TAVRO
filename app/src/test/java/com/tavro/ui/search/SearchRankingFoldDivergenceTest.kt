package com.tavro.ui.search

import com.tavro.core.util.FuzzySearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Divergence pin (dedup S0-5): two shipped folds disagree on `ß`.
 * [foldDiacritics] here in `SearchRanking.kt` folds `ß`->`ss`, while
 * [FuzzySearchMatcher] folds `ß`->`s` (Android NFD actual and iOS fold
 * table alike; that side is pinned in `:core` commonTest). This test pins
 * BOTH sides in one place so neither can be "helpfully" unified in a dedup
 * slice — unifying changes Android search behaviour (query/title forms
 * that compare equal today would shift) and needs an explicit decision
 * when SearchRanking graduates to commonMain in S0-6.
 */
class SearchRankingFoldDivergenceTest {

    @Test
    fun sharpSFoldsToDoubleSInSearchRankingButSingleSInMatcher() {
        assertEquals("strasse", foldDiacritics("straße"))
        assertEquals("ss", foldDiacritics("ß"))

        assertEquals("strase", FuzzySearchMatcher.foldDiacritics("straße"))
        assertEquals("s", FuzzySearchMatcher.foldDiacritics("ß"))
        assertEquals("strase", FuzzySearchMatcher.normalize("Straße"))

        assertNotEquals(foldDiacritics("straße"), FuzzySearchMatcher.foldDiacritics("straße"))
    }
}
