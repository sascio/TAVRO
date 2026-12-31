// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure Room schema pin (Storage Wave 10).
 *
 * The Room database still lives in `:app` (`AppDatabase`, version
 * [DATABASE_VERSION], file [DATABASE_NAME]) and this slice does not
 * move, wire or replace any of it: no catalog entry, no Room
 * dependency in `:core`, no entity/DAO change, behaviour zero change.
 * Entities stay in `:app` until the Room KMP slice (Expert-owned
 * catalog + Room 2.8.5) and the clock-seam integration step land.
 *
 * What this pins, from the committed exported schema
 * `app/schemas/com.tavro.data.local.AppDatabase/8.json`, is exactly
 * what an install-over upgrade must preserve or existing watchlist,
 * playback history, top-ten cache and download-auth rows are lost or
 * the database is recreated empty: the file name, the version, every
 * table/column name in order with affinity and nullability, primary
 * keys, indices, the 7 -> 8 migration statements and the destructive
 * fallback range. When the KMP slice moves entities/DAOs to
 * commonMain it must reproduce this shape byte-for-byte at the SQL
 * level ([createTableSql] / [createIndexSql] match the exported
 * schema's `createSql` with the table placeholder substituted) and
 * prove it with a delegate-style round-trip: a v8 database written by
 * the shipped Android build, opened by the new build, rows intact.
 * Any mismatch is investigated, never silently re-pinned.
 *
 * [IDENTITY_HASH_V8] is the hash Room 2.6.1 recorded for v8. A newer
 * Room may legitimately recompute it; that is a deliberate, reviewed
 * change with the install-over proof above, not a drive-by update.
 */
object TavroRoomSchemaPin {

    const val DATABASE_NAME: String = "tavro_database"
    const val DATABASE_VERSION: Int = 8
    const val IDENTITY_HASH_V8: String = "05d95d5ec411e58942b2891295424783"

    /** Scattered entity/DAO default, pinned so the move cannot drift it. */
    const val DEFAULT_PROFILE_ID: String = "default_user"

    data class Column(val name: String, val affinity: String, val notNull: Boolean)

    data class Index(val name: String, val columns: List<String>, val unique: Boolean = false)

    data class Table(
        val name: String,
        val columns: List<Column>,
        val primaryKey: List<String>,
        val indices: List<Index> = emptyList(),
    )

    /** In `@Database(entities = [...])` order. */
    val tables: List<Table> = listOf(
        Table(
            name = "watchlist",
            columns = listOf(
                Column("mediaId", "TEXT", true),
                Column("profileId", "TEXT", true),
                Column("title", "TEXT", true),
                Column("posterUrl", "TEXT", false),
                Column("backdropUrl", "TEXT", false),
                Column("mediaType", "TEXT", true),
                Column("rating", "REAL", false),
                Column("year", "INTEGER", false),
                Column("status", "TEXT", true),
                Column("addedTimestamp", "INTEGER", true),
                Column("isDirty", "INTEGER", true),
                Column("isDeleted", "INTEGER", true),
                Column("clientUpdatedAtMs", "INTEGER", true),
            ),
            primaryKey = listOf("mediaId", "profileId"),
            indices = listOf(
                Index("index_watchlist_profileId_addedTimestamp", listOf("profileId", "addedTimestamp"), unique = false),
            ),
        ),
        Table(
            name = "playback_history",
            columns = listOf(
                Column("id", "TEXT", true),
                Column("mediaId", "TEXT", true),
                Column("title", "TEXT", true),
                Column("episodeTitle", "TEXT", false),
                Column("seasonNumber", "INTEGER", false),
                Column("episodeNumber", "INTEGER", false),
                Column("posterUrl", "TEXT", false),
                Column("backdropUrl", "TEXT", false),
                Column("currentPositionMs", "INTEGER", true),
                Column("durationMs", "INTEGER", true),
                Column("lastWatchedTimestamp", "INTEGER", true),
                Column("isCompleted", "INTEGER", true),
                Column("provider", "TEXT", false),
                Column("mediaType", "TEXT", false),
                Column("episodeData", "TEXT", false),
                Column("isDismissedFromContinueWatching", "INTEGER", true),
                Column("profileId", "TEXT", true),
                Column("isDirty", "INTEGER", true),
                Column("isDeleted", "INTEGER", true),
                Column("clientUpdatedAtMs", "INTEGER", true),
            ),
            primaryKey = listOf("id"),
            indices = listOf(
                Index("index_playback_history_profileId_mediaId_provider", listOf("profileId", "mediaId", "provider"), unique = false),
                Index("index_playback_history_profileId_lastWatchedTimestamp", listOf("profileId", "lastWatchedTimestamp"), unique = false),
            ),
        ),
        Table(
            name = "top_ten_cache",
            columns = listOf(
                Column("cacheKey", "TEXT", true),
                Column("itemsJson", "TEXT", true),
                Column("fetchedAtEpochMs", "INTEGER", true),
            ),
            primaryKey = listOf("cacheKey"),
            indices = emptyList(),
        ),
        Table(
            name = "download_auth_context",
            columns = listOf(
                Column("downloadId", "TEXT", true),
                Column("headersJson", "TEXT", true),
                Column("scraperId", "TEXT", false),
                Column("mediaType", "TEXT", false),
                Column("videoId", "TEXT", false),
                Column("season", "INTEGER", false),
                Column("episode", "INTEGER", false),
                Column("updatedAt", "INTEGER", true),
            ),
            primaryKey = listOf("downloadId"),
            indices = emptyList(),
        ),
    )

    val tableNames: List<String> = tables.map { it.name }

    fun table(name: String): Table =
        tables.firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("Unknown pinned Room table: $name")

    /**
     * Exact `CREATE TABLE` the exported v8 schema records for [table]
     * (Room's `${TABLE_NAME}` placeholder substituted). Column order,
     * affinity, `NOT NULL` and the primary-key clause are all part of
     * the pin; Room compares this shape on open.
     */
    fun createTableSql(table: Table): String {
        val columns = table.columns.joinToString(", ") { column ->
            "`${column.name}` ${column.affinity}" + if (column.notNull) " NOT NULL" else ""
        }
        val primaryKey = table.primaryKey.joinToString(", ") { "`$it`" }
        return "CREATE TABLE IF NOT EXISTS `${table.name}` ($columns, PRIMARY KEY($primaryKey))"
    }

    /** Exact `CREATE INDEX` the exported v8 schema records for [index]. */
    fun createIndexSql(table: Table, index: Index): String {
        val columns = index.columns.joinToString(", ") { "`$it`" }
        val unique = if (index.unique) "UNIQUE " else ""
        return "CREATE ${unique}INDEX IF NOT EXISTS `${index.name}` ON `${table.name}` ($columns)"
    }

    /** `MIGRATION_7_8` statements, verbatim and in order. */
    val migration7To8Statements: List<String> = listOf(
        "ALTER TABLE playback_history ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE playback_history ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE playback_history ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE watchlist ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE watchlist ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE watchlist ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
    )

    /** `fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6)`, verbatim. */
    val destructiveFallbackFromVersions: List<Int> = listOf(1, 2, 3, 4, 5, 6)
}
