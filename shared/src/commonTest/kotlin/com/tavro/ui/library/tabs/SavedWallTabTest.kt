// Expert ES round35 (sascio). Compile UNVERIFIED; CI gate.
// Pins Saved-wall pure seams: offline display filter over the
// identity-free projection, empty-kind selection, filter-row
// visibility and poster sub-line semantics. No identity/secret data.
package com.tavro.ui.library.tabs

import com.tavro.core.model.MediaType
import com.tavro.download.DownloadState
import com.tavro.ui.library.LibraryFilter
import com.tavro.ui.library.LibraryItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedWallTabTest {

    private fun item(
        id: String,
        mediaType: MediaType = MediaType.MOVIE,
        year: Int? = null,
        season: Int? = null,
        episode: Int? = null,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
    ): LibraryItem = LibraryItem(
        id = id,
        mediaId = "media-$id",
        title = "Title $id",
        posterUrl = null,
        backdropUrl = null,
        mediaType = mediaType,
        rating = null,
        year = year,
        seasonNumber = season,
        episodeNumber = episode,
        currentPositionMs = positionMs,
        durationMs = durationMs,
    )

    @Test
    fun offlineFilterKeepsOnlyCompletedInOrder() {
        val items = listOf(item("1"), item("2"), item("3"))
        val offline = mapOf(
            "media-1" to SavedOfflineInfo(DownloadState.COMPLETED, 10L),
            "media-2" to SavedOfflineInfo(DownloadState.DOWNLOADING, 10L),
            // id-key fallback (mediaId absent) also resolves.
            "3" to SavedOfflineInfo(DownloadState.COMPLETED, 10L),
        )
        assertEquals(items, savedDisplayedItems(items, false, offline))
        assertEquals(
            listOf("1", "3"),
            savedDisplayedItems(items, true, offline).map { it.id },
        )
        assertNull(savedOfflineInfoFor(item("9"), offline))
        // mediaId key wins over id key.
        val both = offline + ("1" to SavedOfflineInfo(DownloadState.FAILED))
        assertTrue(savedOfflineInfoFor(items[0], both)?.isCompleted == true)
    }

    @Test
    fun emptyKindFollowsOfflineThenFilter() {
        assertEquals(
            SavedEmptyKind.NONE,
            savedEmptyKind(true, displayedEmpty = false, LibraryFilter.ALL),
        )
        assertEquals(
            SavedEmptyKind.OFFLINE,
            savedEmptyKind(true, displayedEmpty = true, LibraryFilter.WATCHLIST),
        )
        assertEquals(
            SavedEmptyKind.WATCHLIST,
            savedEmptyKind(false, true, LibraryFilter.WATCHLIST),
        )
        assertEquals(
            SavedEmptyKind.FAVORITES,
            savedEmptyKind(false, true, LibraryFilter.FAVORITES),
        )
        assertEquals(
            SavedEmptyKind.COMPLETED,
            savedEmptyKind(false, true, LibraryFilter.COMPLETED),
        )
        // Non-chip filters fall back to the generic saved empty state.
        assertEquals(
            SavedEmptyKind.SAVED,
            savedEmptyKind(false, true, LibraryFilter.HISTORY),
        )
        assertEquals(
            SavedEmptyKind.SAVED,
            savedEmptyKind(false, true, LibraryFilter.ALL),
        )
    }

    @Test
    fun filterRowsVisibilityAndCategories() {
        assertFalse(savedShowsFilterRows(true, false, LibraryFilter.ALL))
        assertTrue(savedShowsFilterRows(false, false, LibraryFilter.ALL))
        assertTrue(savedShowsFilterRows(true, true, LibraryFilter.ALL))
        assertTrue(savedShowsFilterRows(true, false, LibraryFilter.FAVORITES))
        assertEquals(
            listOf(
                LibraryFilter.ALL,
                LibraryFilter.WATCHLIST,
                LibraryFilter.FAVORITES,
                LibraryFilter.COMPLETED,
            ),
            savedFilterCategories,
        )
    }

    @Test
    fun posterSublineSemantics() {
        assertEquals(
            "Movie · 2024",
            savedPosterSubline(item("1", year = 2024), "Movie", null),
        )
        assertEquals("Movie", savedPosterSubline(item("1"), "Movie", null))
        assertEquals(
            "S2:E5 · 50%",
            savedPosterSubline(
                item(
                    "2",
                    mediaType = MediaType.TV_SERIES,
                    season = 2,
                    episode = 5,
                    positionMs = 500L,
                    durationMs = 1000L,
                ),
                "Movie",
                null,
            ),
        )
        // Missing season/episode default to S1:E1, no progress suffix.
        assertEquals(
            "S1:E1",
            savedPosterSubline(item("3", mediaType = MediaType.TV_SERIES), "Movie", null),
        )
        // Completed size suffix: MB under 1 GiB, none while incomplete.
        assertEquals(
            "Movie · 2024 · 512 MB",
            savedPosterSubline(
                item("1", year = 2024),
                "Movie",
                SavedOfflineInfo(DownloadState.COMPLETED, 512L * 1024 * 1024),
            ),
        )
        assertEquals(
            "Movie · 2024",
            savedPosterSubline(
                item("1", year = 2024),
                "Movie",
                SavedOfflineInfo(DownloadState.DOWNLOADING, 512L * 1024 * 1024),
            ),
        )
    }
}
