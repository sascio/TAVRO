package com.tavro.core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Shared-behaviour pins for [FuzzySearchMatcher] (dedup S0-5). The first
 * three tests moved here verbatim from the Android-only
 * `FuzzySearchAndImdbSuggestionTest` (JUnit -> kotlin.test); the rest pin
 * the fold seam. Every assertion here must hold on BOTH fold actuals —
 * Android NFD and the iOS Latin fold table — so platform-only fold cases
 * (ligatures the table expands but NFD leaves alone) live in iosTest, not
 * here.
 */
class FuzzySearchMatcherTest {

    @Test
    fun fuzzyMatcherHandlesMissingSpacesAndPunctuation() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Breaking Bad", "breakingbad"))
        assertEquals(6, FuzzySearchMatcher.matchTier("3 Idiots", "3idiots"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Stranger Things", "strangerthings"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Spider-Man", "spiderman"))
        assertTrue(FuzzySearchMatcher.matchTier("K.G.F: Chapter 2", "kgf") >= 4)
    }

    @Test
    fun fuzzyMatcherHandlesTyposAndTranspositions() {
        assertTrue(FuzzySearchMatcher.matches("Breaking Bad", "braking bad"))
        assertTrue(FuzzySearchMatcher.matches("Avengers: Doomsday", "avngers"))
        assertTrue(FuzzySearchMatcher.matches("Interstellar", "interstelar"))
        assertTrue(FuzzySearchMatcher.matches("The Dark Knight", "the dark knigt"))
        assertTrue(FuzzySearchMatcher.matches("Jujutsu Kaisen", "jujutsu kisen"))
        assertTrue(FuzzySearchMatcher.matches("Baahubali: The Beginning", "bahubali"))
        assertTrue(FuzzySearchMatcher.matches("Oppenheimer", "oppenhiemer"))
    }

    @Test
    fun fuzzyMatcherFoldsDiacriticsAndRejectsUnrelatedTitles() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Eşref Tek", "esref tek"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Amélie", "amelie"))
        assertFalse(FuzzySearchMatcher.matches("Inception", "batman"))
        assertFalse(FuzzySearchMatcher.matches("War", "saw"))
    }

    @Test
    fun normalizeAndCompactFoldCaseAccentsAndPunctuation() {
        assertEquals("amelie", FuzzySearchMatcher.normalize("Amélie"))
        assertEquals("esref tek", FuzzySearchMatcher.normalize("Eşref Tek"))
        assertEquals("k g f chapter 2", FuzzySearchMatcher.normalize("K.G.F: Chapter 2"))
        assertEquals("the matrix", FuzzySearchMatcher.normalize("  The Matrix  "))
        assertEquals("", FuzzySearchMatcher.normalize("   "))
        assertEquals("spiderman", FuzzySearchMatcher.compact("Spider-Man"))
        assertEquals("breakingbad", FuzzySearchMatcher.compact("Breaking Bad"))
        assertEquals("", FuzzySearchMatcher.compact(""))
        // Already-decomposed input (e + combining acute) folds the same.
        assertEquals("amelie", FuzzySearchMatcher.normalize("Ame\u0301lie"))
    }

    @Test
    fun foldDiacriticsSpecialCasesPreserveCase() {
        assertEquals("Esref", FuzzySearchMatcher.foldDiacritics("Eşref"))
        assertEquals("Amelie", FuzzySearchMatcher.foldDiacritics("Amélie"))
        assertEquals("Istanbul", FuzzySearchMatcher.foldDiacritics("İstanbul"))
        assertEquals("i", FuzzySearchMatcher.foldDiacritics("ı"))
        assertEquals("oO", FuzzySearchMatcher.foldDiacritics("øØ"))
        assertEquals("lL", FuzzySearchMatcher.foldDiacritics("łŁ"))
    }

    /**
     * Divergence pin (S0-5): this matcher folds `ß`->`s` on both platforms,
     * while `SearchRanking.foldDiacritics` in `:app` folds `ß`->`ss`. Both
     * sides are pinned (the other in `SearchRankingFoldDivergenceTest`) so
     * neither can drift silently; unifying them changes Android search
     * behaviour and needs an explicit decision in S0-6.
     */
    @Test
    fun sharpSFoldsToSingleS() {
        assertEquals("s", FuzzySearchMatcher.foldDiacritics("ß"))
        assertEquals("strase", FuzzySearchMatcher.foldDiacritics("straße"))
        assertEquals("strase", FuzzySearchMatcher.normalize("Straße"))
        assertEquals("strase", FuzzySearchMatcher.compact("Straße"))
    }

    @Test
    fun damerauLevenshteinBoundedCountsTranspositionAsOneEdit() {
        assertEquals(0, FuzzySearchMatcher.damerauLevenshteinBounded("dune", "dune", 2))
        assertEquals(1, FuzzySearchMatcher.damerauLevenshteinBounded("knigt", "knight", 2))
        assertEquals(1, FuzzySearchMatcher.damerauLevenshteinBounded("teh", "the", 1))
        // Beyond the bound the sentinel maxDistance + 1 comes back.
        assertEquals(2, FuzzySearchMatcher.damerauLevenshteinBounded("inception", "batman", 1))
        assertEquals(0, FuzzySearchMatcher.maxEditsForLength(3))
        assertEquals(1, FuzzySearchMatcher.maxEditsForLength(6))
        assertEquals(2, FuzzySearchMatcher.maxEditsForLength(10))
        assertEquals(3, FuzzySearchMatcher.maxEditsForLength(11))
    }
}
