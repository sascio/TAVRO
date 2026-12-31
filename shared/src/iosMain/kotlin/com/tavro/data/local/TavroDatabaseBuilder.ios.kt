// Room builders/driver/migration slice (Expert AY, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// iOS half: file path only. Driver, query context, MIGRATION_7_8 and
// the destructive fallback are applied once in commonMain
// (buildTavroDatabase); nothing here configures or opens anything, and
// nothing calls this yet (DI S6a / entry install held).
package com.tavro.data.local

import androidx.room.Room
import androidx.room.RoomDatabase
import com.tavro.core.CorePaths
import com.tavro.core.TavroStorageIdentity

/**
 * Builder for `<filesDir>/tavro_database`, where filesDir is the app
 * Documents directory the Swift shell supplies via CorePaths (same
 * contract as createIosAppContainer / IosCustomAvatarStore: only the
 * bare file name is identity, the absolute container path is rebuilt
 * per launch because the iOS container UUID changes). Documents is
 * backed up and survives updates, which is what watchlist/history rows
 * need; a caches/tmp location would let iOS purge user data.
 *
 * No NSFileManager search-path lookup here on purpose: CorePaths is
 * already the single place the shell hands platform roots to shared
 * code, and a second source for the same directory can only drift.
 * There is no shipped iOS database file to install over, so the name
 * is the only parity that matters — same TavroStorageIdentity pin as
 * Android, so backup/sync tooling sees one identity.
 */
fun tavroDatabaseBuilder(paths: CorePaths): RoomDatabase.Builder<TavroDatabase> =
    Room.databaseBuilder<TavroDatabase>(
        name = "${paths.filesDir}/${TavroStorageIdentity.DATABASE_NAME}",
    )

/** In-memory builder actual (fix-forward, sascio): reified Room builder. */
actual fun inMemoryTavroDatabaseBuilder(): RoomDatabase.Builder<TavroDatabase> =
    Room.inMemoryDatabaseBuilder<TavroDatabase>()
