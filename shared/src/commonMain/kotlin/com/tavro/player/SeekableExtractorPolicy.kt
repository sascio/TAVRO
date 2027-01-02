package com.tavro.player

/**
 * Pure local-file seekability policy ported from the app's
 * SeekableExtractorsFactory (sascio). Every decision that only needs
 * caller-resolved bytes/numbers lives here so it is common-testable;
 * file IO, sidecar caches and the Media3 extractor wrappers stay in
 * the androidMain actual (SeekableExtractors.android.kt).
 *
 * Behaviour is verbatim, quirks included and pinned by tests:
 * a ".ts" name or a lone leading 0x47 byte sniffs as TS, MKV magic
 * beats the ".ts" name, an unindexable TS file gets a synthetic
 * 120-segment index over a fabricated 1-hour duration when nothing
 * else is known, and TS seek points are not time-clamped while MKV
 * seek points are.
 */

/** App `ContainerType`, renamed to avoid colliding with stream containers. */
enum class LocalContainerType { TS, FMP4, MP4, MKV, UNKNOWN }

/** Which extractor family the progressive dispatch picks per container. */
enum class LocalExtractorKind { INDEXED_TS, INDEXED_MKV, FORCED_SEEKABLE }

/** Unified app `MkvClusterIndex` / `TsIndex` shape. */
class LocalSeekIndex(val offsets: LongArray, val timesUs: LongArray, val durationUs: Long)

/** Media3 `C.TIME_UNSET` value, spelled out so common code needs no Media3. */
val SEEK_TIME_UNSET_US: Long = Long.MIN_VALUE + 1L

object SeekableExtractorPolicy {

    // ---- EBML ids / vint sentinels (app MkvClusterIndexer) ----
    const val ID_EBML: Long = 0x1A45DFA3L
    const val ID_SEGMENT: Long = 0x18538067L
    const val ID_INFO: Long = 0x1549A966L
    const val ID_TIMESTAMP_SCALE: Long = 0x2AD7B1L
    const val ID_DURATION: Long = 0x4489L
    const val ID_CLUSTER: Long = 0x1F43B675L
    const val ID_CLUSTER_TIMESTAMP: Long = 0xE7L
    const val ID_POSITION: Long = 0xA7L
    const val ID_PREV_SIZE: Long = 0xABL
    const val ID_VOID: Long = 0xECL
    const val VINT_UNKNOWN_SIZE: Long = -1L
    const val VINT_INVALID: Long = -2L

    // ---- MKV sidecar cache header (app getOrBuildMkvIndex) ----
    const val MKV_INDEX_MAGIC: Int = 0x4D4B5649
    const val MKV_INDEX_VERSION: Int = 1

    const val TS_PACKET_SIZE: Int = 188

    /**
     * App `sniffContainer` decision over caller-read bytes. [head] is the
     * first up-to-380 bytes ([headRead] actually read); [extendedHead] is
     * the first min(64KiB, fileLength) bytes and is only consulted for
     * ISO-BMFF moof/mvex detection when the file is longer than [head].
     * The caller owns existence/IO failure (both sniff as UNKNOWN there).
     */
    fun sniffContainer(
        head: ByteArray,
        headRead: Int,
        fileName: String,
        fileLengthBytes: Long,
        extendedHead: ByteArray? = null,
        extendedHeadLength: Int = 0
    ): LocalContainerType {
        if (fileLengthBytes < 16L) return LocalContainerType.UNKNOWN
        val b = head
        val n = headRead
        if (n < 8) return LocalContainerType.UNKNOWN
        return when {
            b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte() -> {
                LocalContainerType.MKV
            }
            (n >= 189 && b[0] == 0x47.toByte() && b[188] == 0x47.toByte()) ||
                fileName.endsWith(".ts", ignoreCase = true) ||
                b[0] == 0x47.toByte() -> {
                LocalContainerType.TS
            }
            fourCcAt(b, 4) in setOf("ftyp", "styp", "moov") -> {
                val headLen = minOf(65_536L, fileLengthBytes).toInt()
                val scanBuf: ByteArray
                val scanLen: Int
                if (headLen <= n) {
                    scanBuf = b
                    scanLen = headLen
                } else if (extendedHead != null) {
                    scanBuf = extendedHead
                    scanLen = minOf(headLen, extendedHead.size)
                } else {
                    // Caller did not supply the extended head; scan what exists.
                    scanBuf = b
                    scanLen = n
                }
                if (containsFourCc(scanBuf, scanLen, "moof") || containsFourCc(scanBuf, scanLen, "mvex")) {
                    LocalContainerType.FMP4
                } else {
                    LocalContainerType.MP4
                }
            }
            else -> LocalContainerType.UNKNOWN
        }
    }

    private fun fourCcAt(buf: ByteArray, offset: Int): String {
        val chars = CharArray(4)
        for (i in 0 until 4) chars[i] = (buf[offset + i].toInt() and 0xFF).toChar()
        return chars.concatToString()
    }

    fun containsFourCc(buf: ByteArray, length: Int, fourCc: String): Boolean {
        if (length < 4 || fourCc.length != 4) return false
        val c0 = fourCc[0].code.toByte()
        val c1 = fourCc[1].code.toByte()
        val c2 = fourCc[2].code.toByte()
        val c3 = fourCc[3].code.toByte()
        for (i in 0..(length - 4)) {
            if (buf[i] == c0 && buf[i + 1] == c1 && buf[i + 2] == c2 && buf[i + 3] == c3) {
                return true
            }
        }
        return false
    }

    /**
     * App `isGenuineSeekMap`: rejects unseekable maps and degenerate
     * single-point maps that snap non-zero seeks back to byte offset 0.
     * [midPositions] is only invoked when the mid-point probe applies.
     */
    fun isGenuineSeekMap(
        isSeekable: Boolean,
        durationUs: Long,
        fileLengthBytes: Long,
        midPositions: () -> Pair<Long, Long>
    ): Boolean {
        if (!isSeekable) return false
        if (durationUs == SEEK_TIME_UNSET_US || durationUs <= 0L) return false
        if (fileLengthBytes > 64L * 1024L && durationUs >= 4_000_000L) {
            val mid = midPositions()
            if (mid.first <= 0L && mid.second <= 0L) return false
        }
        return true
    }

    /** App PlayerViewModel local progressive dispatch. */
    fun extractorKindFor(container: LocalContainerType): LocalExtractorKind = when (container) {
        LocalContainerType.TS -> LocalExtractorKind.INDEXED_TS
        LocalContainerType.MKV -> LocalExtractorKind.INDEXED_MKV
        LocalContainerType.FMP4, LocalContainerType.MP4, LocalContainerType.UNKNOWN ->
            LocalExtractorKind.FORCED_SEEKABLE
    }

    /** App ForcedSeekableExtractorWrapper duration choice. */
    fun fallbackDurationUs(originalDurationUs: Long, knownDurationUs: Long): Long =
        if (originalDurationUs > 0L && originalDurationUs != SEEK_TIME_UNSET_US) {
            originalDurationUs
        } else if (knownDurationUs > 0L) {
            knownDurationUs
        } else {
            SEEK_TIME_UNSET_US
        }

    /**
     * App fallback seek-map point: (timeUs, bytePosition). With moof
     * offsets the position snaps to a fragment; otherwise it is the
     * linear fraction of the file (constant-bitrate assumption).
     */
    fun fallbackSeekPoint(
        timeUs: Long,
        finalDurationUs: Long,
        fileLengthBytes: Long,
        moofOffsets: LongArray?
    ): Pair<Long, Long> {
        if (fileLengthBytes <= 0L || finalDurationUs <= 0L) {
            return timeUs to 0L
        }
        val safeTimeUs = timeUs.coerceIn(0L, finalDurationUs)
        val fraction = safeTimeUs.toDouble() / finalDurationUs.toDouble()
        val position = if (moofOffsets != null && moofOffsets.isNotEmpty()) {
            val index = ((moofOffsets.size - 1) * fraction).toInt().coerceIn(0, moofOffsets.size - 1)
            moofOffsets[index]
        } else {
            val pos = (fraction * fileLengthBytes).toLong()
            pos.coerceIn(0L, fileLengthBytes - 1L)
        }
        return safeTimeUs to position
    }

    /** Floor index into a non-empty ascending [timesUs] (app binarySearch dance). */
    fun indexedSeekPointIndex(timesUs: LongArray, timeUs: Long): Int {
        val raw = binarySearchLong(timesUs, timeUs, 0, timesUs.size)
        return (if (raw >= 0) raw else -raw - 2).coerceIn(0, timesUs.size - 1)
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

    /** MKV seek times clamp to the index duration; TS times do not (app quirk). */
    fun mkvSeekTimeClamp(timeUs: Long, durationUs: Long): Long =
        if (durationUs > 0L) timeUs.coerceIn(0L, durationUs) else timeUs.coerceAtLeast(0L)

    /** App synthetic TS index when scanning found nothing usable. */
    fun syntheticTsIndex(fileLengthBytes: Long, finalDurationUs: Long): LocalSeekIndex {
        val numSegments = 120
        val offsets = LongArray(numSegments)
        val times = LongArray(numSegments)
        val len = fileLengthBytes
        for (i in 0 until numSegments) {
            times[i] = (finalDurationUs * i) / numSegments
            var pos = (len * i) / numSegments
            pos = (pos / 188L) * 188L
            offsets[i] = pos.coerceIn(0L, (len - 188L).coerceAtLeast(0L))
        }
        return LocalSeekIndex(offsets, times, finalDurationUs)
    }

    /**
     * App getOrBuildTsIndex fallback duration, fabricated 1-hour last
     * resort included.
     */
    fun tsFallbackDurationUs(indexDurationUs: Long, knownDurationUs: Long, scannedDurationMs: Long): Long {
        val durUs = if (indexDurationUs > 0) {
            indexDurationUs
        } else if (knownDurationUs > 0) {
            knownDurationUs
        } else {
            scannedDurationMs * 1000L
        }
        return if (durUs > 0) durUs else 3600_000_000L
    }

    /** App getTsFileDurationMs tail: 90kHz PTS delta to milliseconds. */
    fun tsDurationMsFromPts(firstPts: Long, lastPts: Long): Long =
        if (lastPts > firstPts) (lastPts - firstPts) / 90L else 0L

    fun readTsPts(b: ByteArray, i: Int): Long =
        ((b[i].toLong() and 0x0E) shl 29) or ((b[i + 1].toLong() and 0xFF) shl 22) or
            ((b[i + 2].toLong() and 0xFE) shl 14) or ((b[i + 3].toLong() and 0xFF) shl 7) or
            ((b[i + 4].toLong() and 0xFE) shr 1)

    fun extractPtsFromTsPacket(buf: ByteArray, offset: Int): Long? {
        val b1 = buf[offset + 1].toInt() and 0xFF
        val pusi = (b1 and 0x40) != 0
        if (!pusi) return null

        val b3 = buf[offset + 3].toInt() and 0xFF
        val adaptFieldControl = (b3 and 0x30) shr 4
        var payloadStart = offset + 4
        if (adaptFieldControl == 2 || adaptFieldControl == 3) {
            val adaptLength = buf[offset + 4].toInt() and 0xFF
            payloadStart = offset + 5 + adaptLength
        }
        if (payloadStart + 14 > offset + 188) return null

        if (buf[payloadStart] == 0.toByte() && buf[payloadStart + 1] == 0.toByte() && buf[payloadStart + 2] == 1.toByte()) {
            val streamId = buf[payloadStart + 3].toInt() and 0xFF
            if (streamId in 0xE0..0xEF || streamId in 0xC0..0xDF) {
                val ptsFlags = (buf[payloadStart + 7].toInt() and 0xC0) shr 6
                if (ptsFlags == 2 || ptsFlags == 3) {
                    return readTsPts(buf, payloadStart + 9)
                }
            }
        }
        return null
    }

    fun findFirstPtsInBuffer(buf: ByteArray, length: Int): Long? {
        var i = 0
        while (i <= length - 188) {
            if (buf[i] == 0x47.toByte()) {
                val pts = extractPtsFromTsPacket(buf, i)
                if (pts != null) return pts
                i += 188
            } else {
                i++
            }
        }
        return null
    }

    fun findLastPtsInBuffer(buf: ByteArray, length: Int): Long? {
        var lastPts: Long? = null
        var i = 0
        while (i <= length - 188) {
            if (buf[i] == 0x47.toByte()) {
                val pts = extractPtsFromTsPacket(buf, i)
                if (pts != null) lastPts = pts
                i += 188
            } else {
                i++
            }
        }
        return lastPts
    }

    /** App TsIndexer.findSync decision over the first 376 bytes read. */
    fun tsSyncOffset(check: ByteArray, read: Int): Long {
        if (read >= TS_PACKET_SIZE * 2) {
            for (i in 0 until TS_PACKET_SIZE) {
                if (check[i] == 0x47.toByte() && check[i + TS_PACKET_SIZE] == 0x47.toByte()) {
                    return i.toLong()
                }
            }
        }
        return 0L
    }

    /** App scanMoofOffsets box-size choice (1 = 64-bit size, 0 = to EOF). */
    fun mp4BoxSize(sizeField: Long, extendedSize: Long?, pos: Long, fileLengthBytes: Long): Long =
        if (sizeField == 1L) {
            extendedSize ?: 0L
        } else if (sizeField == 0L) {
            fileLengthBytes - pos
        } else {
            sizeField
        }

    /** App MKV sidecar header validity (IO and array reads stay android). */
    fun isMkvIndexCacheValid(
        magic: Int,
        version: Int,
        cachedLen: Long,
        cachedModified: Long,
        durationUs: Long,
        count: Int,
        fileLengthBytes: Long,
        fileModified: Long
    ): Boolean =
        magic == MKV_INDEX_MAGIC &&
            version == MKV_INDEX_VERSION &&
            cachedLen == fileLengthBytes &&
            cachedModified == fileModified &&
            count in 1..500_000 &&
            durationUs > 0L

    /** App TS sidecar validity after its mtime gate (checked by caller IO). */
    fun isTsIndexCacheValid(count: Int, durationUs: Long): Boolean = count > 0 && durationUs > 0

    // ---- EBML buffer primitives (app MkvClusterIndexer, verbatim) ----

    fun readVintIdFromBuffer(buf: ByteArray, offset: Int, limit: Int): Pair<Long, Int>? {
        if (offset >= limit) return null
        val b0 = buf[offset].toInt() and 0xFF
        if (b0 == 0) return null
        var len = 0
        for (i in 0..3) {
            if ((b0 and (0x80 shr i)) != 0) {
                len = i + 1
                break
            }
        }
        if (len == 0 || offset + len > limit) return null
        var value = b0.toLong()
        for (k in 1 until len) {
            value = (value shl 8) or (buf[offset + k].toInt() and 0xFF).toLong()
        }
        return value to len
    }

    fun readVintSizeFromBuffer(buf: ByteArray, offset: Int, limit: Int): Pair<Long, Int>? {
        if (offset >= limit) return null
        val b0 = buf[offset].toInt() and 0xFF
        if (b0 == 0) return null
        var len = 0
        var mask = 0x80
        for (i in 0..7) {
            if ((b0 and mask) != 0) {
                len = i + 1
                break
            }
            mask = mask shr 1
        }
        if (len == 0 || offset + len > limit) return null
        var value = (b0 and (mask - 1)).toLong()
        for (k in 1 until len) {
            value = (value shl 8) or (buf[offset + k].toInt() and 0xFF).toLong()
        }
        val allOnes = (1L shl (7 * len)) - 1L
        return (if (value == allOnes) VINT_UNKNOWN_SIZE else value) to len
    }

    fun readUnsignedIntFromBuffer(buf: ByteArray, offset: Int, byteCount: Int): Long {
        var value = 0L
        for (k in 0 until byteCount) {
            value = (value shl 8) or (buf[offset + k].toInt() and 0xFF).toLong()
        }
        return value
    }

    fun validateClusterHeaderAndExtractTimestamp(buf: ByteArray, sizeOffset: Int, limit: Int): Long? {
        val (clusterSize, vintLen) = readVintSizeFromBuffer(buf, sizeOffset, limit) ?: return null
        if (clusterSize == VINT_INVALID) return null
        if (clusterSize >= 0L && clusterSize < 3L) return null
        val payloadStart = sizeOffset + vintLen
        val childLimit = if (clusterSize >= 0L) {
            minOf(limit.toLong(), payloadStart.toLong() + clusterSize).toInt()
        } else {
            minOf(limit, payloadStart + 36)
        }
        return extractClusterTimestamp(buf, payloadStart, childLimit, strictClusterChildren = true)
    }

    fun extractClusterTimestamp(
        buf: ByteArray,
        start: Int,
        limit: Int,
        strictClusterChildren: Boolean = false
    ): Long? {
        var pos = start
        var childrenChecked = 0
        while (pos < limit && childrenChecked < 4) {
            val (childId, idLen) = readVintIdFromBuffer(buf, pos, limit) ?: return null
            val (childSize, sizeLen) = readVintSizeFromBuffer(buf, pos + idLen, limit) ?: return null
            if (childSize < 0L) return null
            val dataStart = pos + idLen + sizeLen
            val dataEnd = dataStart.toLong() + childSize
            if (childId == ID_CLUSTER_TIMESTAMP) {
                if (childSize !in 1L..8L || dataEnd > limit.toLong()) return null
                return readUnsignedIntFromBuffer(buf, dataStart, childSize.toInt())
            }
            if (strictClusterChildren && childId != ID_POSITION && childId != ID_PREV_SIZE && childId != ID_VOID) {
                return null
            }
            if (dataEnd > limit.toLong() || dataEnd > Int.MAX_VALUE) return null
            pos = dataEnd.toInt()
            childrenChecked++
        }
        return null
    }
}

/**
 * App MkvClusterIndexer.IndexBuilder, verbatim: min-gap thinning of
 * cluster points, last cluster always appended, duration is the max of
 * the Info duration, last cluster + 2s pad and the caller fallback.
 */
class MkvClusterIndexBuilder(private val minGapUs: Long) {
    var timestampScaleNs: Long = 1_000_000L
    var rawDurationTicks: Double? = null
    val offs = ArrayList<Long>()
    val times = ArrayList<Long>()
    private var lastKeptTimeUs: Long = Long.MIN_VALUE
    var maxClusterTimeUs: Long = Long.MIN_VALUE
    private var lastClusterOffset: Long = -1L
    private var lastClusterTimeUs: Long = -1L

    fun recordCluster(offset: Long, rawTicks: Long) {
        if (rawTicks < 0L) return
        val timeUs = (rawTicks * timestampScaleNs) / 1000L
        if (timeUs > maxClusterTimeUs) {
            maxClusterTimeUs = timeUs
        }
        if (offs.isEmpty()) {
            offs += offset
            times += timeUs
            lastKeptTimeUs = timeUs
        } else if (offset > offs.last() && timeUs >= times.last()) {
            if (timeUs - lastKeptTimeUs >= minGapUs) {
                offs += offset
                times += timeUs
                lastKeptTimeUs = timeUs
            }
        }
        if (offset > lastClusterOffset && (lastClusterTimeUs < 0L || timeUs >= lastClusterTimeUs)) {
            lastClusterOffset = offset
            lastClusterTimeUs = timeUs
        }
    }

    fun buildIndex(fallbackDurationUs: Long): LocalSeekIndex {
        if (lastClusterOffset >= 0L && lastClusterTimeUs >= 0L && offs.isNotEmpty()) {
            if (lastClusterOffset > offs.last() && lastClusterTimeUs >= times.last()) {
                offs += lastClusterOffset
                times += lastClusterTimeUs
            }
        }
        val parsedDurUs = rawDurationTicks?.let { rawDur ->
            if (rawDur.isFinite() && rawDur > 0.0) {
                (rawDur * timestampScaleNs.toDouble() / 1000.0).toLong()
            } else {
                0L
            }
        } ?: 0L
        val maxClusterPadUs = if (maxClusterTimeUs >= 0L) maxClusterTimeUs + 2_000_000L else 0L
        val finalDurUs = maxOf(parsedDurUs, maxClusterPadUs, fallbackDurationUs.coerceAtLeast(0L))
        return LocalSeekIndex(offs.toLongArray(), times.toLongArray(), finalDurUs)
    }
}

/**
 * App TsIndexer packet loop as a stateful chunk scanner: the caller
 * feeds file chunks (188-byte aligned consumption is returned), this
 * keeps PAT anchoring, random-access keyframe thinning and 33-bit
 * PTS wrap handling verbatim.
 */
class TsIndexScanner(private val minGapUs: Long = 2_000_000L) {
    private val offs = ArrayList<Long>()
    private val times = ArrayList<Long>()
    private var firstPts = -1L
    private var lastPts = 0L
    private var wrapBase = 0L
    private var prevRaw = -1L
    private var lastPat = -1L
    private var lastKeyUs = Long.MIN_VALUE

    /** Returns bytes consumed (whole packets); 0 means the caller stops. */
    fun processChunk(buf: ByteArray, readBytes: Int, base: Long): Int {
        val packetSize = SeekableExtractorPolicy.TS_PACKET_SIZE
        val n = readBytes - (readBytes % packetSize)
        if (n <= 0) return 0
        for (o in 0 until n step packetSize) {
            val pos = base + o
            if (buf[o] != 0x47.toByte()) continue
            val pusi = (buf[o + 1].toInt() and 0x40) != 0
            val pid = ((buf[o + 1].toInt() and 0x1F) shl 8) or (buf[o + 2].toInt() and 0xFF)
            val afc = (buf[o + 3].toInt() shr 4) and 3
            if (pid == 0 && pusi) {
                lastPat = pos
                continue
            }
            if (!pusi || (afc and 1) == 0) continue
            var p = o + 4
            var rai = false
            if ((afc and 2) != 0) {
                val afl = buf[p].toInt() and 0xFF
                if (afl > 0 && p + 1 < o + packetSize) rai = (buf[p + 1].toInt() and 0x40) != 0
                p += 1 + afl
            }
            if (p + 14 > o + packetSize) continue
            val isVideoPes = buf[p].toInt() == 0 && buf[p + 1].toInt() == 0 && buf[p + 2].toInt() == 1 &&
                (buf[p + 3].toInt() and 0xF0) == 0xE0
            if (!isVideoPes || (!rai && offs.isNotEmpty()) || (buf[p + 7].toInt() and 0x80) == 0) continue
            val raw = SeekableExtractorPolicy.readTsPts(buf, p + 9)
            if (prevRaw != -1L && raw + (1L shl 32) < prevRaw) wrapBase += (1L shl 33)
            prevRaw = raw
            val pts = raw + wrapBase
            if (firstPts < 0) firstPts = pts
            val tUs = (pts - firstPts) * 1_000_000L / 90_000L
            lastPts = pts
            if (tUs - lastKeyUs >= minGapUs || offs.isEmpty()) {
                offs += if (lastPat >= 0 && pos - lastPat <= 10 * packetSize) lastPat else pos
                times += tUs
                lastKeyUs = tUs
            }
        }
        return n
    }

    fun build(): LocalSeekIndex {
        val dur = if (lastPts > firstPts) {
            (lastPts - firstPts) * 1_000_000L / 90_000L + 2_000_000L
        } else {
            0L
        }
        return LocalSeekIndex(offs.toLongArray(), times.toLongArray(), dur)
    }
}
