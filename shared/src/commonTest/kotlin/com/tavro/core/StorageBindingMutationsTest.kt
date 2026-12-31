// Expert U guard tests (sascio). Compile UNVERIFIED; CI at pushed head
// is gate. kotlin.test only, synchronous, no new deps. Pins the shipped
// :app PlaylistRepository / DownloadRepository transform behaviour the
// round-5 binding extracts; binds nothing, enables no secret
// migration, introduces no draft_* identity.
package com.tavro.core

import com.tavro.core.sync.supabase.CloudPlaylist
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.local.WatchlistEntity
import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StorageBindingMutationsTest {

    private fun playlist(id: String, ts: Long = 10L, deleted: Boolean = false) = Playlist(
        id = id,
        title = "List $id",
        items = listOf(PlaylistItem(mediaId = "tt1", title = "Dune")),
        createdAt = 5L,
        isDeleted = deleted,
        clientUpdatedAtMs = ts,
    )

    private fun download(
        id: String,
        state: DownloadState = DownloadState.DOWNLOADING,
        mediaId: String = "tt1",
        isTv: Boolean = false,
        season: Int? = null,
        episode: Int? = null,
    ) = DownloadItem(
        id = id,
        mediaId = mediaId,
        title = "Dune",
        isTvSeries = isTv,
        state = state,
        speed = "1 MB/s",
        seasonNumber = season,
        episodeNumber = episode,
    )

    // --- PlaylistMutations ---

    @Test
    fun createCleansTitleAndFallsBackWhenBlank() {
        val made = PlaylistMutations.created("p1", "  My+List ", now = 42L)
        assertEquals("My List", made.title)
        assertEquals(42L, made.createdAt)
        assertEquals(42L, made.clientUpdatedAtMs)
        assertEquals("New Playlist", PlaylistMutations.created("p2", " + ", now = 1L).title)
        val withItems = PlaylistMutations.created(
            "p3", "X",
            initialItems = listOf(PlaylistItem(mediaId = "tt1", title = "Dune+Part", episodeTitle = "Ep+1")),
            now = 1L,
        )
        assertEquals("Dune Part", withItems.items[0].title)
        assertEquals("Ep 1", withItems.items[0].episodeTitle)
    }

    @Test
    fun prependCreatedDedupesById() {
        val list = listOf(playlist("p1"))
        assertEquals(list, PlaylistMutations.prependCreated(list, playlist("p1")))
        assertEquals(listOf("p2", "p1"), PlaylistMutations.prependCreated(list, playlist("p2")).map { it.id })
    }

    @Test
    fun softDeleteTombstonesWithMonotonicStamp() {
        val out = PlaylistMutations.softDelete(listOf(playlist("p1", ts = 100L)), "p1", now = 50L)
        assertTrue(out[0].isDeleted)
        assertEquals(101L, out[0].clientUpdatedAtMs)
        val later = PlaylistMutations.softDelete(listOf(playlist("p1", ts = 100L)), "p1", now = 200L)
        assertEquals(200L, later[0].clientUpdatedAtMs)
    }

    @Test
    fun addItemMovesToFrontMergesArtworkAndResurrects() {
        val existing = playlist("p1", ts = 100L, deleted = true).copy(
            items = listOf(
                PlaylistItem(mediaId = "tt1", title = "Old", posterUrl = "p.jpg", backdropUrl = "b.jpg"),
                PlaylistItem(mediaId = "tt2", title = "Other"),
            ),
        )
        val out = PlaylistMutations.addItem(
            listOf(existing), "p1",
            PlaylistItem(mediaId = "tt1", title = "New+Title"),
            now = 50L,
        )[0]
        assertFalse(out.isDeleted)
        assertEquals(101L, out.clientUpdatedAtMs)
        assertEquals(listOf("tt1", "tt2"), out.items.map { it.mediaId })
        assertEquals("New Title", out.items[0].title)
        assertEquals("p.jpg", out.items[0].posterUrl)
        assertEquals("b.jpg", out.items[0].backdropUrl)
    }

    @Test
    fun removeItemMatchesUniqueKeyOrMediaId() {
        val list = listOf(
            playlist("p1").copy(
                items = listOf(
                    PlaylistItem(mediaId = "tt1", title = "E1", seasonNumber = 1, episodeNumber = 1),
                    PlaylistItem(mediaId = "tt1", title = "E2", seasonNumber = 1, episodeNumber = 2),
                    PlaylistItem(mediaId = "tt2", title = "Film"),
                ),
            ),
        )
        val byKey = PlaylistMutations.removeItem(list, "p1", " tt1_s1e1 ", now = 20L)[0]
        assertEquals(listOf("tt1_s1e2", "tt2"), byKey.items.map { it.uniqueKey })
        val byMedia = PlaylistMutations.removeItem(list, "p1", "tt1", now = 20L)[0]
        assertEquals(listOf("tt2"), byMedia.items.map { it.mediaId })
        assertEquals(20L, byMedia.clientUpdatedAtMs)
    }

    @Test
    fun mergeRemoteNewerWinsAndTombstoneWinsTiesOnly() {
        val local = listOf(playlist("p1", ts = 100L), playlist("p2", ts = 100L))
        val remote = listOf(
            CloudPlaylist(userId = "u", playlistId = "p1", title = "Remote", itemsJson = "[]", clientUpdatedAtMs = 100L, isDeleted = true),
            CloudPlaylist(userId = "u", playlistId = "p2", title = "Remote2", itemsJson = "not json", clientUpdatedAtMs = 100L),
            CloudPlaylist(userId = "u", playlistId = "p3", title = "New", clientUpdatedAtMs = 1L),
        )
        val out = PlaylistMutations.mergeRemote(local, remote)
        assertEquals(listOf("p1", "p2", "p3"), out.map { it.id })
        assertTrue(out[0].isDeleted)
        assertEquals("List p2", out[1].title) // tie, remote not tombstone: local kept
        val newer = PlaylistMutations.mergeRemote(
            local,
            listOf(CloudPlaylist(userId = "u", playlistId = "p2", title = "Remote2", itemsJson = "broken", clientUpdatedAtMs = 101L)),
        )
        assertEquals("Remote2", newer[1].title)
        assertEquals(emptyList(), newer[1].items) // corrupt itemsJson -> empty, as shipped
    }

    @Test
    fun restoreMergeForcesVisibleAndWinsTies() {
        val local = listOf(playlist("p1", ts = 100L))
        val incoming = listOf(playlist("p1", ts = 100L, deleted = true), playlist("p9", ts = 0L))
        val out = PlaylistMutations.restoreMerge(local, incoming, now = 90L)
        assertEquals(listOf("p1", "p9"), out.map { it.id })
        assertFalse(out[0].isDeleted)
        assertEquals(100L, out[0].clientUpdatedAtMs)
        assertEquals(90L, out[1].clientUpdatedAtMs)
    }

    @Test
    fun backfillArtworkFillsOnlyMissing() {
        val list = listOf(
            playlist("p1").copy(
                items = listOf(
                    PlaylistItem(mediaId = "tt1", title = "Dune"),
                    PlaylistItem(mediaId = "tt2", title = "dune", posterUrl = "keep.jpg"),
                    PlaylistItem(mediaId = "tt3", title = "Other"),
                ),
            ),
        )
        val out = PlaylistMutations.backfillArtwork(list, "tt1", "Dune", "new.jpg", null, year = 2021)[0]
        assertEquals("new.jpg", out.items[0].posterUrl)
        assertEquals("new.jpg", out.items[0].backdropUrl) // backdrop falls back to poster
        assertEquals(2021, out.items[0].year)
        assertEquals("keep.jpg", out.items[1].posterUrl)
        assertEquals("new.jpg", out.items[1].backdropUrl)
        assertNull(out.items[2].posterUrl)
        assertEquals(list, PlaylistMutations.backfillArtwork(list, "tt1", "Dune", " ", null))
    }

    // --- DownloadListMutations ---

    @Test
    fun userPauseClearsReasonAndSkipsCompleted() {
        val list = listOf(
            download("d1").copy(failureReason = "Waiting for network"),
            download("d2", state = DownloadState.COMPLETED),
        )
        val out = DownloadListMutations.pauseUser(list, "d1")
        assertEquals(DownloadState.PAUSED, out[0].state)
        assertNull(out[0].failureReason)
        assertNull(out[0].speed)
        assertEquals(DownloadState.COMPLETED, DownloadListMutations.pauseUser(list, "d2")[1].state)
        // Null reason keeps it out of auto-resume.
        assertEquals(emptyList(), DownloadRecoveryPolicy.autoResumeCandidates(out))
    }

    @Test
    fun networkPauseOnlyActiveUnlessSingleRowGate() {
        val list = listOf(
            download("d1"),
            download("d2", state = DownloadState.QUEUED),
            download("d3", state = DownloadState.PAUSED),
            download("d4", state = DownloadState.COMPLETED),
        )
        val bulk = DownloadListMutations.pauseForNetwork(list, DownloadRecoveryPolicy.WAITING_FOR_WIFI)
        assertEquals(
            listOf(DownloadState.PAUSED, DownloadState.PAUSED, DownloadState.PAUSED, DownloadState.COMPLETED),
            bulk.map { it.state },
        )
        assertEquals(DownloadRecoveryPolicy.WAITING_FOR_WIFI, bulk[0].failureReason)
        assertNull(bulk[2].failureReason) // already-paused row untouched in bulk mode
        val gate = DownloadListMutations.pauseForNetwork(list, DownloadRecoveryPolicy.WAITING_FOR_WIFI, id = "d3")
        assertEquals(DownloadRecoveryPolicy.WAITING_FOR_WIFI, gate[2].failureReason)
        assertEquals(DownloadState.DOWNLOADING, gate[0].state)
    }

    @Test
    fun markCompletedPinsBytesAndClearsReason() {
        val out = DownloadListMutations.markCompleted(
            listOf(download("d1").copy(failureReason = "x")), "d1", "/files/dune.mp4", 500L,
        )[0]
        assertEquals(DownloadState.COMPLETED, out.state)
        assertEquals(100f, out.progressPercentage)
        assertEquals(500L, out.bytesDownloaded)
        assertEquals(500L, out.totalBytes)
        assertEquals("/files/dune.mp4", out.localFilePath)
        assertNull(out.failureReason)
        assertNull(out.speed)
    }

    @Test
    fun markErrorClassifiesRecoverable() {
        val list = listOf(download("d1"))
        val (wait, waitRecoverable) = DownloadListMutations.markError(list, "d1", "Waiting for Wi-Fi")
        assertTrue(waitRecoverable)
        assertEquals(DownloadState.PAUSED, wait[0].state)
        assertEquals("Waiting for Wi-Fi", wait[0].failureReason)
        val (lost, lostRecoverable) = DownloadListMutations.markError(list, "d1", "Connection lost")
        assertTrue(lostRecoverable)
        assertEquals(DownloadRecoveryPolicy.WAITING_FOR_NETWORK, lost[0].failureReason)
        val (failed, failedRecoverable) = DownloadListMutations.markError(list, "d1", "HTTP 404")
        assertFalse(failedRecoverable)
        assertEquals(DownloadState.FAILED, failed[0].state)
        assertEquals("HTTP 404", failed[0].failureReason)
    }

    @Test
    fun matchesItemMovieAndEpisodeForms() {
        val movie = download("movie456", mediaId = "movie456")
        assertTrue(DownloadListMutations.matchesItem(movie, "movie456", null))
        assertFalse(DownloadListMutations.matchesItem(movie, "movie999", null))
        assertFalse(DownloadListMutations.matchesItem(movie, "movie456", "ep1"))
        val tv = download("show123_s2e5", mediaId = "show123", isTv = true, season = 2, episode = 5)
        assertFalse(DownloadListMutations.matchesItem(tv, "show123", null))
        assertTrue(DownloadListMutations.matchesItem(tv, "show123", "show123:2:5"))
        assertTrue(DownloadListMutations.matchesItem(tv, "show123", "2:5"))
        assertTrue(DownloadListMutations.matchesItem(tv, "show123", "S02E05"))
        assertFalse(DownloadListMutations.matchesItem(tv, "show123", "2:6"))
    }

    @Test
    fun downloadedItemNeedsCompletedAndValidFile() {
        val list = listOf(
            download("d1", state = DownloadState.DOWNLOADING),
            download("d2", state = DownloadState.COMPLETED),
        )
        assertEquals("d2", DownloadListMutations.downloadedItem(list, "tt1") { true }?.id)
        assertNull(DownloadListMutations.downloadedItem(list, "tt1") { false })
    }

    // --- SystemPlaylists ---

    @Test
    fun composeBuildsSystemRowsAndSorts() {
        val user = listOf(
            playlist("p1").copy(lastPlayedAt = 10L, createdAt = 10L),
            playlist("p2", deleted = true).copy(lastPlayedAt = 999L),
        )
        val watchlist = listOf(
            WatchlistEntity(
                mediaId = "tt1", title = "Dune+Part", posterUrl = null, backdropUrl = null,
                mediaType = "MOVIE", rating = null, year = 2024, addedTimestamp = 30L,
            ),
            WatchlistEntity(
                mediaId = "tt2", title = "Show", posterUrl = null, backdropUrl = null,
                mediaType = "ANIME", rating = null, year = null, addedTimestamp = 20L,
            ),
        )
        val history = listOf(
            PlaybackHistoryEntity(
                id = "h1", mediaId = "tt2", title = "Show", episodeTitle = "Ep+1",
                seasonNumber = 1, episodeNumber = 2, posterUrl = null, backdropUrl = null,
                currentPositionMs = 5000L, durationMs = 10000L, lastWatchedTimestamp = 50L,
            ),
            PlaybackHistoryEntity(
                id = "h2", mediaId = "tt2", title = "Show", episodeTitle = null,
                seasonNumber = 1, episodeNumber = 1, posterUrl = null, backdropUrl = null,
                currentPositionMs = 5000L, durationMs = 10000L, lastWatchedTimestamp = 40L,
            ),
        )
        val out = SystemPlaylists.compose(user, watchlist, history, favoriteIds = setOf("tt1", "ttMissing"))
        // Shipped sort (PlaylistRepository.allPlaylists verbatim):
        // lastPlayedAt DESC first, createdAt DESC only as tie-break.
        // In Progress 50/50, user p1 10/10, Saved Watchlist 0/30 (never
        // played, so its newer createdAt does not lift it above p1),
        // Favorites 0/0. Tombstone p2 never surfaces.
        assertEquals(
            listOf("system_continue_watching", "p1", "system_watchlist", "system_favorites"),
            out.map { it.id },
        )
        assertEquals(1, out[0].items.size) // deduped by mediaId
        assertEquals("Ep 1", out[0].items[0].episodeTitle)
        assertTrue(out[0].items[0].isTvSeries)
        assertEquals("Dune Part", out[2].items[0].title)
        assertTrue(out[2].items[1].isTvSeries) // ANIME counts as TV
        assertEquals(listOf("tt1"), out[3].items.map { it.mediaId })
    }

    @Test
    fun composeEmptyInputsStayEmpty() {
        assertEquals(emptyList(), SystemPlaylists.compose(emptyList(), emptyList(), emptyList(), emptySet()))
        // Favorite ids with no watchlist row compose nothing.
        assertEquals(emptyList(), SystemPlaylists.compose(emptyList(), emptyList(), emptyList(), setOf("tt1")))
    }
}
