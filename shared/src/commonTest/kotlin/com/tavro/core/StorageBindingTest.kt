// Expert M guard tests (sascio). Compile UNVERIFIED; CI at pushed head
// is gate. kotlin.test only, synchronous, no new deps (commonTest =
// kotlin("test")). Pins the shipped :app storage behaviour the codecs
// and policies mirror; binds nothing, enables no secret migration,
// introduces no draft_* identity.
package com.tavro.core

import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageBindingTest {

    // --- favorite_media_ids: plain comma String, never stringSet ---

    @Test
    fun favoriteIdsDecodeMirrorsPreferencesImpl() {
        assertEquals(emptySet(), FavoriteMediaIdsCodec.decode(null))
        assertEquals(emptySet(), FavoriteMediaIdsCodec.decode(""))
        assertEquals(setOf("tt1", "tt2"), FavoriteMediaIdsCodec.decode("tt1,,tt2,"))
        // Duplicates collapse (Set), blanks drop, ids are NOT trimmed.
        assertEquals(setOf("tt1", " tt2 "), FavoriteMediaIdsCodec.decode("tt1,tt1, tt2 "))
    }

    @Test
    fun favoriteIdsEncodeIsCommaJoined() {
        assertEquals("", FavoriteMediaIdsCodec.encode(emptySet()))
        assertEquals("tt1", FavoriteMediaIdsCodec.encode(setOf("tt1")))
        assertEquals(
            setOf("tt1", "tt2"),
            FavoriteMediaIdsCodec.decode(FavoriteMediaIdsCodec.encode(setOf("tt1", "tt2"))),
        )
    }

    // --- user_playlists.json ---

    @Test
    fun playlistsJsonRoundTripsIncludingTombstone() {
        val playlists = listOf(
            Playlist(
                id = "p1",
                title = "Weekend",
                items = listOf(PlaylistItem(mediaId = "tt1", title = "Dune")),
                createdAt = 10L,
                clientUpdatedAtMs = 20L,
            ),
            Playlist(id = "p2", title = "Gone", isDeleted = true),
        )
        assertEquals(playlists, PlaylistsJsonCodec.decodeOrEmpty(PlaylistsJsonCodec.encode(playlists)))
    }

    @Test
    fun playlistsJsonToleratesUnknownKeysAndCorruption() {
        val withUnknown = """[{"id":"p1","title":"X","futureField":1}]"""
        assertEquals(listOf("p1"), PlaylistsJsonCodec.decodeOrEmpty(withUnknown).map { it.id })
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrEmpty(null))
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrEmpty("  "))
        assertEquals(emptyList(), PlaylistsJsonCodec.decodeOrEmpty("{not json"))
    }

    @Test
    fun playlistLoadMergeKeepsInMemoryRowsAndAppendsMissingDiskRows() {
        val disk = listOf(Playlist(id = "a", title = "Disk A"), Playlist(id = "b", title = "Disk B"))
        assertEquals(disk, PlaylistLoadPolicy.mergeLoaded(emptyList(), disk))
        val memory = listOf(Playlist(id = "a", title = "Memory A"))
        assertEquals(
            listOf("Memory A", "Disk B"),
            PlaylistLoadPolicy.mergeLoaded(memory, disk).map { it.title },
        )
        assertEquals(
            listOf("a"),
            PlaylistLoadPolicy.visible(
                listOf(Playlist(id = "a", title = "A"), Playlist(id = "b", title = "B", isDeleted = true)),
            ).map { it.id },
        )
    }

    // --- download_metadata.json + download_auth_context headers ---

    @Test
    fun downloadMetadataJsonRoundTrips() {
        val items = listOf(
            DownloadItem(
                id = "d1",
                mediaId = "tt1",
                title = "Dune",
                state = DownloadState.PAUSED,
                localFilePath = "/files/d1.mp4",
            ),
        )
        assertEquals(items, DownloadMetadataJsonCodec.decodeOrEmpty(DownloadMetadataJsonCodec.encode(items)))
        assertEquals(emptyList(), DownloadMetadataJsonCodec.decodeOrEmpty(""))
        assertEquals(emptyList(), DownloadMetadataJsonCodec.decodeOrEmpty("[broken"))
    }

    @Test
    fun downloadMetadataLegacyDoneStateFailsDecodeAsShipped() {
        // DownloadState has no DONE and no shipped build persisted it;
        // the codec must not string-preprocess titles to rescue it.
        val legacy = """[{"id":"d1","mediaId":"tt1","title":"X","state":"DONE"}]"""
        assertEquals(emptyList(), DownloadMetadataJsonCodec.decodeOrEmpty(legacy))
    }

    @Test
    fun authHeadersJsonRoundTripsAndCorruptionRestoresEmpty() {
        val headers = mapOf("Referer" to "https://example.invalid/", "X-Test" to "1")
        assertEquals(headers, DownloadAuthHeadersCodec.decodeOrEmpty(DownloadAuthHeadersCodec.encode(headers)))
        assertEquals(emptyMap(), DownloadAuthHeadersCodec.decodeOrEmpty(null))
        assertEquals(emptyMap(), DownloadAuthHeadersCodec.decodeOrEmpty("{broken"))
    }

    // --- playback_history completion threshold 0.90 ---

    @Test
    fun completionThresholdIsExactlyNinetyPercent() {
        assertEquals(0.90f, PlaybackCompletionPolicy.COMPLETION_RATIO)
        assertFalse(PlaybackCompletionPolicy.isCompleted(899_999L, 1_000_000L))
        assertTrue(PlaybackCompletionPolicy.isCompleted(900_000L, 1_000_000L))
        assertTrue(PlaybackCompletionPolicy.isCompleted(1_000_000L, 1_000_000L))
        assertFalse(PlaybackCompletionPolicy.isCompleted(900_000L, 0L))
        assertFalse(PlaybackCompletionPolicy.isCompleted(900_000L, 1_000_000L, allowComplete = false))
    }

    @Test
    fun continueWatchingEligibilityMatchesDaoRowFilters() {
        fun row(
            positionMs: Long = 5_000L,
            isCompleted: Boolean = false,
            isDismissed: Boolean = false,
            isDeleted: Boolean = false,
        ) = PlaybackHistoryEntity(
            id = "default_user::default::tt1",
            mediaId = "tt1",
            title = "Dune",
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            posterUrl = null,
            backdropUrl = null,
            currentPositionMs = positionMs,
            durationMs = 100_000L,
            isCompleted = isCompleted,
            isDismissedFromContinueWatching = isDismissed,
            isDeleted = isDeleted,
        )
        assertTrue(PlaybackCompletionPolicy.isContinueWatchingEligible(row()))
        assertFalse(PlaybackCompletionPolicy.isContinueWatchingEligible(row(positionMs = 1_000L)))
        assertTrue(PlaybackCompletionPolicy.isContinueWatchingEligible(row(positionMs = 1_001L)))
        assertFalse(PlaybackCompletionPolicy.isContinueWatchingEligible(row(isCompleted = true)))
        assertFalse(PlaybackCompletionPolicy.isContinueWatchingEligible(row(isDismissed = true)))
        assertFalse(PlaybackCompletionPolicy.isContinueWatchingEligible(row(isDeleted = true)))
    }

    // --- download recovery ---

    @Test
    fun completedRowWithMissingFileFailsButNullPathStaysCompleted() {
        val items = listOf(
            DownloadItem(id = "gone", mediaId = "tt1", title = "A",
                state = DownloadState.COMPLETED, localFilePath = "/files/gone.mp4"),
            DownloadItem(id = "kept", mediaId = "tt2", title = "B",
                state = DownloadState.COMPLETED, localFilePath = "/files/kept.mp4"),
            DownloadItem(id = "nopath", mediaId = "tt3", title = "C",
                state = DownloadState.COMPLETED, localFilePath = null),
            DownloadItem(id = "partial", mediaId = "tt4", title = "D",
                state = DownloadState.PAUSED, localFilePath = "/files/gone.mp4"),
        )
        val verified = DownloadRecoveryPolicy.verifyCompletedFiles(items) { it == "/files/kept.mp4" }
        assertEquals(DownloadState.FAILED, verified[0].state)
        assertEquals("File removed from storage", verified[0].failureReason)
        assertEquals(DownloadState.COMPLETED, verified[1].state)
        assertEquals(DownloadState.COMPLETED, verified[2].state) // shipped quirk
        assertEquals(DownloadState.PAUSED, verified[3].state)
    }

    @Test
    fun autoResumeCandidatesAreZombiesAndNetworkPausedOnly() {
        fun item(id: String, state: DownloadState, reason: String? = null) =
            DownloadItem(id = id, mediaId = "tt1", title = "X", state = state, failureReason = reason)
        val items = listOf(
            item("downloading", DownloadState.DOWNLOADING),
            item("queued", DownloadState.QUEUED),
            item("wifi", DownloadState.PAUSED, "Waiting for Wi-Fi"),
            item("network", DownloadState.PAUSED, "Waiting for network"),
            item("userPaused", DownloadState.PAUSED),
            item("failed", DownloadState.FAILED, "Waiting for Wi-Fi"),
            item("done", DownloadState.COMPLETED),
        )
        assertEquals(
            listOf("downloading", "queued", "wifi", "network"),
            DownloadRecoveryPolicy.autoResumeCandidates(items).map { it.id },
        )
    }
}
