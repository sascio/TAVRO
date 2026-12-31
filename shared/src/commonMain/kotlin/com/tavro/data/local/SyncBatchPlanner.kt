// TAVRO sync batch planning, pure commonMain (Expert BO, round 16,
// sascio). Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// BK (round 15, landed Big14 4e80bf2) restated the shipped conflict
// rules as SyncReconciliationPolicy decisions; BG (round 14) gave the
// sync-only storage ports. This slice is the planning layer between
// them: given dirty local rows it produces ordered push batches,
// given local + remote rows it produces a pull plan (merged rows to
// upsert, rows to skip, artwork backfills to run), and given push
// outcomes it produces the ack plan. Every rule is delegated to
// SyncReconciliationPolicy — the planner invents no conflict rule,
// it only groups, orders, chunks and pairs rows by primary key.
//
// Pure values in, plan out: no I/O, no transport, no token/identity,
// no clock (callers pass stamps). Executing a plan is
// LibrarySyncEngine's job; wiring either is still gated (DI S6a /
// entry install held), and :app remains sole sync engine until then.
package com.tavro.data.local

object SyncBatchPlanner {

    // ---- Push planning -------------------------------------------

    /** One ordered, chunked push: batches in send order, each batch
     *  a snapshot list. [rowCount] is the total dirty rows planned;
     *  an empty plan has zero batches and must not hit transport. */
    data class PushPlan<T>(
        val batches: List<List<T>>,
    ) {
        val rowCount: Int get() = batches.sumOf { it.size }
        val isEmpty: Boolean get() = batches.isEmpty()
    }

    /** Watchlist push plan: newest first (policy sort), chunked at
     *  the shipped 100. Duplicate (mediaId, profileId) keys collapse
     *  to the newest-stamped row before chunking — the DAO primary
     *  key makes duplicates impossible from storage, but a caller
     *  merging dirty sets must never push the same key twice in one
     *  run, where the second ack could clean the first's edit. */
    fun planWatchlistPush(
        dirtyRows: List<WatchlistEntity>,
    ): PushPlan<WatchlistEntity> {
        val deduped = dirtyRows
            .groupBy { it.mediaId to it.profileId }
            .values
            .map { group -> group.maxBy { it.clientUpdatedAtMs } }
        return PushPlan(
            SyncReconciliationPolicy.sortDirtyWatchlistForPush(deduped)
                .chunked(SyncReconciliationPolicy.WATCHLIST_PUSH_CHUNK_SIZE),
        )
    }

    /** Playback push plan: newest first (policy sort, 0-stamp falls
     *  back to last-watched), chunked at the shipped 50, duplicate
     *  ids collapsed to the newest effective stamp. */
    fun planPlaybackPush(
        dirtyRows: List<PlaybackHistoryEntity>,
    ): PushPlan<PlaybackHistoryEntity> {
        val deduped = dirtyRows
            .groupBy { it.id }
            .values
            .map { group ->
                group.maxBy {
                    SyncReconciliationPolicy.effectiveLocalTimestampMs(
                        it.clientUpdatedAtMs,
                        it.lastWatchedTimestamp,
                    )
                }
            }
        return PushPlan(
            SyncReconciliationPolicy.sortDirtyPlaybackForPush(deduped)
                .chunked(SyncReconciliationPolicy.PLAYBACK_PUSH_CHUNK_SIZE),
        )
    }

    // ---- Push outcome -> ack planning ----------------------------

    /** Ack plan for one pushed batch. [markCleanExact] rows were
     *  accepted and ack by their exact snapshot stamp; [rejected]
     *  rows stay dirty pending the throttled reconcile. Rows the
     *  transport said nothing about appear in neither list — silence
     *  is never an ack. */
    data class WatchlistAckPlan(
        val markCleanExact: List<WatchlistEntity>,
        val rejected: List<WatchlistEntity>,
    )

    data class PlaybackAckPlan(
        val markCleanExact: List<PlaybackHistoryEntity>,
        val rejected: List<PlaybackHistoryEntity>,
    )

    /** [acceptedKeys] are (mediaId, profileId) pairs the server
     *  accepted; [rejectedKeys] pairs it rejected on the timestamp
     *  guard. A key in both lists is treated as rejected — when the
     *  outcome is ambiguous the row stays dirty and re-pushes. */
    fun planWatchlistAck(
        pushedBatch: List<WatchlistEntity>,
        acceptedKeys: Set<Pair<String, String>>,
        rejectedKeys: Set<Pair<String, String>>,
    ): WatchlistAckPlan {
        val accepted = mutableListOf<WatchlistEntity>()
        val rejected = mutableListOf<WatchlistEntity>()
        for (row in pushedBatch) {
            val key = row.mediaId to row.profileId
            when {
                key in rejectedKeys -> rejected += row
                key in acceptedKeys -> accepted += row
            }
        }
        return WatchlistAckPlan(accepted, rejected)
    }

    /** Playback mirror of [planWatchlistAck], keyed by row id. */
    fun planPlaybackAck(
        pushedBatch: List<PlaybackHistoryEntity>,
        acceptedIds: Set<String>,
        rejectedIds: Set<String>,
    ): PlaybackAckPlan {
        val accepted = mutableListOf<PlaybackHistoryEntity>()
        val rejected = mutableListOf<PlaybackHistoryEntity>()
        for (row in pushedBatch) {
            when {
                row.id in rejectedIds -> rejected += row
                row.id in acceptedIds -> accepted += row
            }
        }
        return PlaybackAckPlan(accepted, rejected)
    }

    /** After the throttled reconcile pull, a rejected row acks only
     *  if the reconcile shows it present remotely (policy rule);
     *  absent rows stay dirty for the next push. Returns the rows
     *  to markCleanExact by snapshot stamp. */
    fun planRejectedWatchlistAck(
        rejected: List<WatchlistEntity>,
        remoteKeysPresent: Set<Pair<String, String>>,
    ): List<WatchlistEntity> = rejected.filter { row ->
        SyncReconciliationPolicy.decideRejectedAfterReconcile(
            presentInRemote = (row.mediaId to row.profileId) in remoteKeysPresent,
        ) == SyncReconciliationPolicy.RejectedRowAction.MARK_CLEAN_EXACT
    }

    fun planRejectedPlaybackAck(
        rejected: List<PlaybackHistoryEntity>,
        remoteIdsPresent: Set<String>,
    ): List<PlaybackHistoryEntity> = rejected.filter { row ->
        SyncReconciliationPolicy.decideRejectedAfterReconcile(
            presentInRemote = row.id in remoteIdsPresent,
        ) == SyncReconciliationPolicy.RejectedRowAction.MARK_CLEAN_EXACT
    }

    // ---- Pull planning: watchlist --------------------------------

    /** One artwork/metadata backfill the executor runs through the
     *  BG sync port (fill-only-missing, no-echo). */
    data class WatchlistBackfill(
        val mediaId: String,
        val profileId: String,
        val posterUrl: String?,
        val backdropUrl: String?,
        val rating: Double?,
        val year: Int?,
    )

    /** Pull plan: [upserts] are merged rows stored clean,
     *  [backfills] repair local rows the remote did not replace,
     *  [skippedRemoteKeys] are remote rows local state beat (dirty
     *  newer local / dirty tombstone) — they stay for push to win. */
    data class WatchlistPullPlan(
        val upserts: List<WatchlistEntity>,
        val backfills: List<WatchlistBackfill>,
        val skippedRemoteKeys: List<Pair<String, String>>,
    )

    /** Pair remote rows with local rows (INCLUDING tombstones —
     *  the caller reads them via the BG port) by primary key and
     *  decide per row. No local row: remote inserts clean. Local
     *  row: policy apply/skip; applied rows merge remote-over-local
     *  artwork/metadata (preferRemote) and store isDirty = false;
     *  skipped rows may still yield a backfill when the remote
     *  carries artwork the local row lacks. Duplicate remote keys
     *  collapse to the newest stamp, same as push. */
    fun planWatchlistPull(
        localRowsIncludingDeleted: List<WatchlistEntity>,
        remoteRows: List<WatchlistEntity>,
    ): WatchlistPullPlan {
        val localByKey = localRowsIncludingDeleted
            .associateBy { it.mediaId to it.profileId }
        val dedupedRemote = remoteRows
            .groupBy { it.mediaId to it.profileId }
            .values
            .map { group -> group.maxBy { it.clientUpdatedAtMs } }

        val upserts = mutableListOf<WatchlistEntity>()
        val backfills = mutableListOf<WatchlistBackfill>()
        val skipped = mutableListOf<Pair<String, String>>()

        for (remote in dedupedRemote) {
            val local = localByKey[remote.mediaId to remote.profileId]
            if (local == null) {
                upserts += remote.copy(isDirty = false)
                continue
            }
            val apply = SyncReconciliationPolicy.shouldApplyRemoteWatchlist(
                localIsDirty = local.isDirty,
                localIsDeleted = local.isDeleted,
                localClientUpdatedAtMs = local.clientUpdatedAtMs,
                remoteIsDeleted = remote.isDeleted,
                remoteClientUpdatedAtMs = remote.clientUpdatedAtMs,
            )
            if (apply) {
                upserts += remote.copy(
                    posterUrl = SyncReconciliationPolicy.preferRemote(
                        remote.posterUrl, local.posterUrl,
                    ),
                    backdropUrl = SyncReconciliationPolicy.preferRemote(
                        remote.backdropUrl, local.backdropUrl,
                    ),
                    rating = SyncReconciliationPolicy.preferRemote(
                        remote.rating, local.rating,
                    ),
                    year = SyncReconciliationPolicy.preferRemote(
                        remote.year, local.year,
                    ),
                    isDirty = false,
                )
            } else {
                skipped += remote.mediaId to remote.profileId
                val backfill = SyncReconciliationPolicy.decideWatchlistBackfill(
                    local = local,
                    sourcePosterUrl = remote.posterUrl,
                    sourceBackdropUrl = remote.backdropUrl,
                    sourceRating = remote.rating,
                    sourceYear = remote.year,
                )
                if (backfill ==
                    SyncReconciliationPolicy.BackfillAction.BACKFILL
                ) {
                    backfills += WatchlistBackfill(
                        mediaId = local.mediaId,
                        profileId = local.profileId,
                        posterUrl = remote.posterUrl,
                        backdropUrl = remote.backdropUrl,
                        rating = remote.rating,
                        year = remote.year,
                    )
                }
            }
        }
        return WatchlistPullPlan(upserts, backfills, skipped)
    }

    // ---- Pull planning: playback ---------------------------------

    data class PlaybackBackfill(
        val id: String,
        val posterUrl: String?,
        val backdropUrl: String?,
    )

    data class PlaybackPullPlan(
        val upserts: List<PlaybackHistoryEntity>,
        val backfills: List<PlaybackBackfill>,
        val skippedRemoteIds: List<String>,
    )

    /** Playback mirror of [planWatchlistPull]. The comparison stamp
     *  is the local EFFECTIVE stamp (max of edit / last-watched);
     *  applied rows preserve the local watch clock across a remote
     *  tombstone/dismissal, never move the merged stamp backwards,
     *  keep completion sticky, and store isDirty = false — all via
     *  the BK merge helpers, restated here only as composition. */
    fun planPlaybackPull(
        localRowsIncludingDeleted: List<PlaybackHistoryEntity>,
        remoteRows: List<PlaybackHistoryEntity>,
    ): PlaybackPullPlan {
        val localById = localRowsIncludingDeleted.associateBy { it.id }
        val dedupedRemote = remoteRows
            .groupBy { it.id }
            .values
            .map { group ->
                group.maxBy {
                    SyncReconciliationPolicy.effectiveLocalTimestampMs(
                        it.clientUpdatedAtMs,
                        it.lastWatchedTimestamp,
                    )
                }
            }

        val upserts = mutableListOf<PlaybackHistoryEntity>()
        val backfills = mutableListOf<PlaybackBackfill>()
        val skipped = mutableListOf<String>()

        for (remote in dedupedRemote) {
            val local = localById[remote.id]
            if (local == null) {
                upserts += remote.copy(isDirty = false)
                continue
            }
            val apply = SyncReconciliationPolicy.shouldApplyRemotePlayback(
                localIsDirty = local.isDirty,
                localIsDeleted = local.isDeleted,
                localIsDismissed = local.isDismissedFromContinueWatching,
                localClientUpdatedAtMs =
                    SyncReconciliationPolicy.effectiveLocalTimestampMs(
                        local.clientUpdatedAtMs,
                        local.lastWatchedTimestamp,
                    ),
                localPositionMs = local.currentPositionMs,
                remoteIsDeleted = remote.isDeleted,
                remoteIsDismissed = remote.isDismissedFromContinueWatching,
                remoteLastWatchedTs = remote.lastWatchedTimestamp,
                remotePositionMs = remote.currentPositionMs,
            )
            if (apply) {
                val preservedWatchTs =
                    SyncReconciliationPolicy.preservedWatchTimestampForRemote(
                        localLastWatchedTimestamp = local.lastWatchedTimestamp,
                        remoteLastWatchedTimestamp = remote.lastWatchedTimestamp,
                        remoteIsDismissed =
                            remote.isDismissedFromContinueWatching,
                        remoteIsDeleted = remote.isDeleted,
                    )
                upserts += remote.copy(
                    posterUrl = SyncReconciliationPolicy.preferRemote(
                        remote.posterUrl, local.posterUrl,
                    ),
                    backdropUrl = SyncReconciliationPolicy.preferRemote(
                        remote.backdropUrl, local.backdropUrl,
                    ),
                    lastWatchedTimestamp = preservedWatchTs,
                    isCompleted =
                        SyncReconciliationPolicy.mergedPlaybackIsCompleted(
                            remoteIsDeleted = remote.isDeleted,
                            remoteIsCompleted = remote.isCompleted,
                            localIsCompleted = local.isCompleted,
                        ),
                    clientUpdatedAtMs =
                        SyncReconciliationPolicy.mergedPlaybackClientUpdatedAtMs(
                            remoteLastWatchedTimestamp =
                                remote.lastWatchedTimestamp,
                            preservedWatchTimestamp = preservedWatchTs,
                        ),
                    isDirty = false,
                )
            } else {
                skipped += remote.id
                val backfill = SyncReconciliationPolicy.decidePlaybackBackfill(
                    local = local,
                    sourcePosterUrl = remote.posterUrl,
                    sourceBackdropUrl = remote.backdropUrl,
                )
                if (backfill ==
                    SyncReconciliationPolicy.BackfillAction.BACKFILL
                ) {
                    backfills += PlaybackBackfill(
                        id = local.id,
                        posterUrl = remote.posterUrl,
                        backdropUrl = remote.backdropUrl,
                    )
                }
            }
        }
        return PlaybackPullPlan(upserts, backfills, skipped)
    }
}
