package com.tavro.core.util

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * iOS-only fold-table pins (dedup S0-5). The iOS actual is the `:shared`
 * spike's explicit Latin fold table, not full Unicode NFD: it expands a
 * few ligatures the Android NFD actual leaves as single letters. Those
 * cases are pinned here so the table cannot drift unnoticed, and they are
 * deliberately NOT in commonTest — Android must keep its shipped NFD
 * behaviour until a separate parity decision. Shared behaviour (including
 * `ß`->`s`) is pinned in commonTest.
 */
class FuzzySearchFoldIosTest {

    @Test
    fun foldTableExpandsLigaturesNfdLeavesAlone() {
        assertEquals("ae", FuzzySearchMatcher.foldDiacritics("æ"))
        assertEquals("AE", FuzzySearchMatcher.foldDiacritics("Æ"))
        assertEquals("oe", FuzzySearchMatcher.foldDiacritics("œ"))
        assertEquals("OE", FuzzySearchMatcher.foldDiacritics("Œ"))
        assertEquals("th", FuzzySearchMatcher.foldDiacritics("þ"))
        assertEquals("TH", FuzzySearchMatcher.foldDiacritics("Þ"))
        assertEquals("d", FuzzySearchMatcher.foldDiacritics("ð"))
        assertEquals("D", FuzzySearchMatcher.foldDiacritics("Ð"))
    }

    @Test
    fun foldTableCoversLatinExtendedA() {
        assertEquals("Zena", FuzzySearchMatcher.foldDiacritics("Žena"))
        assertEquals("Lodz", FuzzySearchMatcher.foldDiacritics("Łódź"))
        assertEquals("senor", FuzzySearchMatcher.normalize("Señor"))
        // Combining marks are dropped even without a precomposed form.
        assertEquals("Amelie", FuzzySearchMatcher.foldDiacritics("Ame\u0301lie"))
    }
}
