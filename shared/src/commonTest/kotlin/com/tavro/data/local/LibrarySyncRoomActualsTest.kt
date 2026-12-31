// LibrarySyncPorts Room actuals tests (Expert BG, round 14, sascio).
// Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// Port-level proof over inMemoryTavroDatabase() (AY), seeding through
// BC's library ports and asserting through the sync ports over the
// same database instance — the composition S6a will bind. Pinned:
// dirty rows span all profiles and include tombstones, markCleanExact
// only acks the exact pushed stamp, batch markClean only acks stamps
// <= upToTimestamp, empty batch ack is a no-op, backfill fills only
// missing artwork on live rows and never dirties or re-stamps, and
// all-including-deleted is profile-scoped while getAll* is not.
// getDirtyRows order is never asserted (shipped query has no ORDER BY).
package com.tavro.data.local

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibrarySyncRoomActualsTest {

    private fun watchlistItem(
        mediaId: String,
        profileId: String = "default_user",
        posterUrl: String? = null,
        rating: Double? = null,
        addedTimestamp: Long = 1_000L,
        isDirty: Boolean = true,
        clientUpdatedAtMs: Long = 1_000L,
    ): WatchlistEntity = WatchlistEntity(
        mediaId = mediaId,
        profileId = profileId,
        title = "Title $mediaId",
        posterUrl = posterUrl,
        backdropUrl = null,
        mediaType = "MOVIE",
        rating = rating,
        year = null,
        addedTimestamp = addedTimestamp,
        isDirty = isDirty,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    private fun playbackItem(
        mediaId: String,
        posterUrl: String? = null,
        lastWatchedTimestamp: Long = 1_000L,
        profileId: String = "default_user",
        isDirty: Boolean = true,
        clientUpdatedAtMs: Long = 1_000L,
    ): PlaybackHistoryEntity = PlaybackHistoryEntity(
        id = PlaybackHistoryEntity.buildId(
            provider = null,
            mediaId = mediaId,
            profileId = profileId,
        ),
        mediaId = mediaId,
        title = "Title $mediaId",
        episodeTitle = null,
        seasonNumber = null,
        episodeNumber = null,
        posterUrl = posterUrl,
        backdropUrl = null,
        currentPositionMs = 60_000L,
        durationMs = 3_600_000L,
        lastWatchedTimestamp = lastWatchedTimestamp,
        profileId = profileId,
        isDirty = isDirty,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    @Test
    fun watchlistSyncDirtyCleanAndBackfillContract() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val library = createRoomLibraryStorageStores(db).watchlist
            val sync = createRoomLibrarySyncStores(db).watchlist
            library.upsertBatch(
                listOf(
                    watchlistItem("m1", addedTimestamp = 1_000L),
                    watchlistItem(
                        "m2",
                        posterUrl = "p2",
                        rating = 8.0,
                        addedTimestamp = 2_000L,
                        isDirty = false,
                        clientUpdatedAtMs = 2_000L,
                    ),
                    watchlistItem(
                        "other",
                        profileId = "p2",
                        addedTimestamp = 3_000L,
                        clientUpdatedAtMs = 3_000L,
                    ),
                    watchlistItem("m3", addedTimestamp = 500L),
                ),
            )
            library.softDelete("m3", now = 4_000L)

            // Dirty = all profiles, tombstone included, clean excluded.
            assertEquals(
                setOf("m1", "other", "m3"),
                sync.getDirtyRows().map { it.mediaId }.toSet(),
            )
            // getAll: live rows, all profiles, addedTimestamp DESC.
            assertEquals(
                listOf("other", "m2", "m1"),
                sync.getAllWatchlist().map { it.mediaId },
            )
            // Including-deleted: profile-scoped, tombstone visible.
            assertEquals(
                listOf("m2", "m1", "m3"),
                sync.getAllWatchlistIncludingDeleted().map { it.mediaId },
            )

            // Exact ack: a stale expected stamp must not clear dirty.
            sync.markCleanExact("m1", expectedTimestamp = 999L)
            assertTrue(sync.getDirtyRows().any { it.mediaId == "m1" })
            sync.markCleanExact("m1", expectedTimestamp = 1_000L)
            assertEquals(
                setOf("other", "m3"),
                sync.getDirtyRows().map { it.mediaId }.toSet(),
            )

            // Batch ack: stamp newer than upToTimestamp stays dirty;
            // empty batch is a no-op, never a profile-wide clear.
            sync.markClean(emptyList(), profileId = "p2", upToTimestamp = 9_000L)
            sync.markClean(listOf("other"), profileId = "p2", upToTimestamp = 2_999L)
            assertEquals(
                setOf("other", "m3"),
                sync.getDirtyRows().map { it.mediaId }.toSet(),
            )
            sync.markClean(listOf("other"), profileId = "p2", upToTimestamp = 3_000L)
            assertEquals(
                setOf("m3"),
                sync.getDirtyRows().map { it.mediaId }.toSet(),
            )

            // Backfill never overwrites, fills only missing fields,
            // and does not dirty or re-stamp a clean row.
            sync.backfillArtwork(
                mediaId = "m2",
                profileId = "default_user",
                posterUrl = "new-poster",
                backdropUrl = "b2",
                rating = 1.0,
                year = 2020,
            )
            val m2 = library.getRawItem("m2")
            assertEquals("p2", m2?.posterUrl)
            assertEquals("b2", m2?.backdropUrl)
            assertEquals(8.0, m2?.rating)
            assertEquals(2020, m2?.year)
            assertTrue(m2?.isDirty == false)
            assertEquals(2_000L, m2?.clientUpdatedAtMs)

            // Backfill fills a missing poster without re-dirtying.
            sync.backfillArtwork(
                mediaId = "m1",
                profileId = "default_user",
                posterUrl = "p1",
                backdropUrl = null,
                rating = 7.5,
                year = null,
            )
            val m1 = library.getRawItem("m1")
            assertEquals("p1", m1?.posterUrl)
            assertEquals(7.5, m1?.rating)
            assertTrue(m1?.isDirty == false)
            assertEquals(1_000L, m1?.clientUpdatedAtMs)

            // Backfill does not touch a tombstone.
            sync.backfillArtwork(
                mediaId = "m3",
                profileId = "default_user",
                posterUrl = "p3",
                backdropUrl = null,
                rating = null,
                year = null,
            )
            assertNull(library.getRawItem("m3")?.posterUrl)

            // Acking the tombstone at its stamp empties the dirty set;
            // the tombstone row itself survives (no hard delete here).
            sync.markClean(listOf("m3"), upToTimestamp = 4_000L)
            assertTrue(sync.getDirtyRows().isEmpty())
            assertTrue(library.getRawItem("m3")?.isDeleted == true)
        } finally {
            db.close()
        }
    }

    @Test
    fun playbackSyncDirtyCleanAndBackfillContract() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val library = createRoomLibraryStorageStores(db).playbackHistory
            val sync = createRoomLibrarySyncStores(db).playbackHistory
            val h1 = playbackItem("show", lastWatchedTimestamp = 1_000L)
            val h2 = playbackItem(
                "film",
                posterUrl = "pf",
                lastWatchedTimestamp = 2_000L,
                isDirty = false,
                clientUpdatedAtMs = 2_000L,
            )
            val other = playbackItem(
                "other",
                lastWatchedTimestamp = 3_000L,
                profileId = "p2",
                clientUpdatedAtMs = 3_000L,
            )
            val h3 = playbackItem("clip", lastWatchedTimestamp = 500L)
            library.upsertBatch(listOf(h1, h2, other, h3))
            library.softDelete(h3.id, now = 4_000L)

            // Dirty = all profiles, tombstone included, clean excluded.
            assertEquals(
                setOf(h1.id, other.id, h3.id),
                sync.getDirtyRows().map { it.id }.toSet(),
            )
            // getAll: live rows, all profiles, lastWatched DESC.
            assertEquals(
                listOf(other.id, h2.id, h1.id),
                sync.getAllHistory().map { it.id },
            )
            // Including-deleted: profile-scoped, tombstone visible.
            assertEquals(
                listOf(h2.id, h1.id, h3.id),
                sync.getAllHistoryIncludingDeleted().map { it.id },
            )

            // Exact ack: stale expected stamp must not clear dirty.
            sync.markCleanExact(h1.id, expectedTimestamp = 999L)
            assertTrue(sync.getDirtyRows().any { it.id == h1.id })
            sync.markCleanExact(h1.id, expectedTimestamp = 1_000L)
            assertEquals(
                setOf(other.id, h3.id),
                sync.getDirtyRows().map { it.id }.toSet(),
            )

            // Batch ack: newer stamp stays dirty; empty is a no-op.
            sync.markClean(emptyList(), upToTimestamp = 9_000L)
            sync.markClean(listOf(other.id), upToTimestamp = 2_999L)
            assertEquals(
                setOf(other.id, h3.id),
                sync.getDirtyRows().map { it.id }.toSet(),
            )
            sync.markClean(listOf(other.id), upToTimestamp = 3_000L)
            assertEquals(
                setOf(h3.id),
                sync.getDirtyRows().map { it.id }.toSet(),
            )

            // Backfill never overwrites and does not dirty/re-stamp.
            sync.backfillArtwork(h2.id, posterUrl = "new", backdropUrl = "bf")
            val film = library.getRawById(h2.id)
            assertEquals("pf", film?.posterUrl)
            assertEquals("bf", film?.backdropUrl)
            assertTrue(film?.isDirty == false)
            assertEquals(2_000L, film?.clientUpdatedAtMs)

            sync.backfillArtwork(h1.id, posterUrl = "ps", backdropUrl = null)
            val show = library.getRawById(h1.id)
            assertEquals("ps", show?.posterUrl)
            assertTrue(show?.isDirty == false)
            assertEquals(1_000L, show?.clientUpdatedAtMs)

            // Backfill does not touch a tombstone.
            sync.backfillArtwork(h3.id, posterUrl = "pc", backdropUrl = null)
            assertNull(library.getRawById(h3.id)?.posterUrl)

            // Acking the tombstone empties dirty; row survives.
            sync.markClean(listOf(h3.id), upToTimestamp = 4_000L)
            assertTrue(sync.getDirtyRows().isEmpty())
            assertTrue(library.getRawById(h3.id)?.isDeleted == true)
        } finally {
            db.close()
        }
    }
}
