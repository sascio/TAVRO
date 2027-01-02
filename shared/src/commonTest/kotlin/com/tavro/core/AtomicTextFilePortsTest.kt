// TAVRO AtomicTextFilePort factory guard tests (sascio). Synchronous,
// kotlin-test only, no coroutines harness (Expert Q/U/AE precedent).
// Creating a port opens nothing, and the load() below reads a
// nonexistent dir, so these run on every target (JVM/Android/iOS sim)
// without touching real user files.
package com.tavro.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AtomicTextFilePortsTest {

    private val paths = CorePaths(
        filesDir = "tavro-ai-test-nonexistent-dir",
        cacheDir = "tavro-ai-test-nonexistent-dir",
        downloadsDir = null,
    )

    @Test
    fun factoryAcceptsOnlyTheTwoFrozenJsonNames() {
        assertEquals(
            TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            createAtomicTextFilePort(
                paths,
                TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            ).fileName,
        )
        assertEquals(
            TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
            createAtomicTextFilePort(
                paths,
                TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
            ).fileName,
        )
        // Settings/secrets/db/arbitrary names must never be reachable
        // through this factory, and neither may path escapes.
        for (bad in listOf(
            TavroStoreNames.SETTINGS,
            TavroStorageIdentity.DATABASE_NAME,
            "user_playlists.json.corrupt",
            "../user_playlists.json",
            "/tmp/user_playlists.json",
            "",
        )) {
            assertFailsWith<IllegalArgumentException>("accepted $bad") {
                createAtomicTextFilePort(paths, bad)
            }
        }
    }

    @Test
    fun missingFileLoadsEmptyNotCorruptThroughConvenienceStores() {
        assertNull(
            createAtomicTextFilePort(
                paths,
                TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            ).readText(),
        )
        val playlists = createPlaylistFileStore(paths).load()
        assertTrue(playlists.items.isEmpty())
        assertFalse(playlists.corrupt)
        val downloads = createDownloadMetadataFileStore(paths).load()
        assertTrue(downloads.items.isEmpty())
        assertFalse(downloads.corrupt)
    }

    @Test
    fun bareSiblingGateRejectsEscapesAndSourceAlias() {
        assertEquals(
            "user_playlists.json.corrupt",
            requireBareSiblingName(
                "user_playlists.json.corrupt",
                TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            ),
        )
        for (bad in listOf(
            "",
            ".",
            "..",
            "../user_playlists.json.corrupt",
            "sub/user_playlists.json.corrupt",
            "sub\\user_playlists.json.corrupt",
            TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
        )) {
            assertFailsWith<IllegalArgumentException>("accepted $bad") {
                requireBareSiblingName(
                    bad,
                    TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
                )
            }
        }
    }
}
