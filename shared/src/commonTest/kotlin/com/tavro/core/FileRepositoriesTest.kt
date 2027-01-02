// TAVRO file-repository tests (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate. Synchronous,
// kotlin-test only (commonTest has no coroutines harness — Q/U/AE
// precedent; StateFlow.value needs none).
package com.tavro.core

import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FileRepositoriesTest {

    /** In-memory AtomicTextFilePort: one text slot + preserve log. */
    private class FakePort(
        override val fileName: String,
        var text: String? = null,
        var preserveResult: CorruptPreserveResult = CorruptPreserveResult.PRESERVED,
    ) : AtomicTextFilePort {
        var writes = 0
        var preservedTo: String? = null

        override fun readText(): String? = text

        override fun writeTextAtomically(text: String) {
            writes++
            this.text = text
        }

        override fun preserveCorruptCopy(backupFileName: String): CorruptPreserveResult {
            preservedTo = backupFileName
            return preserveResult
        }
    }

    private fun playlistRepo(port: FakePort) =
        PlaylistFileRepository(playlistFileStore(port))

    private fun downloadRepo(port: FakePort) =
        DownloadMetadataRepository(downloadMetadataFileStore(port))

    private fun download(
        id: String,
        state: DownloadState = DownloadState.QUEUED,
        failureReason: String? = null,
        localFilePath: String? = null,
    ) = DownloadItem(
        id = id,
        mediaId = "m-$id",
        title = "Title $id",
        state = state,
        failureReason = failureReason,
        localFilePath = localFilePath,
    )

    @Test
    fun playlistCreatePublishesPersistedListAndReloads() {
        val port = FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME)
        val repo = playlistRepo(port)
        assertFalse(repo.load())
        repo.create(id = "p1", title = "My+List", now = 100L)
        repo.addItem(
            "p1",
            PlaylistItem(mediaId = "tt1", title = "Film"),
            now = 200L,
        )
        assertEquals(listOf("p1"), repo.visiblePlaylists.map { it.id })
        assertEquals("My List", repo.playlists.value.single().title)
        assertEquals(listOf("tt1"), repo.playlists.value.single().items.map { it.mediaId })

        // Fresh repository over the same file sees the same list:
        // memory == disk, the drift class this slice removes.
        val reloaded = playlistRepo(port)
        assertFalse(reloaded.load())
        assertEquals(repo.playlists.value, reloaded.playlists.value)
    }

    @Test
    fun playlistPreLoadCreateSurvivesLoadMerge() {
        val port = FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME)
        playlistRepo(port).create(id = "disk", title = "Disk", now = 10L)

        val repo = playlistRepo(port)
        repo.create(id = "pre", title = "Pre-load", now = 20L)
        assertFalse(repo.load())
        // In-memory row first, disk-only row appended (mergeLoaded).
        assertEquals(listOf("pre", "disk"), repo.playlists.value.map { it.id })
    }

    @Test
    fun playlistSoftDeleteKeepsTombstoneRawHidesVisible() {
        val port = FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME)
        val repo = playlistRepo(port)
        repo.create(id = "p1", title = "List", now = 100L)
        repo.softDelete("p1", now = 50L)
        assertTrue(repo.visiblePlaylists.isEmpty())
        val tombstone = repo.playlists.value.single()
        assertTrue(tombstone.isDeleted)
        // Monotonic stamp: MAX(now, old + 1), never goes backwards.
        assertEquals(101L, tombstone.clientUpdatedAtMs)
    }

    @Test
    fun playlistCorruptLoadReportsAndFirstMutationPreserves() {
        val port = FakePort(
            TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            text = "{not json",
        )
        val repo = playlistRepo(port)
        assertTrue(repo.load())
        assertEquals(0, port.writes) // load never writes/preserves
        repo.create(id = "p1", title = "List", now = 1L)
        assertEquals("user_playlists.json.corrupt", port.preservedTo)
        assertEquals(listOf("p1"), repo.playlists.value.map { it.id })
    }

    @Test
    fun playlistPreserveFailureThrowsAndStateUnchanged() {
        val port = FakePort(
            TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
            text = "{not json",
            preserveResult = CorruptPreserveResult.FAILED,
        )
        val repo = playlistRepo(port)
        repo.load()
        assertFailsWith<IllegalStateException> {
            repo.create(id = "p1", title = "List", now = 1L)
        }
        assertTrue(repo.playlists.value.isEmpty())
        assertEquals(0, port.writes)
    }

    @Test
    fun playlistBackfillReportsChange() {
        val port = FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME)
        val repo = playlistRepo(port)
        repo.create(
            id = "p1",
            title = "List",
            initialItems = listOf(PlaylistItem(mediaId = "tt1", title = "Film")),
            now = 1L,
        )
        assertTrue(
            repo.backfillArtwork("tt1", "Film", "poster.jpg", null),
        )
        assertEquals(
            "poster.jpg",
            repo.playlists.value.single().items.single().posterUrl,
        )
        assertFalse(
            repo.backfillArtwork("tt1", "Film", "poster.jpg", null),
        )
    }

    @Test
    fun downloadLoadVerifiesCompletedAndReportsAutoResume() {
        val port = FakePort(TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME)
        val seed = downloadRepo(port)
        seed.upsertPrepend(
            download("done", DownloadState.COMPLETED, localFilePath = "/gone.mp4"),
        )
        seed.upsertPrepend(
            download("zombie", DownloadState.DOWNLOADING),
        )
        seed.upsertPrepend(
            download(
                "waiting",
                DownloadState.PAUSED,
                failureReason = DownloadRecoveryPolicy.WAITING_FOR_WIFI,
            ),
        )
        seed.upsertPrepend(download("user-paused", DownloadState.PAUSED))

        val repo = downloadRepo(port)
        val result = repo.load(fileExists = { false })
        assertFalse(result.corrupt)
        assertEquals(setOf("zombie", "waiting"), result.autoResumeIds.toSet())
        val done = repo.downloads.value.single { it.id == "done" }
        assertEquals(DownloadState.FAILED, done.state)
        assertEquals(DownloadRecoveryPolicy.FILE_REMOVED_REASON, done.failureReason)
    }

    @Test
    fun downloadMutationsPublishPersistedList() {
        val port = FakePort(TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME)
        val repo = downloadRepo(port)
        repo.upsertPrepend(download("a"))
        repo.upsertPrepend(download("b"))
        repo.upsertPrepend(download("a", DownloadState.DOWNLOADING))
        // Replace-by-id prepends, no duplicate row.
        assertEquals(listOf("a", "b"), repo.downloads.value.map { it.id })
        assertTrue(repo.anyActive())

        repo.pauseUser("a")
        val paused = repo.downloads.value.single { it.id == "a" }
        assertEquals(DownloadState.PAUSED, paused.state)
        assertEquals(null, paused.failureReason) // stays out of auto-resume
        assertFalse(repo.anyActive())

        val reloaded = downloadRepo(port)
        reloaded.load(fileExists = { true })
        assertEquals(repo.downloads.value, reloaded.downloads.value)
    }

    @Test
    fun downloadMarkErrorReturnsRecoverableDecision() {
        val port = FakePort(TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME)
        val repo = downloadRepo(port)
        repo.upsertPrepend(download("a", DownloadState.DOWNLOADING))
        assertTrue(repo.markError("a", "connection lost"))
        assertEquals(
            DownloadState.PAUSED,
            repo.downloads.value.single().state,
        )
        repo.markDownloading("a")
        assertFalse(repo.markError("a", "HTTP 404"))
        assertEquals(
            DownloadState.FAILED,
            repo.downloads.value.single().state,
        )
    }

    @Test
    fun downloadCorruptLoadReportsAndPreservesOnMutation() {
        val port = FakePort(
            TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
            text = "[{\"state\":\"DONE\"}]",
        )
        val repo = downloadRepo(port)
        // Legacy DONE state is corrupt, never rescued (M pin).
        val result = repo.load(fileExists = { true })
        assertTrue(result.corrupt)
        assertTrue(result.autoResumeIds.isEmpty())
        assertEquals(0, port.writes)
        repo.upsertPrepend(download("a"))
        assertEquals("download_metadata.json.corrupt", port.preservedTo)
        assertEquals(listOf("a"), repo.downloads.value.map { it.id })
    }

    @Test
    fun playlistRestoreMergeForcesVisible() {
        val port = FakePort(TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME)
        val repo = playlistRepo(port)
        repo.restoreMerge(
            incoming = listOf(
                Playlist(id = "p1", title = "Restored", isDeleted = true),
            ),
            now = 500L,
        )
        assertEquals(listOf("p1"), repo.visiblePlaylists.map { it.id })
        assertEquals(500L, repo.playlists.value.single().clientUpdatedAtMs)
    }
}
