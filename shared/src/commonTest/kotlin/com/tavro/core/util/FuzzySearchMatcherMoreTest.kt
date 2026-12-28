package com.tavro.core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Android FuzzySearchMatcher cases the spike file did not mirror, exact
 * tier values for every tier, distance/budget boundaries, and the known
 * fold-table gaps versus full Unicode NFD (characterization: these pin
 * current spike behaviour for the conversion phase to flip consciously).
 */
class FuzzySearchMatcherMoreTest {

    @Test
    fun compactQueriesMatchSpacedTitlesExactly() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Breaking Bad", "breakingbad"))
        assertEquals(6, FuzzySearchMatcher.matchTier("3 Idiots", "3idiots"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Stranger Things", "strangerthings"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Spider-Man", "spiderman"))
        assertTrue(FuzzySearchMatcher.matchTier("K.G.F: Chapter 2", "kgf") >= 4)
    }

    @Test
    fun typosAndTranspositionsStillMatch() {
        assertTrue(FuzzySearchMatcher.matches("Avengers: Doomsday", "avngers"))
        assertTrue(FuzzySearchMatcher.matches("Interstellar", "interstelar"))
        assertTrue(FuzzySearchMatcher.matches("Jujutsu Kaisen", "jujutsu kisen"))
        assertTrue(FuzzySearchMatcher.matches("Baahubali: The Beginning", "bahubali"))
        assertTrue(FuzzySearchMatcher.matches("Oppenheimer", "oppenhiemer"))
    }

    @Test
    fun diacriticTitlesMatchAsciiQueriesAndUnrelatedReject() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Eşref Tek", "esref tek"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Amélie", "amelie"))
        assertFalse(FuzzySearchMatcher.matches("Inception", "batman"))
        // Short titles get no typo budget: war/saw must not fuzzy-match.
        assertFalse(FuzzySearchMatcher.matches("War", "saw"))
    }

    @Test
    fun everyMatchTierHasAnExactCase() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Dune", "dune"))
        assertEquals(5, FuzzySearchMatcher.matchTier("Dune: Part Two", "dune"))
        // Prefix without a word boundary.
        assertEquals(4, FuzzySearchMatcher.matchTier("Duneland", "dune"))
        // Substring, and all-tokens containment in a different order.
        assertEquals(3, FuzzySearchMatcher.matchTier("The Dune Saga", "dune"))
        assertEquals(3, FuzzySearchMatcher.matchTier("Knight Dark The", "dark knight"))
        // Compact substring across a word boundary.
        assertEquals(2, FuzzySearchMatcher.matchTier("Amazing Spider-Man", "derman"))
        // Pure typo match.
        assertEquals(1, FuzzySearchMatcher.matchTier("Interstellar", "interstelar"))
        assertEquals(0, FuzzySearchMatcher.matchTier("Interstellar", "avengers"))
    }

    @Test
    fun emptyAndTinyInputsNeverMatch() {
        assertEquals("", FuzzySearchMatcher.normalize(""))
        assertEquals("", FuzzySearchMatcher.normalize("   "))
        assertEquals("", FuzzySearchMatcher.compact("!!!"))
        assertEquals(0, FuzzySearchMatcher.matchTier("Dune", ""))
        assertEquals(0, FuzzySearchMatcher.matchTier("", "dune"))
        assertFalse(FuzzySearchMatcher.matches("Dune", ""))
        assertFalse(FuzzySearchMatcher.matches("Dune", "d"))
    }

    @Test
    fun damerauLevenshteinBoundaries() {
        val d = FuzzySearchMatcher::damerauLevenshteinBounded
        assertEquals(0, d("dune", "dune", 0))
        // Adjacent transposition costs one edit, not two.
        assertEquals(1, d("teh", "the", 1))
        assertEquals(1, d("knigt", "knight", 2))
        assertEquals(3, d("kitten", "sitting", 3))
        // Over budget: returns maxDistance + 1, never the true distance.
        assertEquals(3, d("kitten", "sitting", 2))
        assertEquals(2, d("a", "abcdef", 1))
        assertEquals(0, d("", "", 0))
        assertEquals(3, d("", "abc", 3))
        assertEquals(3, d("abc", "", 3))
    }

    @Test
    fun typoBudgetByLength() {
        assertEquals(0, FuzzySearchMatcher.maxEditsForLength(1))
        assertEquals(0, FuzzySearchMatcher.maxEditsForLength(3))
        assertEquals(1, FuzzySearchMatcher.maxEditsForLength(4))
        assertEquals(1, FuzzySearchMatcher.maxEditsForLength(6))
        assertEquals(2, FuzzySearchMatcher.maxEditsForLength(7))
        assertEquals(2, FuzzySearchMatcher.maxEditsForLength(10))
        assertEquals(3, FuzzySearchMatcher.maxEditsForLength(11))
        assertEquals(3, FuzzySearchMatcher.maxEditsForLength(30))
    }

    @Test
    fun decomposedNfdInputFoldsLikePrecomposed() {
        // "Amélie" with combining acute (U+0301) instead of precomposed é.
        assertEquals("amelie", FuzzySearchMatcher.normalize("Ame\u0301lie"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Amélie", "Ame\u0301lie"))
    }

    /**
     * Fold-table gaps versus the Android Normalizer (NFD) original. The
     * table covers Latin-1 / Latin Extended-A title letters; anything
     * outside it survives folding, so ASCII queries for such titles rank
     * lower on shared code than on Android today.
     */
    @Test
    fun knownFoldTableGapsVersusNfd() {
        // Indic transliteration dots (U+1E5B, U+1E63, U+1E47) are not in
        // the table; NFD on Android folds them to r/s/n. Only ā folds here.
        assertEquals("kṛṣṇa", FuzzySearchMatcher.normalize("Kṛṣṇa"))
        // Greek tonos (U+0386) is not in the table; NFD folds it to alpha.
        assertEquals("άλφα", FuzzySearchMatcher.normalize("Άλφα"))
        // Reverse divergence: the table expands æ to "ae", which NFD does
        // not, so shared matches "aeon" where Android does not.
        assertEquals("aeon flux", FuzzySearchMatcher.normalize("Æon Flux"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Æon Flux", "aeon flux"))
        // ß folds to a single s (same as the Android matcher; the Android
        // search-ranking fold used "ss", shared ranking now also gives "s").
        assertEquals("strase", FuzzySearchMatcher.normalize("Straße"))
    }
}
