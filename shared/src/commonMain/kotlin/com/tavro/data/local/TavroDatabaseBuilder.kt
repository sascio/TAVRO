// Room builders/driver/migration slice (Expert AY, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// The slice AU queued after the DAO interfaces landed (Big10 e1fc8f2):
// platform builders (androidMain/iosMain/jvmMain siblings of this file)
// supply only the database file path; everything else is configured
// here, once, in common code exactly as the official Room KMP shape:
// BundledSQLiteDriver (AQ choice, sqlite-bundled 2.6.2, same SQLite on
// every target), Dispatchers.IO query context, MIGRATION_7_8 and the
// destructive fallback range, both reproducing TavroRoomSchemaPin /
// shipped :app AppDatabase verbatim in driver form.
//
// Nothing calls any of this yet: no singleton (AppDatabase.getInstance
// parity is wiring, not builder), no DI binding (S6a held), no entry
// install, no secret migration, LibraryStoragePorts actuals not staged.
// :app AppDatabase remains sole owner of tavro_database until the
// rewire slice deletes it in the same change that binds this class;
// building a second instance over the same Android file while :app
// holds it open is exactly the two-owners failure that rule prevents.
// The in-memory builder below is the only opener exercised before the
// rewire, by the commonTest DAO round-trips.
package com.tavro.data.local

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * `MIGRATION_7_8` statements, verbatim and in order: shipped :app
 * AppDatabase and :core TavroRoomSchemaPin.migration7To8Statements.
 * Exposed as a list so the commonTest guard can pin every string; the
 * migration below runs them in this order and nothing else. Do not
 * "tidy" these (column order, defaults) — an install-over upgrade from
 * a shipped v7 file must land on the pinned v8 shape or Room rejects
 * the open and existing rows are stranded.
 */
val TAVRO_MIGRATION_7_8_STATEMENTS: List<String> = listOf(
    "ALTER TABLE playback_history ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE playback_history ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE playback_history ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE watchlist ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE watchlist ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE watchlist ADD COLUMN clientUpdatedAtMs INTEGER NOT NULL DEFAULT 0",
)

/**
 * Shipped `fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6)`,
 * verbatim (:core TavroRoomSchemaPin.destructiveFallbackFromVersions).
 * Versions 7 and 8 are deliberately absent: 7 migrates via
 * [TAVRO_MIGRATION_7_8], 8 is current. Widening this list deletes user
 * rows on upgrade; narrowing it crashes the open instead. Neither is a
 * drive-by change.
 */
val TAVRO_DESTRUCTIVE_FALLBACK_FROM_VERSIONS: List<Int> = listOf(1, 2, 3, 4, 5, 6)

/**
 * Driver-form `MIGRATION_7_8` (Room 2.8.5 line, not Room 3: this
 * `migrate(SQLiteConnection)` overload is non-suspend here; the suspend
 * form belongs to androidx.room3). Same six statements, same order as
 * the shipped SupportSQLiteDatabase version — only the receiver type
 * changes, which is the whole point of the driver form: one migration
 * object now serves Android, iOS and JVM.
 */
val TAVRO_MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        for (statement in TAVRO_MIGRATION_7_8_STATEMENTS) {
            connection.execSQL(statement)
        }
    }
}

/**
 * Apply the shared configuration to a platform builder and build.
 * Platform files own only the file path (Android databases dir, iOS
 * Documents via CorePaths, JVM filesDir); driver, query context,
 * migration and fallback must never diverge per platform, so they live
 * here and only here.
 *
 * `dropAllTables = true` is parity, not a new choice: it is the
 * behaviour the shipped deprecated
 * `fallbackToDestructiveMigrationFrom(1..6)` call already has, spelled
 * out because the common builder API takes it explicitly. It applies
 * only to the pinned 1..6 range above.
 *
 * Caller owns the instance: build once per process and share it (the
 * S6a wiring slice decides where it lives). Building twice over one
 * file splits invalidation and, on Android, fights :app AppDatabase
 * until the rewire deletes that owner.
 */
fun buildTavroDatabase(builder: RoomDatabase.Builder<TavroDatabase>): TavroDatabase =
    builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .addMigrations(TAVRO_MIGRATION_7_8)
        .fallbackToDestructiveMigrationFrom(
            dropAllTables = true,
            startVersions = TAVRO_DESTRUCTIVE_FALLBACK_FROM_VERSIONS.toIntArray(),
        )
        .build()

/**
 * In-memory database with the identical driver/query-context/migration
 * configuration, for tests only. This is the pre-rewire runtime proof
 * AU asked for: DAO insert/observe/soft-delete/dismiss round-trips run
 * against real generated impls and the bundled SQLite on every target
 * without ever opening the real tavro_database file. Never bind this
 * in production wiring — rows vanish with the process.
 */
fun inMemoryTavroDatabase(): TavroDatabase =
    buildTavroDatabase(Room.inMemoryDatabaseBuilder<TavroDatabase>())
