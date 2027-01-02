// Download storage preflight + estimate policy (Expert BS, round 17,
// sascio). Compile UNVERIFIED in staging; exact-head CI is the gate.
//
// The pure decision half of shipped :app DownloadRepository storage
// handling, extracted so a shared downloads surface (and batch
// planning) stops re-deriving it: parseEstimatedBytes and the
// checkStorageCapacity decision verbatim, with the platform reads
// (StatFs available bytes, directory walk) injected by the caller —
// same convention as DownloadRecoveryPolicy's injected fileExists.
// DownloadStoragePreflight / StorageStats themselves already live in
// shared com.tavro.download beside DownloadItem; this file only adds
// the policy over them and invents no new result type.
//
// Nothing wired: :app DownloadRepository remains sole owner of the
// download directory, engine dispatch and persistMetadata. No
// headers, URLs or credentials are read here; estimates are the
// human size strings streams already carry ("~2.0 GB").
package com.tavro.core

import com.tavro.download.StorageStats

/** Shipped StoragePreflightResult shape, ported (see header). */
sealed class DownloadStoragePreflight {
    object Sufficient : DownloadStoragePreflight()
    data class InsufficientSpace(
        val requiredBytes: Long,
        val availableBytes: Long,
    ) : DownloadStoragePreflight()
    data class UnsupportedStream(
        val reason: String = "Unsupported stream format",
    ) : DownloadStoragePreflight()

    val isSuccessful: Boolean get() = this is Sufficient
}

object DownloadStoragePolicy {

    /** Shipped SAFETY_STORAGE_BUFFER_BYTES: 500 MB kept free. */
    const val SAFETY_STORAGE_BUFFER_BYTES: Long = 500L * 1024L * 1024L

    /**
     * parseEstimatedBytes verbatim: "~2.0 GB" / "700 MB" / "512 KB"
     * to bytes (binary units, first letter of the unit decides);
     * null/blank/unparseable/unknown-unit -> 0, which preflight
     * treats as "unknown, let it through" exactly as shipped.
     */
    fun parseEstimatedBytes(sizeStr: String?): Long {
        if (sizeStr.isNullOrBlank()) return 0L
        return try {
            val clean = sizeStr.replace("~", "").trim()
            val parts = clean.split(Regex("\\s+"))
            val num = parts.getOrNull(0)?.toDoubleOrNull() ?: return 0L
            val unit = parts.getOrNull(1)?.uppercase() ?: return 0L
            when {
                unit.startsWith("G") -> (num * 1024.0 * 1024.0 * 1024.0).toLong()
                unit.startsWith("M") -> (num * 1024.0 * 1024.0).toLong()
                unit.startsWith("K") -> (num * 1024.0).toLong()
                else -> 0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    /** Bytes usable for a new download after the safety buffer. */
    fun usableBytes(availableBytes: Long): Long =
        (availableBytes - SAFETY_STORAGE_BUFFER_BYTES).coerceAtLeast(0L)

    /**
     * checkStorageCapacity decision verbatim, StatFs injected:
     * unknown estimate (<= 0) is Sufficient; estimate above usable
     * (available minus buffer) is InsufficientSpace reporting the
     * RAW available bytes, as shipped does — callers render that
     * number, so it is not "fixed" to usable here.
     */
    fun preflight(estimatedBytes: Long, availableBytes: Long): DownloadStoragePreflight {
        if (estimatedBytes <= 0L) return DownloadStoragePreflight.Sufficient
        if (estimatedBytes > usableBytes(availableBytes)) {
            return DownloadStoragePreflight.InsufficientSpace(
                requiredBytes = estimatedBytes,
                availableBytes = availableBytes,
            )
        }
        return DownloadStoragePreflight.Sufficient
    }

    /** Size-string convenience over [parseEstimatedBytes] + [preflight]. */
    fun preflightForSize(sizeStr: String?, availableBytes: Long): DownloadStoragePreflight =
        preflight(parseEstimatedBytes(sizeStr), availableBytes)

    /**
     * Batch composition (new, labelled): shipped batch enqueue checks
     * each episode against the same available bytes and stops at the
     * first InsufficientSpace, so a batch can pass item-by-item and
     * still overrun in total. This plans cumulatively instead:
     * returns the index of the first estimate that pushes the running
     * total past usable, or -1 when the whole batch fits. Unknown
     * estimates (<= 0) add nothing, matching single-item semantics.
     * Planning only; enqueue/stop behaviour stays with the caller.
     */
    fun firstIndexExceedingCapacity(
        estimatedBytes: List<Long>,
        availableBytes: Long,
    ): Int {
        val usable = usableBytes(availableBytes)
        var running = 0L
        estimatedBytes.forEachIndexed { index, estimate ->
            if (estimate > 0L) {
                running += estimate
                if (running > usable) return index
            }
        }
        return -1
    }

    /**
     * getStorageStats file filter verbatim, walk injected: hidden
     * entries and in-progress suffixes (.part/.download/.tmp) do not
     * count toward app-used bytes. Name-only rule; the caller walks
     * and supplies (name, length) for files under non-hidden dirs,
     * exactly the shipped onEnter/filter split.
     */
    fun isCountedStorageFile(fileName: String): Boolean =
        !fileName.startsWith(".") &&
            !fileName.endsWith(".part") &&
            !fileName.endsWith(".download") &&
            !fileName.endsWith(".tmp")

    /** App-used bytes over injected (name, length) pairs. */
    fun appUsedBytes(files: List<Pair<String, Long>>): Long =
        files.filter { (name, _) -> isCountedStorageFile(name) }
            .sumOf { (_, length) -> length.coerceAtLeast(0L) }

    /** StorageStats composition over injected platform reads. */
    fun storageStats(
        files: List<Pair<String, Long>>,
        freeBytes: Long,
        totalBytes: Long,
    ): StorageStats = StorageStats(
        appUsedBytes = appUsedBytes(files),
        freeBytes = freeBytes,
        totalBytes = totalBytes,
    )
}
