// TAVRO library/download storage ports (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate.
//
// Next binding slice below the API layer, deliberately: LibraryApi /
// PlaylistApi / DownloadApi still carry placeholder shapes (MediaRef /
// PlaylistRef / DownloadRef) that PlaceholderMigration.kt says are
// deleted, not bound, so an impl against them would be throwaway. These
// ports are the seam the real Library/Playlist/Download impls bind to
// once the APIs are reshaped, whatever that reshape looks like.
//
// Storage truth mirrored, nothing opened/created/migrated by this file:
// - Room database "tavro_database", schema version 8 (:app AppDatabase
//   entities order Watchlist/PlaybackHistory/TopTen/DownloadAuthContext;
//   :core TavroRoomSchemaPin is the authoritative pin). TopTen is not
//   ported here — it is a catalog cache, not library/download binding.
// - Tables: "watchlist" (PK mediaId+profileId), "playback_history"
//   (PK id, see PlaybackHistoryEntity.buildId), "download_auth_context"
//   (PK downloadId). Shared entity models carry no Room annotations yet;
//   the Room KMP slice must reuse these table names verbatim (Expert I
//   TavroStorageIdentity constants, queued separately — this file does
//   not reference them, so it can land before or after that batch).
// - profileId default "default_user" mirrors the :app DAO defaults and
//   the shared entity defaults. After Expert I lands, lead may swap the
//   literals for TavroStorageIdentity.DEFAULT_PROFILE_ID (existing-file
//   edit, not this batch).
// - No draft_* / sync_token_* key or table is introduced (invented
//   families, never bind). Secret migration stays disabled; entry
//   install and DI binding (CoreFactories TODO slots) stay held —
//   declaring a port wires nothing.
//
// Semantics below are the shipped :app DAO queries, restated so a
// non-Room actual (iOS) cannot silently diverge: soft-deleted rows
// (isDeleted = 1) are invisible to observe/get/count but visible to the
// *Raw reads (sync timestamp monotonicity needs them), upserts are
// REPLACE by primary key, and soft-delete/status writes stamp
// clientUpdatedAtMs = MAX(now, clientUpdatedAtMs + 1) and isDirty = 1.
// Callers pass `now` explicitly — common code has no clock here, same
// convention as the entity timestamp defaults (0L, caller sets).
package com.tavro.data.local

import kotlinx.coroutines.flow.Flow

/** Port over the Room "watchlist" table (:app WatchlistDao subset used
 *  by LibraryRepository). Favorites are NOT here: favorite ids live in
 *  the "favorite_media_ids" comma-String key inside tavro_settings
 *  (see FavoriteMediaIdsCodec), a separate identity from this table. */
interface WatchlistStore {
    /** isDeleted = 0, addedTimestamp DESC. */
    fun observeWatchlist(profileId: String = "default_user"): Flow<List<WatchlistEntity>>

    /** isDeleted = 0 row for (mediaId, profileId), or null. */
    suspend fun getWatchlistItem(
        mediaId: String,
        profileId: String = "default_user",
    ): WatchlistEntity?

    /** Row including soft-deleted, or null. For timestamp monotonicity. */
    suspend fun getRawItem(
        mediaId: String,
        profileId: String = "default_user",
    ): WatchlistEntity?

    /** Count of isDeleted = 0 rows for (mediaId, profileId); 0 or 1. */
    suspend fun countWatchlist(
        mediaId: String,
        profileId: String = "default_user",
    ): Int

    /** REPLACE by (mediaId, profileId). */
    suspend fun upsert(item: WatchlistEntity)

    /** REPLACE by (mediaId, profileId), one transaction where the
     *  platform store supports it. */
    suspend fun upsertBatch(items: List<WatchlistEntity>)

    /** status write + isDirty = 1 + monotonic clientUpdatedAtMs. */
    suspend fun updateStatus(
        mediaId: String,
        status: String,
        profileId: String = "default_user",
        now: Long,
    )

    /** isDeleted = 1 + isDirty = 1 + monotonic clientUpdatedAtMs.
     *  Never a hard delete: sync must see the tombstone. */
    suspend fun softDelete(
        mediaId: String,
        profileId: String = "default_user",
        now: Long,
    )

    suspend fun softDeleteBatch(
        mediaIds: List<String>,
        profileId: String = "default_user",
        now: Long,
    )
}

/** Port over the Room "playback_history" table (:app PlaybackHistoryDao
 *  subset used by LibraryRepository). Completion is a caller-set flag
 *  on the row; the 0.90 threshold lives in PlaybackCompletionPolicy,
 *  not in the entity or this port. */
interface PlaybackHistoryStore {
    /** Continue-watching rows: latest row per mediaId for the profile,
     *  isCompleted = 0, currentPositionMs > 1000, not dismissed, not
     *  deleted, lastWatchedTimestamp DESC; [provider] null = any
     *  provider, otherwise case-insensitive provider match. The
     *  per-mediaId dedupe is part of the contract — an in-memory actual
     *  must not return every episode row. */
    fun observeContinueWatching(
        provider: String? = null,
        profileId: String = "default_user",
    ): Flow<List<PlaybackHistoryEntity>>

    /** isDeleted = 0, lastWatchedTimestamp DESC, optional provider. */
    fun observeHistory(
        provider: String? = null,
        profileId: String = "default_user",
    ): Flow<List<PlaybackHistoryEntity>>

    /** isCompleted = 1, isDeleted = 0, lastWatchedTimestamp DESC. */
    fun observeCompleted(
        provider: String? = null,
        profileId: String = "default_user",
    ): Flow<List<PlaybackHistoryEntity>>

    /** isDeleted = 0 row by id, or null. */
    suspend fun getProgress(id: String): PlaybackHistoryEntity?

    /** Row including soft-deleted, or null. For timestamp monotonicity. */
    suspend fun getRawById(id: String): PlaybackHistoryEntity?

    /** REPLACE by id. */
    suspend fun upsert(item: PlaybackHistoryEntity)

    suspend fun upsertBatch(items: List<PlaybackHistoryEntity>)

    /** Dismiss every active continue-watching row for the media:
     *  isDismissedFromContinueWatching = 1, isDirty = 1, monotonic
     *  clientUpdatedAtMs. Rows stay in history. */
    suspend fun dismissMediaFromContinueWatching(
        mediaId: String,
        profileId: String = "default_user",
        now: Long,
    )

    /** Tombstone by id (isDeleted = 1, isDirty = 1, monotonic stamp). */
    suspend fun softDelete(id: String, now: Long)
}

/** Port over the Room "download_auth_context" table (:app
 *  DownloadAuthContextDao, whole surface). This is the resume context
 *  paired with download_metadata.json: metadata rows say what is
 *  downloading, this table restores the headers when a zombie download
 *  resumes after process death. headersJson may carry Authorization
 *  values as shipped — never log it, and do not move it into the
 *  SecretStore in this slice (that would orphan in-flight resumes;
 *  secret migration stays disabled). */
interface DownloadAuthContextStore {
    /** REPLACE by downloadId. Caller sets updatedAt (entity default 0L). */
    suspend fun upsert(entity: DownloadAuthContextEntity)

    suspend fun getByDownloadId(downloadId: String): DownloadAuthContextEntity?

    suspend fun deleteByDownloadId(downloadId: String)

    suspend fun clearAll()
}
