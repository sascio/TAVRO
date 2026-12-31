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
    // Expert GP fix: explicit factory, same as the Android actual
    // (EK) — no reflection lookup for the generated TavroDatabase_Impl.
    return Room.databaseBuilder<TavroDatabase>(
        name = dbFile.absolutePath,
        factory = { TavroDatabaseConstructor.initialize() },
    )
}

/**
 * In-memory builder actual (Expert GP fix, sascio): explicit factory
 * overload, identical in shape to the Android actual (EK). The previous
 * reified no-factory form left instantiation of the generated
 * TavroDatabase_Impl to Room's reflection lookup
 * (Class.forName("...TavroDatabase_Impl")) — the one target-specific
 * step in the whole commonTest Room round-trip path that Android
 * (explicit factory) never exercised and JVM/iOS always did. Passing
 * the KSP-generated constructor directly removes that lookup entirely;
 * driver, query context, migration and fallback are still applied
 * once in commonMain (buildTavroDatabase), unchanged.
 */
actual fun inMemoryTavroDatabaseBuilder(): RoomDatabase.Builder<TavroDatabase> =
    Room.inMemoryDatabaseBuilder<TavroDatabase> { TavroDatabaseConstructor.initialize() }
