// TAVRO library sync engine skeleton (Expert BO, round 16, sascio).
// Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// BK's named next candidate: an engine over BG's sync ports + BK's
// reconciliation policy, with the transport behind a port so
// commonTest can drive it with a fake. The transport port moves
// ROWS ONLY — no account, token or identity parameter exists on it,
// so nothing here can bind the held identity families; whichever
// slice later adapts the shipped Supabase transport supplies auth
// inside its own actual, out of this surface.
//
// Composition, no new rules: SyncBatchPlanner decides batches,
// merges and acks (delegating conflict rules to
// SyncReconciliationPolicy); this class only sequences port calls —
// read dirty -> plan -> push batch -> ack exact / collect rejected
// -> throttled reconcile -> ack present-remotely; pull -> plan ->
// upsert merged clean -> backfill skipped rows' missing artwork.
//
// Declaring this wires nothing: no DI binding (S6a held), no entry
// install, no database opened, no scheduler/cooldown/watermark
// (transport-adjacent, excluded as BK excluded them). :app remains
// sole sync engine until the rewire slice binds this.
package com.tavro.data.local

/** Row transport for library sync. Implementations own their auth;
 *  this surface deliberately cannot express it. Push outcomes are
 *  per-key: accepted keys ack clean, rejected keys (server
 *  timestamp guard) stay dirty, unmentioned keys stay dirty too. */
interface LibrarySyncTransport {
    data class WatchlistPushOutcome(
        val acceptedKeys: Set<Pair<String, String>>,
        val rejectedKeys: Set<Pair<String, String>>,
    )

    data class PlaybackPushOutcome(
        val acceptedIds: Set<String>,
        val rejectedIds: Set<String>,
    )

    suspend fun pushWatchlist(
        batch: List<WatchlistEntity>,
    ): WatchlistPushOutcome

    suspend fun pushPlayback(
        batch: List<PlaybackHistoryEntity>,
    ): PlaybackPushOutcome

    /** All remote watchlist rows for [profileId], tombstones
     *  included — reconciliation needs remote deletes visible. */
    suspend fun pullWatchlist(
        profileId: String,
    ): List<WatchlistEntity>

    suspend fun pullPlayback(
        profileId: String,
    ): List<PlaybackHistoryEntity>
}

/** Counts from one engine pass, for caller logging/status. No row
 *  content: titles/artwork never ride a summary. */
data class LibrarySyncSummary(
    val watchlistPushed: Int = 0,
    val watchlistAcked: Int = 0,
    val watchlistRejected: Int = 0,
    val playbackPushed: Int = 0,
    val playbackAcked: Int = 0,
    val playbackRejected: Int = 0,
    val watchlistUpserted: Int = 0,
    val watchlistBackfilled: Int = 0,
    val watchlistSkippedRemote: Int = 0,
    val playbackUpserted: Int = 0,
    val playbackBackfilled: Int = 0,
    val playbackSkippedRemote: Int = 0,
    /** True when this pass ran the rejected-row reconcile pull;
     *  the caller persists its last-reconcile stamp then. */
    val rejectedReconcileRan: Boolean = false,
)

class LibrarySyncEngine(
    private val watchlistStore: WatchlistStore,
    private val playbackStore: PlaybackHistoryStore,
    private val watchlistSyncStore: WatchlistSyncStore,
    private val playbackSyncStore: PlaybackHistorySyncStore,
    private val transport: LibrarySyncTransport,
) {

    /** Push every dirty row (all profiles, tombstones included —
     *  the BG port semantics), acking accepted rows by exact
     *  snapshot stamp so an edit made while its batch was in
     *  flight stays dirty. Rejected rows reconcile once per
     *  throttle window: [nowMs] / [lastRejectedReconcileAtMs] are
     *  caller-owned (no clock read here); when the summary says
     *  the reconcile ran, the caller updates its stamp.
     *
     *  A transport throw propagates: batches already acked stay
     *  acked, the failed and later batches stay dirty, and the
     *  next pass re-plans from storage. No retry is invented. */
    suspend fun pushAll(
        nowMs: Long,
        lastRejectedReconcileAtMs: Long,
    ): LibrarySyncSummary {
        var summary = LibrarySyncSummary()

        val watchlistPlan = SyncBatchPlanner.planWatchlistPush(
            watchlistSyncStore.getDirtyRows(),
        )
        val rejectedWatchlist = mutableListOf<WatchlistEntity>()
        for (batch in watchlistPlan.batches) {
            val outcome = transport.pushWatchlist(batch)
            val ack = SyncBatchPlanner.planWatchlistAck(
                pushedBatch = batch,
                acceptedKeys = outcome.acceptedKeys,
                rejectedKeys = outcome.rejectedKeys,
            )
            for (row in ack.markCleanExact) {
                watchlistSyncStore.markCleanExact(
                    mediaId = row.mediaId,
                    profileId = row.profileId,
                    expectedTimestamp = row.clientUpdatedAtMs,
                )
            }
            rejectedWatchlist += ack.rejected
            summary = summary.copy(
                watchlistPushed = summary.watchlistPushed + batch.size,
                watchlistAcked =
                    summary.watchlistAcked + ack.markCleanExact.size,
                watchlistRejected =
                    summary.watchlistRejected + ack.rejected.size,
            )
        }

        val playbackPlan = SyncBatchPlanner.planPlaybackPush(
            playbackSyncStore.getDirtyRows(),
        )
        val rejectedPlayback = mutableListOf<PlaybackHistoryEntity>()
        for (batch in playbackPlan.batches) {
            val outcome = transport.pushPlayback(batch)
            val ack = SyncBatchPlanner.planPlaybackAck(
                pushedBatch = batch,
                acceptedIds = outcome.acceptedIds,
                rejectedIds = outcome.rejectedIds,
            )
            for (row in ack.markCleanExact) {
                playbackSyncStore.markCleanExact(
                    id = row.id,
                    expectedTimestamp = row.clientUpdatedAtMs,
                )
            }
            rejectedPlayback += ack.rejected
            summary = summary.copy(
                playbackPushed = summary.playbackPushed + batch.size,
                playbackAcked =
                    summary.playbackAcked + ack.markCleanExact.size,
                playbackRejected =
                    summary.playbackRejected + ack.rejected.size,
            )
        }

        val shouldReconcile =
            SyncReconciliationPolicy.shouldReconcileRejected(
                hasRejectedRows =
                    rejectedWatchlist.isNotEmpty() ||
                        rejectedPlayback.isNotEmpty(),
                nowMs = nowMs,
                lastRejectedReconcileAtMs = lastRejectedReconcileAtMs,
            )
        if (shouldReconcile) {
            summary = reconcileRejected(
                summary = summary,
                rejectedWatchlist = rejectedWatchlist,
                rejectedPlayback = rejectedPlayback,
            )
        }
        return summary
    }

    /** Rejected rows ack only when the reconcile pull shows them
     *  present remotely (server copy at least as new); absent rows
     *  stay dirty. Pulls are per distinct rejected profile. */
    private suspend fun reconcileRejected(
        summary: LibrarySyncSummary,
        rejectedWatchlist: List<WatchlistEntity>,
        rejectedPlayback: List<PlaybackHistoryEntity>,
    ): LibrarySyncSummary {
        var result = summary.copy(rejectedReconcileRan = true)

        if (rejectedWatchlist.isNotEmpty()) {
            val remoteKeys = mutableSetOf<Pair<String, String>>()
            for (profileId in rejectedWatchlist.map { it.profileId }.distinct()) {
                remoteKeys += transport.pullWatchlist(profileId)
                    .map { it.mediaId to it.profileId }
            }
            val toAck = SyncBatchPlanner.planRejectedWatchlistAck(
                rejected = rejectedWatchlist,
                remoteKeysPresent = remoteKeys,
            )
            for (row in toAck) {
                watchlistSyncStore.markCleanExact(
                    mediaId = row.mediaId,
                    profileId = row.profileId,
                    expectedTimestamp = row.clientUpdatedAtMs,
                )
            }
            result = result.copy(
                watchlistAcked = result.watchlistAcked + toAck.size,
            )
        }

        if (rejectedPlayback.isNotEmpty()) {
            val remoteIds = mutableSetOf<String>()
            for (profileId in rejectedPlayback.map { it.profileId }.distinct()) {
                remoteIds += transport.pullPlayback(profileId).map { it.id }
            }
            val toAck = SyncBatchPlanner.planRejectedPlaybackAck(
                rejected = rejectedPlayback,
                remoteIdsPresent = remoteIds,
            )
            for (row in toAck) {
                playbackSyncStore.markCleanExact(
                    id = row.id,
                    expectedTimestamp = row.clientUpdatedAtMs,
                )
            }
            result = result.copy(
                playbackAcked = result.playbackAcked + toAck.size,
            )
        }
        return result
    }

    /** Pull [profileId] and apply the planner's verdicts: merged
     *  rows upsert clean through the library stores (REPLACE +
     *  caller-set stamps stay in one place, per BG), skipped rows
     *  get fill-only-missing artwork backfill through the sync
     *  ports (no-echo: dirty/stamp untouched). Local input includes
     *  tombstones so a stale remote row cannot resurrect a delete. */
    suspend fun pullAll(
        profileId: String = "default_user",
    ): LibrarySyncSummary {
        val watchlistPlan = SyncBatchPlanner.planWatchlistPull(
            localRowsIncludingDeleted =
                watchlistSyncStore.getAllWatchlistIncludingDeleted(profileId),
            remoteRows = transport.pullWatchlist(profileId),
        )
        if (watchlistPlan.upserts.isNotEmpty()) {
            watchlistStore.upsertBatch(watchlistPlan.upserts)
        }
        for (backfill in watchlistPlan.backfills) {
            watchlistSyncStore.backfillArtwork(
                mediaId = backfill.mediaId,
                profileId = backfill.profileId,
                posterUrl = backfill.posterUrl,
                backdropUrl = backfill.backdropUrl,
                rating = backfill.rating,
                year = backfill.year,
            )
        }

        val playbackPlan = SyncBatchPlanner.planPlaybackPull(
            localRowsIncludingDeleted =
                playbackSyncStore.getAllHistoryIncludingDeleted(profileId),
            remoteRows = transport.pullPlayback(profileId),
        )
        if (playbackPlan.upserts.isNotEmpty()) {
            playbackStore.upsertBatch(playbackPlan.upserts)
        }
        for (backfill in playbackPlan.backfills) {
            playbackSyncStore.backfillArtwork(
                id = backfill.id,
                posterUrl = backfill.posterUrl,
                backdropUrl = backfill.backdropUrl,
            )
        }

        return LibrarySyncSummary(
            watchlistUpserted = watchlistPlan.upserts.size,
            watchlistBackfilled = watchlistPlan.backfills.size,
            watchlistSkippedRemote = watchlistPlan.skippedRemoteKeys.size,
            playbackUpserted = playbackPlan.upserts.size,
            playbackBackfilled = playbackPlan.backfills.size,
            playbackSkippedRemote = playbackPlan.skippedRemoteIds.size,
        )
    }
}
