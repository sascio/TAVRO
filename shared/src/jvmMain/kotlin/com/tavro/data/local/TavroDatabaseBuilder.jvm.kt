// Room builders/driver/migration slice (Expert AY, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// JVM half: file path only. Driver, query context, MIGRATION_7_8 and
// the destructive fallback are applied once in commonMain
// (buildTavroDatabase); nothing here configures or opens anything, and
// nothing calls this yet (DI S6a / entry install held).
package com.tavro.data.local

import androidx.room.Room
import androidx.room.RoomDatabase
import com.tavro.core.CorePaths
import com.tavro.core.TavroStorageIdentity
import java.io.File

/**
 * Builder for `<filesDir>/tavro_database` on the plain JVM target.
 * JVM is test/desktop only — never production persistence (same rule
 * as PlatformStores.jvm): this exists so jvmTest/desktop runs exercise
 * the identical builder shape and bundled driver as Android/iOS,
 * including a real-file open if a future migration test wants one.
 * The commonTest round-trips use inMemoryTavroDatabase instead and
 * never touch this path.
 *
 * Parent directories are created because, unlike Android's databases
 * dir and iOS Documents, a JVM filesDir handed in by a test may not
 * exist yet and BundledSQLiteDriver creates the file, not its parents.
 */
fun tavroDatabaseBuilder(paths: CorePaths): RoomDatabase.Builder<TavroDatabase> {
    val dbFile = File(paths.filesDir, TavroStorageIdentity.DATABASE_NAME)
    dbFile.parentFile?.mkdirs()
    return Room.databaseBuilder<TavroDatabase>(name = dbFile.absolutePath)
}

/** In-memory builder actual (fix-forward, sascio): reified Room builder. */
actual fun inMemoryTavroDatabaseBuilder(): RoomDatabase.Builder<TavroDatabase> =
    Room.inMemoryDatabaseBuilder<TavroDatabase>()
