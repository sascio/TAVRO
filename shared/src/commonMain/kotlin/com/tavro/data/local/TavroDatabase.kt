// Room KMP build slice (Expert AQ, sascio) + DAO accessors (Expert AU,
// sascio) + builders/driver/migration (Expert AY, sascio, in
// TavroDatabaseBuilder*.kt). Compile UNVERIFIED in staging;
// exact-head CI is the gate.
//
// The shared @Database declaration: entities in :app AppDatabase order,
// version 8, schema export on, plus the four DAO accessors in :app
// AppDatabase order (watchlist/playbackHistory/topTen/
// downloadAuthContext) over the commonMain DAO interfaces ported
// verbatim from :app (sole change: `now` explicit, no clock default).
// This proves the Room Gradle plugin, per-target KSP generation (DAO
// impls included) and the schemaDirectory pin compile on every :shared
// target (android/iosArm64/iosSimulatorArm64/jvm). Adding accessors
// does not change the schema: same entities/version, exported 8.json
// must still diff empty.
//
// Builders/driver/migration now exist beside this file
// (TavroDatabaseBuilder.kt + .android/.ios/.jvm siblings, Expert AY):
// platform file paths, BundledSQLiteDriver setDriver, Dispatchers.IO
// query context, MIGRATION_7_8 and fallbackToDestructiveMigrationFrom
// (1..6) reproducing TavroRoomSchemaPin verbatim in driver form, plus
// an in-memory builder exercised only by commonTest DAO round-trips.
//
// Deliberately NOT here (next slices, in order):
// - The M LibraryStoragePorts actuals over these DAOs.
// - Any wiring: DI binding (S6a), entry install and secret migration stay
//   held; nothing in production opens, creates or migrates
//   tavro_database, and :app AppDatabase remains its sole owner until
//   the rewire slice deletes it in the same change that binds this
//   class.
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
abstract class TavroDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun topTenDao(): TopTenDao
    abstract fun downloadAuthContextDao(): DownloadAuthContextDao
}

// The Room compiler generates the actual implementation per target; a
// missing ksp<Target> line compiles here and crashes on that platform at
// first database build, which is why shared/build.gradle.kts carries one
// compiler line per declared target.
@Suppress("KotlinNoActualForExpect")
expect object TavroDatabaseConstructor : RoomDatabaseConstructor<TavroDatabase> {
    override fun initialize(): TavroDatabase
}
