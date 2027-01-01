package com.tavro.player

import com.tavro.core.platform.TavroLock
import com.tavro.core.platform.withLock
import kotlin.concurrent.Volatile

/**
 * Sequential-stream engine, common policy lane (sascio, expert DS round30).
 *
 * Pure port of :app `ui/player/sequential/ files` (~1581L) decisions that need
 * no platform type: cluster index + EBML scanner (DM next-safest hint),
 * sequential-stream recognition, seek-map decision trees, session byte
 * math and the redirect pin store. Android Media3 actuals live in
 * `SequentialEngine.android.kt`; the download/disk session itself
 * (Context/StorageManager/coroutine single-pipe) is the next lane and
 * arrives behind caller seams there — no singleton is bound here.
 *
 * Verbatim app behaviour, quirks pinned in commonTest: exact-case
 * response-header keys, monotonic cluster rejection, 64-byte timestamp
 * search window, never-START seek synthesis, chunk-0 eviction anchor.
 * Container arrives as the shared [PlayerContainer] mirror; no held
 * model is referenced. No quality/height cap anywhere. Unwired.
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */

/** Matches Media3 `C.TIME_UNSET` so androidMain can compare directly. */
const val SEQUENTIAL_TIME_UNSET_US: Long = Long.MIN_VALUE + 1L

/** Matches Media3 `C.LENGTH_UNSET`. */
const val SEQUENTIAL_LENGTH_UNSET: Long = -1L

/** App `BridgeState`, verbatim. */
sealed interface BridgeState {
    data object Idle : BridgeState
    data class FastForwarding(
        val currentOffset: Long,
        val targetOffset: Long,
        val speedBytesPerSec: Long
    ) : BridgeState
    data class SeekClamped(val maxAvailableTimeUs: Long, val reason: String) : BridgeState
}

/** Common stand-in for Media3 `SeekPoint` (timeUs + byte position). */
data class SequentialSeekPoint(val timeUs: Long, val position: Long) {
    companion object {
        val START = SequentialSeekPoint(0L, 0L)
    }
}

/**
 * Thread-safe sparse index mapping Matroska Cluster timestamps (us) to
 * their exact starting byte offset. App verbatim except the read/write
 * lock collapses to [TavroLock] (exclusive; same mutual exclusion,
 * readers serialise — index reads are O(log n) array probes).
 */
class MatroskaClusterIndex {
    private val lock = TavroLock()
    private var timesUs = LongArray(2048)
    private var byteOffsets = LongArray(2048)
    var size: Int = 0
        private set

    // Default Matroska TimestampScale is 1,000,000 ns (1 ms = 1,000 us)
    @Volatile var timestampScaleNs: Long = 1_000_000L
    @Volatile var parsedDurationUs: Long = SEQUENTIAL_TIME_UNSET_US

    fun recordCluster(clusterTimecodeTicks: Long, clusterStartByteOffset: Long) {
        val timeUs = (clusterTimecodeTicks * timestampScaleNs) / 1_000L
        lock.withLock {
            if (size > 0 && byteOffsets[size - 1] == clusterStartByteOffset) return
            if (size > 0 && timeUs <= timesUs[size - 1]) return // Enforce monotonic order
            if (size == timesUs.size) {
                timesUs = timesUs.copyOf(timesUs.size * 2)
                byteOffsets = byteOffsets.copyOf(byteOffsets.size * 2)
            }
            timesUs[size] = timeUs
            byteOffsets[size] = clusterStartByteOffset
            size++
        }
    }

    fun getMaxIndexedTimeUs(): Long = lock.withLock {
        if (size == 0) 0L else timesUs[size - 1]
    }

    fun getMaxIndexedByteOffset(): Long = lock.withLock {
        if (size == 0) 0L else byteOffsets[size - 1]
    }

    /**
     * commonMain stand-in for the JVM-only `LongArray.binarySearch`:
     * index of [element] in [fromIndex, toIndex), else
     * `-(insertion point) - 1`, exactly the JVM contract callers decode.
     */
    private fun binarySearchLong(array: LongArray, element: Long, fromIndex: Int, toIndex: Int): Int {
        var low = fromIndex
        var high = toIndex - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val midVal = array[mid]
            when {
                midVal < element -> low = mid + 1
                midVal > element -> high = mid - 1
                else -> return mid
            }
        }
        return -(low + 1)
    }

    /** Closest indexed Cluster at or before [targetTimeUs]. */
    fun findFloorCluster(targetTimeUs: Long): SequentialSeekPoint? = lock.withLock {
        if (size == 0) return null
        val idx = binarySearchLong(timesUs, targetTimeUs, 0, size)
        val resolvedIdx = if (idx >= 0) idx else (-idx - 2).coerceAtLeast(0)
        SequentialSeekPoint(timesUs[resolvedIdx], byteOffsets[resolvedIdx])
    }
}

/**
 * Zero-allocation streaming byte scanner detecting Matroska Cluster
 * (0x1F43B675) followed by Timestamp (0xE7), plus SegmentInfo
 * TimestampScale (0x2AD7B1) / Duration (0x4489) in the first 1 MB.
 * App verbatim; JVM bit helpers become common equivalents
 * (`countLeadingZeroBits`, `Float/Double.fromBits`).
 */
class EbmlClusterStreamScanner(
    private val index: MatroskaClusterIndex
) {
    private var matchState = 0
    private var clusterStartOffset = 0L
    private var vintBytesRemaining = 0
    private var timestampBytesRemaining = 0
    private var timestampAccumulator = 0L

    // For skipping optional small elements before 0xE7 (CRC-32, Position, PrevSize)
    private var clusterBytesInspected = 0
    private var skipVintBytesRemaining = 0
    private var skipVintValue = 0L
    private var skipPayloadBytesRemaining = 0

    // Initial EBML SegmentInfo header scanner for TimestampScale/Duration
    private var headerState = 0
    private var headerMode = 0 // 1 = TimestampScale, 2 = Duration
    private var headerVintRemaining = 0
    private var headerVintValue = 0L
    private var headerPayloadLength = 0
    private var headerPayloadRemaining = 0
    private var headerAccumulator = 0L
    private var rawDurationVal: Double? = null

    fun onBytesReceived(buffer: ByteArray, offset: Int, length: Int, streamOffsetOfBufferStart: Long) {
        for (i in 0 until length) {
            val b = buffer[offset + i].toInt() and 0xFF
            val absPos = streamOffsetOfBufferStart + i

            if (absPos < 1024L * 1024L) {
                scanSegmentInfo(b)
            }

            when (matchState) {
                0 -> if (b == 0x1F) { clusterStartOffset = absPos; matchState = 1 }
                1 -> matchState = if (b == 0x43) 2 else if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                2 -> matchState = if (b == 0xB6) 3 else if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                3 -> matchState = if (b == 0x75) 4 else if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                4 -> {
                    val vintLen = b.countLeadingZeroBits() - 23
                    if (vintLen in 1..8) {
                        vintBytesRemaining = vintLen - 1
                        if (vintBytesRemaining == 0) {
                            clusterBytesInspected = 0
                            matchState = 6
                        } else {
                            matchState = 5
                        }
                    } else {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    }
                }
                5 -> {
                    vintBytesRemaining--
                    if (vintBytesRemaining == 0) {
                        clusterBytesInspected = 0
                        matchState = 6
                    }
                }
                6 -> {
                    clusterBytesInspected++
                    if (clusterBytesInspected > 64) {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    } else if (b == 0xE7) {
                        matchState = 7
                    } else if (b == 0xBF || b == 0xA7 || b == 0xAB) {
                        matchState = 9
                    } else if (b == 0xA3 || b == 0xA0) {
                        matchState = 0
                    } else {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    }
                }
                7 -> {
                    clusterBytesInspected++
                    val tsLen = b and 0x7F
                    if ((b and 0x80) != 0 && tsLen in 1..8) {
                        timestampBytesRemaining = tsLen
                        timestampAccumulator = 0L
                        matchState = 8
                    } else {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    }
                }
                8 -> {
                    clusterBytesInspected++
                    timestampAccumulator = (timestampAccumulator shl 8) or b.toLong()
                    timestampBytesRemaining--
                    if (timestampBytesRemaining == 0) {
                        index.recordCluster(timestampAccumulator, clusterStartOffset)
                        matchState = 0
                    }
                }
                9 -> {
                    clusterBytesInspected++
                    if (clusterBytesInspected > 64) {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    } else {
                        val vintLen = b.countLeadingZeroBits() - 23
                        if (vintLen in 1..8) {
                            val mask = (1 shl (8 - vintLen)) - 1
                            skipVintValue = (b and mask).toLong()
                            if (vintLen == 1) {
                                skipPayloadBytesRemaining = skipVintValue.toInt()
                                if (skipPayloadBytesRemaining > 64) {
                                    matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                                } else {
                                    matchState = if (skipPayloadBytesRemaining == 0) 6 else 11
                                }
                            } else {
                                skipVintBytesRemaining = vintLen - 1
                                matchState = 10
                            }
                        } else {
                            matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                        }
                    }
                }
                10 -> {
                    clusterBytesInspected++
                    if (clusterBytesInspected > 64) {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    } else {
                        skipVintValue = (skipVintValue shl 8) or b.toLong()
                        skipVintBytesRemaining--
                        if (skipVintBytesRemaining == 0) {
                            skipPayloadBytesRemaining = skipVintValue.toInt()
                            if (skipPayloadBytesRemaining > 64 || skipPayloadBytesRemaining < 0) {
                                matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                            } else {
                                matchState = if (skipPayloadBytesRemaining == 0) 6 else 11
                            }
                        }
                    }
                }
                11 -> {
                    clusterBytesInspected++
                    if (clusterBytesInspected > 64) {
                        matchState = if (b == 0x1F) { clusterStartOffset = absPos; 1 } else 0
                    } else {
                        skipPayloadBytesRemaining--
                        if (skipPayloadBytesRemaining <= 0) {
                            matchState = 6
                        }
                    }
                }
            }
        }
    }

    private fun scanSegmentInfo(b: Int) {
        when (headerState) {
            0 -> {
                if (b == 0x2A) headerState = 1
                else if (b == 0x44) headerState = 10
            }
            1 -> {
                if (b == 0xD7) headerState = 2
                else if (b == 0x2A) headerState = 1
                else if (b == 0x44) headerState = 10
                else headerState = 0
            }
            2 -> {
                if (b == 0xB1) {
                    headerMode = 1
                    headerState = 20
                } else if (b == 0x2A) {
                    headerState = 1
                } else if (b == 0x44) {
                    headerState = 10
                } else {
                    headerState = 0
                }
            }
            10 -> {
                if (b == 0x89) {
                    headerMode = 2
                    headerState = 20
                } else if (b == 0x44) {
                    headerState = 10
                } else if (b == 0x2A) {
                    headerState = 1
                } else {
                    headerState = 0
                }
            }
            20 -> {
                val vintLen = b.countLeadingZeroBits() - 23
                if (vintLen in 1..8) {
                    val mask = (1 shl (8 - vintLen)) - 1
                    headerVintValue = (b and mask).toLong()
                    if (vintLen == 1) {
                        headerPayloadLength = headerVintValue.toInt()
                        headerPayloadRemaining = headerPayloadLength
                        headerAccumulator = 0L
                        headerState = if (headerPayloadRemaining in 1..8) 22 else 0
                    } else {
                        headerVintRemaining = vintLen - 1
                        headerState = 21
                    }
                } else {
                    headerState = 0
                }
            }
            21 -> {
                headerVintValue = (headerVintValue shl 8) or b.toLong()
                headerVintRemaining--
                if (headerVintRemaining == 0) {
                    headerPayloadLength = headerVintValue.toInt()
                    headerPayloadRemaining = headerPayloadLength
                    headerAccumulator = 0L
                    headerState = if (headerPayloadRemaining in 1..8) 22 else 0
                }
            }
            22 -> {
                headerAccumulator = (headerAccumulator shl 8) or b.toLong()
                headerPayloadRemaining--
                if (headerPayloadRemaining == 0) {
                    if (headerMode == 1) {
                        if (headerAccumulator > 0L) {
                            index.timestampScaleNs = headerAccumulator
                            rawDurationVal?.let { dur ->
                                val durUs = ((dur * headerAccumulator) / 1000.0).toLong()
                                if (durUs > 0L) {
                                    index.parsedDurationUs = durUs
                                }
                            }
                        }
                    } else if (headerMode == 2) {
                        val durationVal = when (headerPayloadLength) {
                            4 -> Float.fromBits(headerAccumulator.toInt()).toDouble()
                            8 -> Double.fromBits(headerAccumulator)
                            else -> headerAccumulator.toDouble()
                        }
                        if (durationVal > 0.0) {
                            rawDurationVal = durationVal
                            val durationUs = ((durationVal * index.timestampScaleNs) / 1000.0).toLong()
                            if (durationUs > 0L) {
                                index.parsedDurationUs = durationUs
                            }
                        }
                    }
                    headerState = 0
                }
            }
        }
    }
}

/**
 * Redirect pin store: instance, not a singleton — caller owns lifetime
 * and binds [pin]/[get] into the DM engine seams. App rules verbatim:
 * blank or unchanged URLs never pin.
 */
class SequentialPinStore {
    private val lock = TavroLock()
    private val pinnedUrls = mutableMapOf<String, String>()

    /** Returns true when stored (caller then updates its live session). */
    fun pin(originalUrl: String, resolvedUrl: String): Boolean {
        if (originalUrl.isBlank() || resolvedUrl.isBlank() || originalUrl == resolvedUrl) return false
        lock.withLock { pinnedUrls[originalUrl] = resolvedUrl }
        return true
    }

    fun get(originalUrl: String): String? = lock.withLock { pinnedUrls[originalUrl] }

    fun clear() = lock.withLock { pinnedUrls.clear() }
}

object SequentialStreamPolicy {

    const val CHUNK_SIZE: Long = 32L * 1024L * 1024L // 32 MB per chunk file
    const val CACHE_BUDGET_FALLBACK_BYTES: Long = 512L * 1024L * 1024L

    /**
     * Recognises remote http/https progressive streams on non-range /
     * single-pipe cloud hosts. App verbatim; Android `Uri.parse` host
     * extraction becomes [hostOf] (authority, userinfo/port stripped,
     * IPv6 brackets removed), substring loopback checks unchanged.
     */
    fun isSequentialStream(
        url: String,
        container: PlayerContainer? = null,
        responseHeaders: Map<String, String> = emptyMap(),
        isLive: Boolean = false
    ): Boolean {
        if (isLive) return false
        val trimmedUrl = url.trim()
        val urlLower = trimmedUrl.lowercase()

        if (!urlLower.startsWith("http://") && !urlLower.startsWith("https://")) {
            return false
        }

        val host = hostOf(trimmedUrl)?.lowercase()?.removePrefix("[")?.removeSuffix("]") ?: ""
        if (host == "127.0.0.1" || host == "localhost" || host == "::1" ||
            urlLower.contains("://127.0.0.1") || urlLower.contains("://localhost") || urlLower.contains("://[::1]")
        ) {
            return false
        }

        if (container == PlayerContainer.HLS ||
            ((container == null || container == PlayerContainer.AUTO) &&
                (urlLower.contains(".m3u8") || urlLower.contains("format=m3u8") ||
                    responseHeaders["Content-Type"]?.contains("mpegurl", ignoreCase = true) == true))
        ) {
            return false
        }

        if (container == PlayerContainer.DASH ||
            ((container == null || container == PlayerContainer.AUTO) &&
                (urlLower.contains(".mpd") || urlLower.contains("format=mpd") ||
                    responseHeaders["Content-Type"]?.contains("dash+xml", ignoreCase = true) == true))
        ) {
            return false
        }

        if (container == PlayerContainer.TS || container == PlayerContainer.P2P) {
            return false
        }

        val acceptRanges = responseHeaders["Accept-Ranges"]
        if (acceptRanges != null && acceptRanges.equals("none", ignoreCase = true)) {
            return true
        }

        if (isKnownSequentialCloudHost(urlLower)) {
            return true
        }

        return false
    }

    /** Known rate-limited / single-pipe cloud hosts. App verbatim. */
    fun isKnownSequentialCloudHost(url: String): Boolean {
        val u = url.trim().lowercase()
        return u.contains("googleusercontent.com") ||
                u.contains("drive.usercontent.google.com") ||
                u.contains("docs.googleusercontent.com") ||
                u.contains("video-seed.dev") ||
                u.contains("cdn.video-gen.xyz") ||
                u.contains("pixel.hubcloud") ||
                u.contains("gpdl.hubcloud") ||
                u.contains("hubcloud") ||
                u.contains("workers.dev")
    }

    /** Loopback URL check used by redirect pre-resolve. App verbatim. */
    fun isLoopbackUrl(url: String): Boolean =
        url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost") ||
            url.startsWith("http://[::1]")

    /** Authority host of an absolute URL, or null when unparseable. */
    fun hostOf(url: String): String? {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return null
        var authority = url.substring(schemeEnd + 3)
        val pathStart = authority.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (pathStart >= 0) authority = authority.substring(0, pathStart)
        val userInfoEnd = authority.lastIndexOf('@')
        if (userInfoEnd >= 0) authority = authority.substring(userInfoEnd + 1)
        if (authority.isEmpty()) return null
        if (authority.startsWith("[")) {
            val close = authority.indexOf(']')
            return if (close > 0) authority.substring(0, close + 1) else null
        }
        val portStart = authority.indexOf(':')
        val host = if (portStart >= 0) authority.substring(0, portStart) else authority
        return host.ifEmpty { null }
    }

    // ---- Session byte math (app SequentialStreamSession verbatim) ----

    /** Quarter of allocatable space, clamped 128 MB..1 GB. */
    fun cacheBudgetBytes(availableBytes: Long): Long =
        (availableBytes / 4L).coerceIn(128L * 1024L * 1024L, 1024L * 1024L * 1024L)

    fun maxForwardBridgeBytes(maxDiskCacheBytes: Long): Long =
        (maxDiskCacheBytes * 0.50).toLong().coerceAtLeast(256L * 1024L * 1024L)

    fun maxRewindWindowBytes(maxDiskCacheBytes: Long): Long = (maxDiskCacheBytes * 0.25).toLong()

    fun maxReadAheadBytes(maxDiskCacheBytes: Long): Long = (maxDiskCacheBytes * 0.70).toLong()

    fun isOffsetAvailable(
        offset: Long,
        acceptsRanges: Boolean,
        totalContentLength: Long,
        evictionFloorOffset: Long,
        highWaterMark: Long,
        maxForwardBridgeBytes: Long
    ): Boolean {
        if (offset < 0L) return false
        if (offset == 0L) return true
        if (acceptsRanges && (totalContentLength <= 0L || offset <= totalContentLength)) return true
        val minValidOffset = if (offset < CHUNK_SIZE) 0L else evictionFloorOffset
        return offset in minValidOffset..(highWaterMark + maxForwardBridgeBytes)
    }

    fun isOffsetBuffered(offset: Long, evictionFloorOffset: Long, highWaterMark: Long): Boolean {
        if (offset < 0L) return false
        val minValidOffset = if (offset < CHUNK_SIZE) 0L else evictionFloorOffset
        return offset in minValidOffset..highWaterMark
    }

    /**
     * Chunk indices safe to evict, or null when none. Chunk 0 (EBML
     * header/tracks) is never evicted; a pending seek anchors at the
     * high-water mark instead of the read offset. App verbatim.
     */
    fun evictableChunkRange(
        pendingTargetByteOffset: Long,
        pendingTargetTimeUs: Long,
        highWaterMark: Long,
        currentReadOffset: Long,
        maxRewindWindowBytes: Long,
        evictionFloorOffset: Long
    ): LongRange? {
        val anchorOffset = if (pendingTargetByteOffset > 0L || pendingTargetTimeUs > 0L) {
            highWaterMark
        } else {
            currentReadOffset
        }
        val safeEvictBeforeOffset = anchorOffset - maxRewindWindowBytes
        val maxChunkIdxToEvict = (safeEvictBeforeOffset / CHUNK_SIZE) - 1
        if (maxChunkIdxToEvict <= 0) return null
        val startChunk = (evictionFloorOffset / CHUNK_SIZE).coerceAtLeast(1L)
        if (startChunk > maxChunkIdxToEvict) return null
        return startChunk..maxChunkIdxToEvict
    }

    fun chunkIndexOf(position: Long): Long = position / CHUNK_SIZE

    fun chunkOffsetOf(position: Long): Long = position % CHUNK_SIZE

    /** `chunk_%05d.bin` without JVM format. */
    fun chunkFileName(chunkIdx: Long): String =
        "chunk_" + chunkIdx.toString().padStart(5, '0') + ".bin"

    fun sessionDirName(sessionId: String): String = "seq_stream_$sessionId"

    fun isOrphanedSessionDir(dirName: String, activeDirName: String?): Boolean =
        dirName.startsWith("seq_stream_") && dirName != activeDirName

    /** Initial-bytes container sniff. App verbatim. */
    fun detectContainer(bytes: ByteArray, length: Int): PlayerContainer = when {
        length >= 4 && (bytes[0].toInt() and 0xFF == 0x1A) &&
                (bytes[1].toInt() and 0xFF == 0x45) &&
                (bytes[2].toInt() and 0xFF == 0xDF) &&
                (bytes[3].toInt() and 0xFF == 0xA3) -> PlayerContainer.MKV
        length >= 8 && run {
            val boxType = bytes.decodeToString(4, 8)
            boxType == "ftyp" || boxType == "moov" || boxType == "mdat" ||
                    boxType == "free" || boxType == "wide" || boxType == "skip"
        } -> PlayerContainer.MP4
        length >= 7 && bytes.decodeToString(0, minOf(length, 16)).startsWith("#EXTM3U") ->
            PlayerContainer.HLS
        else -> PlayerContainer.AUTO
    }

    /** Total length from a `Content-Range` header, or null. App verbatim. */
    fun contentRangeTotal(header: String?): Long? {
        if (header == null) return null
        val totalStr = header.substringAfterLast('/', "")
        return totalStr.toLongOrNull()
    }

    fun acceptsRanges(code: Int, acceptRangesHeader: String?): Boolean =
        code == 206 || acceptRangesHeader?.equals("bytes", ignoreCase = true) == true

    /** Message half of the app transient-error predicate (types stay platform). */
    fun isTransientErrorMessage(message: String?): Boolean =
        message?.contains("unexpected end of stream", ignoreCase = true) == true ||
            message?.contains("stream was reset", ignoreCase = true) == true ||
            message?.contains("connection reset", ignoreCase = true) == true

    /** HTTP Range header value. App verbatim (length unset = open-ended). */
    fun rangeHeader(position: Long, length: Long): String =
        if (length != SEQUENTIAL_LENGTH_UNSET) {
            "bytes=$position-${position + length - 1}"
        } else {
            "bytes=$position-"
        }

    /** Bytes remaining after an in-session open. App verbatim. */
    fun bytesRemaining(dataSpecLength: Long, totalContentLength: Long, readPosition: Long): Long = when {
        dataSpecLength != SEQUENTIAL_LENGTH_UNSET -> dataSpecLength
        totalContentLength != -1L -> (totalContentLength - readPosition).coerceAtLeast(0L)
        else -> SEQUENTIAL_LENGTH_UNSET
    }

    /** Range-probe outcome: 206, or 200 only at offset 0. App verbatim. */
    fun rangeProbeAccepted(code: Int, targetOffset: Long): Boolean =
        code == 206 || (code == 200 && targetOffset == 0L)

    /** Range-probe codes that prove ranges are refused. App verbatim. */
    fun rangeProbeRefused(code: Int): Boolean =
        code == 200 || code == 416 || code == 405 || code == 501

    /** Linear time->byte estimate, clamped into the stream. App verbatim. */
    fun estimatedOffset(timeUs: Long, durationUs: Long, totalBytes: Long): Long =
        ((timeUs.toDouble() / durationUs.toDouble()) * totalBytes).toLong().coerceIn(1L, totalBytes)

    /** Linear byte->time estimate. App verbatim. */
    fun estimatedTimeUs(offset: Long, totalBytes: Long, durationUs: Long): Long =
        ((offset.toDouble() / totalBytes.toDouble()) * durationUs).toLong().coerceAtLeast(1L)
}

/** Side effects a seek decision asks the caller to apply to its session. */
sealed interface SequentialSeekEffect {
    data object None : SequentialSeekEffect
    data object ClearClamped : SequentialSeekEffect
    data class NotifyClamped(val maxAvailableTimeUs: Long, val reason: String) : SequentialSeekEffect
}

/**
 * One seek-map decision. [useDelegate] = return the delegate's points
 * untouched; otherwise [point] is the synthesized point.
 * [pendingTargetTimeUs] null = leave the session field unchanged.
 */
data class SequentialSeekDecision(
    val point: SequentialSeekPoint,
    val useDelegate: Boolean = false,
    val pendingTargetTimeUs: Long? = null,
    val effect: SequentialSeekEffect = SequentialSeekEffect.None
)

object SequentialSeekPolicy {

    /** App `DynamicClusterSeekMap.getSeekPoints`, verbatim decision tree. */
    fun dynamicSeekPoints(
        timeUs: Long,
        durationUs: Long,
        index: MatroskaClusterIndex,
        totalContentLength: Long,
        highWaterMark: Long,
        isOffsetAvailable: (Long) -> Boolean
    ): SequentialSeekDecision {
        if (timeUs <= 0L) {
            return SequentialSeekDecision(SequentialSeekPoint.START)
        }

        val maxIndexedTimeUs = index.getMaxIndexedTimeUs()

        if (timeUs <= maxIndexedTimeUs) {
            val floor = index.findFloorCluster(timeUs)
            if (floor != null && (floor.timeUs > 0L || floor.position > 0L)) {
                return SequentialSeekDecision(floor)
            }
        }

        val totalBytes = totalContentLength
        if (totalBytes <= 0 || durationUs <= 0) {
            val latest = index.findFloorCluster(maxIndexedTimeUs)
            if (latest != null && (latest.timeUs > 0L || latest.position > 0L)) {
                return SequentialSeekDecision(
                    point = latest,
                    effect = SequentialSeekEffect.NotifyClamped(
                        latest.timeUs, "Duration or content length unavailable"
                    )
                )
            }
            val fallbackPos = highWaterMark.coerceAtLeast(1L)
            return SequentialSeekDecision(
                point = SequentialSeekPoint(timeUs, fallbackPos),
                pendingTargetTimeUs = timeUs,
                effect = SequentialSeekEffect.NotifyClamped(
                    maxIndexedTimeUs.coerceAtLeast(0L), "Stream length unknown"
                )
            )
        }

        val estimatedTargetOffset = SequentialStreamPolicy.estimatedOffset(timeUs, durationUs, totalBytes)

        if (!isOffsetAvailable(estimatedTargetOffset)) {
            val latest = index.findFloorCluster(maxIndexedTimeUs)
            if (latest != null && (latest.timeUs > 0L || latest.position > 0L)) {
                return SequentialSeekDecision(
                    point = latest,
                    effect = SequentialSeekEffect.NotifyClamped(
                        latest.timeUs, "Server does not allow seeking past buffered data"
                    )
                )
            }
            val fallbackOffset = highWaterMark.coerceAtLeast(1L)
            val fallbackTimeUs = if (totalBytes > 0 && durationUs > 0) {
                SequentialStreamPolicy.estimatedTimeUs(fallbackOffset, totalBytes, durationUs)
            } else {
                timeUs
            }
            return SequentialSeekDecision(
                point = SequentialSeekPoint(fallbackTimeUs, fallbackOffset),
                pendingTargetTimeUs = fallbackTimeUs,
                effect = SequentialSeekEffect.NotifyClamped(
                    fallbackTimeUs, "Server does not support HTTP Range seeking"
                )
            )
        }

        return SequentialSeekDecision(
            point = SequentialSeekPoint(timeUs, estimatedTargetOffset),
            pendingTargetTimeUs = timeUs,
            effect = SequentialSeekEffect.ClearClamped
        )
    }

    /** App `SafeSeekMap.getDurationUs`, verbatim fallback chain. */
    fun safeDurationUs(delegateDurationUs: Long, index: MatroskaClusterIndex): Long {
        if (delegateDurationUs != SEQUENTIAL_TIME_UNSET_US && delegateDurationUs > 0) {
            return delegateDurationUs
        }
        val parsedDuration = index.parsedDurationUs
        if (parsedDuration != SEQUENTIAL_TIME_UNSET_US && parsedDuration > 0) {
            return parsedDuration
        }
        val maxIndexedTime = index.getMaxIndexedTimeUs()
        if (maxIndexedTime > 0) {
            return maxIndexedTime
        }
        return SEQUENTIAL_TIME_UNSET_US
    }

    /**
     * App `SafeSeekMap.getSeekPoints`: never START for a non-zero seek.
     * [delegateFirst] is the delegate's first point (null = none read).
     */
    fun safeSeekPoints(
        timeUs: Long,
        delegateSeekable: Boolean,
        delegateFirst: SequentialSeekPoint?,
        durationUs: Long,
        index: MatroskaClusterIndex,
        totalContentLength: Long,
        highWaterMark: Long,
        isOffsetAvailable: (Long) -> Boolean
    ): SequentialSeekDecision {
        if (timeUs <= 0L) {
            return SequentialSeekDecision(SequentialSeekPoint.START, useDelegate = true)
        }

        if (delegateSeekable && delegateFirst != null &&
            (delegateFirst.timeUs > 0L || delegateFirst.position > 0L)
        ) {
            return SequentialSeekDecision(delegateFirst, useDelegate = true)
        }

        val dynamic = dynamicSeekPoints(
            timeUs = timeUs,
            durationUs = if (durationUs != SEQUENTIAL_TIME_UNSET_US) durationUs else 0L,
            index = index,
            totalContentLength = totalContentLength,
            highWaterMark = highWaterMark,
            isOffsetAvailable = isOffsetAvailable
        )
        if (dynamic.point.timeUs > 0L || dynamic.point.position > 0L) {
            return dynamic
        }

        val totalBytes = totalContentLength
        val estimatedOffset = if (totalBytes > 0 && durationUs > 0) {
            SequentialStreamPolicy.estimatedOffset(timeUs, durationUs, totalBytes)
        } else {
            highWaterMark.coerceAtLeast(1L)
        }
        return SequentialSeekDecision(
            point = SequentialSeekPoint(timeUs, estimatedOffset),
            pendingTargetTimeUs = timeUs
        )
    }

    /** App `LoopbackSafeSeekMap.getDurationUs`, verbatim. */
    fun loopbackDurationUs(delegateDurationUs: Long, durationMs: Long): Long {
        if (delegateDurationUs != SEQUENTIAL_TIME_UNSET_US && delegateDurationUs > 0) {
            return delegateDurationUs
        }
        if (durationMs > 0L) {
            return durationMs * 1000L
        }
        return SEQUENTIAL_TIME_UNSET_US
    }

    /** App `LoopbackSafeSeekMap.getSeekPoints`: never START past zero. */
    fun loopbackSeekPoints(
        timeUs: Long,
        delegateSeekable: Boolean,
        delegateFirst: SequentialSeekPoint?,
        durationUs: Long,
        totalContentLength: Long
    ): SequentialSeekDecision {
        if (timeUs <= 0L) {
            return SequentialSeekDecision(SequentialSeekPoint.START, useDelegate = true)
        }

        if (delegateSeekable && delegateFirst != null &&
            (delegateFirst.timeUs > 0L || delegateFirst.position > 0L)
        ) {
            return SequentialSeekDecision(delegateFirst, useDelegate = true)
        }

        val totalBytes = totalContentLength
        val estimatedOffset = if (totalBytes > 0L && durationUs > 0L && durationUs != SEQUENTIAL_TIME_UNSET_US) {
            SequentialStreamPolicy.estimatedOffset(timeUs, durationUs, totalBytes)
        } else {
            1L
        }
        return SequentialSeekDecision(SequentialSeekPoint(timeUs, estimatedOffset))
    }
}
