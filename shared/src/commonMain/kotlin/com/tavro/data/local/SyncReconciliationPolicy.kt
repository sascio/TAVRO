// TAVRO sync reconciliation policy (Expert BK, round 15, sascio).
// Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// BG (round 14, landed Big13 4c43ae4) staged the sync-only row ports
// (WatchlistSyncStore / PlaybackHistorySyncStore) and left as its
// suggested next slice: "sync reconciliation policy as pure commonMain
// logic over these ports (local vs remote row decision, no transport)
// once lead/Berlin call the conflict rule". The conflict rule does not
// need inventing: shipped :app already runs one, in two places, and
// this file is that rule restated as transport-free pure functions so
// a future shared sync impl decides identically to the shipped one:
//
// - SupabaseSyncManager.SyncEfficiencyPolicy.shouldApplyRemoteWatchlist
//   / shouldApplyRemotePlayback / effectiveLocalTimestampMs /
//   preservedWatchTimestampForRemote: cloud pull vs local row, keyed
//   on isDirty + clientUpdatedAtMs (playback: effective stamp is
//   max(clientUpdatedAtMs, lastWatchedTimestamp), caller-computed).
// - SupabaseSyncManager push: dirty rows sorted newest-first, chunked
//   (playback 50 / watchlist 100); accepted rows acked with
//   markCleanExact(snapshot stamp); server-rejected playback rows
//   stay dirty, trigger ONE throttled reconcile pull (5 min), and are
//   acked only if the reconcile shows the row now exists remotely.
// - TrackerReconciliationPolicy (Trakt/Simkl pull): a local tombstone
//   beats a remote row unless the remote add is newer than the
//   tombstone stamp + 5s clock-skew guard; playback tombstone /
//   dismissal / completed / newer-local guards likewise.
// - MediaSyncManager poster repair + BG backfillArtwork contract:
//   backfill fills only missing artwork on live rows and must NOT
//   set isDirty or stamp clientUpdatedAtMs, or every repair echoes
//   back as a sync write.
//
// Deliberately NOT here: transport, cloud/tracker wire models, token
// or account identity (SyncApi placeholder stays unbound), profile
// eligibility (TrackerReconciliationPolicy.shouldSyncTrackersForProfile
// is identity-adjacent and stays with the wiring slice), hashing /
// watermark / cooldown throttling, and any DAO or port call — every
// function takes plain values or the shared entities and returns a
// decision; the caller executes it through the BG ports / library
// upserts. Nothing is wired: no DI binding (S6a held), no entry
// install, :app remains sole owner and sole sync engine.
package com.tavro.data.local

import kotlin.math.abs

object SyncReconciliationPolicy {

    /** Tracker pull: remote must beat a local tombstone by more than
     *  this before it may resurrect the row (shipped guard). */
    const val CLOCK_SKEW_GUARD_MS: Long = 5_000L

    /** Minimum gap between rejected-row reconcile pulls (shipped). */
    const val REJECTED_RECONCILE_THROTTLE_MS: Long = 5L * 60L * 1000L

    /** Shipped push chunk sizes. */
    const val PLAYBACK_PUSH_CHUNK_SIZE: Int = 50
    const val WATCHLIST_PUSH_CHUNK_SIZE: Int = 100

    /** Dirty playback rows whose stamps are within this window of the
     *  remote stamp may still yield to a strictly-further remote
     *  position (shipped near-tie rule). */
    const val PLAYBACK_NEAR_TIE_WINDOW_MS: Long = 60_000L

    // ---- Cloud pull: apply remote over local? --------------------

    /** Playback comparison stamp: a row watched after its last edit
     *  stamp still counts as that new. Caller passes the result as
     *  localClientUpdatedAtMs to [shouldApplyRemotePlayback]. */
    fun effectiveLocalTimestampMs(
        clientUpdatedAtMs: Long,
        lastWatchedTimestamp: Long,
    ): Long = maxOf(clientUpdatedAtMs, lastWatchedTimestamp)

    /** Shipped watchlist rule, verbatim: a clean local row always
     *  yields (remote is the last acked truth); a dirty row yields
     *  only to a strictly newer remote, or to a same-stamp remote
     *  tombstone over a live local row (delete wins ties). A dirty
     *  local tombstone is never overwritten by an older/equal live
     *  remote — it stays dirty and pushes its delete. */
    fun shouldApplyRemoteWatchlist(
        localIsDirty: Boolean,
        localIsDeleted: Boolean,
        localClientUpdatedAtMs: Long,
        remoteIsDeleted: Boolean,
        remoteClientUpdatedAtMs: Long,
    ): Boolean {
        if (!localIsDirty) return true
        if (remoteClientUpdatedAtMs > localClientUpdatedAtMs) return true
        if (remoteClientUpdatedAtMs == localClientUpdatedAtMs &&
            !localIsDeleted && remoteIsDeleted
        ) return true
        return false
    }

    /** Shipped playback rule, verbatim. [localClientUpdatedAtMs] is
     *  the EFFECTIVE stamp ([effectiveLocalTimestampMs]). Clean row:
     *  newer remote wins; local tombstone/dismissal otherwise holds
     *  unless the remote itself is deleted/dismissed; exact tie goes
     *  to the further-or-equal remote position. Dirty row: newer
     *  remote wins; local tombstone/dismissal holds; remote
     *  tombstone/dismissal needs stamp >= local; tie by position;
     *  near-tie (<60s older) still yields to a further position. */
    fun shouldApplyRemotePlayback(
        localIsDirty: Boolean,
        localIsDeleted: Boolean,
        localIsDismissed: Boolean,
        localClientUpdatedAtMs: Long,
        localPositionMs: Long,
        remoteIsDeleted: Boolean,
        remoteIsDismissed: Boolean,
        remoteLastWatchedTs: Long,
        remotePositionMs: Long,
    ): Boolean {
        if (!localIsDirty) {
            if (remoteLastWatchedTs > localClientUpdatedAtMs) return true
            if (localIsDeleted || localIsDismissed) return false
            if (remoteIsDeleted || remoteIsDismissed) return true
            if (remoteLastWatchedTs == localClientUpdatedAtMs) {
                return remotePositionMs >= localPositionMs
            }
            return false
        }
        if (remoteLastWatchedTs > localClientUpdatedAtMs) return true
        if (localIsDeleted || localIsDismissed) return false
        if (remoteIsDeleted || remoteIsDismissed) {
            return remoteLastWatchedTs >= localClientUpdatedAtMs
        }
        if (remoteLastWatchedTs == localClientUpdatedAtMs) {
            return remotePositionMs >= localPositionMs
        }
        return abs(remoteLastWatchedTs - localClientUpdatedAtMs) <
            PLAYBACK_NEAR_TIE_WINDOW_MS &&
            remotePositionMs > localPositionMs
    }

    // ---- Cloud pull: merged-row field rules ----------------------
    // Applied remote rows are stored isDirty = false (caller sets it
    // on the upsert); these pin the fields shipped merge preserves.

    /** A remote tombstone/dismissal must not move the local
     *  last-watched clock: keep the local stamp when there is one. */
    fun preservedWatchTimestampForRemote(
        localLastWatchedTimestamp: Long?,
        remoteLastWatchedTimestamp: Long,
        remoteIsDismissed: Boolean,
        remoteIsDeleted: Boolean,
    ): Long =
        if ((remoteIsDismissed || remoteIsDeleted) &&
            localLastWatchedTimestamp != null &&
            localLastWatchedTimestamp > 0L
        ) {
            localLastWatchedTimestamp
        } else {
            remoteLastWatchedTimestamp
        }

    /** Merged playback stamp never goes backwards vs either side. */
    fun mergedPlaybackClientUpdatedAtMs(
        remoteLastWatchedTimestamp: Long,
        preservedWatchTimestamp: Long,
    ): Long = maxOf(remoteLastWatchedTimestamp, preservedWatchTimestamp)

    /** Completion is sticky across a live remote merge; a remote
     *  tombstone's own flag stands as-is. */
    fun mergedPlaybackIsCompleted(
        remoteIsDeleted: Boolean,
        remoteIsCompleted: Boolean,
        localIsCompleted: Boolean?,
    ): Boolean =
        if (remoteIsDeleted) remoteIsCompleted
        else remoteIsCompleted || (localIsCompleted == true)

    /** Artwork/metadata merge: remote value wins, local fills gaps.
     *  (Watchlist rating/year and both tables' poster/backdrop use
     *  this same remote-?:-local shape in shipped merge.) */
    fun <T> preferRemote(remote: T?, local: T?): T? = remote ?: local

    // ---- Dirty-row push: order, ack, reject ----------------------

    /** Newest dirty watchlist rows push first (shipped sort; the DAO
     *  query itself has no ORDER BY, so the caller sorts). */
    fun sortDirtyWatchlistForPush(
        rows: List<WatchlistEntity>,
    ): List<WatchlistEntity> =
        rows.sortedByDescending { it.clientUpdatedAtMs }

    /** Newest dirty playback rows push first; a 0 edit stamp falls
     *  back to the last-watched clock (shipped sort). */
    fun sortDirtyPlaybackForPush(
        rows: List<PlaybackHistoryEntity>,
    ): List<PlaybackHistoryEntity> =
        rows.sortedByDescending {
            it.clientUpdatedAtMs.takeIf { ts -> ts > 0L }
                ?: it.lastWatchedTimestamp
        }

    enum class PushAckAction {
        /** Server accepted the snapshot: markCleanExact(snapshot stamp). */
        MARK_CLEAN_EXACT,

        /** Server rejected it (timestamp guard): row stays dirty;
         *  reconcile from remote before deciding (throttled). */
        KEEP_DIRTY_RECONCILE,
    }

    fun decidePushAck(acceptedByServer: Boolean): PushAckAction =
        if (acceptedByServer) PushAckAction.MARK_CLEAN_EXACT
        else PushAckAction.KEEP_DIRTY_RECONCILE

    /** Exact-ack guard, restated from the DAO SQL so a caller can
     *  predict it: the ack lands only if the row was not edited
     *  again while the push was in flight. The DAO stays
     *  authoritative; this never widens it. */
    fun exactAckApplies(
        currentClientUpdatedAtMs: Long,
        expectedTimestamp: Long,
    ): Boolean = currentClientUpdatedAtMs == expectedTimestamp

    /** Batch-ack guard, restated from the DAO SQL (`<= upTo`). */
    fun batchAckApplies(
        currentClientUpdatedAtMs: Long,
        upToTimestamp: Long,
    ): Boolean = currentClientUpdatedAtMs <= upToTimestamp

    /** One reconcile pull per throttle window, only when something
     *  was actually rejected (shipped gate; caller owns the
     *  last-reconcile stamp and updates it when this returns true). */
    fun shouldReconcileRejected(
        hasRejectedRows: Boolean,
        nowMs: Long,
        lastRejectedReconcileAtMs: Long,
    ): Boolean =
        hasRejectedRows &&
            nowMs - lastRejectedReconcileAtMs >=
            REJECTED_RECONCILE_THROTTLE_MS

    enum class RejectedRowAction {
        /** Reconcile shows the row exists remotely: the server copy
         *  is at least as new, so ack the local snapshot clean. */
        MARK_CLEAN_EXACT,

        /** Row absent remotely: keep it dirty for the next push;
         *  never ack a delete/edit the server never saw. */
        KEEP_DIRTY,
    }

    fun decideRejectedAfterReconcile(
        presentInRemote: Boolean,
    ): RejectedRowAction =
        if (presentInRemote) RejectedRowAction.MARK_CLEAN_EXACT
        else RejectedRowAction.KEEP_DIRTY

    // ---- Tracker pull: tombstone / dismissal guards --------------

    enum class WatchlistTrackerPullAction {
        INSERT_LOCAL,
        SKIP_LOCAL_TOMBSTONE_AND_REMOVE_REMOTE,
        RESURRECT_REMOTE_NEWER,
        KEEP_LOCAL,
    }

    /** Shipped tracker watchlist rule, verbatim: no local row ->
     *  insert; local tombstone -> remote resurrects only if added
     *  strictly after tombstone stamp + skew guard, else the
     *  tombstone wins and the remote entry is removed; live local
     *  row is kept as-is. */
    fun decideWatchlistTrackerPull(
        local: WatchlistEntity?,
        remoteAddedAtMs: Long?,
    ): WatchlistTrackerPullAction {
        if (local == null) return WatchlistTrackerPullAction.INSERT_LOCAL
        if (local.isDeleted) {
            return if (remoteAddedAtMs != null &&
                remoteAddedAtMs >
                local.clientUpdatedAtMs + CLOCK_SKEW_GUARD_MS
            ) {
                WatchlistTrackerPullAction.RESURRECT_REMOTE_NEWER
            } else {
                WatchlistTrackerPullAction
                    .SKIP_LOCAL_TOMBSTONE_AND_REMOVE_REMOTE
            }
        }
        return WatchlistTrackerPullAction.KEEP_LOCAL
    }

    enum class PlaybackTrackerPullAction {
        APPLY_REMOTE,
        SKIP_LOCAL_DELETED_OR_DISMISSED,
        SKIP_LOCAL_NEWER_OR_COMPLETED,
    }

    /** Shipped tracker playback rule, verbatim: synthetic placeholder
     *  never overwrites real local rows; a tombstone at/after the
     *  remote event (within skew guard) blocks it; an incomplete
     *  remote never un-completes or un-dismisses local state; a
     *  local row with real progress at/after the remote event wins. */
    fun decidePlaybackTrackerPull(
        localRowsForMedia: List<PlaybackHistoryEntity>,
        remoteEventTsMs: Long?,
        remoteIsCompleted: Boolean,
        isSyntheticPlaceholder: Boolean,
    ): PlaybackTrackerPullAction {
        if (isSyntheticPlaceholder && localRowsForMedia.isNotEmpty()) {
            return PlaybackTrackerPullAction
                .SKIP_LOCAL_DELETED_OR_DISMISSED
        }

        val deletedRows = localRowsForMedia.filter { it.isDeleted }
        if (deletedRows.isNotEmpty()) {
            val maxDeletedTs = deletedRows.maxOf {
                maxOf(it.clientUpdatedAtMs, it.lastWatchedTimestamp)
            }
            if (remoteEventTsMs == null ||
                maxDeletedTs + CLOCK_SKEW_GUARD_MS >= remoteEventTsMs
            ) {
                return PlaybackTrackerPullAction
                    .SKIP_LOCAL_DELETED_OR_DISMISSED
            }
        }

        val activeRows = localRowsForMedia.filterNot { it.isDeleted }
        if (!remoteIsCompleted) {
            if (activeRows.any { it.isCompleted }) {
                return PlaybackTrackerPullAction
                    .SKIP_LOCAL_NEWER_OR_COMPLETED
            }
            val dismissedRows = activeRows.filter {
                it.isDismissedFromContinueWatching
            }
            if (dismissedRows.isNotEmpty()) {
                val maxDismissedTs = dismissedRows.maxOf {
                    maxOf(it.clientUpdatedAtMs, it.lastWatchedTimestamp)
                }
                if (remoteEventTsMs == null ||
                    maxDismissedTs + CLOCK_SKEW_GUARD_MS >= remoteEventTsMs
                ) {
                    return PlaybackTrackerPullAction
                        .SKIP_LOCAL_DELETED_OR_DISMISSED
                }
            }
        }

        val hasNewerOrMatchedLocal = activeRows.any { row ->
            row.currentPositionMs > 1000L &&
                row.lastWatchedTimestamp >= (remoteEventTsMs ?: 0L) &&
                (!remoteIsCompleted || row.isCompleted)
        }
        if (hasNewerOrMatchedLocal) {
            return PlaybackTrackerPullAction
                .SKIP_LOCAL_NEWER_OR_COMPLETED
        }

        return PlaybackTrackerPullAction.APPLY_REMOTE
    }

    /** A later episode already watched locally at/after the remote
     *  event means the remote episode is stale (shipped rule). */
    fun hasNewerOrLaterEpisodeLocally(
        localRowsForShow: List<PlaybackHistoryEntity>,
        remoteSeason: Int,
        remoteEpisode: Int,
        remoteEventTsMs: Long?,
    ): Boolean {
        val remoteTs = remoteEventTsMs ?: 0L
        return localRowsForShow.any { row ->
            if (row.isDeleted) return@any false
            val rs = row.seasonNumber ?: 0
            val re = row.episodeNumber ?: 0
            val isLaterEpisode = rs > remoteSeason ||
                (rs == remoteSeason && re > remoteEpisode)
            isLaterEpisode && row.lastWatchedTimestamp >= remoteTs
        }
    }

    /** Tracker merge never moves the client stamp backwards. */
    fun preserveClientTimestamp(
        existingClientUpdatedAtMs: Long,
        remoteWatchedEpochMs: Long,
    ): Long = maxOf(existingClientUpdatedAtMs, remoteWatchedEpochMs)

    fun isTvMediaType(mediaType: String?): Boolean =
        mediaType?.contains("TV", ignoreCase = true) == true ||
            mediaType?.contains("ANIME", ignoreCase = true) == true

    // ---- Backfill echo rules -------------------------------------

    enum class BackfillAction {
        /** Call backfillArtwork on the BG sync port. */
        BACKFILL,

        /** Tombstones are never repaired (DAO live-rows-only). */
        SKIP_TOMBSTONE,

        /** Local row already carries everything fillable. */
        SKIP_NOTHING_MISSING,

        /** Remote/hydrated source has nothing the local row lacks. */
        SKIP_NO_SOURCE_VALUE,
    }

    /** Shipped poster-repair scan filter: a live row needs repair
     *  when either artwork URL is null or blank. */
    fun needsArtworkBackfill(
        posterUrl: String?,
        backdropUrl: String?,
    ): Boolean = posterUrl.isNullOrBlank() || backdropUrl.isNullOrBlank()

    /** Watchlist backfill decision: fill-only-missing over poster /
     *  backdrop and rating / year (null counts missing). Artwork
     *  null-or-BLANK counts missing here (shipped repair filter);
     *  the DAO fill itself is null-or-empty, so a whitespace-only
     *  URL decides BACKFILL but the update no-ops — safe, never an
     *  overwrite, and the row keeps failing the repair filter until
     *  a real edit replaces it. */
    fun decideWatchlistBackfill(
        local: WatchlistEntity,
        sourcePosterUrl: String?,
        sourceBackdropUrl: String?,
        sourceRating: Double?,
        sourceYear: Int?,
    ): BackfillAction {
        if (local.isDeleted) return BackfillAction.SKIP_TOMBSTONE
        val missingPoster = local.posterUrl.isNullOrBlank()
        val missingBackdrop = local.backdropUrl.isNullOrBlank()
        val missingRating = local.rating == null
        val missingYear = local.year == null
        if (!missingPoster && !missingBackdrop &&
            !missingRating && !missingYear
        ) {
            return BackfillAction.SKIP_NOTHING_MISSING
        }
        val sourceFillsGap =
            (missingPoster && !sourcePosterUrl.isNullOrBlank()) ||
                (missingBackdrop && !sourceBackdropUrl.isNullOrBlank()) ||
                (missingRating && sourceRating != null) ||
                (missingYear && sourceYear != null)
        return if (sourceFillsGap) BackfillAction.BACKFILL
        else BackfillAction.SKIP_NO_SOURCE_VALUE
    }

    /** Playback backfill decision: artwork only, same fill rules. */
    fun decidePlaybackBackfill(
        local: PlaybackHistoryEntity,
        sourcePosterUrl: String?,
        sourceBackdropUrl: String?,
    ): BackfillAction {
        if (local.isDeleted) return BackfillAction.SKIP_TOMBSTONE
        val missingPoster = local.posterUrl.isNullOrBlank()
        val missingBackdrop = local.backdropUrl.isNullOrBlank()
        if (!missingPoster && !missingBackdrop) {
            return BackfillAction.SKIP_NOTHING_MISSING
        }
        val sourceFillsGap =
            (missingPoster && !sourcePosterUrl.isNullOrBlank()) ||
                (missingBackdrop && !sourceBackdropUrl.isNullOrBlank())
        return if (sourceFillsGap) BackfillAction.BACKFILL
        else BackfillAction.SKIP_NO_SOURCE_VALUE
    }

    /** No-echo pin: backfill is repair, not a user edit. The DAO
     *  SQL already leaves isDirty / clientUpdatedAtMs untouched;
     *  these state the invariant for any caller merging in memory —
     *  a clean row stays clean (no echo push) and a dirty row keeps
     *  its exact stamp (its pending ack guard is undisturbed). */
    fun dirtyAfterBackfill(isDirty: Boolean): Boolean = isDirty

    fun stampAfterBackfill(clientUpdatedAtMs: Long): Long =
        clientUpdatedAtMs
}
