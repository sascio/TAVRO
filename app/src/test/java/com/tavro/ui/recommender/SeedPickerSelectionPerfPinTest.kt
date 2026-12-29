package com.tavro.ui.recommender

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behaviour pins for the Performance seed-picker slice: candidate
 * selection is now derived once per list/selection change instead of
 * trim+lowercase per visible row per recomposition, but the identity
 * rule is exactly the shipped one — id match OR title match after
 * trim + default-locale lowercase (no Locale argument, as before).
 * No process cache is involved; the derivation lives in composition
 * `remember` keyed on the list and the selected id/title sets.
 */
class SeedPickerSelectionPerfPinTest {

    @Test
    fun idMatchWinsRegardlessOfTitle() {
        assertTrue(
            isSeedCandidateSelected("42", "Anything", setOf("42"), emptySet())
        )
        assertTrue(
            isSeedCandidateSelected("42", "", setOf("42"), emptySet())
        )
    }

    @Test
    fun titleMatchIsTrimmedAndCaseInsensitive() {
        val selectedTitles = setOf(normalizedSeedTitle("  Dune Part Two "))
        assertEquals(setOf("dune part two"), selectedTitles)
        assertTrue(
            isSeedCandidateSelected("7", "DUNE PART TWO", emptySet(), selectedTitles)
        )
        assertTrue(
            isSeedCandidateSelected("7", "\t dune part two \n", emptySet(), selectedTitles)
        )
        assertFalse(
            isSeedCandidateSelected("7", "Dune Part  Two", emptySet(), selectedTitles)
        )
        assertFalse(
            isSeedCandidateSelected("7", "Dune", emptySet(), selectedTitles)
        )
    }

    @Test
    fun blankTitleNormalisesToEmptyAndMatchesBlankSelection() {
        // Shipped quirk, pinned not fixed: a blank candidate title
        // matches when a selected seed also had a blank title.
        val selectedTitles = setOf(normalizedSeedTitle("   "))
        assertEquals(setOf(""), selectedTitles)
        assertTrue(isSeedCandidateSelected("7", "", emptySet(), selectedTitles))
        assertTrue(isSeedCandidateSelected("7", "  ", emptySet(), selectedTitles))
        assertFalse(isSeedCandidateSelected("7", "Dune", emptySet(), selectedTitles))
    }

    @Test
    fun emptySelectionSelectsNothing() {
        assertFalse(isSeedCandidateSelected("7", "Dune", emptySet(), emptySet()))
        assertFalse(isSeedCandidateSelected("", "", emptySet(), emptySet()))
    }

    @Test
    fun innerWhitespaceAndPunctuationAreNotNormalisedAway() {
        assertEquals("a  b: c!", normalizedSeedTitle("  A  B: C! "))
        assertEquals("spider-man", normalizedSeedTitle("Spider-Man"))
    }
}
