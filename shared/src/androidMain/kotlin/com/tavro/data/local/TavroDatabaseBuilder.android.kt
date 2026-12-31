// Room builders/driver/migration slice (Expert AY, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// Android half: file path only. Driver, query context, MIGRATION_7_8
// and the destructive fallback are applied once in commonMain
// (buildTavroDatabase); nothing here configures or opens anything, and
// nothing calls this yet (DI S6a / entry install held).
package com.tavro.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.tavro.core.TavroStorageIdentity
import com.tavro.core.requireContext

/**
 * Builder for the shipped database file, install-over exact:
 * `getDatabasePath("tavro_database")` is the same
 * `<dataDir>/databases/tavro_database` file :app AppDatabase opens via
 * `Room.databaseBuilder(context, AppDatabase::class.java,
 * "tavro_database")`, so a rewire build reads the rows the shipped
 * build wrote (v7 files migrate via TAVRO_MIGRATION_7_8, v1..6 fall
 * back destructively, exactly as shipped). Passing the bare name to
 * the KMP builder instead would resolve relative to the process
 * working directory under BundledSQLiteDriver — a different, empty
 * file and silent data loss; the absolute path is load-bearing.
 *
 * Context is an explicit parameter, mirroring
 * createAndroidAppContainer(paths, context): no hidden
 * registerTavroAndroidContext dependency, no singleton here. The
 * caller (future S6a wiring, same change that deletes :app
 * AppDatabase) builds once via buildTavroDatabase and owns the
 * instance; until then :app remains sole owner of the file.
 */
fun tavroDatabaseBuilder(context: Context): RoomDatabase.Builder<TavroDatabase> {
    val appContext = context.applicationContext
    val dbFile = appContext.getDatabasePath(TavroStorageIdentity.DATABASE_NAME)
    return Room.databaseBuilder<TavroDatabase>(
        context = appContext,
        name = dbFile.absolutePath,
    )
}

/** In-memory builder actual (fix-forward, sascio): Android Room has no
 * reified overload; context from the registered app context. */
actual fun inMemoryTavroDatabaseBuilder(): RoomDatabase.Builder<TavroDatabase> =
    Room.inMemoryDatabaseBuilder(requireContext(), TavroDatabase::class.java)
