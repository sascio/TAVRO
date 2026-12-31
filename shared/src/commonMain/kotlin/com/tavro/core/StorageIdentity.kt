// TAVRO storage identity constants (sascio). Compile UNVERIFIED in staging;
// CI at the pushed head is the gate.
//
// Follow-up to the Expert B guard-test batch: tavro_database,
// favorite_media_ids, user_playlists.json and download_metadata.json had
// no shared commonMain constant, so the guard test could only pin them as
// literals. This file is that shared home, for the Library / Playlist /
// Download impls to bind when they land.
//
// Honesty notes — what this file is NOT:
// - It binds nothing. No store, database, file or key is opened, created,
//   migrated or renamed by declaring these constants. Secret migration
//   stays disabled; no draft_* / sync_token_* key is introduced (those
//   families are invented and must never be bound).
// - It is not yet the single source of truth. :app and :core do not
//   depend on :shared, so the shipped literals stay where they are:
//   AppDatabase name/version + PlaylistRepository / DownloadRepository
//   file names in :app, TavroRoomSchemaPin in :core (the authoritative
//   Room schema pin, guarded by TavroRoomSchemaPinTest), and
//   PreferencesImpl's private K.FAVORITES in this module. Values below
//   mirror those sites exactly; a rename there must be mirrored here in
//   the same change until the rewire (lead follow-up, see REPORT) makes
//   this the only copy. Do not add a :shared dependency to :app/:core
//   just for these constants.
// - Gift store identity is deliberately absent (held slice; see the
//   pinned-names comment in NamedStores.kt).
package com.tavro.core

/**
 * Persisted storage identities shared by Android (shipped) and the KMP
 * port. Renaming any value orphans existing user data — treat every
 * value here as frozen unless a reviewed migration ships with it.
 */
object TavroStorageIdentity {

    /** Room database file name. Mirror: :app AppDatabase databaseBuilder
     *  name and :core TavroRoomSchemaPin.DATABASE_NAME. */
    const val DATABASE_NAME: String = "tavro_database"

    /** Room schema version. Mirror: :app AppDatabase version = 8 and
     *  :core TavroRoomSchemaPin.DATABASE_VERSION. Bumping this without
     *  the matching migration + schema-pin update loses user rows. */
    const val DATABASE_VERSION: Int = 8

    // Room table names, in @Database(entities = [...]) order. Mirror:
    // :app entity @Entity(tableName = ...) and TavroRoomSchemaPin.tables.
    // The shared entity models carry no Room annotations yet; when the
    // Room KMP slice annotates them it must use these names verbatim.
    const val TABLE_WATCHLIST: String = "watchlist"
    const val TABLE_PLAYBACK_HISTORY: String = "playback_history"
    const val TABLE_TOP_TEN_CACHE: String = "top_ten_cache"
    const val TABLE_DOWNLOAD_AUTH_CONTEXT: String = "download_auth_context"

    /** All Room tables in [DATABASE_NAME], entities order. */
    val roomTableNames: List<String> = listOf(
        TABLE_WATCHLIST,
        TABLE_PLAYBACK_HISTORY,
        TABLE_TOP_TEN_CACHE,
        TABLE_DOWNLOAD_AUTH_CONTEXT,
    )

    /** Saved/favourite ids key inside [TavroStoreNames.SETTINGS].
     *  Plain comma-joined String, NEVER a stringSet (wrong DataStore
     *  type = crash/data loss). Mirror: PreferencesImpl private
     *  K.FAVORITES in this module. */
    const val FAVORITE_MEDIA_IDS_KEY: String = "favorite_media_ids"

    /** Playlists JSON file, bare name under filesDir (never persist an
     *  absolute path). Mirror: :app PlaylistRepository AtomicJsonStore
     *  file. */
    const val USER_PLAYLISTS_FILE_NAME: String = "user_playlists.json"

    /** Download metadata JSON file, bare name under filesDir. Mirror:
     *  :app DownloadRepository metadataFile. Zombie downloads auto-resume
     *  from this file; renaming it strands them. */
    const val DOWNLOAD_METADATA_FILE_NAME: String = "download_metadata.json"

    /** Default profile id baked into entity defaults and the profile
     *  store. Mirror: shared WatchlistEntity / PlaybackHistoryEntity
     *  defaults and :core TavroRoomSchemaPin.DEFAULT_PROFILE_ID. */
    const val DEFAULT_PROFILE_ID: String = "default_user"
}
