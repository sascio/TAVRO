// LibrarySyncPorts Room actuals (Expert BG, round 14, sascio).
// Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// Pure delegation over the AU DAO interfaces, same discipline as BC's
// LibraryStorageRoomActuals (landed Big12 f6e08b6): every sync
// semantic — dirty rows across all profiles with tombstones,
// markClean <= upToTimestamp vs markCleanExact == expectedTimestamp,
// backfill filling only missing artwork without dirtying or
// stamping — already lives in the DAO queries ported verbatim from
// shipped :app, so re-deriving any of it here in Kotlin would only
// create a second place for it to diverge. The sole logic added is
// the empty-batch guard on markClean, mirroring BC's softDeleteBatch
// guard: the DAO binds the id list into IN (:mediaIds) / IN (:ids),
// where an empty collection has no valid SQL spelling, and a no-op
// is the only correct empty result.
//
// Caller supplies the database instance; nothing here builds, opens,
// closes or owns one. No singleton, no DI binding (S6a held), no
// entry install, no secret migration, no sync transport or token
// storage: constructing these stores wires nothing, binds no
// SyncApi impl, and production must not construct them over the real
// tavro_database file until the rewire slice deletes :app
// AppDatabase in the same change that binds TavroDatabase (two
// owners over one file split invalidation — AY risk 4, restated by
// BC). The only opener exercised pre-rewire is
// inMemoryTavroDatabase() in commonTest.
//
// The factory is separate from BC's createRoomLibraryStorageStores
// on purpose: the sync surface can land, and later bind, without
// editing the landed BC file or widening the library holder. At S6a
// wiring time both factories composed over the same caller-supplied
// TavroDatabase share its DAO instances, so library writes and sync
// acks provably hit one database. Whether the lead then merges the
// two holders is a wiring-time call, not this slice.
//
// No hard delete is exposed here even though the DAOs have it: a
// tombstone must survive until its delete is acked remotely, and no
// shipped caller hard-deletes. No draft_* / sync_token_* identity is
// introduced; DownloadAuthContext/headersJson is untouched.
package com.tavro.data.local

/**
 * [WatchlistSyncStore] over [WatchlistDao]. Every method is the
 * same-named DAO query, parameter order included; override
 * signatures drop the port defaults as Kotlin requires, so
 * "default_user" keeps living only in the port (and the DAO).
 */
class RoomWatchlistSyncStore(
    private val dao: WatchlistDao,
) : WatchlistSyncStore {

    override suspend fun getAllWatchlist(): List<WatchlistEntity> =
        dao.getAllWatchlist()

    override suspend fun getAllWatchlistIncludingDeleted(
        profileId: String,
    ): List<WatchlistEntity> =
        dao.getAllWatchlistIncludingDeleted(profileId)

    override suspend fun backfillArtwork(
        mediaId: String,
        profileId: String,
        posterUrl: String?,
        backdropUrl: String?,
        rating: Double?,
        year: Int?,
    ) {
        dao.backfillArtwork(
            mediaId,
            profileId,
            posterUrl,
            backdropUrl,
            rating,
            year,
        )
    }

    override suspend fun getDirtyRows(): List<WatchlistEntity> =
        dao.getDirtyRows()

    override suspend fun markClean(
        mediaIds: List<String>,
        profileId: String,
        upToTimestamp: Long,
    ) {
        // Guard, not semantics: empty IN (:mediaIds) has no valid
        // SQL spelling; acking nothing must stay a no-op and never
        // widen to clearing the profile.
        if (mediaIds.isEmpty()) return
        dao.markClean(mediaIds, profileId, upToTimestamp)
    }

    override suspend fun markCleanExact(
        mediaId: String,
        profileId: String,
        expectedTimestamp: Long,
    ) {
        dao.markCleanExact(mediaId, profileId, expectedTimestamp)
    }
}

/**
 * [PlaybackHistorySyncStore] over [PlaybackHistoryDao]. Every method
 * is the same-named DAO query; the dirty/clean guards and the
 * fill-only-missing backfill stay in SQL exactly as shipped.
 */
class RoomPlaybackHistorySyncStore(
    private val dao: PlaybackHistoryDao,
) : PlaybackHistorySyncStore {

    override suspend fun getAllHistory(): List<PlaybackHistoryEntity> =
        dao.getAllHistory()

    override suspend fun getAllHistoryIncludingDeleted(
        profileId: String,
    ): List<PlaybackHistoryEntity> =
        dao.getAllHistoryIncludingDeleted(profileId)

    override suspend fun backfillArtwork(
        id: String,
        posterUrl: String?,
        backdropUrl: String?,
    ) {
        dao.backfillArtwork(id, posterUrl, backdropUrl)
    }

    override suspend fun getDirtyRows(): List<PlaybackHistoryEntity> =
        dao.getDirtyRows()

    override suspend fun markClean(ids: List<String>, upToTimestamp: Long) {
        // Guard, not semantics: empty IN (:ids) has no valid SQL
        // spelling; acking nothing must stay a no-op.
        if (ids.isEmpty()) return
        dao.markClean(ids, upToTimestamp)
    }

    override suspend fun markCleanExact(id: String, expectedTimestamp: Long) {
        dao.markCleanExact(id, expectedTimestamp)
    }
}

/**
 * The two sync port actuals over one caller-supplied
 * [TavroDatabase], so the eventual S6a wiring binds sync ports that
 * provably share a single database instance — and, composed over the
 * same instance as BC's RoomLibraryStorageStores, the same DAOs the
 * library ports write through. Holding this holder owns nothing:
 * the caller built the database (AY builders) and closes it.
 */
class RoomLibrarySyncStores(
    val watchlist: WatchlistSyncStore,
    val playbackHistory: PlaybackHistorySyncStore,
)

/**
 * Compose the sync actuals over [database]. Still unwired: no DI
 * slot is filled, no entry install runs, no SyncApi impl is bound,
 * and calling this over a database built on the real
 * tavro_database file before the rewire would make shared code a
 * second owner beside :app AppDatabase.
 */
fun createRoomLibrarySyncStores(
    database: TavroDatabase,
): RoomLibrarySyncStores = RoomLibrarySyncStores(
    watchlist = RoomWatchlistSyncStore(database.watchlistDao()),
    playbackHistory = RoomPlaybackHistorySyncStore(
        database.playbackHistoryDao(),
    ),
)
