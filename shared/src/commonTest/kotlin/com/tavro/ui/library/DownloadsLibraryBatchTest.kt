// Expert Y round6 (sascio): guard tests for DownloadsLedgerTab support extractions.
// Pins formatDownloadBytes thresholds (app DownloadRepository.formatBytes), LibraryItem.progress,
// and QuietRecede stagger math so extractions cannot drift. kotlin-test only. Compile UNVERIFIED.
package com.tavro.ui.library

import com.tavro.core.model.MediaType
import com.tavro.download.formatDownloadBytes
import com.tavro.ui.theme.QuietRecedeFrame
import com.tavro.ui.theme.computeBatchExitStaggers
import com.tavro.ui.theme.evaluateQuietRecedeExit
import com.tavro.ui.theme.maxVisibleExitStaggerMs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadsLibraryBatchTest {

    @Test
    fun formatDownloadBytesThresholdsPinned() {
        assertEquals("0 MB", formatDownloadBytes(0L))
        assertEquals("0 MB", formatDownloadBytes(-5L))
        assertEquals("5.0 MB", formatDownloadBytes(5L * 1024 * 1024))
        assertEquals("512 MB", formatDownloadBytes(512L * 1024 * 1024))
        assertEquals("1.50 GB", formatDownloadBytes(1536L * 1024 * 1024))
    }

    @Test
    fun libraryItemProgressClamped() {
        fun item(pos: Long, dur: Long) = LibraryItem(
            id = "1", mediaId = "m1", title = "T", posterUrl = null, backdropUrl = null,
            mediaType = MediaType.MOVIE, rating = null, year = null,
            currentPositionMs = pos, durationMs = dur,
        )
        assertEquals(0f, item(10L, 0L).progress)
        assertEquals(0.5f, item(50L, 100L).progress)
        assertEquals(1f, item(200L, 100L).progress)
        assertEquals(LibraryFilter.ALL, LibraryFilter.entries.first())
        assertEquals(3, LibrarySortOrder.entries.size)
    }

    @Test
    fun quietRecedeStaggersBounded() {
        val staggers = computeBatchExitStaggers(
            targetIds = setOf("a", "b", "c", "offscreen"),
            visibleIdsInOrder = listOf("a", "b", "c"),
        )
        assertEquals(0L, staggers["offscreen"])
        assertTrue((staggers["c"] ?: 0L) <= 55L)
        assertEquals(staggers.values.max(), maxVisibleExitStaggerMs(staggers))
        assertEquals(0L, maxVisibleExitStaggerMs(emptyMap()))
        assertFalse(QuietRecedeFrame.Idle.isActive)
        assertTrue(evaluateQuietRecedeExit(0.5f).isActive)
    }
}
