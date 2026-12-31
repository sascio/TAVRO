@file:OptIn(UnstableApi::class)

package com.tavro.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile

/**
 * Android actual for the app's SeekableExtractorsFactory (sascio):
 * file IO, sidecar index caches and Media3 extractor wrappers, with
 * every pure decision delegated to [SeekableExtractorPolicy].
 *
 * Unwired: nothing binds this yet. The wiring round swaps the app
 * PlayerViewModel local dispatch to [createLocalExtractorsFactory]
 * (and its duration probe to [getOrBuildMkvIndex] / [getOrBuildTsIndex]
 * / [getTsFileDurationMs]) and deletes the app file; the app's unused
 * Context/MediaItem/DefaultDataSource/MediaSource imports are dropped.
 * Names match the app originals except ContainerType ->
 * [LocalContainerType] and the unified [LocalSeekIndex] (aliases below
 * keep the app index names available).
 */

typealias MkvClusterIndex = LocalSeekIndex
typealias TsIndex = LocalSeekIndex

/** Sniffs the real container format from header bytes without full-file scans. */
fun sniffContainer(file: File): LocalContainerType {
    if (!file.exists() || file.length() < 16) return LocalContainerType.UNKNOWN
    return try {
        val b = ByteArray(380)
        val n = file.inputStream().use { it.read(b) }
        if (n < 8) return LocalContainerType.UNKNOWN
        val headLen = minOf(65_536L, file.length()).toInt()
        // Extended head is only read for ISO-BMFF, as in the app.
        val brand = String(b, 4, 4, Charsets.ISO_8859_1)
        val extendedHead = if (headLen > n && brand in setOf("ftyp", "styp", "moov")) {
            ByteArray(headLen).also { buf ->
                file.inputStream().use { ins ->
                    var readTotal = 0
                    while (readTotal < headLen) {
                        val r = ins.read(buf, readTotal, headLen - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                }
            }
        } else {
            null
        }
        SeekableExtractorPolicy.sniffContainer(b, n, file.name, file.length(), extendedHead, headLen)
    } catch (_: Throwable) {
        LocalContainerType.UNKNOWN
    }
}

/**
 * Verifies whether a [SeekMap] is genuinely seekable (rejects unseekable maps and
 * degenerate single-point maps that snap non-zero seeks back to byte offset 0).
 */
internal fun isGenuineSeekMap(seekMap: SeekMap, fileLengthBytes: Long): Boolean =
    SeekableExtractorPolicy.isGenuineSeekMap(seekMap.isSeekable, seekMap.durationUs, fileLengthBytes) {
        val mid = seekMap.getSeekPoints(seekMap.durationUs / 2L)
        mid.first.position to mid.second.position
    }

/**
 * Matroska / WebM cluster indexer: byte offsets aligned to Cluster
 * headers (0x1F43B675) and timestamps, without needing Cues.
 */
object MkvClusterIndexer {
    private const val SCAN_BUFFER_BYTES = 256 * 1024
    private const val SCAN_CARRY_BYTES = 48

    fun build(file: File, minGapUs: Long = 1_500_000L, fallbackDurationUs: Long = 0L): MkvClusterIndex {
        if (!file.exists() || file.length() < 16L) {
            return LocalSeekIndex(LongArray(0), LongArray(0), fallbackDurationUs.coerceAtLeast(0L))
        }
        val state = MkvClusterIndexBuilder(minGapUs.coerceAtLeast(0L))
        try {
            RandomAccessFile(file, "r").use { raf ->
                val fileLen = raf.length()
                val segInfo = locateSegment(raf, fileLen)
                if (segInfo == null) {
                    scanClustersBuffered(raf, 0L, fileLen, state)
                    return@use
                }
                val (segDataStart, segSize) = segInfo
                val walkLimit = if (segSize > 0L) minOf(fileLen, segDataStart + segSize) else fileLen
                var pos = segDataStart
                val peekBuf = ByteArray(64)

                while (pos < walkLimit) {
                    raf.seek(pos)
                    val elemId = readVintId(raf)
                    if (elemId <= 0L) {
                        scanClustersBuffered(raf, pos, fileLen, state)
                        break
                    }
                    val elemSize = readVintSize(raf)
                    val dataStart = raf.filePointer
                    if (elemSize == SeekableExtractorPolicy.VINT_INVALID) {
                        scanClustersBuffered(raf, pos + 1L, fileLen, state)
                        break
                    }

                    when (elemId) {
                        SeekableExtractorPolicy.ID_INFO -> {
                            if (elemSize > 0L && dataStart + elemSize <= fileLen) {
                                parseInfo(raf, dataStart, dataStart + elemSize, state)
                                pos = dataStart + elemSize
                            } else {
                                scanClustersBuffered(raf, dataStart, fileLen, state)
                                pos = walkLimit
                            }
                        }
                        SeekableExtractorPolicy.ID_CLUSTER -> {
                            val toPeek = if (elemSize >= 0L) {
                                minOf(64L, elemSize, fileLen - dataStart).toInt()
                            } else {
                                minOf(64L, fileLen - dataStart).toInt()
                            }
                            if (toPeek > 0) {
                                raf.seek(dataStart)
                                val read = raf.read(peekBuf, 0, toPeek)
                                val ts = if (read > 0) {
                                    SeekableExtractorPolicy.extractClusterTimestamp(peekBuf, 0, read)
                                } else {
                                    null
                                }
                                if (ts != null) {
                                    state.recordCluster(pos, ts)
                                }
                            }
                            if (elemSize >= 0L && dataStart + elemSize <= fileLen) {
                                pos = dataStart + elemSize
                            } else {
                                scanClustersBuffered(raf, dataStart, fileLen, state)
                                break
                            }
                        }
                        else -> {
                            if (elemSize >= 0L && dataStart + elemSize <= fileLen) {
                                pos = dataStart + elemSize
                            } else {
                                scanClustersBuffered(raf, dataStart, fileLen, state)
                                break
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
        return state.buildIndex(fallbackDurationUs)
    }

    private fun locateSegment(raf: RandomAccessFile, fileLen: Long): Pair<Long, Long>? {
        var pos = 0L
        val limit = minOf(fileLen, 4096L)
        while (pos < limit) {
            raf.seek(pos)
            val id = readVintId(raf)
            if (id <= 0L) break
            val size = readVintSize(raf)
            val dataStart = raf.filePointer
            if (id == SeekableExtractorPolicy.ID_SEGMENT) {
                return if (size == SeekableExtractorPolicy.VINT_INVALID) null else (dataStart to size)
            }
            if (id == SeekableExtractorPolicy.ID_EBML) {
                if (size >= 0L && dataStart + size <= fileLen) {
                    pos = dataStart + size
                    continue
                }
                break
            }
            if (size >= 0L && dataStart + size <= fileLen) {
                pos = dataStart + size
            } else {
                break
            }
        }
        val probeLen = minOf(fileLen, 4096L).toInt()
        if (probeLen >= 8) {
            val probe = ByteArray(probeLen)
            raf.seek(0L)
            val read = raf.read(probe, 0, probeLen)
            for (i in 0..(read - 5)) {
                if (probe[i] == 0x18.toByte() &&
                    probe[i + 1] == 0x53.toByte() &&
                    probe[i + 2] == 0x80.toByte() &&
                    probe[i + 3] == 0x67.toByte()
                ) {
                    raf.seek(i.toLong() + 4L)
                    val segSize = readVintSize(raf)
                    return if (segSize == SeekableExtractorPolicy.VINT_INVALID) null else (raf.filePointer to segSize)
                }
            }
        }
        return null
    }

    private fun parseInfo(raf: RandomAccessFile, startPos: Long, endPos: Long, state: MkvClusterIndexBuilder) {
        var pos = startPos
        while (pos < endPos) {
            raf.seek(pos)
            val id = readVintId(raf)
            if (id <= 0L) break
            val size = readVintSize(raf)
            val dataStart = raf.filePointer
            if (size < 0L || dataStart + size > endPos) break
            when (id) {
                SeekableExtractorPolicy.ID_TIMESTAMP_SCALE -> {
                    if (size in 1L..8L) {
                        val scale = readUnsignedIntFromRaf(raf, size.toInt())
                        if (scale > 0L) state.timestampScaleNs = scale
                    }
                }
                SeekableExtractorPolicy.ID_DURATION -> {
                    if (size == 4L) {
                        state.rawDurationTicks = Float.fromBits(raf.readInt()).toDouble()
                    } else if (size == 8L) {
                        state.rawDurationTicks = Double.fromBits(raf.readLong())
                    }
                }
            }
            pos = dataStart + size
        }
    }

    private fun scanClustersBuffered(
        raf: RandomAccessFile,
        startPos: Long,
        endPos: Long,
        state: MkvClusterIndexBuilder
    ) {
        if (startPos >= endPos) return
        val buf = ByteArray(SCAN_BUFFER_BYTES)
        raf.seek(startPos)
        var bufFileStart = startPos
        var carry = 0
        while (bufFileStart < endPos) {
            val maxToRead = minOf((buf.size - carry).toLong(), endPos - (bufFileStart + carry)).toInt()
            if (maxToRead <= 0) break
            val n = raf.read(buf, carry, maxToRead)
            val total = carry + maxOf(0, n)
            if (total < 7) break
            val atEnd = n <= 0 || (bufFileStart + total) >= endPos
            val scanLimit = if (atEnd) total - 6 else (total - SCAN_CARRY_BYTES).coerceAtLeast(0)

            var i = 0
            while (i < scanLimit) {
                if (buf[i] == 0x1F.toByte() &&
                    buf[i + 1] == 0x43.toByte() &&
                    buf[i + 2] == 0xB6.toByte() &&
                    buf[i + 3] == 0x75.toByte()
                ) {
                    val ts = SeekableExtractorPolicy.validateClusterHeaderAndExtractTimestamp(buf, i + 4, total)
                    if (ts != null) {
                        state.recordCluster(bufFileStart + i, ts)
                        i += 4
                        continue
                    }
                }
                i++
            }
            if (atEnd || scanLimit >= total) break
            val newCarry = total - scanLimit
            System.arraycopy(buf, scanLimit, buf, 0, newCarry)
            bufFileStart += scanLimit
            carry = newCarry
        }
    }

    private fun readVintId(raf: RandomAccessFile): Long {
        val b0 = raf.read()
        if (b0 <= 0) return -1L
        var len = 0
        for (i in 0..3) {
            if ((b0 and (0x80 shr i)) != 0) {
                len = i + 1
                break
            }
        }
        if (len == 0) return -1L
        var value = b0.toLong()
        for (k in 1 until len) {
            val next = raf.read()
            if (next < 0) return -1L
            value = (value shl 8) or next.toLong()
        }
        return value
    }

    private fun readVintSize(raf: RandomAccessFile): Long {
        val b0 = raf.read()
        if (b0 <= 0) return SeekableExtractorPolicy.VINT_INVALID
        var len = 0
        var mask = 0x80
        for (i in 0..7) {
            if ((b0 and mask) != 0) {
                len = i + 1
                break
            }
            mask = mask shr 1
        }
        if (len == 0) return SeekableExtractorPolicy.VINT_INVALID
        var value = (b0 and (mask - 1)).toLong()
        for (k in 1 until len) {
            val next = raf.read()
            if (next < 0) return SeekableExtractorPolicy.VINT_INVALID
            value = (value shl 8) or next.toLong()
        }
        val allOnes = (1L shl (7 * len)) - 1L
        return if (value == allOnes) SeekableExtractorPolicy.VINT_UNKNOWN_SIZE else value
    }

    private fun readUnsignedIntFromRaf(raf: RandomAccessFile, byteCount: Int): Long {
        var value = 0L
        for (k in 0 until byteCount) {
            val b = raf.read()
            if (b < 0) return -1L
            value = (value shl 8) or b.toLong()
        }
        return value
    }
}

/**
 * Cached loader for [MkvClusterIndex]: scans Clusters once and saves `movie.mkv.mkv.idx`.
 */
fun getOrBuildMkvIndex(file: File, knownDurationUs: Long = 0L): MkvClusterIndex {
    val idxFile = File(file.parentFile, "${file.name}.mkv.idx")
    val fileLen = file.length()
    val fileModified = file.lastModified()
    if (idxFile.exists() && idxFile.length() >= 36L) {
        try {
            DataInputStream(idxFile.inputStream().buffered()).use { dis ->
                val magic = dis.readInt()
                val version = dis.readInt()
                val cachedLen = dis.readLong()
                val cachedModified = dis.readLong()
                val durUs = dis.readLong()
                val count = dis.readInt()
                if (SeekableExtractorPolicy.isMkvIndexCacheValid(
                        magic, version, cachedLen, cachedModified, durUs, count, fileLen, fileModified
                    )
                ) {
                    val offsets = LongArray(count)
                    val times = LongArray(count)
                    for (i in 0 until count) offsets[i] = dis.readLong()
                    for (i in 0 until count) times[i] = dis.readLong()
                    return LocalSeekIndex(offsets, times, maxOf(durUs, knownDurationUs))
                }
            }
        } catch (_: Throwable) {
            idxFile.delete()
        }
    }

    val index = MkvClusterIndexer.build(file, fallbackDurationUs = knownDurationUs)
    if (index.offsets.isNotEmpty() && index.durationUs > 0L) {
        try {
            val tmpIdx = File(file.parentFile, "${idxFile.name}.tmp")
            DataOutputStream(tmpIdx.outputStream().buffered()).use { dos ->
                dos.writeInt(SeekableExtractorPolicy.MKV_INDEX_MAGIC)
                dos.writeInt(SeekableExtractorPolicy.MKV_INDEX_VERSION)
                dos.writeLong(fileLen)
                dos.writeLong(fileModified)
                dos.writeLong(index.durationUs)
                dos.writeInt(index.offsets.size)
                for (off in index.offsets) dos.writeLong(off)
                for (t in index.timesUs) dos.writeLong(t)
            }
            if (!tmpIdx.renameTo(idxFile)) {
                tmpIdx.copyTo(idxFile, overwrite = true)
                tmpIdx.delete()
            }
        } catch (_: Throwable) {}
    }
    return index
}

class IndexedMkvSeekMap(private val index: MkvClusterIndex) : SeekMap {
    override fun isSeekable(): Boolean = index.offsets.isNotEmpty() && index.durationUs > 0L
    override fun getDurationUs(): Long = index.durationUs
    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (index.timesUs.isEmpty() || index.offsets.isEmpty()) {
            val pt = SeekPoint(0L, 0L)
            return SeekMap.SeekPoints(pt, pt)
        }
        val safeTimeUs = SeekableExtractorPolicy.mkvSeekTimeClamp(timeUs, index.durationUs)
        val idx = SeekableExtractorPolicy.indexedSeekPointIndex(index.timesUs, safeTimeUs)
        val a = SeekPoint(index.timesUs[idx], index.offsets[idx])
        return if (idx + 1 < index.offsets.size) {
            SeekMap.SeekPoints(a, SeekPoint(index.timesUs[idx + 1], index.offsets[idx + 1]))
        } else {
            SeekMap.SeekPoints(a)
        }
    }
}

class IndexedMkvExtractorsFactory(
    private val file: File,
    private val knownDurationUs: Long = 0L
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> {
        val defaultExtractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .createExtractors()
        return defaultExtractors.map { delegate ->
            IndexedMkvExtractorWrapper(delegate, file, knownDurationUs)
        }.toTypedArray()
    }

    override fun createExtractors(
        uri: Uri,
        responseHeaders: MutableMap<String, MutableList<String>>
    ): Array<Extractor> = createExtractors()
}

private class IndexedMkvExtractorWrapper(
    private val delegate: Extractor,
    private val file: File,
    private val knownDurationUs: Long
) : Extractor {
    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(originalSeekMap: SeekMap) {
                val fileLengthBytes = file.length()
                if (isGenuineSeekMap(originalSeekMap, fileLengthBytes)) {
                    output.seekMap(originalSeekMap)
                    return
                }
                val nativeDur = originalSeekMap.durationUs.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                val seedDur = maxOf(knownDurationUs, nativeDur)
                val index = getOrBuildMkvIndex(file, seedDur)
                if (index.offsets.isNotEmpty() && index.durationUs > 0L) {
                    output.seekMap(IndexedMkvSeekMap(index))
                } else {
                    output.seekMap(
                        ForcedSeekableExtractorWrapper.buildFallbackSeekMap(
                            originalSeekMap, seedDur, fileLengthBytes, null
                        )
                    )
                }
            }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)
    override fun release() = delegate.release()
}

/** MPEG-TS indexer: packet offsets aligned to 188 bytes and timestamps. */
object TsIndexer {
    fun build(file: File, minGapUs: Long = 2_000_000L): TsIndex {
        val scanner = TsIndexScanner(minGapUs)
        val buf = ByteArray(SeekableExtractorPolicy.TS_PACKET_SIZE * 4096)
        RandomAccessFile(file, "r").use { raf ->
            val start = findSync(raf)
            raf.seek(start)
            var base = start
            while (true) {
                val readBytes = raf.read(buf)
                if (readBytes <= 0) break
                val consumed = scanner.processChunk(buf, readBytes, base)
                if (consumed <= 0) break
                base += consumed
            }
        }
        return scanner.build()
    }

    private fun findSync(raf: RandomAccessFile): Long {
        val check = ByteArray(SeekableExtractorPolicy.TS_PACKET_SIZE * 2)
        val read = raf.read(check)
        return SeekableExtractorPolicy.tsSyncOffset(check, read)
    }
}

/**
 * Cached loader for TsIndex: scans once and saves movie.ts.idx for instant loads subsequently.
 */
fun getOrBuildTsIndex(file: File, knownDurationUs: Long = 0L): TsIndex {
    val idxFile = File(file.parentFile, "${file.name}.idx")
    if (idxFile.exists() && idxFile.lastModified() >= file.lastModified()) {
        try {
            DataInputStream(idxFile.inputStream().buffered()).use { dis ->
                val count = dis.readInt()
                val offsets = LongArray(count)
                val times = LongArray(count)
                for (i in 0 until count) offsets[i] = dis.readLong()
                for (i in 0 until count) times[i] = dis.readLong()
                val dur = dis.readLong()
                if (SeekableExtractorPolicy.isTsIndexCacheValid(count, dur)) {
                    return LocalSeekIndex(offsets, times, dur)
                }
            }
        } catch (_: Throwable) {
            idxFile.delete()
        }
    }

    var index = TsIndexer.build(file)
    if (index.offsets.isEmpty() || index.durationUs <= 0L) {
        val finalDurUs = SeekableExtractorPolicy.tsFallbackDurationUs(
            index.durationUs,
            knownDurationUs,
            if (index.durationUs > 0 || knownDurationUs > 0) 0L else getTsFileDurationMs(file)
        )
        index = SeekableExtractorPolicy.syntheticTsIndex(file.length(), finalDurUs)
    }

    try {
        DataOutputStream(idxFile.outputStream().buffered()).use { dos ->
            dos.writeInt(index.offsets.size)
            for (off in index.offsets) dos.writeLong(off)
            for (t in index.timesUs) dos.writeLong(t)
            dos.writeLong(index.durationUs)
        }
    } catch (_: Throwable) {}

    return index
}

class IndexedSeekMap(private val ix: TsIndex) : SeekMap {
    override fun isSeekable(): Boolean = true
    override fun getDurationUs(): Long = ix.durationUs
    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (ix.timesUs.isEmpty()) {
            val pt = SeekPoint(timeUs, 0L)
            return SeekMap.SeekPoints(pt, pt)
        }
        val idx = SeekableExtractorPolicy.indexedSeekPointIndex(ix.timesUs, timeUs)
        val a = SeekPoint(ix.timesUs[idx], ix.offsets[idx])
        return if (idx + 1 < ix.offsets.size) {
            SeekMap.SeekPoints(a, SeekPoint(ix.timesUs[idx + 1], ix.offsets[idx + 1]))
        } else {
            SeekMap.SeekPoints(a)
        }
    }
}

class IndexedTsExtractor(private val indexProvider: () -> TsIndex) : Extractor {
    constructor(ix: TsIndex) : this({ ix })

    private val ix: TsIndex by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { indexProvider() }

    private val delegate = TsExtractor(
        DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
            DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
            DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
    )

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(map: SeekMap) {
                output.seekMap(IndexedSeekMap(ix))
            }
        })
    }

    override fun read(input: ExtractorInput, pos: PositionHolder): Int = delegate.read(input, pos)

    override fun seek(position: Long, timeUs: Long) {
        val i = ix.offsets.indexOf(position).takeIf { it >= 0 }
        delegate.seek(position, if (i != null && i < ix.timesUs.size) ix.timesUs[i] else timeUs)
    }

    override fun release() = delegate.release()
}

/** Scans an fMP4 file to locate byte offsets of all top-level `moof` boxes. */
fun scanMoofOffsets(file: File): LongArray? {
    if (!file.exists() || file.length() < 16) return null
    return try {
        val offsets = mutableListOf<Long>()
        RandomAccessFile(file, "r").use { raf ->
            var pos = 0L
            val len = raf.length()
            val header = ByteArray(8)
            while (pos + 8 <= len) {
                raf.seek(pos)
                raf.readFully(header)
                val size = ((header[0].toLong() and 0xFF) shl 24) or
                    ((header[1].toLong() and 0xFF) shl 16) or
                    ((header[2].toLong() and 0xFF) shl 8) or
                    (header[3].toLong() and 0xFF)
                val type = String(header, 4, 4, Charsets.US_ASCII)

                val boxSize = SeekableExtractorPolicy.mp4BoxSize(
                    size,
                    if (size == 1L) raf.readLong() else null,
                    pos,
                    len
                )

                if (type == "moof") {
                    offsets.add(pos)
                }

                if (boxSize <= 0 || boxSize > len - pos) break
                pos += boxSize
            }
        }
        if (offsets.isNotEmpty()) offsets.toLongArray() else null
    } catch (_: Throwable) {
        null
    }
}

/**
 * Scans an MPEG-TS file to extract presentation timestamps (PTS) from the beginning
 * and end of the file, returning media duration in milliseconds.
 */
fun getTsFileDurationMs(file: File): Long {
    if (!file.exists() || file.length() < 188L * 10L) return 0L
    return try {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            val bufSize = (188 * 500).coerceAtMost(len.toInt())
            val buf = ByteArray(bufSize)

            raf.seek(0L)
            val readStart = raf.read(buf)
            val firstPts = SeekableExtractorPolicy.findFirstPtsInBuffer(buf, readStart) ?: return@use 0L

            val endOffset = (len - bufSize).coerceAtLeast(0L)
            raf.seek(endOffset)
            val readEnd = raf.read(buf)
            val lastPts = SeekableExtractorPolicy.findLastPtsInBuffer(buf, readEnd) ?: return@use 0L

            SeekableExtractorPolicy.tsDurationMsFromPts(firstPts, lastPts)
        }
    } catch (_: Throwable) {
        0L
    }
}

/** Wraps an Extractor to ensure it is always seekable for local fMP4/MP4 playback. */
class ForcedSeekableExtractorWrapper(
    private val delegate: Extractor,
    private val durationUs: Long,
    private val fileLengthBytesProvider: () -> Long,
    private val moofOffsetsProvider: () -> LongArray? = { null }
) : Extractor {
    constructor(
        delegate: Extractor,
        durationUs: Long,
        fileLengthBytes: Long,
        moofOffsets: LongArray? = null
    ) : this(delegate, durationUs, { fileLengthBytes }, { moofOffsets })

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(originalSeekMap: SeekMap) {
                val len = fileLengthBytesProvider()
                if (isGenuineSeekMap(originalSeekMap, len)) {
                    output.seekMap(originalSeekMap)
                    return
                }
                output.seekMap(buildFallbackSeekMap(originalSeekMap, durationUs, len, moofOffsetsProvider()))
            }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)
    override fun release() = delegate.release()

    companion object {
        internal fun buildFallbackSeekMap(
            originalSeekMap: SeekMap,
            durationUs: Long,
            fileLengthBytes: Long,
            moofs: LongArray?
        ): SeekMap {
            val finalDurationUs = SeekableExtractorPolicy.fallbackDurationUs(
                originalSeekMap.durationUs, durationUs
            )

            return object : SeekMap {
                override fun isSeekable(): Boolean = true
                override fun getDurationUs(): Long = finalDurationUs

                override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                    val (pointTimeUs, position) = SeekableExtractorPolicy.fallbackSeekPoint(
                        timeUs, finalDurationUs, fileLengthBytes, moofs
                    )
                    val pt = SeekPoint(pointTimeUs, position)
                    return SeekMap.SeekPoints(pt, pt)
                }
            }
        }
    }
}

/**
 * Custom ExtractorsFactory for local playback that lazily ensures extractors produce
 * a genuine seekable SeekMap without performing heavy disk scans on the Main thread.
 */
class SeekableExtractorsFactory(
    private val durationUs: Long,
    private val file: File?
) : ExtractorsFactory {
    private val fileLengthBytes: Long by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { file?.length() ?: 0L }
    private val moofOffsets: LongArray? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { file?.let { scanMoofOffsets(it) } }

    override fun createExtractors(): Array<Extractor> {
        val defaultFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                    DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                    DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
            )
            .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)

        return defaultFactory.createExtractors().map {
            ForcedSeekableExtractorWrapper(it, durationUs, { fileLengthBytes }, { moofOffsets })
        }.toTypedArray()
    }

    override fun createExtractors(uri: Uri, responseHeaders: MutableMap<String, MutableList<String>>): Array<Extractor> {
        return createExtractors()
    }
}

/**
 * Caller seam replicating the app PlayerViewModel local-file dispatch:
 * TS gets the indexed extractor first, MKV the indexed factory, and
 * fMP4/MP4/UNKNOWN the forced-seekable factory. Index builds stay lazy
 * inside the extractors, exactly as in the app.
 */
fun createLocalExtractorsFactory(file: File, knownDurationUs: Long): ExtractorsFactory =
    when (SeekableExtractorPolicy.extractorKindFor(sniffContainer(file))) {
        LocalExtractorKind.INDEXED_TS -> ExtractorsFactory {
            val list = mutableListOf<Extractor>()
            list.add(IndexedTsExtractor { getOrBuildTsIndex(file, knownDurationUs) })
            list.addAll(
                DefaultExtractorsFactory()
                    .setConstantBitrateSeekingEnabled(true)
                    .setConstantBitrateSeekingAlwaysEnabled(true)
                    .setTsExtractorFlags(
                        DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                            DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                            DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
                    )
                    .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
                    .createExtractors()
            )
            list.toTypedArray()
        }
        LocalExtractorKind.INDEXED_MKV -> IndexedMkvExtractorsFactory(file, knownDurationUs)
        LocalExtractorKind.FORCED_SEEKABLE -> SeekableExtractorsFactory(knownDurationUs, file)
    }

/**
 * Caller seam replicating the app PlayerViewModel remote progressive
 * branch. Note the app quirk: no FLAG_IGNORE_SPLICE_INFO_STREAM here,
 * unlike the local TS and forced-seekable factories above.
 */
fun createRemoteExtractorsFactory(): ExtractorsFactory =
    DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setConstantBitrateSeekingAlwaysEnabled(true)
        .setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
        )
        .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
