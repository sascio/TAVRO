// Expert GC round47 (sascio). Compile UNVERIFIED; CI gate.
// Pins PlaylistDetailView pure derivations against shipped :app
// semantics: mosaic posters, remaining-time total/format, resume
// label, delete/remove gates, row progress/labels. No identity data.
package com.tavro.ui.library.tabs

import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistDetailViewTest {

    private fun item(
        mediaId: String,
        isTvSeries: Boolean = false,
        durationMinutes: Int? = null,
        posterUrl: String? = null,
        backdropUrl: String? = null
    ): PlaylistItem = PlaylistItem(
        mediaId = mediaId,
        title = "Title $mediaId",
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        isTvSeries = isTvSeries,
        durationMinutes = durationMinutes
    )

    @Test
    fun postersPreferBackdropSkipMissingTakeFour() {
        val items = listOf(
            item("1", posterUrl = "p1", backdropUrl = "b1"),
            item("2", posterUrl = "p2"),
            item("3"),
            item("4", backdropUrl = "b4"),
            item("5", posterUrl = "p5"),
            item("6", posterUrl = "p6")
        )
        assertEquals(listOf("b1", "p2", "b4", "p5"), playlistPosters(items))
        assertEquals(emptyList(), playlistPosters(emptyList()))
    }

    @Test
    fun totalRemainingMixesUntouchedPartialAndCompleted() {
        val items = listOf(
            item("movie", durationMinutes = 120),          // untouched: 120
            item("series", isTvSeries = true),             // partial below
            item("done", durationMinutes = 90),            // completed: 0
            item("default")                                // untouched: 110
        )
        val history = mapOf(
            // 50m default series runtime, 20m watched -> 30 left.
            "series" to PlaylistHistoryInfo(
                currentPositionMs = 20L * 60000L, seasonNumber = 2, episodeNumber = 3
            ),
            "done" to PlaylistHistoryInfo(
                isCompleted = true, currentPositionMs = 90L * 60000L,
                durationMs = 90L * 60000L
            )
        )
        assertEquals(260, playlistTotalRemainingMinutes(items, history))
        // History duration wins over item duration; overrun clamps to 0.
        val overrun = mapOf(
            "movie" to PlaylistHistoryInfo(
                currentPositionMs = 200L * 60000L, durationMs = 100L * 60000L
            )
        )
        assertEquals(0, playlistTotalRemainingMinutes(listOf(items[0]), overrun))
    }

    @Test
    fun remainingFormatAndResumeLabel() {
        assertEquals("0m left", formatPlaylistRemainingTime(0))
        assertEquals("45m left", formatPlaylistRemainingTime(45))
        assertEquals("2h left", formatPlaylistRemainingTime(120))
        assertEquals("2h 5m left", formatPlaylistRemainingTime(125))
        assertEquals("Resume all", playlistResumeLabel(false))
        assertEquals("Replay all", playlistResumeLabel(true))

        val items = listOf(item("1"), item("2"))
        assertFalse(playlistAllCompleted(items, emptyMap()))
        assertFalse(
            playlistAllCompleted(
                items, mapOf("1" to PlaylistHistoryInfo(isCompleted = true))
            )
        )
        assertTrue(
            playlistAllCompleted(
                items,
                mapOf(
                    "1" to PlaylistHistoryInfo(isCompleted = true),
                    "2" to PlaylistHistoryInfo(isCompleted = true)
                )
            )
        )
        // Shipped vacuous truth; pill is hidden for empty playlists.
        assertTrue(playlistAllCompleted(emptyList(), emptyMap()))
    }

    @Test
    fun deleteAndRemoveGatesNeedUserPlaylistAndCallback() {
        val user = Playlist(id = "u", title = "Mine")
        val system = Playlist(id = "s", title = "System", isSystem = true)
        assertTrue(playlistCanDelete(user, hasOnDeletePlaylist = true))
        assertFalse(playlistCanDelete(user, hasOnDeletePlaylist = false))
        assertFalse(playlistCanDelete(system, hasOnDeletePlaylist = true))
        assertTrue(playlistCanRemoveItem(user, hasOnRemoveItem = true))
        assertFalse(playlistCanRemoveItem(user, hasOnRemoveItem = false))
        assertFalse(playlistCanRemoveItem(system, hasOnRemoveItem = true))
    }

    @Test
    fun rowStateCoversUntouchedPartialCompletedAndThresholds() {
        val movie = item("m", durationMinutes = 100)
        val untouched = playlistRowState(movie, null)
        assertEquals(0f, untouched.progress)
        assertFalse(untouched.hasProgress)
        assertEquals("100m", untouched.remainingLabel)
        assertEquals("Not started", untouched.subline)

        // Default movie runtime when duration unknown.
        assertEquals("110m", playlistRowState(item("x"), null).remainingLabel)
        assertEquals(
            "50m",
            playlistRowState(item("t", isTvSeries = true), null).remainingLabel
        )

        val partial = playlistRowState(
            item("s", isTvSeries = true),
            PlaylistHistoryInfo(
                currentPositionMs = 10L * 60000L, seasonNumber = 2, episodeNumber = 3
            )
        )
        assertTrue(partial.hasProgress)
        assertEquals("40m left", partial.remainingLabel)
        assertEquals("Continue · S2 E3", partial.subline)

        // Series sub-line defaults S1 E1 when history lacks numbering.
        val partialNoNumbers = playlistRowState(
            item("s", isTvSeries = true),
            PlaylistHistoryInfo(currentPositionMs = 10L * 60000L)
        )
        assertEquals("Continue · S1 E1", partialNoNumbers.subline)

        val moviePartial = playlistRowState(
            movie, PlaylistHistoryInfo(currentPositionMs = 25L * 60000L)
        )
        assertEquals(0.25f, moviePartial.progress)
        assertEquals("75m left", moviePartial.remainingLabel)
        assertEquals("Continue", moviePartial.subline)

        val completed = playlistRowState(
            movie,
            PlaylistHistoryInfo(
                isCompleted = true, currentPositionMs = 100L * 60000L,
                durationMs = 100L * 60000L
            )
        )
        assertFalse(completed.hasProgress)
        assertEquals("Finished", completed.remainingLabel)
        assertEquals("Completed", completed.subline)

        // At/below shipped thresholds (5s and 2%) is not "in progress";
        // remaining label then has no "left" suffix.
        val barelyStarted = playlistRowState(
            movie, PlaylistHistoryInfo(currentPositionMs = 1000L)
        )
        assertFalse(barelyStarted.hasProgress)
        assertEquals("99m", barelyStarted.remainingLabel)
        assertEquals("Not started", barelyStarted.subline)
    }
}
