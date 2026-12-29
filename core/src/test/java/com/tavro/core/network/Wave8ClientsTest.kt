package com.tavro.core.network

import com.tavro.core.trailer.TrailerExtractionPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.Collections

/**
 * Wave 8 TrailerExtractionPlatform on a fake [TavroHttp]: extraction
 * (watch page / player API / HLS manifest) and the googlevideo host
 * probe moved to the seam under the trailer / trailerProbe profiles,
 * same IPv4-first clients underneath on Android.
 *
 * Pins: profile timeouts (20s extraction, 2s probe + cap, redirects
 * on), performRequest shape (method mapping, Accept-Encoding strip,
 * default User-Agent, Content-Type as seam contentType, per-request
 * cap = timeoutMillis), non-2xx as data, transport failure surfacing
 * only sanitized (no URL/token), cancellation propagation in both
 * paths (the old probe swallowed it), probe request shape (Range
 * bytes=0-0, body discarded unread), host-candidate building from
 * `mn` (rr/sn swap, percent-decoded mn, single-candidate fallbacks),
 * and the probe race (first reachable wins, all-fail and tier
 * timeout return null, non-googlevideo passes through unprobed).
 * Real transport (Ktor over the IPv4-first client), Darwin/Innertube
 * TLS and device behaviour are separate CI/device claims.
 */
class Wave8ClientsTest {

    private class FakeHttp(
        @Volatile var handler: suspend (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests: MutableList<TavroHttpRequest> =
            Collections.synchronizedList(mutableListOf())

        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            return handler(request)
        }
    }

    private fun response(
        status: Int,
        body: String = "",
        finalUrl: String? = null,
        statusText: String = "",
    ) = TavroHttpResponse(
        statusCode = status,
        headers = emptyMap(),
        body = body.encodeToByteArray(),
        finalUrl = finalUrl,
        statusText = statusText,
    )

    @Before
    fun setUp() {
        TrailerExtractionPlatform.resetForTest()
    }

    @After
    fun tearDown() {
        TrailerExtractionPlatform.resetForTest()
    }

    // -- profiles --

    @Test
    fun trailerProfilesPinOldClientTimeouts() {
        // Extraction client: call/connect/read/write all 20s,
        // redirects on; the per-request cap rides on the request.
        assertEquals(20_000L, TavroHttpProfiles.trailer.connectTimeoutMs)
        assertEquals(20_000L, TavroHttpProfiles.trailer.socketTimeoutMs)
        assertNull(TavroHttpProfiles.trailer.requestTimeoutMs)
        assertTrue(TavroHttpProfiles.trailer.followRedirects)
        // Probe client: call/connect/read all 2s, redirects on.
        assertEquals(2_000L, TavroHttpProfiles.trailerProbe.connectTimeoutMs)
        assertEquals(2_000L, TavroHttpProfiles.trailerProbe.socketTimeoutMs)
        assertEquals(2_000L, TavroHttpProfiles.trailerProbe.requestTimeoutMs)
        assertTrue(TavroHttpProfiles.trailerProbe.followRedirects)
    }

    // -- performRequest shape --

    @Test
    fun getRequestShapeHeaderRulesAndCap() = runBlocking {
        val http = FakeHttp { response(200, "watch-html", finalUrl = "https://www.youtube.com/watch?v=x") }
        TrailerExtractionPlatform.extractionTransportOverride = http
        val result = TrailerExtractionPlatform.performRequest(
            url = "https://www.youtube.com/watch?v=abcdefghijk&hl=en",
            method = "GET",
            headers = TrailerExtractionPlatform.defaultHeaders +
                mapOf("Accept-Encoding" to "gzip", "accept-encoding" to "br"),
            body = null,
            timeoutMillis = 20_000L,
        )
        assertTrue(result.ok)
        assertEquals(200, result.status)
        assertEquals("watch-html", result.body)
        assertEquals("https://www.youtube.com/watch?v=x", result.url)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertNull(request.body)
        assertNull(request.contentType)
        // Per-request cap = the old derived-client callTimeout.
        assertEquals(20_000L, request.requestTimeoutMs)
        // Accept-Encoding stripped (engine-managed), caller UA kept.
        assertTrue(request.headers.keys.none { it.equals("Accept-Encoding", true) })
        assertEquals(
            TrailerExtractionPlatform.defaultHeaders.getValue("user-agent"),
            request.headers["user-agent"],
        )
        assertEquals("en-US,en;q=0.9", request.headers["accept-language"])
    }

    @Test
    fun defaultUserAgentAddedWhenCallerOmitsIt() = runBlocking {
        val http = FakeHttp { response(200) }
        TrailerExtractionPlatform.extractionTransportOverride = http
        TrailerExtractionPlatform.performRequest(
            url = "https://example.com/manifest.m3u8",
            method = "get",
            headers = emptyMap(),
            body = null,
            timeoutMillis = 5_000L,
        )
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals(
            TrailerExtractionPlatform.defaultHeaders.getValue("user-agent"),
            request.headers["User-Agent"],
        )
        assertEquals(5_000L, request.requestTimeoutMs)
    }

    @Test
    fun postCarriesBodyAndContentTypeFromHeaderMap() = runBlocking {
        val http = FakeHttp { response(200, "{}") }
        TrailerExtractionPlatform.extractionTransportOverride = http
        TrailerExtractionPlatform.performRequest(
            url = "https://www.youtube.com/youtubei/v1/player?key=placeholder",
            method = "POST",
            headers = mapOf(
                "content-type" to "application/json",
                "Content-Length" to "999",
                "user-agent" to "client-ua",
            ),
            body = """{"videoId":"abcdefghijk"}""",
            timeoutMillis = 20_000L,
        )
        val request = http.requests.single()
        assertEquals("POST", request.method)
        assertEquals("""{"videoId":"abcdefghijk"}""", request.body!!.decodeToString())
        // Content-Type rides as the seam contentType, not a raw
        // header; Content-Length is transport-owned and dropped.
        assertEquals("application/json", request.contentType)
        assertTrue(request.headers.keys.none { it.equals("Content-Type", true) })
        assertTrue(request.headers.keys.none { it.equals("Content-Length", true) })
        assertEquals("client-ua", request.headers["user-agent"])
    }

    @Test
    fun methodMappingMatchesOldBuilder() = runBlocking {
        val http = FakeHttp { response(200) }
        TrailerExtractionPlatform.extractionTransportOverride = http
        // PUT with null body sends an empty body, as before.
        TrailerExtractionPlatform.performRequest("https://example.com/a", "PUT", emptyMap(), null, 1_000L)
        // DELETE sends no body even when one is passed.
        TrailerExtractionPlatform.performRequest("https://example.com/a", "DELETE", emptyMap(), "x", 1_000L)
        // Unknown method became a GET before and still does.
        TrailerExtractionPlatform.performRequest("https://example.com/a", "HEAD", emptyMap(), "x", 1_000L)
        assertEquals(listOf("PUT", "DELETE", "GET"), http.requests.map { it.method })
        assertEquals("", http.requests[0].body!!.decodeToString())
        assertNull(http.requests[1].body)
        assertNull(http.requests[2].body)
    }

    @Test
    fun non2xxIsDataNotException() = runBlocking {
        val http = FakeHttp { response(403, "forbidden-body", statusText = "Forbidden") }
        TrailerExtractionPlatform.extractionTransportOverride = http
        val result = TrailerExtractionPlatform.performRequest(
            "https://www.youtube.com/watch?v=abcdefghijk", "GET", emptyMap(), null, 20_000L,
        )
        assertFalse(result.ok)
        assertEquals(403, result.status)
        assertEquals("Forbidden", result.statusText)
        assertEquals("forbidden-body", result.body)
        // No final URL from the transport: the request URL stands.
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk", result.url)
    }

    @Test
    fun transportFailureSurfacesOnlySanitized() = runBlocking {
        // The seam converts transport failures to a host-only
        // exception; whatever it throws must not carry the URL or
        // its query credentials into a caller log.
        val http = FakeHttp {
            throw TavroHttpException("HTTP POST to www.youtube.com failed: IOException")
        }
        TrailerExtractionPlatform.extractionTransportOverride = http
        try {
            TrailerExtractionPlatform.performRequest(
                "https://www.youtube.com/youtubei/v1/player?key=secret-token-value",
                "POST", emptyMap(), "{}", 20_000L,
            )
            fail("transport failure must propagate")
        } catch (e: TavroHttpException) {
            assertFalse(e.message!!.contains("secret-token-value"))
            assertFalse(e.message!!.contains("youtubei"))
            assertTrue(e.message!!.contains("www.youtube.com"))
        }
    }

    @Test
    fun extractionCancellationPropagates() = runBlocking {
        val http = FakeHttp {
            delay(5_000)
            response(200)
        }
        TrailerExtractionPlatform.extractionTransportOverride = http
        val job = async {
            TrailerExtractionPlatform.performRequest(
                "https://www.youtube.com/watch?v=abcdefghijk", "GET", emptyMap(), null, 20_000L,
            )
        }
        delay(250)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate")
        } catch (_: CancellationException) {
            // expected
        }
    }

    // -- host candidates --

    private val googleVideoUrl =
        "https://rr2---sn-aaa-bbb.googlevideo.com/videoplayback?expire=1&mn=sn-aaa-bbb,sn-ccc-ddd&sig=placeholder"

    @Test
    fun hostCandidatesSwapRrAndSnPerServer() {
        val candidates = TrailerExtractionPlatform.buildHostCandidates(googleVideoUrl)
        assertEquals(
            listOf(
                googleVideoUrl,
                "https://rr1---sn-aaa-bbb.googlevideo.com/videoplayback?expire=1&mn=sn-aaa-bbb,sn-ccc-ddd&sig=placeholder",
                "https://rr2---sn-ccc-ddd.googlevideo.com/videoplayback?expire=1&mn=sn-aaa-bbb,sn-ccc-ddd&sig=placeholder",
            ),
            candidates,
        )
    }

    @Test
    fun hostCandidatesPercentDecodedMn() {
        val url = "https://rr1---sn-aaa-bbb.googlevideo.com/videoplayback" +
            "?mn=sn-aaa-bbb%2Csn-ccc-ddd&sig=placeholder"
        val candidates = TrailerExtractionPlatform.buildHostCandidates(url)
        // Original + rr2/sn-ccc swap; the rr1/sn-aaa entry equals
        // the original host and is skipped, as before.
        assertEquals(2, candidates.size)
        assertTrue(candidates[1].startsWith("https://rr2---sn-ccc-ddd.googlevideo.com/"))
    }

    @Test
    fun hostCandidatesSingleCandidateFallbacks() {
        // No mn, one server, and no host: the URL alone, as before.
        val noMn = "https://rr1---sn-aaa-bbb.googlevideo.com/videoplayback?sig=placeholder"
        assertEquals(listOf(noMn), TrailerExtractionPlatform.buildHostCandidates(noMn))
        val oneServer = "$noMn&mn=sn-aaa-bbb"
        assertEquals(listOf(oneServer), TrailerExtractionPlatform.buildHostCandidates(oneServer))
        assertEquals(
            listOf("not-a-url"),
            TrailerExtractionPlatform.buildHostCandidates("not-a-url"),
        )
    }

    // -- probe race --

    @Test
    fun nonGoogleVideoPassesThroughUnprobed() = runBlocking {
        val probe = FakeHttp { response(200) }
        TrailerExtractionPlatform.probeTransportOverride = probe
        val url = "https://example.com/video.mp4"
        assertEquals(url, TrailerExtractionPlatform.resolvePlayableUrl(url))
        assertEquals(0, probe.requests.size)
    }

    @Test
    fun singleCandidateProbedWithRangeAndDiscardedBody() = runBlocking {
        val url = "https://rr1---sn-aaa-bbb.googlevideo.com/videoplayback?sig=placeholder"
        val probe = FakeHttp { response(206) }
        TrailerExtractionPlatform.probeTransportOverride = probe
        assertEquals(url, TrailerExtractionPlatform.resolvePlayableUrl(url))
        val request = probe.requests.single()
        assertEquals("GET", request.method)
        assertEquals("bytes=0-0", request.headers["Range"])
        assertEquals(
            TrailerExtractionPlatform.defaultHeaders.getValue("user-agent"),
            request.headers["user-agent"],
        )
        // Status alone decides; the body is discarded unread.
        assertTrue(request.discardBodyIf!!.invoke(206, emptyMap()))
        // Unreachable single candidate resolves to null.
        probe.handler = { response(403) }
        assertNull(TrailerExtractionPlatform.resolvePlayableUrl(url))
        // Transport failure is unreachable, not an exception.
        probe.handler = { throw TavroHttpException("HTTP GET to host failed: IOException") }
        assertNull(TrailerExtractionPlatform.resolvePlayableUrl(url))
    }

    @Test
    fun probeRaceFirstReachableWins() = runBlocking {
        val probe = FakeHttp { request ->
            when {
                request.url.contains("rr1---") -> {
                    delay(1_500)
                    response(200)
                }
                request.url.contains("---sn-ccc-ddd.googlevideo.com") -> response(200)
                else -> response(403)
            }
        }
        TrailerExtractionPlatform.probeTransportOverride = probe
        val started = System.currentTimeMillis()
        val winner = TrailerExtractionPlatform.resolvePlayableUrl(googleVideoUrl)
        val elapsed = System.currentTimeMillis() - started
        // The fast reachable host wins; the slow one is not awaited.
        assertTrue("winner=$winner", winner!!.contains("rr2---sn-ccc-ddd"))
        assertTrue("race waited for slow probe: ${elapsed}ms", elapsed < 1_000)
    }

    @Test
    fun probeRaceAllFailReturnsNull() = runBlocking {
        val probe = FakeHttp { response(403) }
        TrailerExtractionPlatform.probeTransportOverride = probe
        assertNull(TrailerExtractionPlatform.resolvePlayableUrl(googleVideoUrl))
        assertEquals(3, probe.requests.size)
    }

    @Test
    fun probeRaceTierTimeoutReturnsNull() = runBlocking {
        val probe = FakeHttp {
            delay(10_000)
            response(200)
        }
        TrailerExtractionPlatform.probeTransportOverride = probe
        val started = System.currentTimeMillis()
        assertNull(TrailerExtractionPlatform.resolvePlayableUrl(googleVideoUrl))
        val elapsed = System.currentTimeMillis() - started
        // 3s tier cap, not the probes' own duration.
        assertTrue("tier cap missed: ${elapsed}ms", elapsed in 2_500..6_000)
    }

    @Test
    fun probeCancellationPropagatesNotUnreachable() = runBlocking {
        // The old probe runCatching turned cancellation into
        // "unreachable" (null); a cancelled race must stay cancelled.
        val probe = FakeHttp {
            delay(5_000)
            response(200)
        }
        TrailerExtractionPlatform.probeTransportOverride = probe
        val job = async { TrailerExtractionPlatform.resolvePlayableUrl(googleVideoUrl) }
        delay(250)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate")
        } catch (_: CancellationException) {
            // expected
        }
    }
}
