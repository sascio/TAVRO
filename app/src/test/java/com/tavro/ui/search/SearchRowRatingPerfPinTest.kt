package com.tavro.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Behaviour pins for the shared search-row rating formatter extracted
 * from the BestMatch/Compact rows (previously duplicated inline).
 */
class SearchRowRatingPerfPinTest {

    @Test
    fun rating_parsesAndFormatsOneDecimal() {
        assertEquals(String.format("%.1f", 8.25f), formatSearchRowRating("8.25"))
        assertEquals(String.format("%.1f", 8f), formatSearchRowRating("8"))
        assertEquals(String.format("%.1f", 0f), formatSearchRowRating("0"))
    }

    @Test
    fun rating_absentOrUnparseableIsNull() {
        assertNull(formatSearchRowRating(null))
        assertNull(formatSearchRowRating(""))
        assertNull(formatSearchRowRating("not-a-rating"))
    }
}
