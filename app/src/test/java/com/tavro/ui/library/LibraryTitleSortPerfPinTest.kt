package com.tavro.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Behaviour pins for the normalize-once library title sort: order must
 * match the previous comparator-selector form exactly, including article
 * stripping, case-insensitive comparison and stable full-tie order.
 */
class LibraryTitleSortPerfPinTest {

    @Test
    fun titleSort_stripsArticlesAndIgnoresCase() {
        val sorted = listOf("The Zebra", "apple", "An Orange", "A Banana", "mango")
            .sortedByNormalizedLibraryTitle { it }
        assertEquals(
            listOf("apple", "A Banana", "mango", "An Orange", "The Zebra"),
            sorted
        )
    }

    @Test
    fun titleSort_fullTiesKeepInputOrder() {
        val sorted = listOf("The Same", "same", "SAME", "a same")
            .sortedByNormalizedLibraryTitle { it }
        assertEquals(listOf("The Same", "same", "SAME", "a same"), sorted)
    }

    @Test
    fun titleSort_trimsAndHandlesBlankAndEmpty() {
        assertEquals(
            listOf("", "  beta ", "Alpha"),
            listOf("  beta ", "", "Alpha").sortedByNormalizedLibraryTitle { it }
        )
        assertEquals(
            emptyList<String>(),
            emptyList<String>().sortedByNormalizedLibraryTitle { it }
        )
        assertEquals(
            listOf("only"),
            listOf("only").sortedByNormalizedLibraryTitle { it }
        )
    }

    @Test
    fun titleSort_usesTitleSelectorForItems() {
        val items = listOf(1 to "The B", 2 to "a", 3 to "C")
        val sorted = items.sortedByNormalizedLibraryTitle { it.second }
        assertEquals(listOf(2, 1, 3), sorted.map { it.first })
    }
}
