package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Sequential policy pins (sascio, expert DS round30): app scanner /
 * manager tests ported verbatim, plus seek-decision and session-math
 * branches the app only exercised through Android types.
 */
class SequentialStreamPolicyTest {

    private fun clusterBytes(timestampMs: Int): ByteArray = byteArrayOf(
        0x1F, 0x43, 0xB6.toByte(), 0x75, 0x88.toByte(), 0xE7.toByte(), 0x82.toByte(),
        (timestampMs shr 8).toByte(), timestampMs.toByte()
    )

    @Test
    fun scanner_detectsNormalClusterWithoutSkippables() {
        val index = MatroskaClusterIndex()
        EbmlClusterStreamScanner(index).onBytesReceived(clusterBytes(1000), 0, 9, 0L)
        assertEquals(1, index.size)
        assertEquals(1_000_000L, index.getMaxIndexedTimeUs())
        assertEquals(0L, index.getMaxIndexedByteOffset())
    }

    @Test
    fun scanner_skipsCrc32BeforeTimestamp() {
        val index = MatroskaClusterIndex()
        val bytes = byteArrayOf(
            0x1F, 0x43, 0xB6.toByte(), 0x75, 0x8E.toByte(),
            0xBF.toByte(), 0x84.toByte(), 0x12, 0x34, 0x56, 0x78,
            0xE7.toByte(), 0x82.toByte(), 0x07, 0xD0.toByte()
        )
        EbmlClusterStreamScanner(index).onBytesReceived(bytes, 0, bytes.size, 1024L)
        assertEquals(1, index.size)
        assertEquals(2_000_000L, index.getMaxIndexedTimeUs())
        assertEquals(1024L, index.getMaxIndexedByteOffset())
    }

    @Test
    fun scanner_skipsMultipleElementsCrc32PrevSizePosition() {
        val index = MatroskaClusterIndex()
        val bytes = byteArrayOf(
            0x1F, 0x43, 0xB6.toByte(), 0x75, 0x95.toByte(),
            0xBF.toByte(), 0x84.toByte(), 0x01, 0x02, 0x03, 0x04,
            0xAB.toByte(), 0x82.toByte(), 0x05, 0x06,
            0xA7.toByte(), 0x81.toByte(), 0x07,
            0xE7.toByte(), 0x82.toByte(), 0x0B, 0xB8.toByte()
        )
        EbmlClusterStreamScanner(index).onBytesReceived(bytes, 0, bytes.size, 2048L)
        assertEquals(1, index.size)
        assertEquals(3_000_000L, index.getMaxIndexedTimeUs())
        assertEquals(2048L, index.getMaxIndexedByteOffset())
    }

    @Test
    fun scanner_parsesSegmentInfoTimestampScaleAndFloatDuration() {
        val index = MatroskaClusterIndex()
        val bits = 120000.0f.toRawBits()
        val bytes = byteArrayOf(
            0x2A, 0xD7.toByte(), 0xB1.toByte(), 0x83.toByte(),
            0x0F, 0x42, 0x40,
            0x44, 0x89.toByte(), 0x84.toByte(),
            (bits shr 24).toByte(), (bits shr 16).toByte(),
            (bits shr 8).toByte(), bits.toByte()
        )
        EbmlClusterStreamScanner(index).onBytesReceived(bytes, 0, bytes.size, 0L)
        assertEquals(1_000_000L, index.timestampScaleNs)
        assertEquals(120_000_000L, index.parsedDurationUs)
    }

    @Test
    fun scanner_parsesSegmentInfoDoubleDurationFirstThenTimestampScale() {
        val index = MatroskaClusterIndex()
        val bits = 60000.0.toRawBits()
        val bytes = byteArrayOf(
            0x44, 0x89.toByte(), 0x88.toByte(),
            (bits shr 56).toByte(), (bits shr 48).toByte(),
            (bits shr 40).toByte(), (bits shr 32).toByte(),
            (bits shr 24).toByte(), (bits shr 16).toByte(),
            (bits shr 8).toByte(), bits.toByte(),
            0x2A, 0xD7.toByte(), 0xB1.toByte(), 0x83.toByte(),
            0x0F, 0x42, 0x40
        )
        EbmlClusterStreamScanner(index).onBytesReceived(bytes, 0, bytes.size, 0L)
        assertEquals(1_000_000L, index.timestampScaleNs)
        assertEquals(60_000_000L, index.parsedDurationUs)
    }

    @Test
    fun scanner_abortsOnSimpleBlockAndOnSearchWindowOver64() {
        val index = MatroskaClusterIndex()
        val scanner = EbmlClusterStreamScanner(index)
        val simpleBlock = byteArrayOf(
            0x1F, 0x43, 0xB6.toByte(), 0x75, 0x88.toByte(), 0xA3.toByte(),
            0xE7.toByte(), 0x82.toByte(), 0x03, 0xE8.toByte()
        )
        scanner.onBytesReceived(simpleBlock, 0, simpleBlock.size, 0L)
        assertEquals(0, index.size)

        val padded = mutableListOf<Byte>(0x1F, 0x43, 0xB6.toByte(), 0x75, 0x88.toByte())
        repeat(66) { padded.add(0x00) }
        padded.addAll(listOf(0xE7.toByte(), 0x82.toByte(), 0x03, 0xE8.toByte()))
        val bytes = padded.toByteArray()
        scanner.onBytesReceived(bytes, 0, bytes.size, 0L)
        assertEquals(0, index.size)
    }

    @Test
    fun index_rejectsDuplicateOffsetAndNonMonotonicTime_floorResolves() {
        val index = MatroskaClusterIndex()
        index.recordCluster(1000L, 0L)
        index.recordCluster(2000L, 0L) // duplicate offset: rejected
        index.recordCluster(500L, 100L) // non-monotonic: rejected
        index.recordCluster(3000L, 300L)
        assertEquals(2, index.size)
        assertEquals(SequentialSeekPoint(1_000_000L, 0L), index.findFloorCluster(2_500_000L))
        assertEquals(SequentialSeekPoint(3_000_000L, 300L), index.findFloorCluster(9_000_000L))
        assertNull(MatroskaClusterIndex().findFloorCluster(1L))
    }

    @Test
    fun isSequentialStream_recognizesCloudHostsAndRejectsOthers() {
        val cloud = listOf(
            "https://video-downloads.googleusercontent.com/video.mp4",
            "https://drive.usercontent.google.com/download?id=123",
            "https://video-seed.dev/stream/file.mkv",
            "https://pixel.hubcloud.club/file",
            "https://custom-proxy.workers.dev/direct/video.mp4",
            "https://pixel.hubcloud.club/videos/dash-in-the-snow.mp4"
        )
        for (url in cloud) {
            assertTrue(SequentialStreamPolicy.isSequentialStream(url, PlayerContainer.AUTO), url)
            assertTrue(SequentialStreamPolicy.isSequentialStream(url, PlayerContainer.MKV), url)
        }
        assertFalse(
            SequentialStreamPolicy.isSequentialStream(
                "https://cdn.example.com/video.mp4", PlayerContainer.AUTO
            )
        )
        // Accept-Ranges: none always sequential; exact-case key pinned.
        assertTrue(
            SequentialStreamPolicy.isSequentialStream(
                "https://cdn.example.com/stream", null, mapOf("Accept-Ranges" to "none")
            )
        )
        assertFalse(
            SequentialStreamPolicy.isSequentialStream(
                "https://cdn.example.com/stream", null, mapOf("accept-ranges" to "none")
            )
        )
    }

    @Test
    fun isSequentialStream_rejectsLoopbackHlsDashTsP2pLive() {
        for (url in listOf(
            "http://127.0.0.1:8080/stream.mp4",
            "http://localhost:8080/stream.mkv",
            "http://[::1]:8080/stream.mp4",
            "http://user@[::1]/stream.mp4"
        )) {
            assertFalse(SequentialStreamPolicy.isSequentialStream(url, PlayerContainer.MP4), url)
        }
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "https://cdn.example.com/playlist.m3u8", PlayerContainer.AUTO))
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "https://cdn.example.com/stream?format=mpd", PlayerContainer.AUTO))
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "https://cdn.example.com/stream", PlayerContainer.HLS))
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "https://cdn.example.com/stream", PlayerContainer.AUTO,
            mapOf("Content-Type" to "application/dash+xml")))
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "https://cdn.example.com/stream.ts", PlayerContainer.TS))
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "https://hubcloud.one/file", PlayerContainer.MP4, isLive = true))
        assertFalse(SequentialStreamPolicy.isSequentialStream(
            "file:///sdcard/video.mp4", PlayerContainer.MP4))
    }

    @Test
    fun pinStore_storesResolvesAndRejectsBlankOrUnchanged() {
        val store = SequentialPinStore()
        assertNull(store.get("https://gateway.example.com/watch/1"))
        assertFalse(store.pin("https://a.example.com/x", "https://a.example.com/x"))
        assertFalse(store.pin("", "https://cdn.example.com/x"))
        assertTrue(store.pin("https://gateway.example.com/watch/1", "https://cdn.example.com/x"))
        assertEquals("https://cdn.example.com/x", store.get("https://gateway.example.com/watch/1"))
        store.clear()
        assertNull(store.get("https://gateway.example.com/watch/1"))
    }

    @Test
    fun dynamicSeek_indexedHitBridgeAndClamps() {
        val index = MatroskaClusterIndex()
        index.recordCluster(10_000L, 1_000L)
        index.recordCluster(20_000L, 2_000L)

        val hit = SequentialSeekPolicy.dynamicSeekPoints(
            15_000_000L, 100_000_000L, index, 10_000L, 2_000L
        ) { true }
        assertEquals(SequentialSeekPoint(10_000_000L, 1_000L), hit.point)

        val bridge = SequentialSeekPolicy.dynamicSeekPoints(
            50_000_000L, 100_000_000L, index, 10_000L, 2_000L
        ) { true }
        assertEquals(SequentialSeekPoint(50_000_000L, 5_000L), bridge.point)
        assertEquals(50_000_000L, bridge.pendingTargetTimeUs)
        assertEquals(SequentialSeekEffect.ClearClamped, bridge.effect)

        val clamped = SequentialSeekPolicy.dynamicSeekPoints(
            50_000_000L, 100_000_000L, index, 10_000L, 2_000L
        ) { false }
        assertEquals(SequentialSeekPoint(20_000_000L, 2_000L), clamped.point)
        assertTrue(clamped.effect is SequentialSeekEffect.NotifyClamped)

        val unknown = SequentialSeekPolicy.dynamicSeekPoints(
            50_000_000L, 0L, MatroskaClusterIndex(), -1L, 777L
        ) { true }
        assertEquals(SequentialSeekPoint(50_000_000L, 777L), unknown.point)
        assertEquals(50_000_000L, unknown.pendingTargetTimeUs)

        assertEquals(
            SequentialSeekPoint.START,
            SequentialSeekPolicy.dynamicSeekPoints(0L, 0L, index, -1L, 0L) { true }.point
        )
    }

    @Test
    fun safeAndLoopbackSeek_neverStartForNonZero_delegateWhenValid() {
        val index = MatroskaClusterIndex()
        val safe = SequentialSeekPolicy.safeSeekPoints(
            timeUs = 30_000_000L, delegateSeekable = false,
            delegateFirst = SequentialSeekPoint.START,
            durationUs = SEQUENTIAL_TIME_UNSET_US, index = index,
            totalContentLength = -1L, highWaterMark = 42L
        ) { true }
        assertEquals(SequentialSeekPoint(30_000_000L, 42L), safe.point)
        assertFalse(safe.useDelegate)

        val delegated = SequentialSeekPolicy.safeSeekPoints(
            timeUs = 30_000_000L, delegateSeekable = true,
            delegateFirst = SequentialSeekPoint(29_000_000L, 900L),
            durationUs = 60_000_000L, index = index,
            totalContentLength = 10_000L, highWaterMark = 42L
        ) { true }
        assertTrue(delegated.useDelegate)

        val loopback = SequentialSeekPolicy.loopbackSeekPoints(
            timeUs = 30_000_000L, delegateSeekable = false,
            delegateFirst = SequentialSeekPoint.START,
            durationUs = 60_000_000L, totalContentLength = 10_000L
        )
        assertEquals(SequentialSeekPoint(30_000_000L, 5_000L), loopback.point)

        val loopbackUnknown = SequentialSeekPolicy.loopbackSeekPoints(
            timeUs = 30_000_000L, delegateSeekable = false,
            delegateFirst = SequentialSeekPoint.START,
            durationUs = SEQUENTIAL_TIME_UNSET_US, totalContentLength = -1L
        )
        assertEquals(SequentialSeekPoint(30_000_000L, 1L), loopbackUnknown.point)
    }

    @Test
    fun durationFallbackChains() {
        val index = MatroskaClusterIndex()
        assertEquals(SEQUENTIAL_TIME_UNSET_US, SequentialSeekPolicy.safeDurationUs(SEQUENTIAL_TIME_UNSET_US, index))
        index.parsedDurationUs = 120_000_000L
        assertEquals(120_000_000L, SequentialSeekPolicy.safeDurationUs(0L, index))
        assertEquals(99L, SequentialSeekPolicy.safeDurationUs(99L, index))
        assertEquals(60_000_000L, SequentialSeekPolicy.loopbackDurationUs(SEQUENTIAL_TIME_UNSET_US, 60_000L))
        assertEquals(SEQUENTIAL_TIME_UNSET_US, SequentialSeekPolicy.loopbackDurationUs(SEQUENTIAL_TIME_UNSET_US, 0L))
    }

    @Test
    fun sessionMath_budgetsOffsetsEvictionSniffHeaders() {
        val p = SequentialStreamPolicy
        assertEquals(128L * 1024 * 1024, p.cacheBudgetBytes(0L))
        assertEquals(512L * 1024 * 1024, p.cacheBudgetBytes(2L * 1024 * 1024 * 1024))
        assertEquals(1024L * 1024 * 1024, p.cacheBudgetBytes(64L * 1024 * 1024 * 1024))
        assertEquals(256L * 1024 * 1024, p.maxForwardBridgeBytes(128L * 1024 * 1024))

        assertTrue(p.isOffsetAvailable(0L, false, -1L, 0L, 0L, 0L))
        assertFalse(p.isOffsetAvailable(-1L, true, -1L, 0L, 0L, 0L))
        assertTrue(p.isOffsetAvailable(999_999L, true, -1L, 0L, 0L, 0L))
        assertFalse(p.isOffsetBuffered(100L, 0L, 50L))
        assertTrue(p.isOffsetBuffered(50L, 0L, 50L))

        val chunk = SequentialStreamPolicy.CHUNK_SIZE
        assertNull(p.evictableChunkRange(-1L, -1L, chunk * 2, chunk * 2, chunk, 0L))
        assertEquals(
            1L..4L,
            p.evictableChunkRange(-1L, -1L, chunk * 6, chunk * 6, chunk, 0L)
        )
        assertEquals("chunk_00007.bin", p.chunkFileName(7L))
        assertTrue(p.isOrphanedSessionDir("seq_stream_old", "seq_stream_live"))
        assertFalse(p.isOrphanedSessionDir("seq_stream_live", "seq_stream_live"))

        assertEquals(
            PlayerContainer.MKV,
            p.detectContainer(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()), 4)
        )
        assertEquals(
            PlayerContainer.MP4,
            p.detectContainer(byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()), 8)
        )
        assertEquals(
            PlayerContainer.HLS,
            p.detectContainer("#EXTM3U\n#EXT-X-VERSION:3".encodeToByteArray(), 16)
        )
        assertEquals(PlayerContainer.AUTO, p.detectContainer(byteArrayOf(1, 2, 3, 4), 4))

        assertEquals(12345L, p.contentRangeTotal("bytes 0-99/12345"))
        assertNull(p.contentRangeTotal("bytes 0-99/*"))
        assertNull(p.contentRangeTotal(null))
        assertTrue(p.acceptsRanges(206, null))
        assertTrue(p.acceptsRanges(200, "bytes"))
        assertTrue(p.isTransientErrorMessage("Connection reset by peer"))
        assertFalse(p.isTransientErrorMessage("HTTP 404"))
        assertEquals("bytes=100-199", p.rangeHeader(100L, 100L))
        assertEquals("bytes=100-", p.rangeHeader(100L, SEQUENTIAL_LENGTH_UNSET))
        assertEquals(900L, p.bytesRemaining(SEQUENTIAL_LENGTH_UNSET, 1000L, 100L))
        assertEquals(SEQUENTIAL_LENGTH_UNSET, p.bytesRemaining(SEQUENTIAL_LENGTH_UNSET, -1L, 100L))
        assertTrue(p.rangeProbeAccepted(206, 500L))
        assertFalse(p.rangeProbeAccepted(200, 500L))
        assertTrue(p.rangeProbeRefused(416))
        assertFalse(p.rangeProbeRefused(404))
    }
}
