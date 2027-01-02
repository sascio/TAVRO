package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** EA round31: app session/manager decision branches, pinned verbatim. */
class SequentialSessionPolicyTest {

    @Test
    fun downloadTargetPrefersPin() {
        assertEquals("https://cdn/x", SequentialSessionPolicy.downloadTargetUrl("https://gw/x", "https://cdn/x"))
        assertEquals("https://gw/x", SequentialSessionPolicy.downloadTargetUrl("https://gw/x", null))
    }

    @Test
    fun userAgentOnlyWhenAbsentCaseInsensitive() {
        assertTrue(SequentialSessionPolicy.needsUserAgent(emptyMap()))
        assertFalse(SequentialSessionPolicy.needsUserAgent(mapOf("user-agent" to "x")))
        assertTrue(SequentialSessionPolicy.needsUserAgent(mapOf("Range" to "bytes=0-")))
    }

    @Test
    fun rangeHeaderResumeFreshAndCallerKept() {
        assertEquals("bytes=100-", SequentialSessionPolicy.downloadRangeHeader(100L, mapOf("Range" to "bytes=5-")))
        assertEquals("bytes=0-", SequentialSessionPolicy.downloadRangeHeader(0L, emptyMap()))
        assertNull(SequentialSessionPolicy.downloadRangeHeader(0L, mapOf("range" to "bytes=5-")))
    }

    @Test
    fun responseErrorResumeDemands206FreshAcceptsSuccess() {
        assertNull(SequentialSessionPolicy.downloadResponseError(100L, 206, true, "Partial"))
        assertEquals(
            "Sequential stream resume failed: expected 206 Partial Content, got 200",
            SequentialSessionPolicy.downloadResponseError(100L, 200, true, "OK")
        )
        assertNull(SequentialSessionPolicy.downloadResponseError(0L, 200, true, "OK"))
        assertNull(SequentialSessionPolicy.downloadResponseError(0L, 206, false, "Partial"))
        assertEquals(
            "Sequential stream HTTP 404: Not Found",
            SequentialSessionPolicy.downloadResponseError(0L, 404, false, "Not Found")
        )
    }

    @Test
    fun totalLengthInitialAndResume() {
        assertEquals(500L, SequentialSessionPolicy.initialTotalContentLength(500L, "bytes 0-0/900"))
        assertEquals(900L, SequentialSessionPolicy.initialTotalContentLength(-1L, "bytes 0-0/900"))
        assertEquals(-1L, SequentialSessionPolicy.initialTotalContentLength(-1L, null))
        assertEquals(900L, SequentialSessionPolicy.resumedTotalContentLength(-1L, "bytes 0-0/900"))
        assertEquals(700L, SequentialSessionPolicy.resumedTotalContentLength(700L, "bytes 0-0/900"))
        assertEquals(-1L, SequentialSessionPolicy.resumedTotalContentLength(-1L, "bytes 0-0/*"))
    }

    @Test
    fun backpressurePausesOnlyWithoutPendingSeek() {
        assertTrue(SequentialSessionPolicy.shouldPauseDownload(false, -1L, -1L, 1000L, 0L, 500L))
        assertFalse(SequentialSessionPolicy.shouldPauseDownload(false, 42L, -1L, 1000L, 0L, 500L))
        assertFalse(SequentialSessionPolicy.shouldPauseDownload(false, -1L, 42L, 1000L, 0L, 500L))
        assertFalse(SequentialSessionPolicy.shouldPauseDownload(true, -1L, -1L, 1000L, 0L, 500L))
        assertFalse(SequentialSessionPolicy.shouldPauseDownload(false, -1L, -1L, 500L, 0L, 500L))
    }

    @Test
    fun retryNeedsBytesTransientAndBudget() {
        assertTrue(SequentialSessionPolicy.shouldRetryDownload(10L, 0, true))
        assertFalse(SequentialSessionPolicy.shouldRetryDownload(0L, 0, true))
        assertFalse(SequentialSessionPolicy.shouldRetryDownload(10L, 3, true))
        assertFalse(SequentialSessionPolicy.shouldRetryDownload(10L, 0, false))
        assertEquals(500L, SequentialSessionPolicy.retryDelayMs(1))
        assertEquals(1500L, SequentialSessionPolicy.retryDelayMs(3))
    }

    @Test
    fun chunkWritesSplitAcrossBoundary() {
        val chunk = SequentialStreamPolicy.CHUNK_SIZE
        assertEquals(
            listOf(SequentialChunkWrite(0L, 10L, 0, 5)),
            SequentialSessionPolicy.chunkWrites(10L, 5)
        )
        assertEquals(
            listOf(
                SequentialChunkWrite(0L, chunk - 4L, 0, 4),
                SequentialChunkWrite(1L, 0L, 4, 6)
            ),
            SequentialSessionPolicy.chunkWrites(chunk - 4L, 10)
        )
        assertTrue(SequentialSessionPolicy.chunkWrites(0L, 0).isEmpty())
    }

    @Test
    fun awaitWaitsForHeadersFirst() {
        assertEquals(
            SequentialAwaitDecision.WaitForHeaders,
            SequentialSessionPolicy.awaitDecision(0L, -1L, 0L, false, -1L, -1L, null)
        )
        // EOF with zero bytes: byte branch wins over EOF (app order).
        assertEquals(
            SequentialAwaitDecision.ByteOffset(0L),
            SequentialSessionPolicy.awaitDecision(0L, -1L, 0L, true, -1L, -1L, null)
        )
    }

    @Test
    fun awaitClusterFloorBeatsByteAndEof() {
        assertEquals(
            SequentialAwaitDecision.ClusterFloor(1234L),
            SequentialSessionPolicy.awaitDecision(9999L, 5000L, 2000L, true, 2000L, 6000L, 1234L)
        )
        // Indexed time not yet covering target: fast-forward toward request.
        assertEquals(
            SequentialAwaitDecision.FastForward(9999L),
            SequentialSessionPolicy.awaitDecision(9999L, 5000L, 2000L, false, -1L, 4000L, 1234L)
        )
    }

    @Test
    fun awaitByteOffsetAndEofResolution() {
        assertEquals(
            SequentialAwaitDecision.ByteOffset(100L),
            SequentialSessionPolicy.awaitDecision(100L, -1L, 200L, false, -1L, -1L, null)
        )
        // Past total length resolves to the request; plain EOF to HWM.
        assertEquals(
            SequentialAwaitDecision.EndOfStream(500L),
            SequentialSessionPolicy.awaitDecision(500L, -1L, 200L, false, 300L, -1L, null)
        )
        assertEquals(
            SequentialAwaitDecision.EndOfStream(200L),
            SequentialSessionPolicy.awaitDecision(500L, 9000L, 200L, true, -1L, -1L, null)
        )
        // Fast-forward target never behind HWM.
        assertEquals(
            SequentialAwaitDecision.FastForward(200L),
            SequentialSessionPolicy.awaitDecision(100L, 9000L, 200L, false, -1L, -1L, null)
        )
    }

    @Test
    fun readEofAndLengthClamps() {
        assertTrue(SequentialSessionPolicy.readIsEof(true, -1L, 10L))
        assertTrue(SequentialSessionPolicy.readIsEof(false, 10L, 10L))
        assertFalse(SequentialSessionPolicy.readIsEof(false, 100L, 10L))
        assertEquals(50, SequentialSessionPolicy.readLength(100, 60L, 10L))
        val chunk = SequentialStreamPolicy.CHUNK_SIZE
        assertEquals(4, SequentialSessionPolicy.readLength(100, chunk + 100L, chunk - 4L))
    }

    @Test
    fun managerReuseAndMatchRules() {
        assertTrue(SequentialSessionPolicy.shouldReuseSession("u", false, "u"))
        assertFalse(SequentialSessionPolicy.shouldReuseSession("u", true, "u"))
        assertFalse(SequentialSessionPolicy.shouldReuseSession("u", false, "v"))
        assertFalse(SequentialSessionPolicy.shouldReuseSession(null, false, "u"))
        assertTrue(SequentialSessionPolicy.sessionMatches("u", "r", false, "r"))
        assertTrue(SequentialSessionPolicy.sessionMatches("u", "r", false, "u"))
        assertFalse(SequentialSessionPolicy.sessionMatches("u", "r", true, "u"))
        assertFalse(SequentialSessionPolicy.sessionMatches(null, null, false, "u"))
    }

    @Test
    fun preResolveShortCircuitAndFinalUrl() {
        assertEquals("p", SequentialSessionPolicy.preResolveShortCircuit("https://x", "p"))
        assertEquals(
            "http://127.0.0.1:9/x",
            SequentialSessionPolicy.preResolveShortCircuit("http://127.0.0.1:9/x", null)
        )
        assertNull(SequentialSessionPolicy.preResolveShortCircuit("https://x", null))
        assertEquals("https://cdn", SequentialSessionPolicy.preResolveFinalUrl("https://cdn", "https://gw", "https://gw"))
        assertEquals("https://cdn", SequentialSessionPolicy.preResolveFinalUrl(null, "https://cdn", "https://gw"))
        assertNull(SequentialSessionPolicy.preResolveFinalUrl(null, "https://gw", "https://gw"))
        assertNull(SequentialSessionPolicy.preResolveFinalUrl("", "https://gw", "https://gw"))
    }
}
