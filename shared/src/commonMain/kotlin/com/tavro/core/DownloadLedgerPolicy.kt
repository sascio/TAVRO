// Download ledger aggregates (Expert BS, round 17, sascio). Compile
// UNVERIFIED in staging; exact-head CI is the gate.
//
// Pure read-side aggregates over the shared DownloadItem list, for
// the downloads ledger / settings storage surfaces: the partition
// rule mirrors the landed shared DownloadsLedgerTab (active =
// DOWNLOADING/QUEUED/PAUSED/FAILED, completed separate), and the
// byte totals are the sums those surfaces render. List order is
// preserved everywhere (metadata list is newest-first by prepend, AM
// pin), so partitions read exactly as the shipped tab shows them.
//
// Metadata only: ids, states and byte counts. streamUrl/headers on
// DownloadItem are never read here, so an aggregate is always safe
// to log. Nothing wired; DownloadMetadataRepository stays the state
// owner and :app stays sole download owner until the rewire.
package com.tavro.core

import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState

/** Counts + byte totals for one download list snapshot. */
data class DownloadLedgerSummary(
    val totalCount: Int,
    val queuedCount: Int,
    val downloadingCount: Int,
    val pausedCount: Int,
    val completedCount: Int,
    val failedCount: Int,
    /** Bytes on disk for completed rows (landed tab formula:
     *  max(bytesDownloaded, totalBytes) per row). */
    val completedBytes: Long,
    /** Partial bytes held by non-completed rows. */
    val partialBytes: Long,
) {
    val activeCount: Int
        get() = queuedCount + downloadingCount + pausedCount + failedCount

    /** Ledger storage footprint: completed + partial bytes. */
    val storageUsedBytes: Long get() = completedBytes + partialBytes

    val isEmpty: Boolean get() = totalCount == 0
}

object DownloadLedgerPolicy {

    /** Landed DownloadsLedgerTab active partition, verbatim states. */
    fun isActive(item: DownloadItem): Boolean =
        item.state == DownloadState.DOWNLOADING ||
            item.state == DownloadState.QUEUED ||
            item.state == DownloadState.PAUSED ||
            item.state == DownloadState.FAILED

    fun active(items: List<DownloadItem>): List<DownloadItem> =
        items.filter { isActive(it) }

    fun completed(items: List<DownloadItem>): List<DownloadItem> =
        items.filter { it.state == DownloadState.COMPLETED }

    fun byState(items: List<DownloadItem>, state: DownloadState): List<DownloadItem> =
        items.filter { it.state == state }

    fun summarize(items: List<DownloadItem>): DownloadLedgerSummary {
        var queued = 0
        var downloading = 0
        var paused = 0
        var completedCount = 0
        var failed = 0
        var completedBytes = 0L
        var partialBytes = 0L
        for (item in items) {
            when (item.state) {
                DownloadState.QUEUED -> queued++
                DownloadState.DOWNLOADING -> downloading++
                DownloadState.PAUSED -> paused++
                DownloadState.COMPLETED -> {
                    completedCount++
                    completedBytes += item.bytesDownloaded.coerceAtLeast(item.totalBytes)
                }
                DownloadState.FAILED -> failed++
            }
            if (item.state != DownloadState.COMPLETED) {
                partialBytes += item.bytesDownloaded.coerceAtLeast(0L)
            }
        }
        return DownloadLedgerSummary(
            totalCount = items.size,
            queuedCount = queued,
            downloadingCount = downloading,
            pausedCount = paused,
            completedCount = completedCount,
            failedCount = failed,
            completedBytes = completedBytes,
            partialBytes = partialBytes,
        )
    }

    /**
     * Rows grouped by media for series/movie ledger sections. Key is
     * mediaId lowercased (matchesItem matches mediaId
     * case-insensitively, U pin); group order is first-seen in list
     * order and rows keep list order inside a group.
     */
    fun groupByMedia(items: List<DownloadItem>): Map<String, List<DownloadItem>> =
        items.groupBy { it.mediaId.lowercase() }

    /** Completed episode/movie rows for one media, list order kept. */
    fun completedForMedia(
        items: List<DownloadItem>,
        mediaId: String,
    ): List<DownloadItem> = items.filter {
        it.state == DownloadState.COMPLETED &&
            it.mediaId.equals(mediaId, ignoreCase = true)
    }

    /**
     * Byte-weighted progress across in-flight rows with a known
     * total (DOWNLOADING/QUEUED/PAUSED, totalBytes > 0); 0f when
     * nothing qualifies, clamped to 0f..1f. FAILED rows are excluded:
     * their partial bytes are not progress toward completion.
     */
    fun inFlightProgressFraction(items: List<DownloadItem>): Float {
        var downloaded = 0L
        var total = 0L
        for (item in items) {
            val inFlight = item.state == DownloadState.DOWNLOADING ||
                item.state == DownloadState.QUEUED ||
                item.state == DownloadState.PAUSED
            if (inFlight && item.totalBytes > 0L) {
                total += item.totalBytes
                downloaded += item.bytesDownloaded.coerceIn(0L, item.totalBytes)
            }
        }
        if (total <= 0L) return 0f
        return (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Rows whose partial bytes a cleanup could reclaim: FAILED rows
     * only. PAUSED rows are resumable and never listed here; deleting
     * anything stays with the repository/engine owner.
     */
    fun reclaimableFailed(items: List<DownloadItem>): List<DownloadItem> =
        items.filter {
            it.state == DownloadState.FAILED && it.bytesDownloaded > 0L
        }
}
