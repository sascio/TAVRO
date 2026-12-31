// Expert DQ round30 (sascio). Compile UNVERIFIED; CI gate.
// Pins library-slot route resolution, placeholder coverage (only the
// models-only Saved section needs a caller slot), selection toggling
// and saved-item sort semantics over the landed LibraryItem model.
package com.tavro.ui.library

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibrarySlotAssemblyTest {

    private fun item(
        id: String,
        title: String,
        year: Int? = null,
        timestamp: Long = 0L,
    ): LibraryItem = LibraryItem(
        id = id,
        mediaId = "media-$id",
        title = title,
        posterUrl = null,
        backdropUrl = null,
        mediaType = MediaType.MOVIE,
        rating = null,
        year = year,
        timestamp = timestamp,
    )

    @Test
    fun routesResolveKnownSectionsOnly() {
        assertNull(librarySectionForRoute(null))
        assertNull(librarySectionForRoute(""))
        assertNull(librarySectionForRoute("library"))
        assertNull(librarySectionForRoute("/library/"))
        assertNull(librarySectionForRoute("library/no-such-section"))
        assertEquals(
            LibrarySection.DOWNLOADS,
            librarySectionForRoute("downloads"),
        )
        assertEquals(
            LibrarySection.DOWNLOADS,
            librarySectionForRoute("/library/downloads?from=nav"),
        )
        assertEquals(
            LibrarySection.SAVED,
            librarySectionForRoute("library/saved"),
        )
        assertEquals(
            LibrarySection.PLAYLIST,
            librarySectionForRoute("library/playlists"),
        )
    }

    @Test
    fun onlySavedNeedsCallerSlot() {
        assertEquals(
            listOf(LibrarySection.SAVED),
            libraryPlaceholderSections(LibrarySavedContract()),
        )
        assertFalse(
            librarySectionNeedsCallerSlot(
                LibrarySection.DOWNLOADS,
                LibrarySavedContract(),
            ),
        )
        assertFalse(
            librarySectionNeedsCallerSlot(
                LibrarySection.PLAYLIST,
                LibrarySavedContract(),
            ),
        )
        val withSlot = LibrarySavedContract(savedSlot = { _, _, _ -> })
        assertTrue(libraryPlaceholderSections(withSlot).isEmpty())
    }

    @Test
    fun selectionToggleAddsAndRemovesWithoutMutating() {
        val start = setOf("a")
        assertEquals(setOf("a", "b"), libraryToggleSelection(start, "b"))
        assertEquals(emptySet(), libraryToggleSelection(start, "a"))
        assertEquals(setOf("a"), start)
    }

    @Test
    fun savedSortOrdersFollowLandedModelSemantics() {
        val items = listOf(
            item("1", "banana", year = 2001, timestamp = 10L),
            item("2", "Apple", year = null, timestamp = 30L),
            item("3", "cherry", year = 2024, timestamp = 20L),
        )
        assertEquals(
            listOf("2", "3", "1"),
            librarySortSavedItems(items, LibrarySortOrder.RECENTLY_ADDED)
                .map { it.id },
        )
        assertEquals(
            listOf("2", "1", "3"),
            librarySortSavedItems(items, LibrarySortOrder.TITLE)
                .map { it.id },
        )
        // Newest year first; unknown year last, never first.
        assertEquals(
            listOf("3", "1", "2"),
            librarySortSavedItems(items, LibrarySortOrder.RELEASE_DATE)
                .map { it.id },
        )
    }
}
