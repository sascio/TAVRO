package com.tavro.core.network

import com.tavro.core.anilist.AniListClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Collections

/**
 * Wave 7 AniList on a fake [TavroHttp]: the GraphQL client moved to the
 * seam under the metadata profile (DohDns client underneath on
 * Android), the `setSharedClient` leak is seam-typed, and the plain
 * fallback client is gone.
 *
 * Pins, per the task list: request shape (endpoint, headers, body,
 * per-attempt 10s cap), 429/Retry-After retry, rate-limit spacing,
 * single-flight coalescing, stale-on-failure (search and by-ID),
 * cancellation propagation, transport failure staying sanitized
 * (nothing surfaces to the caller), and shared-injection precedence
 * over the caller transport. Real transport (Ktor over the DohDns
 * metadata client) and device behaviour are separate CI/device
 * claims, not asserted here.
 */
class Wave7ClientsTest {

    private class FakeHttp(
        @Volatile var handler: suspend (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests: MutableList<TavroHttpRequest> =
            Collections.synchronizedList(mutableListOf())
        val requestTimesMs: MutableList<Long> =
            Collections.synchronizedList(mutableListOf())

        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            requestTimesMs += System.currentTimeMillis()
            return handler(request)
        }
    }

    private fun response(
        status: Int,
        body: String = "",
        headers: Map<String, List<String>> = emptyMap(),
    ) = TavroHttpResponse(
        statusCode = status,
        headers = headers,
        body = body.encodeToByteArray(),
        finalUrl = null,
    )

    private fun searchBody(id: Int = 20, title: String = "Naruto") =
        """{"data":{"Page":{"media":[{"id":$id,"idMal":11,"title":{"romaji":"$title","english":"$title"}}]}}}"""

    private fun byIdBody(id: Int = 20, title: String = "Naruto") =
        """{"data":{"Media":{"id":$id,"idMal":11,"title":{"romaji":"$title","english":"$title"}}}}"""

    private var tempDir: File? = null

    @Before
    fun setUp() {
        AniListClient.resetForTest()
    }

    @After
    fun tearDown() {
        AniListClient.resetForTest()
        tempDir?.deleteRecursively()
        tempDir = null
    }

    // -- request shape + caller transport without injection --

    @Test
    fun searchRequestShapeAndPerAttemptCap() = runBlocking {
        val http = FakeHttp { response(200, searchBody()) }
        val media = AniListClient.search(http, "  Naruto  ", limit = 8)
        assertEquals(listOf(20), media.map { it.id })
        assertEquals(1, http.requests.size)
        val request = http.requests.single()
        assertEquals("POST", request.method)
        assertEquals(AniListClient.ENDPOINT, request.url)
        assertEquals("application/json", request.headers["Content-Type"])
        assertEquals("application/json", request.headers["Accept"])
        assertEquals(AniListClient.USER_AGENT, request.headers["User-Agent"])
        assertEquals("application/json; charset=utf-8", request.contentType)
        // Per-attempt cap: the old withTimeoutOrNull(10s) around
        // execute(), now the seam's per-request cap.
        assertEquals(10_000L, request.requestTimeoutMs)
        val body = request.body!!.decodeToString()
        assertTrue(body.contains("TavroSearch"))
        assertTrue(body.contains("\"search\":\"Naruto\""))
        assertTrue(body.contains("\"perPage\":8"))
    }

    @Test
    fun sharedInjectionWinsOverCallerTransport() = runBlocking {
        // TavroApp injects the shared metadata transport at startup;
        // that precedence is the pre-Wave-7 shape and stays.
        val caller = FakeHttp { response(500) }
        val shared = FakeHttp { response(200, searchBody()) }
        AniListClient.setSharedClient(shared)
        val media = AniListClient.search(caller, "Naruto")
        assertEquals(listOf(20), media.map { it.id })
        assertEquals(1, shared.requests.size)
        assertEquals(0, caller.requests.size)
    }

    // -- 429 / retry policy --

    @Test
    fun http429HonorsRetryAfterThenSucceeds() = runBlocking {
        var calls = 0
        val http = FakeHttp {
            calls++
            if (calls == 1) {
                response(429, headers = mapOf("Retry-After" to listOf("1")))
            } else {
                response(200, searchBody())
            }
        }
        val started = System.currentTimeMillis()
        val media = AniListClient.search(http, "Naruto")
        val elapsed = System.currentTimeMillis() - started
        assertEquals(listOf(20), media.map { it.id })
        assertEquals(2, http.requests.size)
        assertTrue("Retry-After 1s must be honored, elapsed=${elapsed}ms", elapsed >= 900)
    }

    @Test
    fun http4xxIsNotRetried() = runBlocking {
        val http = FakeHttp { response(400, """{"errors":[{"message":"bad query"}]}""") }
        val media = AniListClient.search(http, "Naruto")
        assertTrue(media.isEmpty())
        assertEquals(1, http.requests.size)
    }

    @Test
    fun transportFailureRetriesBoundedAndNothingSurfaces() = runBlocking {
        // Even a transport exception carrying sensitive text must not
        // reach the caller: AniList returns empty after bounded
        // retries (the seam's own exception is host-only sanitized).
        val http = FakeHttp { throw RuntimeException("secret-token-value") }
        val media = AniListClient.search(http, "Naruto")
        assertTrue(media.isEmpty())
        assertEquals(AniListClient.MAX_ATTEMPTS, http.requests.size)
    }

    // -- rate limit + single-flight --

    @Test
    fun requestsAreSpacedByRateLimit() = runBlocking {
        val http = FakeHttp { response(200, searchBody()) }
        AniListClient.search(http, "Naruto")
        AniListClient.search(http, "Bleach")
        assertEquals(2, http.requestTimesMs.size)
        val gap = http.requestTimesMs[1] - http.requestTimesMs[0]
        assertTrue(
            "spacing ${gap}ms below rate-limit floor",
            gap >= AniListClient.MIN_REQUEST_INTERVAL_MS - 100,
        )
    }

    @Test
    fun concurrentIdenticalSearchesCoalesce() = runBlocking {
        val http = FakeHttp {
            delay(400)
            response(200, searchBody())
        }
        val first = async { AniListClient.search(http, "Naruto") }
        val second = async { AniListClient.search(http, "naruto") }
        assertEquals(listOf(20), first.await().map { it.id })
        assertEquals(listOf(20), second.await().map { it.id })
        assertEquals(1, http.requests.size)
    }

    // -- stale-on-failure --

    private fun ageDiskCache(dir: File) {
        val cacheDir = File(dir, "anilist_cache")
        val files = cacheDir.listFiles()?.toList().orEmpty()
        assertTrue("disk cache file expected", files.isNotEmpty())
        files.forEach { file ->
            file.writeText(
                file.readText().replace(Regex("\"savedAtMs\":\\d+"), "\"savedAtMs\":1"),
            )
        }
        AniListClient.clearMemoryCache()
    }

    @Test
    fun searchServesStaleDiskCopyOnFailure() = runBlocking {
        val dir = Files.createTempDirectory("anilist-wave7").toFile()
        tempDir = dir
        AniListClient.initDiskCache(dir)
        val http = FakeHttp { response(200, searchBody()) }
        assertEquals(listOf(20), AniListClient.search(http, "Naruto").map { it.id })
        ageDiskCache(dir)
        http.handler = { response(500) }
        // Stale copy (any age) is served instead of empty.
        assertEquals(listOf(20), AniListClient.search(http, "Naruto").map { it.id })
    }

    @Test
    fun getByIdsServesStaleDiskCopyOnFailure() = runBlocking {
        val dir = Files.createTempDirectory("anilist-wave7").toFile()
        tempDir = dir
        AniListClient.initDiskCache(dir)
        val http = FakeHttp { response(200, byIdBody()) }
        assertEquals(20, AniListClient.getByIds(http, anilistId = 20)?.id)
        ageDiskCache(dir)
        http.handler = { response(500) }
        assertEquals(20, AniListClient.getByIds(http, anilistId = 20)?.id)
    }

    // -- cancellation --

    @Test
    fun cancellationPropagatesAndDoesNotRetry() = runBlocking {
        val http = FakeHttp {
            delay(5_000)
            response(200, searchBody())
        }
        val job = async { AniListClient.search(http, "Naruto") }
        delay(250)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate")
        } catch (_: CancellationException) {
            // expected
        }
        assertEquals(1, http.requests.size)
    }
}
