// LibraryStoragePorts Room actuals tests (Expert BC, round 13,
// sascio). Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// Port-level proof over inMemoryTavroDatabase() (AY): the actuals are
// delegation, so these tests pin the port contract M wrote —
// soft-deleted invisible except via *Raw, monotonic stamps, REPLACE,
// continue-watching dedupe/provider/filter behaviour, empty-batch
// no-ops — through the port interfaces only, never the DAOs, so a
// future non-Room actual must pass the same shape. headersJson is a
// dummy "{}" and is never asserted on (secret migration held).
package com.tavro.data.local

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryStorageRoomActualsTest {

    private fun watchlistItem(
        mediaId: String,
        profileId: String = "default_user",
        addedTimestamp: Long = 1_000L,
        clientUpdatedAtMs: Long = 1_000L,
    ): WatchlistEntity = WatchlistEntity(
        mediaId = mediaId,
        profileId = profileId,
        title = "Title $mediaId",
        posterUrl = null,
        backdropUrl = null,
        mediaType = "MOVIE",
        rating = null,
        year = null,
        addedTimestamp = addedTimestamp,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    private fun playbackItem(
        mediaId: String,
        provider: String? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null,
        currentPositionMs: Long = 60_000L,
        lastWatchedTimestamp: Long = 1_000L,
        isCompleted: Boolean = false,
        profileId: String = "default_user",
    ): PlaybackHistoryEntity = PlaybackHistoryEntity(
        id = PlaybackHistoryEntity.buildId(
            provider = provider,
            mediaId = mediaId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            profileId = profileId,
        ),
        mediaId = mediaId,
        title = "Title $mediaId",
        episodeTitle = null,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        posterUrl = null,
        backdropUrl = null,
        currentPositionMs = currentPositionMs,
        durationMs = 3_600_000L,
        lastWatchedTimestamp = lastWatchedTimestamp,
        isCompleted = isCompleted,
        provider = provider,
        profileId = profileId,
        clientUpdatedAtMs = lastWatchedTimestamp,
    )

    @Test
    fun watchlistPortRoundTripAndTombstoneVisibility() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val store = createRoomLibraryStorageStores(db).watchlist
            store.upsertBatch(
                listOf(
                    watchlistItem("m1", addedTimestamp = 1_000L),
                    watchlistItem("m2", addedTimestamp = 2_000L),
                    watchlistItem("other", profileId = "p2", addedTimestamp = 3_000L),
                ),
            )
            // addedTimestamp DESC, profile-scoped.
            assertEquals(
                listOf("m2", "m1"),
                store.observeWatchlist().first().map { it.mediaId },
            )
            assertEquals("Title m1", store.getWatchlistItem("m1")?.title)
            assertEquals(1, store.countWatchlist("m1"))
            assertNull(store.getWatchlistItem("other"))

            // REPLACE by (mediaId, profileId), not a second row.
            store.upsert(watchlistItem("m1", addedTimestamp = 4_000L))
            assertEquals(1, store.countWatchlist("m1"))
            assertEquals(
                listOf("m1", "m2"),
                store.observeWatchlist().first().map { it.mediaId },
            )

            // Status stamp is monotonic: now behind the row still
            // advances clientUpdatedAtMs by one and marks dirty.
            store.updateStatus("m1", status = "WATCHING", now = 500L)
            val updated = store.getRawItem("m1")
            assertEquals("WATCHING", updated?.status)
            assertTrue(updated?.isDirty == true)
            assertEquals(1_001L, updated?.clientUpdatedAtMs)

            // Empty batch is a no-op, never a clear.
            store.softDeleteBatch(emptyList(), now = 5_000L)
            assertEquals(2, store.observeWatchlist().first().size)

            store.softDeleteBatch(listOf("m1", "m2"), now = 6_000L)
            assertTrue(store.observeWatchlist().first().isEmpty())
            assertNull(store.getWatchlistItem("m1"))
            assertEquals(0, store.countWatchlist("m1"))
            val tombstone = store.getRawItem("m1")
            assertTrue(tombstone?.isDeleted == true)
            assertTrue(tombstone?.isDirty == true)
            assertEquals(6_000L, tombstone?.clientUpdatedAtMs)
            // Other profile untouched by the batch.
            assertEquals(
                listOf("other"),
                store.observeWatchlist(profileId = "p2").first().map { it.mediaId },
            )

            store.softDelete("other", profileId = "p2", now = 7_000L)
            assertTrue(store.observeWatchlist(profileId = "p2").first().isEmpty())
            assertTrue(store.getRawItem("other", profileId = "p2")?.isDeleted == true)
        } finally {
            db.close()
        }
    }

    @Test
    fun playbackPortContinueWatchingContract() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val store = createRoomLibraryStorageStores(db).playbackHistory
            val ep1 = playbackItem(
                "show",
                provider = "ProvA",
                seasonNumber = 1,
                episodeNumber = 1,
                lastWatchedTimestamp = 1_000L,
            )
            val ep2 = playbackItem(
                "show",
                provider = "ProvA",
                seasonNumber = 1,
                episodeNumber = 2,
                lastWatchedTimestamp = 2_000L,
            )
            val done = playbackItem(
                "film",
                provider = "ProvB",
                lastWatchedTimestamp = 3_000L,
                isCompleted = true,
            )
            val barelyStarted = playbackItem(
                "clip",
                lastWatchedTimestamp = 4_000L,
                currentPositionMs = 1_000L,
            )
            store.upsertBatch(listOf(ep1, ep2, done, barelyStarted))
            store.upsertBatch(emptyList())

            // Latest row per mediaId only; completed and
            // position <= 1000 rows excluded.
            assertEquals(
                listOf(ep2.id),
                store.observeContinueWatching().first().map { it.id },
            )
            // Provider match is case-insensitive; a non-matching
            // provider sees nothing.
            assertEquals(
                listOf(ep2.id),
                store.observeContinueWatching(provider = "prova").first().map { it.id },
            )
            assertTrue(
                store.observeContinueWatching(provider = "provb").first().isEmpty(),
            )
            assertEquals(
                listOf(done.id),
                store.observeCompleted().first().map { it.id },
            )
            assertEquals(4, store.observeHistory().first().size)
            assertEquals(60_000L, store.getProgress(ep1.id)?.currentPositionMs)

            // Dismiss removes the media from continue-watching but
            // keeps history rows.
            store.dismissMediaFromContinueWatching("show", now = 5_000L)
            assertTrue(store.observeContinueWatching().first().isEmpty())
            assertEquals(4, store.observeHistory().first().size)
            assertTrue(
                store.getProgress(ep2.id)?.isDismissedFromContinueWatching == true,
            )

            store.softDelete(ep2.id, now = 6_000L)
            assertNull(store.getProgress(ep2.id))
            val tombstone = store.getRawById(ep2.id)
            assertTrue(tombstone?.isDeleted == true)
            assertTrue(tombstone?.isDirty == true)
            assertEquals(6_000L, tombstone?.clientUpdatedAtMs)
        } finally {
            db.close()
        }
    }

    @Test
    fun downloadAuthPortRoundTrip() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val store = createRoomLibraryStorageStores(db).downloadAuthContext
            store.upsert(
                DownloadAuthContextEntity(
                    downloadId = "d1",
                    headersJson = "{}",
                    updatedAt = 1_000L,
                ),
            )
            store.upsert(
                DownloadAuthContextEntity(
                    downloadId = "d2",
                    headersJson = "{}",
                    updatedAt = 1_000L,
                ),
            )
            // REPLACE by downloadId.
            store.upsert(
                DownloadAuthContextEntity(
                    downloadId = "d1",
                    headersJson = "{}",
                    scraperId = "s1",
                    updatedAt = 2_000L,
                ),
            )
            assertEquals("s1", store.getByDownloadId("d1")?.scraperId)
            assertEquals(2_000L, store.getByDownloadId("d1")?.updatedAt)

            store.deleteByDownloadId("d1")
            assertNull(store.getByDownloadId("d1"))
            assertEquals("d2", store.getByDownloadId("d2")?.downloadId)

            store.clearAll()
            assertNull(store.getByDownloadId("d2"))
            assertNull(store.getByDownloadId("missing"))
        } finally {
            db.close()
        }
    }
}
