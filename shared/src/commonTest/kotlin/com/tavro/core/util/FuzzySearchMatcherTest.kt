package com.tavro.core.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Verifies the common-Kotlin diacritic fold table behaves like the Android
 * Normalizer-based original for the title shapes that matter.
 */
class FuzzySearchMatcherTest {

    @Test
    fun normalizeFoldsDiacriticsAndPunctuation() {
        assertEquals("amelie", FuzzySearchMatcher.normalize("Amélie"))
        assertEquals("esref", FuzzySearchMatcher.normalize("Eşref"))
        assertEquals("spider man", FuzzySearchMatcher.normalize("Spider-Man"))
        assertEquals("k g f", FuzzySearchMatcher.normalize("K.G.F"))
    }

    @Test
    fun compactStripsSpacesAndPunctuation() {
        assertEquals("breakingbad", FuzzySearchMatcher.compact("Breaking Bad"))
        assertEquals("spiderman", FuzzySearchMatcher.compact("Spider-Man"))
        assertEquals("kgf", FuzzySearchMatcher.compact("K.G.F"))
    }

    @Test
    fun foldHandlesSpecialLetters() {
        assertEquals("Lodz", FuzzySearchMatcher.foldDiacritics("Łódź"))
        assertEquals("s", FuzzySearchMatcher.foldDiacritics("ß"))
        assertEquals("i", FuzzySearchMatcher.foldDiacritics("ı"))
        assertEquals("I", FuzzySearchMatcher.foldDiacritics("İ"))
    }

    @Test
    fun matchTiersRankExactAboveFuzzy() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Dune", "dune"))
        assertEquals(5, FuzzySearchMatcher.matchTier("Dune: Part Two", "dune"))
        assertTrue(FuzzySearchMatcher.matchTier("Interstellar", "interstelar") in 1..3)
        assertEquals(0, FuzzySearchMatcher.matchTier("Interstellar", "avengers"))
    }

    @Test
    fun matchesIsTypoTolerant() {
        assertTrue(FuzzySearchMatcher.matches("Breaking Bad", "braking bad"))
        assertTrue(FuzzySearchMatcher.matches("The Dark Knight", "the dark knigt"))
        assertFalse(FuzzySearchMatcher.matches("Breaking Bad", "stranger things"))
    }
}
