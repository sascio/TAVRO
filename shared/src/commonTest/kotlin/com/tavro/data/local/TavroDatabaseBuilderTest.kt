// Room builders/driver/migration slice (Expert AY, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// The runtime proof AU queued for this slice: in-memory
// BundledSQLiteDriver round-trips per DAO (insert / observe /
// soft-delete / dismiss) against the real KSP-generated impls, on
// every :shared target, before any real tavro_database file is opened
// by shared code. Plus literal guards pinning MIGRATION_7_8 and the
// destructive fallback range to TavroRoomSchemaPin / shipped :app, so
// a drive-by edit to either list turns this test red instead of
// stranding an install-over upgrade. headersJson below is a dummy
// "{}" — real values may carry Authorization headers and are never
// logged or asserted on (secret migration held).
package com.tavro.data.local

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TavroDatabaseBuilderTest {

    @Test
    fun migration7To8StatementsMatchPinVerbatim() {
        assertEquals(7, TAVRO_MIGRATION_7_8.startVersion)
        assertEquals(8, TAVRO_MIGRATION_7_8.endVersion)
        assertEquals(
            listOf(
                "ALTER TABLE playback_history ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE playback_history ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE playback_history ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE watchlist ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE watchlist ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE watchlist ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
            ),
            TAVRO_MIGRATION_7_8_STATEMENTS,
        )
    }

    @Test
    fun destructiveFallbackRangeMatchesPinVerbatim() {
        // 7 migrates, 8 is current: neither may ever join this list.
        assertEquals(listOf(1, 2, 3, 4, 5, 6), TAVRO_DESTRUCTIVE_FALLBACK_FROM_VERSIONS)
    }

    @Test
    fun watchlistInsertObserveSoftDeleteRoundTrip() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val dao = db.watchlistDao()
            dao.insert(
                WatchlistEntity(
                    mediaId = "m1",
                    title = "Title",
                    posterUrl = null,
                    backdropUrl = null,
                    mediaType = "MOVIE",
                    rating = null,
                    year = null,
                    addedTimestamp = 1_000L,
                    clientUpdatedAtMs = 1_000L,
                ),
            )
            assertEquals("Title", dao.getWatchlistItem(mediaId = "m1")?.title)
            assertEquals(1, dao.countWatchlist(mediaId = "m1"))
            assertEquals(listOf("m1"), dao.observeWatchlist().first().map { it.mediaId })
            assertTrue(dao.isWatchlisted(mediaId = "m1").first())

            dao.softDelete(mediaId = "m1", now = 2_000L)
            assertNull(dao.getWatchlistItem(mediaId = "m1"))
            assertEquals(0, dao.countWatchlist(mediaId = "m1"))
            assertTrue(dao.observeWatchlist().first().isEmpty())
            // Raw sync read still sees the tombstone, stamped dirty.
            val raw = dao.getRawItem(mediaId = "m1")
            assertTrue(raw?.isDeleted == true)
            assertTrue(raw?.isDirty == true)
            assertEquals(2_000L, raw?.clientUpdatedAtMs)
        } finally {
            db.close()
        }
    }

    @Test
    fun playbackUpsertDismissSoftDeleteRoundTrip() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val dao = db.playbackHistoryDao()
            val id = PlaybackHistoryEntity.buildId(provider = null, mediaId = "m1")
            dao.upsert(
                PlaybackHistoryEntity(
                    id = id,
                    mediaId = "m1",
                    title = "Title",
                    episodeTitle = null,
                    seasonNumber = null,
                    episodeNumber = null,
                    posterUrl = null,
                    backdropUrl = null,
                    currentPositionMs = 60_000L,
                    durationMs = 3_600_000L,
                    lastWatchedTimestamp = 1_000L,
                    clientUpdatedAtMs = 1_000L,
                ),
            )
            assertEquals(60_000L, dao.getProgress(id)?.currentPositionMs)
            assertEquals(
                listOf(id),
                dao.observeContinueWatching(provider = null).first().map { it.id },
            )

            dao.dismissFromContinueWatching(id = id, now = 2_000L)
            assertTrue(dao.observeContinueWatching(provider = null).first().isEmpty())
            assertTrue(dao.getProgress(id)?.isDismissedFromContinueWatching == true)

            dao.softDelete(id = id, now = 3_000L)
            assertNull(dao.getProgress(id))
            val raw = dao.getRawById(id)
            assertTrue(raw?.isDeleted == true)
            assertEquals(3_000L, raw?.clientUpdatedAtMs)
        } finally {
            db.close()
        }
    }

    @Test
    fun topTenAndDownloadAuthRoundTrips() = runTest {
        val db = inMemoryTavroDatabase()
        try {
            val topTen = db.topTenDao()
            topTen.insertOrUpdate(
                TopTenEntity(cacheKey = "k1", itemsJson = "[]", fetchedAtEpochMs = 1_000L),
            )
            assertEquals("[]", topTen.getByKey("k1")?.itemsJson)
            topTen.deleteByKey("k1")
            assertNull(topTen.getByKey("k1"))

            val downloads = db.downloadAuthContextDao()
            downloads.insert(
                DownloadAuthContextEntity(
                    downloadId = "d1",
                    headersJson = "{}",
                    updatedAt = 1_000L,
                ),
            )
            assertEquals("d1", downloads.getByDownloadId("d1")?.downloadId)
            downloads.deleteByDownloadId("d1")
            assertNull(downloads.getByDownloadId("d1"))
            assertFalse(downloads.getByDownloadId("missing") != null)
        } finally {
            db.close()
        }
    }
}
