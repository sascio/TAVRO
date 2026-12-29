package com.tavro.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Behaviour pin for the catalog-card score formatter. MediaCard/PosterCard
 * compute this once per card and pass the formatted value into
 * MediaCardTitleAndRatingRow; the formatting itself must not drift.
 */
class MediaCardScoreFormatTest {

    @Test
    fun formatImdbScoreValue_normalizesToOneDecimal() {
        assertEquals("8.4", formatImdbScoreValue("8.4"))
        assertEquals("8.4", formatImdbScoreValue("8.37"))
        assertEquals("7.9", formatImdbScoreValue("7.9/10"))
        assertEquals("9.0", formatImdbScoreValue(" ★ 9 "))
        assertEquals("10.0", formatImdbScoreValue("10"))
    }

    @Test
    fun formatImdbScoreValue_absentOrOutOfRangeIsNull() {
        assertNull(formatImdbScoreValue(null))
        assertNull(formatImdbScoreValue(""))
        assertNull(formatImdbScoreValue("   "))
        assertNull(formatImdbScoreValue("0"))
        assertNull(formatImdbScoreValue("-1.5"))
        assertNull(formatImdbScoreValue("10.1"))
        assertNull(formatImdbScoreValue("not-a-rating"))
    }
}
