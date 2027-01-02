// Expert AE guard tests (sascio). Compile UNVERIFIED; CI at pushed
// head is gate. kotlin.test only, synchronous, no new deps. Pins the
// corrupt-preservation decision and the load/update/write contract
// over a fake port; binds nothing, no secret migration, no draft_*.
package com.tavro.core

import com.tavro.data.repository.Playlist
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JsonFileStoresTest {

    private class FakePort(
        override val fileName: String,
        var content: String? = null,
        var preserveResult: CorruptPreserveResult = CorruptPreserveResult.PRESERVED,
    ) : AtomicTextFilePort {
        val preservedTo = mutableListOf<String>()
        var writes = 0

        override fun readText(): String? = content

        override fun writeTextAtomically(text: String) {
            writes++
            content = text
        }

        override fun preserveCorruptCopy(
            backupFileName: String,
        ): CorruptPreserveResult {
            preservedTo += backupFileName
            return preserveResult
        }
    }

    private fun playlistPort(content: String? = null) =
        FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME, content)

    // --- strict codec twins ---

    @Test
    fun decodeOrNullDistinguishesBlankFromCorrupt() {
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrNull(null))
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrNull("  "))
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrNull("[]"))
        assertNull(PlaylistsJsonCodec.decodeOrNull("{not json"))
        assertEquals(emptyList(), DownloadMetadataJsonCodec.decodeOrNull(null))
        assertNull(DownloadMetadataJsonCodec.decodeOrNull("[{\"id\":1}]"))
        // Legacy DONE state stays corrupt, never rescued (M pin).
        assertNull(
            DownloadMetadataJsonCodec.decodeOrNull(
                """[{"id":"d1","mediaId":"tt1","title":"X","state":"DONE"}]""",
            ),
        )
        // Lenient behaviour unchanged.
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrEmpty("{not json"))
    }

    // --- load: read-only, corrupt reported not hidden ---

    @Test
    fun loadMissingOrBlankIsEmptyNotCorruptAndWritesNothing() {
        val port = playlistPort(null)
        val load = playlistFileStore(port).load()
        assertEquals(emptyList(), load.items)
        assertFalse(load.corrupt)
        assertEquals(0, port.writes)
        assertTrue(port.preservedTo.isEmpty())
    }

    @Test
    fun loadCorruptIsEmptyCorruptAndStillWritesNothing() {
        val port = playlistPort("{corrupt")
        val load = playlistFileStore(port).load()
        assertEquals(emptyList(), load.items)
        assertTrue(load.corrupt)
        // Preservation happens before overwrite, never on read.
        assertEquals(0, port.writes)
        assertTrue(port.preservedTo.isEmpty())
        assertEquals("{corrupt", port.content)
    }

    @Test
    fun loadValidRoundTripsThroughStoreWrite() {
        val port = playlistPort()
        val store = playlistFileStore(port)
        val playlists = listOf(Playlist(id = "p1", title = "Weekend"))
        store.write(playlists)
        assertEquals(playlists, store.load().items)
        assertFalse(store.load().corrupt)
    }

    // --- update: one list for memory + disk, U transforms apply ---

    @Test
    fun updateAppliesTransformToDiskListAndPersistsResult() {
        val port = playlistPort()
        val store = playlistFileStore(port)
        store.write(listOf(Playlist(id = "p1", title = "A")))
        val next = store.update { list ->
            PlaylistMutations.softDelete(list, "p1", now = 100L)
        }
        assertTrue(next.single().isDeleted)
        assertEquals(next, store.load().items)
        assertTrue(port.preservedTo.isEmpty())
    }

    @Test
    fun updateOverCorruptPreservesFirstThenStartsFromEmpty() {
        val port = playlistPort("{corrupt")
        val store = playlistFileStore(port)
        val next = store.update { list ->
            assertEquals(emptyList(), list)
            listOf(Playlist(id = "p1", title = "Fresh"))
        }
        assertEquals(listOf("user_playlists.json.corrupt"), port.preservedTo)
        assertEquals(next, store.load().items)
    }

    @Test
    fun updateOverCorruptWithExistingBackupProceedsWithoutClobber() {
        val port = playlistPort("{corrupt again")
        port.preserveResult = CorruptPreserveResult.ALREADY_PRESERVED
        val next = playlistFileStore(port).update {
            listOf(Playlist(id = "p1", title = "Fresh"))
        }
        assertEquals(1, next.size)
        assertEquals(1, port.writes)
    }

    @Test
    fun updateRefusesToOverwriteWhenPreservationFails() {
        val port = playlistPort("{corrupt")
        port.preserveResult = CorruptPreserveResult.FAILED
        assertFailsWith<IllegalStateException> {
            playlistFileStore(port).update { it }
        }
        assertEquals(0, port.writes)
        assertEquals("{corrupt", port.content)
    }

    @Test
    fun writeOverValidFileDoesNotPreserve() {
        val port = playlistPort()
        val store = playlistFileStore(port)
        store.write(listOf(Playlist(id = "p1", title = "A")))
        store.write(listOf(Playlist(id = "p2", title = "B")))
        assertTrue(port.preservedTo.isEmpty())
        assertEquals(listOf("p2"), store.load().items.map { it.id })
    }

    // --- download metadata store + port-name guards ---

    @Test
    fun downloadMetadataStoreRoundTripsAndPreservesCorrupt() {
        val port = FakePort(
            TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
            content = "{corrupt",
        )
        val store = downloadMetadataFileStore(port)
        assertTrue(store.load().corrupt)
        val item = DownloadItem(
            id = "d1",
            mediaId = "tt1",
            title = "X",
            state = DownloadState.PAUSED,
            failureReason = DownloadRecoveryPolicy.WAITING_FOR_NETWORK,
        )
        store.write(listOf(item))
        assertEquals(
            listOf("download_metadata.json.corrupt"),
            port.preservedTo,
        )
        assertEquals(listOf(item), store.load().items)
        // Recovery policy composes over the loaded list unchanged.
        assertEquals(
            listOf(item),
            DownloadRecoveryPolicy.autoResumeCandidates(store.load().items),
        )
    }

    @Test
    fun swappedPortsAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            playlistFileStore(
                FakePort(TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            downloadMetadataFileStore(
                FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME),
            )
        }
    }
}
