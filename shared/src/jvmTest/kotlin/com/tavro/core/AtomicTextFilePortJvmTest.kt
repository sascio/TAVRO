// TAVRO JVM AtomicTextFilePort contract tests (sascio). Real files in
// a temp dir: this is the executable pin for the port contract the
// Android (AtomicFile) and iOS (writeToFile atomically) actuals
// implement with platform mechanisms jvmTest cannot run. kotlin-test
// only (commonTest dep, inherited by jvmTest).
package com.tavro.core

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AtomicTextFilePortJvmTest {

    private lateinit var dir: File
    private lateinit var paths: CorePaths

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("tavro-ai-port-test").toFile()
        paths = CorePaths(dir.absolutePath, dir.absolutePath, null)
    }

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun playlistPort() = createAtomicTextFilePort(
        paths,
        TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
    )

    @Test
    fun missingReadsNullWriteReadOverwriteRoundTrips() {
        val port = playlistPort()
        assertNull(port.readText())
        port.writeTextAtomically("""[{"id":"a"}]""")
        assertEquals("""[{"id":"a"}]""", port.readText())
        port.writeTextAtomically("[]")
        assertEquals("[]", port.readText())
        // No temp/bak litter after a clean write.
        assertEquals(
            listOf(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME),
            dir.listFiles().orEmpty().map { it.name }.sorted(),
        )
    }

    @Test
    fun writeCreatesParentDirs() {
        val nested = CorePaths(
            File(dir, "a/b").absolutePath,
            dir.absolutePath,
            null,
        )
        val port = createAtomicTextFilePort(
            nested,
            TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
        )
        port.writeTextAtomically("[]")
        assertEquals("[]", port.readText())
    }

    @Test
    fun bakSiblingRecoversWhenBaseMissingAndWriteDropsBak() {
        val name = TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME
        File(dir, "$name.bak").writeText("""[{"id":"recovered"}]""")
        val port = playlistPort()
        assertEquals("""[{"id":"recovered"}]""", port.readText())
        port.writeTextAtomically("[]")
        assertFalse(File(dir, "$name.bak").exists())
        assertEquals("[]", port.readText())
    }

    @Test
    fun preserveCorruptOnceNeverClobbersAndReportsNoSource() {
        val port = playlistPort()
        val backup = "${port.fileName}.corrupt"
        assertEquals(
            CorruptPreserveResult.NO_SOURCE,
            port.preserveCorruptCopy(backup),
        )
        port.writeTextAtomically("{not json")
        assertEquals(
            CorruptPreserveResult.PRESERVED,
            port.preserveCorruptCopy(backup),
        )
        assertEquals("{not json", File(dir, backup).readText())
        // Second corruption: earliest bytes win, never clobbered.
        port.writeTextAtomically("{also not json")
        assertEquals(
            CorruptPreserveResult.ALREADY_PRESERVED,
            port.preserveCorruptCopy(backup),
        )
        assertEquals("{not json", File(dir, backup).readText())
    }

    @Test
    fun storeOverActualPreservesCorruptBeforeUpdate() {
        // End-to-end AE contract on a real file: corrupt on disk is
        // reported, preserved exactly, and update starts from empty.
        val name = TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME
        File(dir, name).writeText("{corrupt playlists")
        val store = createPlaylistFileStore(paths)
        val load = store.load()
        assertTrue(load.items.isEmpty())
        assertTrue(load.corrupt)
        assertFalse(File(dir, "$name.corrupt").exists())
        val next = store.update { it }
        assertTrue(next.isEmpty())
        assertEquals(
            "{corrupt playlists",
            File(dir, "$name.corrupt").readText(),
        )
        assertEquals("[]", File(dir, name).readText())
    }
}
