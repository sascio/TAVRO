// Room KMP build slice (Expert AQ, sascio). Compile UNVERIFIED in staging;
// exact-head CI is the gate.
//
// The shared @Database declaration only: entities in :app AppDatabase
// order, version 8, schema export on. This proves the Room Gradle plugin,
// per-target KSP generation and the schemaDirectory pin compile on every
// :shared target (android/iosArm64/iosSimulatorArm64/jvm) before any DAO,
// builder or migration lands.
//
// Deliberately NOT here (next slices, in order):
// - DAO interfaces/accessors and the M LibraryStoragePorts actuals.
// - Platform builders (Android Context path / iOS documents path / JVM
//   file), BundledSQLiteDriver setDriver, query coroutine context.
// - MIGRATION_7_8 and fallbackToDestructiveMigrationFrom(1..6), which must
//   reproduce TavroRoomSchemaPin statements verbatim in driver form.
// - Any wiring: DI binding (S6a), entry install and secret migration stay
//   held; nothing opens, creates or migrates tavro_database, and :app
//   AppDatabase remains its sole owner until the rewire slice deletes it
//   in the same change that binds this class.
//
// Name is TavroDatabase, not AppDatabase: :app already owns
// com.tavro.data.local.AppDatabase, and the rewire must not need a rename
// to avoid the clash. Version literal 8 mirrors
// TavroStorageIdentity.DATABASE_VERSION and TavroRoomSchemaPin; annotation
// values stay literal exactly as :app declares them.
package com.tavro.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(
    entities = [
        WatchlistEntity::class,
        PlaybackHistoryEntity::class,
        TopTenEntity::class,
        DownloadAuthContextEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
@ConstructedBy(TavroDatabaseConstructor::class)
abstract class TavroDatabase : RoomDatabase()

// The Room compiler generates the actual implementation per target; a
// missing ksp<Target> line compiles here and crashes on that platform at
// first database build, which is why shared/build.gradle.kts carries one
// compiler line per declared target.
@Suppress("KotlinNoActualForExpect")
expect object TavroDatabaseConstructor : RoomDatabaseConstructor<TavroDatabase> {
    override fun initialize(): TavroDatabase
}
