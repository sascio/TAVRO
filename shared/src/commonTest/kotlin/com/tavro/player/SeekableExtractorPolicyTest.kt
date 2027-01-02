package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeekableExtractorPolicyTest {

    private fun sniff(
        head: ByteArray,
        name: String = "movie.bin",
        fileLength: Long = 100_000L,
        extended: ByteArray? = null
    ): LocalContainerType = SeekableExtractorPolicy.sniffContainer(
        head, head.size, name, fileLength, extended, extended?.size ?: 0
    )

    @Test
    fun sniffMagicAndQuirks() {
        val mkv = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + ByteArray(60)
        assertEquals(LocalContainerType.MKV, sniff(mkv, "movie.mp4"))
        // MKV magic beats a .ts name.
        assertEquals(LocalContainerType.MKV, sniff(mkv, "fake.ts"))

        val ts = ByteArray(376).also { it[0] = 0x47; it[188] = 0x47 }
        assertEquals(LocalContainerType.TS, sniff(ts, "segment.bin"))
        // Quirks: lone leading sync byte, and .ts name alone, both sniff TS.
        assertEquals(LocalContainerType.TS, sniff(byteArrayOf(0x47) + ByteArray(63), "segment.bin"))
        assertEquals(LocalContainerType.TS, sniff(ByteArray(64) { (it + 1).toByte() }, "movie.TS"))

        val unknown = ByteArray(64) { (it + 1).toByte() }
        assertEquals(LocalContainerType.UNKNOWN, sniff(unknown, "mystery.bin"))
        // Short file / short read never sniff, even with MKV magic.
        assertEquals(LocalContainerType.UNKNOWN, sniff(mkv, "movie.mkv", fileLength = 15L))
        assertEquals(
            LocalContainerType.UNKNOWN,
            SeekableExtractorPolicy.sniffContainer(mkv, 7, "movie.mkv", 100_000L)
        )
    }

    @Test
    fun sniffIsoBmffFmp4VsMp4() {
        fun isoBmff(vararg boxes: String): ByteArray {
            val out = ArrayList<Byte>()
            for (box in boxes) {
                out += listOf(0, 0, 0, 16).map { it.toByte() }
                box.forEach { out += it.code.toByte() }
                repeat(8) { out += 0 }
            }
            return out.toByteArray()
        }
        assertEquals(LocalContainerType.MP4, sniff(isoBmff("ftyp", "moov"), "a.mp4", fileLength = 32L))
        assertEquals(LocalContainerType.FMP4, sniff(isoBmff("ftyp", "moof"), "a.mp4", fileLength = 32L))
        assertEquals(LocalContainerType.FMP4, sniff(isoBmff("styp", "mvex"), "a.mp4", fileLength = 32L))
        // moof beyond the 380-byte head is found via the extended head.
        val head = isoBmff("ftyp") + ByteArray(364)
        val extended = isoBmff("ftyp") + ByteArray(1000) + isoBmff("moof")
        assertEquals(
            LocalContainerType.FMP4,
            sniff(head, "big.mp4", fileLength = extended.size.toLong(), extended = extended)
        )
        assertEquals(
            LocalContainerType.MP4,
            sniff(head, "big.mp4", fileLength = extended.size.toLong())
        )
    }

    @Test
    fun genuineSeekMapGate() {
        var probed = false
        val degenerate = { probed = true; 0L to 0L }
        assertFalse(SeekableExtractorPolicy.isGenuineSeekMap(false, 60_000_000L, 1_000_000L, degenerate))
        assertFalse(SeekableExtractorPolicy.isGenuineSeekMap(true, SEEK_TIME_UNSET_US, 1_000_000L, degenerate))
        assertFalse(SeekableExtractorPolicy.isGenuineSeekMap(true, 0L, 1_000_000L, degenerate))
        assertFalse(probed)
        // Degenerate single-point map on a large file is rejected.
        assertFalse(SeekableExtractorPolicy.isGenuineSeekMap(true, 60_000_000L, 1_000_000L, degenerate))
        assertTrue(probed)
        assertTrue(
            SeekableExtractorPolicy.isGenuineSeekMap(true, 60_000_000L, 1_000_000L) { 0L to 500_000L }
        )
        // Small file / short duration skip the mid-point probe.
        probed = false
        assertTrue(SeekableExtractorPolicy.isGenuineSeekMap(true, 60_000_000L, 64L * 1024L, degenerate))
        assertTrue(SeekableExtractorPolicy.isGenuineSeekMap(true, 3_999_999L, 1_000_000L, degenerate))
        assertFalse(probed)
    }

    @Test
    fun dispatchAndFallbackMath() {
        assertEquals(LocalExtractorKind.INDEXED_TS, SeekableExtractorPolicy.extractorKindFor(LocalContainerType.TS))
        assertEquals(LocalExtractorKind.INDEXED_MKV, SeekableExtractorPolicy.extractorKindFor(LocalContainerType.MKV))
        for (c in listOf(LocalContainerType.FMP4, LocalContainerType.MP4, LocalContainerType.UNKNOWN)) {
            assertEquals(LocalExtractorKind.FORCED_SEEKABLE, SeekableExtractorPolicy.extractorKindFor(c))
        }

        assertEquals(10_000_000L, SeekableExtractorPolicy.fallbackDurationUs(10_000_000L, 5_000_000L))
        assertEquals(5_000_000L, SeekableExtractorPolicy.fallbackDurationUs(SEEK_TIME_UNSET_US, 5_000_000L))
        assertEquals(SEEK_TIME_UNSET_US, SeekableExtractorPolicy.fallbackDurationUs(0L, 0L))

        // Linear fraction, clamped.
        assertEquals(
            5_000_000L to 500_000L,
            SeekableExtractorPolicy.fallbackSeekPoint(5_000_000L, 10_000_000L, 1_000_000L, null)
        )
        assertEquals(
            10_000_000L to 999_999L,
            SeekableExtractorPolicy.fallbackSeekPoint(99_000_000L, 10_000_000L, 1_000_000L, null)
        )
        // Moof snapping: fraction picks (size-1)*fraction.
        val moofs = longArrayOf(0L, 1_000L, 2_000L)
        assertEquals(
            5_000_000L to 1_000L,
            SeekableExtractorPolicy.fallbackSeekPoint(5_000_000L, 10_000_000L, 1_000_000L, moofs)
        )
        // No length/duration: point echoes the request at offset 0.
        assertEquals(
            7_000_000L to 0L,
            SeekableExtractorPolicy.fallbackSeekPoint(7_000_000L, SEEK_TIME_UNSET_US, 0L, moofs)
        )
    }

    @Test
    fun indexedSeekPointSelection() {
        val times = longArrayOf(0L, 10_000_000L, 20_000_000L)
        assertEquals(0, SeekableExtractorPolicy.indexedSeekPointIndex(times, -5L))
        assertEquals(1, SeekableExtractorPolicy.indexedSeekPointIndex(times, 10_000_000L))
        assertEquals(1, SeekableExtractorPolicy.indexedSeekPointIndex(times, 19_999_999L))
        assertEquals(2, SeekableExtractorPolicy.indexedSeekPointIndex(times, 99_000_000L))
        // MKV clamps, TS does not (pinned by mkvSeekTimeClamp being MKV-only).
        assertEquals(20_000_000L, SeekableExtractorPolicy.mkvSeekTimeClamp(99_000_000L, 20_000_000L))
        assertEquals(0L, SeekableExtractorPolicy.mkvSeekTimeClamp(-1L, 0L))
    }

    @Test
    fun ebmlVintAndClusterTimestamp() {
        // Unknown size is all-ones in the value bits.
        assertEquals(
            SeekableExtractorPolicy.VINT_UNKNOWN_SIZE to 1,
            SeekableExtractorPolicy.readVintSizeFromBuffer(byteArrayOf(0xFF.toByte()), 0, 1)
        )
        assertEquals(
            SeekableExtractorPolicy.VINT_UNKNOWN_SIZE to 2,
            SeekableExtractorPolicy.readVintSizeFromBuffer(byteArrayOf(0x7F, 0xFF.toByte()), 0, 2)
        )
        assertEquals(4L to 1, SeekableExtractorPolicy.readVintSizeFromBuffer(byteArrayOf(0x84.toByte()), 0, 1))
        assertNull(SeekableExtractorPolicy.readVintSizeFromBuffer(byteArrayOf(0), 0, 1))
        assertEquals(
            SeekableExtractorPolicy.ID_CLUSTER to 4,
            SeekableExtractorPolicy.readVintIdFromBuffer(
                byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75), 0, 4
            )
        )

        // Cluster payload: Timestamp(0xE7) size 2 value 10000, cluster size 4.
        val cluster = byteArrayOf(0x84.toByte(), 0xE7.toByte(), 0x82.toByte(), 0x27, 0x10)
        assertEquals(10_000L, SeekableExtractorPolicy.validateClusterHeaderAndExtractTimestamp(cluster, 0, cluster.size))
        // Unknown-size cluster still validates within the 36-byte window.
        val unknownSize = byteArrayOf(0xFF.toByte(), 0xE7.toByte(), 0x82.toByte(), 0x27, 0x10)
        assertEquals(
            10_000L,
            SeekableExtractorPolicy.validateClusterHeaderAndExtractTimestamp(unknownSize, 0, unknownSize.size)
        )
        // Strict children: a SimpleBlock (0xA3) before Timestamp rejects
        // the header (decoy protection), non-strict extraction skips it.
        val decoy = byteArrayOf(
            0x87.toByte(), 0xA3.toByte(), 0x81.toByte(), 0x00,
            0xE7.toByte(), 0x82.toByte(), 0x27, 0x10
        )
        assertNull(SeekableExtractorPolicy.validateClusterHeaderAndExtractTimestamp(decoy, 0, decoy.size))
        assertEquals(
            10_000L,
            SeekableExtractorPolicy.extractClusterTimestamp(decoy, 1, decoy.size, strictClusterChildren = false)
        )
        // Position (0xA7) is an allowed strict child.
        val withPosition = byteArrayOf(
            0x87.toByte(), 0xA7.toByte(), 0x81.toByte(), 0x00,
            0xE7.toByte(), 0x82.toByte(), 0x27, 0x10
        )
        assertEquals(
            10_000L,
            SeekableExtractorPolicy.validateClusterHeaderAndExtractTimestamp(withPosition, 0, withPosition.size)
        )
    }

    @Test
    fun mkvIndexBuilderThinningAndDuration() {
        val builder = MkvClusterIndexBuilder(minGapUs = 1_500_000L)
        builder.rawDurationTicks = 45_000.0
        builder.recordCluster(100L, 0L)
        builder.recordCluster(200L, 1_000L) // 1s < min gap: thinned out
        builder.recordCluster(300L, 2_000L)
        builder.recordCluster(400L, 40_000L)
        builder.recordCluster(500L, -1L) // negative ticks ignored
        val index = builder.buildIndex(fallbackDurationUs = 0L)
        assertEquals(listOf(100L, 300L, 400L), index.offsets.toList())
        assertEquals(listOf(0L, 2_000_000L, 40_000_000L), index.timesUs.toList())
        // Info duration 45s beats last cluster + 2s pad (42s).
        assertEquals(45_000_000L, index.durationUs)

        // Last cluster is appended even inside the min gap; fallback wins.
        val tail = MkvClusterIndexBuilder(minGapUs = 1_500_000L)
        tail.recordCluster(100L, 0L)
        tail.recordCluster(200L, 1_000L)
        val tailIndex = tail.buildIndex(fallbackDurationUs = 90_000_000L)
        assertEquals(listOf(100L, 200L), tailIndex.offsets.toList())
        assertEquals(90_000_000L, tailIndex.durationUs)

        // Non-default timestamp scale (0.5ms ticks).
        val scaled = MkvClusterIndexBuilder(minGapUs = 0L)
        scaled.timestampScaleNs = 500_000L
        scaled.recordCluster(0L, 2_000L)
        assertEquals(listOf(1_000_000L), scaled.buildIndex(0L).timesUs.toList())
    }

    private fun encodePts(pts: Long): ByteArray = byteArrayOf(
        (((pts shr 29) and 0x0E) or 0x20L).toByte(),
        ((pts shr 22) and 0xFF).toByte(),
        (((pts shr 14) and 0xFE) or 1L).toByte(),
        ((pts shr 7) and 0xFF).toByte(),
        (((pts shl 1) and 0xFE) or 1L).toByte()
    )

    private fun tsVideoPacket(pts: Long, randomAccess: Boolean, pid: Int = 0x11): ByteArray {
        val packet = ByteArray(188)
        packet[0] = 0x47
        packet[1] = (0x40 or ((pid shr 8) and 0x1F)).toByte()
        packet[2] = (pid and 0xFF).toByte()
        var p = 4
        if (randomAccess) {
            packet[3] = 0x30 // adaptation + payload
            packet[4] = 1 // adaptation field length
            packet[5] = 0x40 // random_access_indicator
            p = 6
        } else {
            packet[3] = 0x10 // payload only
        }
        packet[p] = 0
        packet[p + 1] = 0
        packet[p + 2] = 1
        packet[p + 3] = 0xE0.toByte()
        packet[p + 7] = 0x80.toByte() // PTS present
        encodePts(pts).copyInto(packet, p + 9)
        return packet
    }

    @Test
    fun tsPtsAndScanner() {
        assertEquals(90_000L, SeekableExtractorPolicy.readTsPts(encodePts(90_000L), 0))
        val packet = tsVideoPacket(pts = 270_000L, randomAccess = false)
        assertEquals(270_000L, SeekableExtractorPolicy.extractPtsFromTsPacket(packet, 0))
        assertEquals(270_000L, SeekableExtractorPolicy.findFirstPtsInBuffer(packet, packet.size))
        assertEquals(270_000L, SeekableExtractorPolicy.findLastPtsInBuffer(packet, packet.size))
        assertEquals(2_000L, SeekableExtractorPolicy.tsDurationMsFromPts(90_000L, 270_000L))
        assertEquals(0L, SeekableExtractorPolicy.tsDurationMsFromPts(270_000L, 90_000L))

        // PAT anchors the next keyframe; non-RA packets after the first
        // point are skipped; duration is last PTS + 2s pad.
        val pat = ByteArray(188).also {
            it[0] = 0x47
            it[1] = 0x40
            it[2] = 0
            it[3] = 0x10
        }
        val stream = pat +
            tsVideoPacket(pts = 0L, randomAccess = false) +
            tsVideoPacket(pts = 90_000L, randomAccess = false) +
            tsVideoPacket(pts = 270_000L, randomAccess = true)
        val scanner = TsIndexScanner()
        assertEquals(stream.size, scanner.processChunk(stream, stream.size, base = 0L))
        val index = scanner.build()
        assertEquals(listOf(0L, 0L), index.offsets.toList()) // PAT anchor, still within 10 packets of RA point (app quirk)
        assertEquals(listOf(0L, 3_000_000L), index.timesUs.toList())
        assertEquals(5_000_000L, index.durationUs)

        // Sync search finds a shifted packet boundary.
        val shifted = ByteArray(10) + tsVideoPacket(0L, false) + tsVideoPacket(0L, false)
        assertEquals(10L, SeekableExtractorPolicy.tsSyncOffset(shifted, 376))
        assertEquals(0L, SeekableExtractorPolicy.tsSyncOffset(ByteArray(376), 376))
    }

    @Test
    fun tsFallbacksAndCacheValidity() {
        // Fabricated 1-hour duration when nothing is known (app quirk).
        assertEquals(3_600_000_000L, SeekableExtractorPolicy.tsFallbackDurationUs(0L, 0L, 0L))
        assertEquals(60_000_000L, SeekableExtractorPolicy.tsFallbackDurationUs(0L, 0L, 60_000L))
        assertEquals(5_000_000L, SeekableExtractorPolicy.tsFallbackDurationUs(0L, 5_000_000L, 60_000L))
        assertEquals(9_000_000L, SeekableExtractorPolicy.tsFallbackDurationUs(9_000_000L, 5_000_000L, 60_000L))

        val synthetic = SeekableExtractorPolicy.syntheticTsIndex(188_000L, 120_000_000L)
        assertEquals(120, synthetic.offsets.size)
        assertEquals(0L, synthetic.offsets[0])
        assertEquals(60_000_000L, synthetic.timesUs[60])
        assertTrue(synthetic.offsets.all { it % 188L == 0L })
        assertTrue(synthetic.offsets.toList().zipWithNext().all { (a, b) -> b >= a })

        assertTrue(
            SeekableExtractorPolicy.isMkvIndexCacheValid(
                SeekableExtractorPolicy.MKV_INDEX_MAGIC, 1, 1_000L, 42L, 60_000_000L, 10, 1_000L, 42L
            )
        )
        assertFalse(
            SeekableExtractorPolicy.isMkvIndexCacheValid(
                SeekableExtractorPolicy.MKV_INDEX_MAGIC, 1, 1_000L, 41L, 60_000_000L, 10, 1_000L, 42L
            )
        )
        assertFalse(
            SeekableExtractorPolicy.isMkvIndexCacheValid(
                SeekableExtractorPolicy.MKV_INDEX_MAGIC, 1, 1_000L, 42L, 60_000_000L, 0, 1_000L, 42L
            )
        )
        assertTrue(SeekableExtractorPolicy.isTsIndexCacheValid(10, 60_000_000L))
        assertFalse(SeekableExtractorPolicy.isTsIndexCacheValid(0, 60_000_000L))
        assertFalse(SeekableExtractorPolicy.isTsIndexCacheValid(10, 0L))

        assertEquals(16L, SeekableExtractorPolicy.mp4BoxSize(16L, null, 0L, 1_000L))
        assertEquals(5_000L, SeekableExtractorPolicy.mp4BoxSize(1L, 5_000L, 0L, 10_000L))
        assertEquals(900L, SeekableExtractorPolicy.mp4BoxSize(0L, null, 100L, 1_000L))
    }
}
