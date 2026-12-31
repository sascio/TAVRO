// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Pins the shipped Room v8 shape exactly as the exported schema
 * `app/schemas/com.tavro.data.local.AppDatabase/8.json` records it.
 * If any string here changes without the install-over proof (v8
 * database written by the shipped build, opened by the new build,
 * rows intact), existing installs can lose watchlist/history or get
 * an empty database — that is the failure this test makes loud.
 */
class TavroRoomSchemaPinTest {

    @Test
    fun databaseIdentityIsPinned() {
        assertEquals("tavro_database", TavroRoomSchemaPin.DATABASE_NAME)
        assertEquals(8, TavroRoomSchemaPin.DATABASE_VERSION)
        assertEquals(
            "05d95d5ec411e58942b2891295424783",
            TavroRoomSchemaPin.IDENTITY_HASH_V8,
        )
        assertEquals("default_user", TavroRoomSchemaPin.DEFAULT_PROFILE_ID)
    }

    @Test
    fun tablesAreTheFourPinnedInDatabaseOrder() {
        assertEquals(
            listOf(
                "watchlist",
                "playback_history",
                "top_ten_cache",
                "download_auth_context",
            ),
            TavroRoomSchemaPin.tableNames,
        )
        assertEquals(
            TavroRoomSchemaPin.tableNames.size,
            TavroRoomSchemaPin.tableNames.toSet().size,
        )
        assertFailsWith<IllegalArgumentException> {
            TavroRoomSchemaPin.table("watchlist_v9")
        }
    }

    @Test
    fun everyTableMatchesExportedV8SchemaExactly() {
        val watchlist = TavroRoomSchemaPin.table("watchlist")
        assertEquals(
            listOf("mediaId:TEXT:NN", "profileId:TEXT:NN", "title:TEXT:NN", "posterUrl:TEXT:NULL", "backdropUrl:TEXT:NULL", "mediaType:TEXT:NN", "rating:REAL:NULL", "year:INTEGER:NULL", "status:TEXT:NN", "addedTimestamp:INTEGER:NN", "isDirty:INTEGER:NN", "isDeleted:INTEGER:NN", "clientUpdatedAtMs:INTEGER:NN"),
            watchlist.columns.map { "${it.name}:${it.affinity}:${if (it.notNull) "NN" else "NULL"}" },
        )
        assertEquals(listOf("mediaId", "profileId"), watchlist.primaryKey)
        assertEquals(
            "CREATE TABLE IF NOT EXISTS `watchlist` (`mediaId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `title` TEXT NOT NULL, `posterUrl` TEXT, `backdropUrl` TEXT, `mediaType` TEXT NOT NULL, `rating` REAL, `year` INTEGER, `status` TEXT NOT NULL, `addedTimestamp` INTEGER NOT NULL, `isDirty` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `clientUpdatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`mediaId`, `profileId`))",
            TavroRoomSchemaPin.createTableSql(watchlist),
        )
        assertEquals(
            "CREATE INDEX IF NOT EXISTS `index_watchlist_profileId_addedTimestamp` ON `watchlist` (`profileId`, `addedTimestamp`)",
            TavroRoomSchemaPin.createIndexSql(
                watchlist,
                watchlist.indices.single { it.name == "index_watchlist_profileId_addedTimestamp" },
            ),
        )
        val playback_history = TavroRoomSchemaPin.table("playback_history")
        assertEquals(
            listOf("id:TEXT:NN", "mediaId:TEXT:NN", "title:TEXT:NN", "episodeTitle:TEXT:NULL", "seasonNumber:INTEGER:NULL", "episodeNumber:INTEGER:NULL", "posterUrl:TEXT:NULL", "backdropUrl:TEXT:NULL", "currentPositionMs:INTEGER:NN", "durationMs:INTEGER:NN", "lastWatchedTimestamp:INTEGER:NN", "isCompleted:INTEGER:NN", "provider:TEXT:NULL", "mediaType:TEXT:NULL", "episodeData:TEXT:NULL", "isDismissedFromContinueWatching:INTEGER:NN", "profileId:TEXT:NN", "isDirty:INTEGER:NN", "isDeleted:INTEGER:NN", "clientUpdatedAtMs:INTEGER:NN"),
            playback_history.columns.map { "${it.name}:${it.affinity}:${if (it.notNull) "NN" else "NULL"}" },
        )
        assertEquals(listOf("id"), playback_history.primaryKey)
        assertEquals(
            "CREATE TABLE IF NOT EXISTS `playback_history` (`id` TEXT NOT NULL, `mediaId` TEXT NOT NULL, `title` TEXT NOT NULL, `episodeTitle` TEXT, `seasonNumber` INTEGER, `episodeNumber` INTEGER, `posterUrl` TEXT, `backdropUrl` TEXT, `currentPositionMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `lastWatchedTimestamp` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `provider` TEXT, `mediaType` TEXT, `episodeData` TEXT, `isDismissedFromContinueWatching` INTEGER NOT NULL, `profileId` TEXT NOT NULL, `isDirty` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `clientUpdatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            TavroRoomSchemaPin.createTableSql(playback_history),
        )
        assertEquals(
            "CREATE INDEX IF NOT EXISTS `index_playback_history_profileId_mediaId_provider` ON `playback_history` (`profileId`, `mediaId`, `provider`)",
            TavroRoomSchemaPin.createIndexSql(
                playback_history,
                playback_history.indices.single { it.name == "index_playback_history_profileId_mediaId_provider" },
            ),
        )
        assertEquals(
            "CREATE INDEX IF NOT EXISTS `index_playback_history_profileId_lastWatchedTimestamp` ON `playback_history` (`profileId`, `lastWatchedTimestamp`)",
            TavroRoomSchemaPin.createIndexSql(
                playback_history,
                playback_history.indices.single { it.name == "index_playback_history_profileId_lastWatchedTimestamp" },
            ),
        )
        val top_ten_cache = TavroRoomSchemaPin.table("top_ten_cache")
        assertEquals(
            listOf("cacheKey:TEXT:NN", "itemsJson:TEXT:NN", "fetchedAtEpochMs:INTEGER:NN"),
            top_ten_cache.columns.map { "${it.name}:${it.affinity}:${if (it.notNull) "NN" else "NULL"}" },
        )
        assertEquals(listOf("cacheKey"), top_ten_cache.primaryKey)
        assertEquals(
            "CREATE TABLE IF NOT EXISTS `top_ten_cache` (`cacheKey` TEXT NOT NULL, `itemsJson` TEXT NOT NULL, `fetchedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))",
            TavroRoomSchemaPin.createTableSql(top_ten_cache),
        )
        val download_auth_context = TavroRoomSchemaPin.table("download_auth_context")
        assertEquals(
            listOf("downloadId:TEXT:NN", "headersJson:TEXT:NN", "scraperId:TEXT:NULL", "mediaType:TEXT:NULL", "videoId:TEXT:NULL", "season:INTEGER:NULL", "episode:INTEGER:NULL", "updatedAt:INTEGER:NN"),
            download_auth_context.columns.map { "${it.name}:${it.affinity}:${if (it.notNull) "NN" else "NULL"}" },
        )
        assertEquals(listOf("downloadId"), download_auth_context.primaryKey)
        assertEquals(
            "CREATE TABLE IF NOT EXISTS `download_auth_context` (`downloadId` TEXT NOT NULL, `headersJson` TEXT NOT NULL, `scraperId` TEXT, `mediaType` TEXT, `videoId` TEXT, `season` INTEGER, `episode` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`downloadId`))",
            TavroRoomSchemaPin.createTableSql(download_auth_context),
        )
    }

    @Test
    fun indicesAreExactlyTheThreePinned() {
        assertEquals(
            listOf(
                "index_watchlist_profileId_addedTimestamp",
                "index_playback_history_profileId_mediaId_provider",
                "index_playback_history_profileId_lastWatchedTimestamp",
            ),
            TavroRoomSchemaPin.tables.flatMap { table ->
                table.indices.map { it.name }
            },
        )
        assertTrue(
            TavroRoomSchemaPin.tables.all { table ->
                table.indices.none { it.unique }
            },
        )
    }

    @Test
    fun migration7To8AndDestructiveFallbackAreVerbatim() {
        assertEquals(
            listOf(
                "ALTER TABLE playback_history ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE playback_history ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE playback_history ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE watchlist ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE watchlist ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE watchlist ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
            ),
            TavroRoomSchemaPin.migration7To8Statements,
        )
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6),
            TavroRoomSchemaPin.destructiveFallbackFromVersions,
        )
    }

    @Test
    fun pinIsInternallyConsistent() {
        for (table in TavroRoomSchemaPin.tables) {
            val columnNames = table.columns.map { it.name }
            assertEquals(columnNames.size, columnNames.toSet().size, table.name)
            assertTrue(table.primaryKey.isNotEmpty(), table.name)
            assertTrue(columnNames.containsAll(table.primaryKey), table.name)
            // Primary-key columns are NOT NULL in the exported schema.
            assertTrue(
                table.columns
                    .filter { it.name in table.primaryKey }
                    .all { it.notNull },
                table.name,
            )
            for (index in table.indices) {
                assertTrue(columnNames.containsAll(index.columns), index.name)
            }
        }
    }
}
