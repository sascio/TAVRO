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
        // Expert GP fix: explicit factory, same as the Android actual
        // (EK). Without it Room falls back to reflection to find the
        // generated TavroDatabase_Impl / RoomDatabaseConstructor —
        // the one instantiation path that differs per target and the
        // only code asymmetry between the green Android actual and
        // the red JVM/iOS actuals. The factory hands Room the
        // KSP-generated constructor directly; no lookup, no reflection.
        factory = { TavroDatabaseConstructor.initialize() },
    )

/**
 * In-memory builder actual (Expert GP fix, sascio): explicit factory
 * overload, identical in shape to the Android actual (EK). The previous
 * reified no-factory form left instantiation of the generated
 * TavroDatabase_Impl to Room's reflection/constructor lookup — on
 * Kotlin/Native there is no reflective instantiation to fall back on,
 * so this was the one target-specific step in the whole commonTest
 * Room round-trip path that Android (explicit factory) never exercised
 * and JVM/iOS always did. Passing the KSP-generated constructor
 * directly removes that lookup entirely; driver, query context,
 * migration and fallback are still applied once in commonMain
 * (buildTavroDatabase), unchanged.
 */
actual fun inMemoryTavroDatabaseBuilder(): RoomDatabase.Builder<TavroDatabase> =
    Room.inMemoryDatabaseBuilder<TavroDatabase> { TavroDatabaseConstructor.initialize() }
