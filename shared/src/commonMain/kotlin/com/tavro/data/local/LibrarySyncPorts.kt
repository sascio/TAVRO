// TAVRO library sync ports (Expert BG, round 14, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// The decision BC (round 13, landed Big12 f6e08b6) deliberately left
// open: the dirty/clean, all-including-deleted and backfill DAO
// methods are not on M's LibraryStoragePorts, so when sync binds it
// either extends those ports or takes the DAOs directly. This slice
// takes a third, narrower shape: separate sync-only ports beside the
// library ports. Widening WatchlistStore/PlaybackHistoryStore would
// hand every library caller the power to mark rows clean or read
// tombstones; handing sync the Room DAOs would couple the sync impl
// to Room and to the whole DAO surface (hard deletes included).
// A sync port is exactly the surface shipped sync already uses, and
// nothing else:
//
// - SupabaseSyncManager push: getDirtyRows() + markCleanExact(...)
//   per acked/rejected row (watchlist and playback).
// - MediaSyncManager reconciliation: getAllWatchlistIncludingDeleted
//   / getAllHistoryIncludingDeleted per profile (tombstones must be
//   visible or a remote row resurrects a local delete), plus
//   backfillArtwork(...) when a remote row carries artwork the local
//   row lacks.
// - Poster repair (SyncApi.repairMissingLocalPosters shape):
//   getAllWatchlist() / getAllHistory() (live rows, all profiles)
//   filtered caller-side for missing artwork, then backfillArtwork.
//
// Semantics are the shipped :app DAO queries restated, not redesigned:
// getDirtyRows() has NO profile filter (all profiles, tombstones
// included — a dirty tombstone is exactly what push must send);
// markClean clears only rows whose clientUpdatedAtMs is still
// <= upToTimestamp and markCleanExact only == expectedTimestamp, so
// a row edited again while its push was in flight stays dirty and is
// pushed again instead of being silently acked; backfillArtwork
// fills only null/empty artwork (COALESCE for rating/year), touches
// live rows only, and deliberately does NOT set isDirty or stamp
// clientUpdatedAtMs — artwork repair must not re-dirty a clean row
// or every repair would echo back as a sync write.
//
// Deliberately NOT on these ports:
// - Hard delete (DAO delete/deleteBatch/deleteBatchByMediaId/
//   clearHistory): no shipped caller, and exposing it to sync would
//   invite dropping a tombstone before the delete is acked remotely.
//   Tombstone GC, if ever wanted, is its own deliberate slice.
// - softClearWatchlist/softClearHistory and the observe-by-status /
//   isWatchlisted / observeItem reads: library/UI surface, not sync;
//   they stay DAO-only until a library-port slice claims them.
// - Any sync_token_* / draft_* identity, token storage or transport:
//   SyncApi's placeholder account shape and the invented token
//   families stay unbound (held). These ports move rows, not auth.
// - DownloadAuthContext: no dirty flag, no sync; headersJson stays
//   untouched and out of SecretStore (secret migration held).
//
// Declaring a port wires nothing: no DI binding (S6a held), no entry
// install, no database opened. profileId defaults mirror the DAO /
// M-port "default_user" literals verbatim.
package com.tavro.data.local

/** Sync-only surface over the Room "watchlist" table. The library
 *  reads/writes live on [WatchlistStore]; this port is what a sync
 *  engine may touch, and it cannot create, edit or hard-delete a row
 *  — upserts from a remote pull go through [WatchlistStore.upsert]
 *  so REPLACE + caller-set stamps stay in one place. */
interface WatchlistSyncStore {
    /** Live rows (isDeleted = 0), ALL profiles, addedTimestamp DESC.
     *  Poster-repair scan; profile filtering is the caller's job,
     *  exactly as shipped MediaSyncManager does it. */
    suspend fun getAllWatchlist(): List<WatchlistEntity>

    /** Rows for [profileId] INCLUDING soft-deleted tombstones,
     *  addedTimestamp DESC. Reconciliation input: without tombstones
     *  a stale remote row would resurrect a local delete. */
    suspend fun getAllWatchlistIncludingDeleted(
        profileId: String = "default_user",
    ): List<WatchlistEntity>

    /** Fill only missing artwork/metadata on a live row: posterUrl /
     *  backdropUrl when null or empty, rating / year when null.
     *  Existing values are never overwritten, tombstones are not
     *  touched, and isDirty / clientUpdatedAtMs are NOT changed —
     *  repair is not a user edit and must not echo into sync. */
    suspend fun backfillArtwork(
        mediaId: String,
        profileId: String,
        posterUrl: String?,
        backdropUrl: String?,
        rating: Double?,
        year: Int?,
    )

    /** Every isDirty = 1 row, all profiles, tombstones included.
     *  No ORDER BY in the shipped query: callers must not depend on
     *  push order. */
    suspend fun getDirtyRows(): List<WatchlistEntity>

    /** Clear isDirty for [mediaIds] in [profileId] whose
     *  clientUpdatedAtMs <= [upToTimestamp] (batch ack). A row edited
     *  after the pushed snapshot keeps its newer stamp and stays
     *  dirty. Empty [mediaIds] is a no-op. */
    suspend fun markClean(
        mediaIds: List<String>,
        profileId: String = "default_user",
        upToTimestamp: Long,
    )

    /** Clear isDirty for one row only if its clientUpdatedAtMs is
     *  still exactly [expectedTimestamp] — the shipped Supabase ack
     *  shape, per pushed row. Any newer local edit survives dirty. */
    suspend fun markCleanExact(
        mediaId: String,
        profileId: String = "default_user",
        expectedTimestamp: Long,
    )
}

/** Sync-only surface over the Room "playback_history" table, mirror
 *  of [WatchlistSyncStore]: remote-pull upserts go through
 *  [PlaybackHistoryStore.upsert], never through here. */
interface PlaybackHistorySyncStore {
    /** Live rows (isDeleted = 0), ALL profiles,
     *  lastWatchedTimestamp DESC. Poster-repair scan. */
    suspend fun getAllHistory(): List<PlaybackHistoryEntity>

    /** Rows for [profileId] INCLUDING soft-deleted tombstones,
     *  lastWatchedTimestamp DESC. Reconciliation input. */
    suspend fun getAllHistoryIncludingDeleted(
        profileId: String = "default_user",
    ): List<PlaybackHistoryEntity>

    /** Fill only null/empty posterUrl / backdropUrl on a live row
     *  by [id]. Never overwrites, never touches a tombstone, and
     *  does NOT set isDirty or stamp clientUpdatedAtMs. */
    suspend fun backfillArtwork(
        id: String,
        posterUrl: String?,
        backdropUrl: String?,
    )

    /** Every isDirty = 1 row, all profiles, tombstones included.
     *  No ORDER BY in the shipped query. */
    suspend fun getDirtyRows(): List<PlaybackHistoryEntity>

    /** Clear isDirty for [ids] whose clientUpdatedAtMs <=
     *  [upToTimestamp] (batch ack); newer edits stay dirty.
     *  Empty [ids] is a no-op. */
    suspend fun markClean(ids: List<String>, upToTimestamp: Long)

    /** Clear isDirty for one row only if its clientUpdatedAtMs is
     *  still exactly [expectedTimestamp] — the shipped Supabase ack
     *  shape, per pushed row. */
    suspend fun markCleanExact(id: String, expectedTimestamp: Long)
}
