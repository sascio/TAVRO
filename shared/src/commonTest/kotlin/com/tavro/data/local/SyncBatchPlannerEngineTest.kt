// TAVRO sync batch planner + engine tests (Expert BO, round 16,
// sascio). Compile UNVERIFIED in staging; exact-head CI is the gate.
// Pins: push order/chunking/dedupe, ack silence-is-not-ack and
// ambiguous-is-rejected, pull merge/skip/backfill composition over
// BK policy, and the engine sequencing over BG ports with a fake
// transport (no auth surface to fake — the port has none).
package com.tavro.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncBatchPlannerEngineTest {

    private fun watchlist(
        mediaId: String = "m1",
        profileId: String = "default_user",
        posterUrl: String? = "p",
        rating: Double? = 8.0,
        isDirty: Boolean = true,
        isDeleted: Boolean = false,
        clientUpdatedAtMs: Long = 1_000L,
    ) = WatchlistEntity(
        mediaId = mediaId,
        profileId = profileId,
        title = "T",
        posterUrl = posterUrl,
        backdropUrl = "b",
        mediaType = "MOVIE",
        rating = rating,
        year = 2020,
        isDirty = isDirty,
        isDeleted = isDeleted,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    private fun playback(
        id: String = "default_user::default::m1",
        posterUrl: String? = "p",
        currentPositionMs: Long = 5_000L,
        lastWatchedTimestamp: Long = 1_000L,
        isCompleted: Boolean = false,
        isDirty: Boolean = true,
        isDeleted: Boolean = false,
        clientUpdatedAtMs: Long = 1_000L,
    ) = PlaybackHistoryEntity(
        id = id,
        mediaId = "m1",
        title = "T",
        episodeTitle = null,
        seasonNumber = null,
        episodeNumber = null,
        posterUrl = posterUrl,
        backdropUrl = "b",
        currentPositionMs = currentPositionMs,
        durationMs = 100_000L,
        lastWatchedTimestamp = lastWatchedTimestamp,
        isCompleted = isCompleted,
        isDirty = isDirty,
        isDeleted = isDeleted,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    // ---- Planner: push -------------------------------------------

    @Test
    fun watchlistPushChunksNewestFirstAndDedupesKeys() {
        val rows = (1..205).map {
            watchlist(mediaId = "m$it", clientUpdatedAtMs = it.toLong())
        } + watchlist(mediaId = "m205", clientUpdatedAtMs = 999L)
        val plan = SyncBatchPlanner.planWatchlistPush(rows)
        assertEquals(205, plan.rowCount)
        assertEquals(listOf(100, 100, 5), plan.batches.map { it.size })
        // Newest (the deduped m205 @999) pushes first.
        assertEquals("m205", plan.batches[0][0].mediaId)
        assertEquals(999L, plan.batches[0][0].clientUpdatedAtMs)
        assertTrue(SyncBatchPlanner.planWatchlistPush(emptyList()).isEmpty)
    }

    @Test
    fun playbackPushChunksAtFifty() {
        val rows = (1..120).map {
            playback(id = "id$it", clientUpdatedAtMs = it.toLong())
        }
        val plan = SyncBatchPlanner.planPlaybackPush(rows)
        assertEquals(listOf(50, 50, 20), plan.batches.map { it.size })
        assertEquals("id120", plan.batches[0][0].id)
    }

    @Test
    fun ackPlanSilenceIsNotAckAndAmbiguousIsRejected() {
        val batch = listOf(
            watchlist(mediaId = "a"),
            watchlist(mediaId = "b"),
            watchlist(mediaId = "c"),
            watchlist(mediaId = "d"),
        )
        val ack = SyncBatchPlanner.planWatchlistAck(
            pushedBatch = batch,
            acceptedKeys = setOf(
                "a" to "default_user",
                "d" to "default_user",
            ),
            rejectedKeys = setOf(
                "b" to "default_user",
                "d" to "default_user",
            ),
        )
        assertEquals(listOf("a"), ack.markCleanExact.map { it.mediaId })
        assertEquals(listOf("b", "d"), ack.rejected.map { it.mediaId })
        // "c" unmentioned: in neither list, stays dirty.
    }

    @Test
    fun rejectedAckOnlyWhenPresentRemotely() {
        val rejected = listOf(watchlist(mediaId = "a"), watchlist(mediaId = "b"))
        val toAck = SyncBatchPlanner.planRejectedWatchlistAck(
            rejected = rejected,
            remoteKeysPresent = setOf("a" to "default_user"),
        )
        assertEquals(listOf("a"), toAck.map { it.mediaId })
    }

    // ---- Planner: pull -------------------------------------------

    @Test
    fun watchlistPullInsertsAppliesSkipsAndBackfills() {
        val local = listOf(
            // Clean local yields to remote; remote poster null keeps local.
            watchlist(mediaId = "clean", isDirty = false, posterUrl = "local-p"),
            // Dirty newer local beats older remote; remote fills poster.
            watchlist(
                mediaId = "dirty",
                isDirty = true,
                posterUrl = null,
                rating = null,
                clientUpdatedAtMs = 5_000L,
            ),
            // Dirty tombstone never resurrected by older live remote.
            watchlist(
                mediaId = "gone",
                isDirty = true,
                isDeleted = true,
                clientUpdatedAtMs = 5_000L,
            ),
        )
        val remote = listOf(
            watchlist(mediaId = "new", isDirty = true),
            watchlist(
                mediaId = "clean",
                isDirty = true,
                posterUrl = null,
                clientUpdatedAtMs = 2_000L,
            ),
            watchlist(
                mediaId = "dirty",
                isDirty = false,
                posterUrl = "remote-p",
                clientUpdatedAtMs = 1_000L,
            ),
            watchlist(mediaId = "gone", isDirty = false, clientUpdatedAtMs = 1_000L),
        )
        val plan = SyncBatchPlanner.planWatchlistPull(local, remote)
        assertEquals(
            setOf("new", "clean"),
            plan.upserts.map { it.mediaId }.toSet(),
        )
        assertTrue(plan.upserts.all { !it.isDirty })
        assertEquals(
            "local-p",
            plan.upserts.first { it.mediaId == "clean" }.posterUrl,
        )
        assertEquals(
            setOf("dirty" to "default_user", "gone" to "default_user"),
            plan.skippedRemoteKeys.toSet(),
        )
        // Only the live dirty row backfills; tombstone never repaired.
        assertEquals(listOf("dirty"), plan.backfills.map { it.mediaId })
        assertEquals("remote-p", plan.backfills[0].posterUrl)
    }

    @Test
    fun playbackPullMergesStickyCompletionAndPreservesWatchClock() {
        val local = listOf(
            playback(
                isDirty = false,
                isCompleted = true,
                lastWatchedTimestamp = 9_000L,
                clientUpdatedAtMs = 9_000L,
            ),
        )
        // Newer remote tombstone: applies, but watch clock preserved
        // and tombstone's own completion flag stands.
        val remote = listOf(
            playback(
                isDirty = false,
                isDeleted = true,
                isCompleted = false,
                lastWatchedTimestamp = 10_000L,
                clientUpdatedAtMs = 10_000L,
            ),
        )
        val plan = SyncBatchPlanner.planPlaybackPull(local, remote)
        assertEquals(1, plan.upserts.size)
        val merged = plan.upserts[0]
        assertTrue(merged.isDeleted)
        assertFalse(merged.isDirty)
        assertEquals(9_000L, merged.lastWatchedTimestamp)
        assertEquals(10_000L, merged.clientUpdatedAtMs)
        assertFalse(merged.isCompleted)
    }

    // ---- Engine over fakes ---------------------------------------

    private class FakeWatchlistStore : WatchlistStore {
        val rows = mutableMapOf<Pair<String, String>, WatchlistEntity>()
        override fun observeWatchlist(
            profileId: String,
        ): Flow<List<WatchlistEntity>> = flowOf(rows.values.toList())
        override suspend fun getWatchlistItem(
            mediaId: String,
            profileId: String,
        ): WatchlistEntity? = rows[mediaId to profileId]
        override suspend fun getRawItem(
            mediaId: String,
            profileId: String,
        ): WatchlistEntity? = rows[mediaId to profileId]
        override suspend fun countWatchlist(
            mediaId: String,
            profileId: String,
        ): Int = if (rows.containsKey(mediaId to profileId)) 1 else 0
        override suspend fun upsert(item: WatchlistEntity) {
            rows[item.mediaId to item.profileId] = item
        }
        override suspend fun upsertBatch(items: List<WatchlistEntity>) {
            items.forEach { upsert(it) }
        }
        override suspend fun updateStatus(
            mediaId: String,
            status: String,
            profileId: String,
            now: Long,
        ) = Unit
        override suspend fun softDelete(
            mediaId: String,
            profileId: String,
            now: Long,
        ) = Unit
        override suspend fun softDeleteBatch(
            mediaIds: List<String>,
            profileId: String,
            now: Long,
        ) = Unit
    }

    private class FakePlaybackStore : PlaybackHistoryStore {
        val rows = mutableMapOf<String, PlaybackHistoryEntity>()
        override fun observeContinueWatching(
            provider: String?,
            profileId: String,
        ): Flow<List<PlaybackHistoryEntity>> = flowOf(rows.values.toList())
        override fun observeHistory(
            provider: String?,
            profileId: String,
        ): Flow<List<PlaybackHistoryEntity>> = flowOf(rows.values.toList())
        override fun observeCompleted(
            provider: String?,
            profileId: String,
        ): Flow<List<PlaybackHistoryEntity>> = flowOf(rows.values.toList())
        override suspend fun getProgress(
            id: String,
        ): PlaybackHistoryEntity? = rows[id]
        override suspend fun getRawById(
            id: String,
        ): PlaybackHistoryEntity? = rows[id]
        override suspend fun upsert(item: PlaybackHistoryEntity) {
            rows[item.id] = item
        }
        override suspend fun upsertBatch(items: List<PlaybackHistoryEntity>) {
            items.forEach { upsert(it) }
        }
        override suspend fun dismissMediaFromContinueWatching(
            mediaId: String,
            profileId: String,
            now: Long,
        ) = Unit
        override suspend fun softDelete(id: String, now: Long) = Unit
    }

    private class FakeWatchlistSyncStore(
        private val store: FakeWatchlistStore,
    ) : WatchlistSyncStore {
        val backfills = mutableListOf<SyncBatchPlanner.WatchlistBackfill>()
        override suspend fun getAllWatchlist(): List<WatchlistEntity> =
            store.rows.values.filterNot { it.isDeleted }
        override suspend fun getAllWatchlistIncludingDeleted(
            profileId: String,
        ): List<WatchlistEntity> =
            store.rows.values.filter { it.profileId == profileId }
        override suspend fun backfillArtwork(
            mediaId: String,
            profileId: String,
            posterUrl: String?,
            backdropUrl: String?,
            rating: Double?,
            year: Int?,
        ) {
            backfills += SyncBatchPlanner.WatchlistBackfill(
                mediaId, profileId, posterUrl, backdropUrl, rating, year,
            )
        }
        override suspend fun getDirtyRows(): List<WatchlistEntity> =
            store.rows.values.filter { it.isDirty }
        override suspend fun markClean(
            mediaIds: List<String>,
            profileId: String,
            upToTimestamp: Long,
        ) {
            mediaIds.forEach { mediaId ->
                val row = store.rows[mediaId to profileId] ?: return@forEach
                if (row.clientUpdatedAtMs <= upToTimestamp) {
                    store.rows[mediaId to profileId] = row.copy(isDirty = false)
                }
            }
        }
        override suspend fun markCleanExact(
            mediaId: String,
            profileId: String,
            expectedTimestamp: Long,
        ) {
            val row = store.rows[mediaId to profileId] ?: return
            if (row.clientUpdatedAtMs == expectedTimestamp) {
                store.rows[mediaId to profileId] = row.copy(isDirty = false)
            }
        }
    }

    private class FakePlaybackSyncStore(
        private val store: FakePlaybackStore,
    ) : PlaybackHistorySyncStore {
        override suspend fun getAllHistory(): List<PlaybackHistoryEntity> =
            store.rows.values.filterNot { it.isDeleted }
        override suspend fun getAllHistoryIncludingDeleted(
            profileId: String,
        ): List<PlaybackHistoryEntity> =
            store.rows.values.filter { it.profileId == profileId }
        override suspend fun backfillArtwork(
            id: String,
            posterUrl: String?,
            backdropUrl: String?,
        ) = Unit
        override suspend fun getDirtyRows(): List<PlaybackHistoryEntity> =
            store.rows.values.filter { it.isDirty }
        override suspend fun markClean(ids: List<String>, upToTimestamp: Long) {
            ids.forEach { id ->
                val row = store.rows[id] ?: return@forEach
                if (row.clientUpdatedAtMs <= upToTimestamp) {
                    store.rows[id] = row.copy(isDirty = false)
                }
            }
        }
        override suspend fun markCleanExact(
            id: String,
            expectedTimestamp: Long,
        ) {
            val row = store.rows[id] ?: return
            if (row.clientUpdatedAtMs == expectedTimestamp) {
                store.rows[id] = row.copy(isDirty = false)
            }
        }
    }

    private class FakeTransport : LibrarySyncTransport {
        var watchlistOutcome = LibrarySyncTransport.WatchlistPushOutcome(
            acceptedKeys = emptySet(),
            rejectedKeys = emptySet(),
        )
        var remoteWatchlist: List<WatchlistEntity> = emptyList()
        var pullWatchlistCalls = 0
        override suspend fun pushWatchlist(
            batch: List<WatchlistEntity>,
        ): LibrarySyncTransport.WatchlistPushOutcome = watchlistOutcome
        override suspend fun pushPlayback(
            batch: List<PlaybackHistoryEntity>,
        ): LibrarySyncTransport.PlaybackPushOutcome =
            LibrarySyncTransport.PlaybackPushOutcome(emptySet(), emptySet())
        override suspend fun pullWatchlist(
            profileId: String,
        ): List<WatchlistEntity> {
            pullWatchlistCalls++
            return remoteWatchlist
        }
        override suspend fun pullPlayback(
            profileId: String,
        ): List<PlaybackHistoryEntity> = emptyList()
    }

    private fun engine(
        watchlistStore: FakeWatchlistStore,
        playbackStore: FakePlaybackStore,
        transport: FakeTransport,
    ) = LibrarySyncEngine(
        watchlistStore = watchlistStore,
        playbackStore = playbackStore,
        watchlistSyncStore = FakeWatchlistSyncStore(watchlistStore),
        playbackSyncStore = FakePlaybackSyncStore(playbackStore),
        transport = transport,
    )

    @Test
    fun enginePushAcksAcceptedAndReconcilesRejectedPresentRemotely() =
        runTest {
            val watchlistStore = FakeWatchlistStore()
            watchlistStore.upsert(watchlist(mediaId = "a"))
            watchlistStore.upsert(watchlist(mediaId = "b"))
            watchlistStore.upsert(watchlist(mediaId = "c", isDirty = false))
            val transport = FakeTransport().apply {
                watchlistOutcome = LibrarySyncTransport.WatchlistPushOutcome(
                    acceptedKeys = setOf("a" to "default_user"),
                    rejectedKeys = setOf("b" to "default_user"),
                )
                remoteWatchlist = listOf(
                    watchlist(mediaId = "b", isDirty = false),
                )
            }
            val summary = engine(
                watchlistStore, FakePlaybackStore(), transport,
            ).pushAll(nowMs = 1_000_000L, lastRejectedReconcileAtMs = 0L)
            assertEquals(2, summary.watchlistPushed)
            // a accepted + b acked after reconcile shows it remotely.
            assertEquals(2, summary.watchlistAcked)
            assertEquals(1, summary.watchlistRejected)
            assertTrue(summary.rejectedReconcileRan)
            assertFalse(
                watchlistStore.rows.getValue("a" to "default_user").isDirty,
            )
            assertFalse(
                watchlistStore.rows.getValue("b" to "default_user").isDirty,
            )
        }

    @Test
    fun enginePushRejectedAbsentRemotelyStaysDirtyAndThrottleGates() =
        runTest {
            val watchlistStore = FakeWatchlistStore()
            watchlistStore.upsert(watchlist(mediaId = "b"))
            val transport = FakeTransport().apply {
                watchlistOutcome = LibrarySyncTransport.WatchlistPushOutcome(
                    acceptedKeys = emptySet(),
                    rejectedKeys = setOf("b" to "default_user"),
                )
                remoteWatchlist = emptyList()
            }
            val syncEngine = engine(
                watchlistStore, FakePlaybackStore(), transport,
            )
            // Inside the 5-minute throttle: no reconcile pull at all.
            val throttled = syncEngine.pushAll(
                nowMs = 60_000L,
                lastRejectedReconcileAtMs = 0L,
            )
            assertFalse(throttled.rejectedReconcileRan)
            assertEquals(0, transport.pullWatchlistCalls)
            assertTrue(
                watchlistStore.rows.getValue("b" to "default_user").isDirty,
            )
            // Past the throttle: reconcile runs, row absent remotely,
            // still dirty for the next push.
            val reconciled = syncEngine.pushAll(
                nowMs = 1_000_000L,
                lastRejectedReconcileAtMs = 0L,
            )
            assertTrue(reconciled.rejectedReconcileRan)
            assertEquals(0, reconciled.watchlistAcked)
            assertTrue(
                watchlistStore.rows.getValue("b" to "default_user").isDirty,
            )
        }

    @Test
    fun enginePullUpsertsCleanAndBackfillsSkipped() = runTest {
        val watchlistStore = FakeWatchlistStore()
        watchlistStore.upsert(
            watchlist(
                mediaId = "dirty",
                posterUrl = null,
                rating = null,
                clientUpdatedAtMs = 5_000L,
            ),
        )
        val transport = FakeTransport().apply {
            remoteWatchlist = listOf(
                watchlist(mediaId = "new", isDirty = true),
                watchlist(
                    mediaId = "dirty",
                    isDirty = false,
                    posterUrl = "remote-p",
                    clientUpdatedAtMs = 1_000L,
                ),
            )
        }
        val summary = engine(
            watchlistStore, FakePlaybackStore(), transport,
        ).pullAll()
        assertEquals(1, summary.watchlistUpserted)
        assertEquals(1, summary.watchlistBackfilled)
        assertEquals(1, summary.watchlistSkippedRemote)
        assertFalse(
            watchlistStore.rows.getValue("new" to "default_user").isDirty,
        )
        // Skipped dirty row untouched locally (backfill is port-side).
        assertTrue(
            watchlistStore.rows.getValue("dirty" to "default_user").isDirty,
        )
    }
}
