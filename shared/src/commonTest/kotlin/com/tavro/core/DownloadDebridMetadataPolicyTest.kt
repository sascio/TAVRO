// Expert BS round 17 tests (sascio): debrid selection presence-only,
// storage preflight/estimate, ledger aggregates. Compile UNVERIFIED
// in staging; exact-head CI is the gate. kotlin-test only, no fakes:
// every input is a value, mirroring the pure policies under test.
package com.tavro.core

import com.tavro.core.debrid.DebridKeyPresence
import com.tavro.core.debrid.DebridProviderSelection
import com.tavro.core.debrid.DebridProviderType
import com.tavro.core.debrid.DebridSelection
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadDebridMetadataPolicyTest {

    // ---- Debrid selection (shipped resolver, presence-only) ----

    @Test
    fun debridDisabledAlwaysSelectsNone() {
        val presence = DebridKeyPresence(realDebrid = true, torBox = true)
        assertEquals(
            DebridSelection.DISABLED,
            DebridProviderSelection.resolve(false, "REAL_DEBRID", presence),
        )
    }

    @Test
    fun preferredProviderWithKeyWins() {
        val presence = DebridKeyPresence(realDebrid = true, allDebrid = true)
        val selection = DebridProviderSelection.resolve(true, "all_debrid", presence)
        assertTrue(selection.enabled)
        assertEquals(DebridProviderType.ALL_DEBRID, selection.provider)
    }

    @Test
    fun preferredWithoutKeyFallsBackInShippedOrder() {
        val presence = DebridKeyPresence(allDebrid = true, torBox = true)
        assertEquals(
            DebridProviderType.ALL_DEBRID,
            DebridProviderSelection.resolve(true, "REAL_DEBRID", presence).provider,
        )
        assertEquals(
            DebridProviderType.TORBOX,
            DebridProviderSelection.resolve(
                true, "REAL_DEBRID", DebridKeyPresence(torBox = true),
            ).provider,
        )
    }

    @Test
    fun preferredNoneStillFallsBackShippedQuirk() {
        // Shipped: NONE's key is "", so fallback picks first configured.
        val selection = DebridProviderSelection.resolve(
            true, "NONE", DebridKeyPresence(torBox = true),
        )
        assertTrue(selection.enabled)
        assertEquals(DebridProviderType.TORBOX, selection.provider)
    }

    @Test
    fun noKeysOrUnknownProviderSelectsNone() {
        assertEquals(
            DebridSelection.DISABLED,
            DebridProviderSelection.resolve(true, "REAL_DEBRID", DebridKeyPresence()),
        )
        assertEquals(DebridProviderType.NONE, DebridProviderType.fromId("bogus"))
        assertEquals(DebridProviderType.NONE, DebridProviderType.fromId(null))
        assertEquals(
            listOf(DebridProviderType.REAL_DEBRID, DebridProviderType.TORBOX),
            DebridKeyPresence(realDebrid = true, torBox = true).configuredProviders(),
        )
    }

    // ---- Storage estimate + preflight ----

    @Test
    fun parseEstimatedBytesMirrorsShippedUnits() {
        assertEquals(2L * 1024 * 1024 * 1024, DownloadStoragePolicy.parseEstimatedBytes("~2.0 GB"))
        assertEquals(700L * 1024 * 1024, DownloadStoragePolicy.parseEstimatedBytes("700 MB"))
        assertEquals(512L * 1024, DownloadStoragePolicy.parseEstimatedBytes("512 KB"))
        assertEquals(0L, DownloadStoragePolicy.parseEstimatedBytes(null))
        assertEquals(0L, DownloadStoragePolicy.parseEstimatedBytes(""))
        assertEquals(0L, DownloadStoragePolicy.parseEstimatedBytes("2.0"))
        assertEquals(0L, DownloadStoragePolicy.parseEstimatedBytes("2.0 TB"))
        assertEquals(0L, DownloadStoragePolicy.parseEstimatedBytes("huge GB"))
    }

    @Test
    fun preflightKeepsSafetyBufferAndReportsRawAvailable() {
        val buffer = DownloadStoragePolicy.SAFETY_STORAGE_BUFFER_BYTES
        val available = buffer + 100L
        assertTrue(
            DownloadStoragePolicy.preflight(100L, available)
                is DownloadStoragePreflight.Sufficient,
        )
        val insufficient = DownloadStoragePolicy.preflight(101L, available)
        assertTrue(insufficient is DownloadStoragePreflight.InsufficientSpace)
        assertEquals(101L, insufficient.requiredBytes)
        assertEquals(available, insufficient.availableBytes)
        // Unknown estimate passes even with no space, as shipped.
        assertTrue(
            DownloadStoragePolicy.preflight(0L, 0L)
                is DownloadStoragePreflight.Sufficient,
        )
    }

    @Test
    fun batchCapacityIsCumulative() {
        val buffer = DownloadStoragePolicy.SAFETY_STORAGE_BUFFER_BYTES
        val available = buffer + 250L
        assertEquals(
            -1,
            DownloadStoragePolicy.firstIndexExceedingCapacity(
                listOf(100L, 0L, 150L), available,
            ),
        )
        assertEquals(
            2,
            DownloadStoragePolicy.firstIndexExceedingCapacity(
                listOf(100L, 100L, 100L), available,
            ),
        )
    }

    @Test
    fun countedStorageFilesExcludeHiddenAndPartials() {
        val files = listOf(
            "movie.mp4" to 100L,
            ".hidden" to 50L,
            "ep.part" to 40L,
            "ep.download" to 30L,
            "ep.tmp" to 20L,
            "index.m3u8" to 10L,
        )
        assertEquals(110L, DownloadStoragePolicy.appUsedBytes(files))
        val stats = DownloadStoragePolicy.storageStats(files, freeBytes = 5L, totalBytes = 9L)
        assertEquals(110L, stats.appUsedBytes)
        assertEquals(5L, stats.freeBytes)
        assertEquals(9L, stats.totalBytes)
    }

    // ---- Ledger aggregates ----

    private fun item(
        id: String,
        state: DownloadState,
        mediaId: String = "m-$id",
        bytesDownloaded: Long = 0L,
        totalBytes: Long = 0L,
    ) = DownloadItem(
        id = id,
        mediaId = mediaId,
        title = "Title $id",
        state = state,
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
    )

    @Test
    fun ledgerSummaryPartitionsAndBytes() {
        val items = listOf(
            item("a", DownloadState.DOWNLOADING, bytesDownloaded = 30L, totalBytes = 100L),
            item("b", DownloadState.COMPLETED, bytesDownloaded = 90L, totalBytes = 100L),
            item("c", DownloadState.FAILED, bytesDownloaded = 10L, totalBytes = 100L),
            item("d", DownloadState.PAUSED, bytesDownloaded = 0L, totalBytes = 50L),
        )
        val summary = DownloadLedgerPolicy.summarize(items)
        assertEquals(4, summary.totalCount)
        assertEquals(3, summary.activeCount)
        assertEquals(1, summary.completedCount)
        assertEquals(100L, summary.completedBytes)
        assertEquals(40L, summary.partialBytes)
        assertEquals(140L, summary.storageUsedBytes)
        assertEquals(
            listOf("a", "c", "d"),
            DownloadLedgerPolicy.active(items).map { it.id },
        )
        assertEquals(
            listOf("c"),
            DownloadLedgerPolicy.reclaimableFailed(items).map { it.id },
        )
    }

    @Test
    fun ledgerGroupingIsCaseInsensitiveAndOrderPreserving() {
        val items = listOf(
            item("e2", DownloadState.COMPLETED, mediaId = "Show1"),
            item("m1", DownloadState.COMPLETED, mediaId = "movie9"),
            item("e1", DownloadState.QUEUED, mediaId = "show1"),
        )
        val groups = DownloadLedgerPolicy.groupByMedia(items)
        assertEquals(listOf("show1", "movie9"), groups.keys.toList())
        assertEquals(listOf("e2", "e1"), groups.getValue("show1").map { it.id })
        assertEquals(
            listOf("e2"),
            DownloadLedgerPolicy.completedForMedia(items, "SHOW1").map { it.id },
        )
    }

    @Test
    fun inFlightProgressIsByteWeightedAndExcludesFailed() {
        val items = listOf(
            item("a", DownloadState.DOWNLOADING, bytesDownloaded = 50L, totalBytes = 100L),
            item("b", DownloadState.PAUSED, bytesDownloaded = 100L, totalBytes = 300L),
            item("c", DownloadState.FAILED, bytesDownloaded = 100L, totalBytes = 100L),
            item("d", DownloadState.QUEUED, bytesDownloaded = 0L, totalBytes = 0L),
        )
        assertEquals(0.375f, DownloadLedgerPolicy.inFlightProgressFraction(items))
        assertEquals(0f, DownloadLedgerPolicy.inFlightProgressFraction(emptyList()))
        assertFalse(DownloadLedgerPolicy.summarize(items).isEmpty)
        assertTrue(DownloadLedgerPolicy.summarize(emptyList()).isEmpty)
    }
}
