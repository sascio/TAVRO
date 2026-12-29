package com.tavro.core.network

import com.tavro.core.registry.PluginRegistry
import com.tavro.core.repository.ProviderRepository
import com.tavro.core.streams.AudioLanguageDiscovery
import com.tavro.core.util.TmdbBridge
import com.tavro.core.util.TmdbMediaExtrasClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.Collections

/**
 * Wave 4 clients on a fake [TavroHttp]: TmdbBridge, ProviderRepository's
 * mediator GET, AudioLanguageDiscovery and TmdbMediaExtrasClient.
 * Pins per client: request shape (method/url/headers/per-request cap),
 * failure handling without credential leakage, and cancellation
 * propagation (the seam is cancellable where OkHttp `execute()` was
 * not; folding cancellation into a null/empty fallback would break
 * structured concurrency, so every migrated client rethrows it).
 *
 * Real transport (Ktor over the preconfigured DohDns/plain OkHttp
 * clients) is a separate CI/device claim, not asserted here.
 */
class Wave4ClientsTest {

    private class FakeHttp(
        private val handler: suspend (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests: MutableList<TavroHttpRequest> =
            Collections.synchronizedList(mutableListOf())

        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            return handler(request)
        }
    }

    private fun response(status: Int, body: String) = TavroHttpResponse(
        statusCode = status,
        headers = emptyMap(),
        body = body.encodeToByteArray(),
        finalUrl = null,
    )

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
    }

    // -- TmdbBridge --

    @Test
    fun tmdbBridgeRequestShapeCarriesUserAgentAndNoCap() = runBlocking {
        val http = FakeHttp { response(200, """{"imdb_id":"tt0137523"}""") }
        val imdbId = TmdbBridge.resolveImdbId(
            client = http,
            tmdbId = "550",
            isTv = false,
            apiKey = "test-key",
        )
        assertEquals("tt0137523", imdbId)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertTrue(request.url.contains("/movie/550/external_ids"))
        assertTrue(request.url.contains("api_key=test-key"))
        assertEquals(TmdbBridge.DEFAULT_USER_AGENT, request.headers["User-Agent"])
        assertNull(request.requestTimeoutMs)
        assertNull(request.body)
    }

    @Test
    fun tmdbBridgeAniZipProbeKeepsIts2500msCap() = runBlocking {
        val http = FakeHttp {
            response(200, """{"mappings":{"mal_id":987654,"themoviedb_id":"603"}}""")
        }
        val data = TmdbBridge.fetchAniZipMappings(client = http, malId = 987654)
        assertEquals("603", data?.tmdbId)
        val request = http.requests.single()
        assertTrue(request.url.startsWith("https://api.ani.zip/mappings?mal_id=987654"))
        // The old derived-client callTimeout(2500), now per-request.
        assertEquals(2_500L, request.requestTimeoutMs)
    }

    @Test
    fun tmdbBridgeStaticCatalogKeepsIts9000msCapAndBacksOffOnFailure() = runBlocking {
        TmdbBridge.configureStaticCatalog("https://static.example.test/catalog/")
        val http = FakeHttp { request ->
            if (request.url.contains("topten.json")) {
                response(404, "nope")
            } else {
                response(200, """{"results":[]}""")
            }
        }
        val items = TmdbBridge.fetchAnimeTopTen(client = http, apiKey = "")
        assertTrue(items.isEmpty())
        val staticRequest = http.requests.first()
        assertEquals("https://static.example.test/catalog/topten.json", staticRequest.url)
        assertEquals(9_000L, staticRequest.requestTimeoutMs)
        assertTrue(TmdbBridge.isStaticCatalogBackedOff())
        // Fell back to the live discover call, uncapped.
        val liveRequest = http.requests.last()
        assertTrue(liveRequest.url.contains("/discover/tv"))
        assertNull(liveRequest.requestTimeoutMs)
    }

    @Test
    fun tmdbBridgeTransportFailureIsSwallowedWithoutLeakingKey() = runBlocking {
        val http = FakeHttp {
            throw TavroHttpException("HTTP GET to api.themoviedb.org failed: IOException")
        }
        // Old behaviour: failure folds to null. The sanitized exception
        // (host only) is what the seam hands up; nothing here can log
        // the api_key query string.
        val imdbId = TmdbBridge.resolveImdbId(
            client = http,
            tmdbId = "551",
            isTv = false,
            apiKey = "test-key",
        )
        assertNull(imdbId)
    }

    @Test
    fun tmdbBridgeCancellationPropagates() = runBlocking {
        val http = FakeHttp {
            delay(10_000)
            response(200, """{"imdb_id":"tt0000001"}""")
        }
        val job = async {
            TmdbBridge.resolveImdbId(client = http, tmdbId = "552", isTv = false, apiKey = "")
        }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into null")
        } catch (_: CancellationException) {
            // expected
        }
    }

    // -- ProviderRepository mediator GET (the old enqueue site) --

    @Test
    fun providerMediatorRequestShapeAndSuccess() = runBlocking {
        val http = FakeHttp { response(200, """{"metas":[]}""") }
        val repo = ProviderRepository(PluginRegistry()).apply {
            metadataClientFactory = { http }
        }
        val result = repo.addonHttpGet("https://addon.example.test/catalog.json")
        assertEquals(200, result.statusCode)
        assertEquals("""{"metas":[]}""", result.body)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals(TmdbBridge.DEFAULT_USER_AGENT, request.headers["User-Agent"])
        assertNull(request.requestTimeoutMs)
    }

    @Test
    fun providerMediatorFailureIsZeroResultWithoutLeak() = runBlocking {
        val http = FakeHttp {
            throw TavroHttpException("HTTP GET to addon.example.test failed: IOException")
        }
        val repo = ProviderRepository(PluginRegistry()).apply {
            metadataClientFactory = { http }
        }
        val result = repo.addonHttpGet("https://addon.example.test/x?token=SECRET-VALUE")
        assertEquals(0, result.statusCode)
        assertEquals("", result.body)
        assertTrue(!result.body.contains("SECRET-VALUE"))
    }

    @Test
    fun providerMediatorCancellationPropagates() = runBlocking {
        val http = FakeHttp {
            delay(10_000)
            response(200, "{}")
        }
        val repo = ProviderRepository(PluginRegistry()).apply {
            metadataClientFactory = { http }
        }
        val job = async { repo.addonHttpGet("https://addon.example.test/slow") }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into a 0 result")
        } catch (_: CancellationException) {
            // expected
        }
    }

    // -- TmdbMediaExtrasClient --

    @Test
    fun extrasRequestShapeAndTitleParse() = runBlocking {
        val http = FakeHttp { response(200, """{"title":"Wave Four Trailer"}""") }
        val title = TmdbMediaExtrasClient.fetchYoutubeTitle("w4testkey01", client = http)
        assertEquals("Wave Four Trailer", title)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertTrue(request.url.startsWith("https://www.youtube.com/oembed?url="))
        assertTrue(request.url.contains("w4testkey01"))
        assertEquals(TmdbBridge.DEFAULT_USER_AGENT, request.headers["User-Agent"])
    }

    @Test
    fun extrasFailureFoldsToNullAndCancellationPropagates() = runBlocking {
        val failing = FakeHttp {
            throw TavroHttpException("HTTP GET to www.youtube.com failed: IOException")
        }
        assertNull(TmdbMediaExtrasClient.fetchYoutubeTitle("w4testkey02", client = failing))

        val slow = FakeHttp {
            delay(10_000)
            response(200, """{"title":"late"}""")
        }
        val job = async { TmdbMediaExtrasClient.fetchYoutubeTitle("w4testkey03", client = slow) }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into null")
        } catch (_: CancellationException) {
            // expected
        }
    }

    // -- AudioLanguageDiscovery --

    @Test
    fun audioHlsProbeRequestShapeAndParse() = runBlocking {
        val original = AudioLanguageDiscovery.httpOverride
        try {
            val http = FakeHttp {
                response(
                    200,
                    "#EXTM3U\n" +
                        "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",LANGUAGE=\"hi\",NAME=\"Hindi\"\n" +
                        "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",LANGUAGE=\"en\",NAME=\"English\"\n",
                )
            }
            AudioLanguageDiscovery.httpOverride = http
            val languages = AudioLanguageDiscovery.probeHlsAudioTracks(
                "https://stream.example.test/wave4/master.m3u8",
                headers = mapOf("Referer" to "https://example.test/"),
            )
            assertEquals(listOf("HIN", "ENG"), languages)
            val request = http.requests.single()
            assertEquals("GET", request.method)
            assertEquals("https://example.test/", request.headers["Referer"])
        } finally {
            AudioLanguageDiscovery.httpOverride = original
        }
    }

    @Test
    fun audioRangeProbeRangeHeaderWinsAnd206Accepted() = runBlocking {
        val original = AudioLanguageDiscovery.httpOverride
        try {
            // Minimal MKV EBML language tag bytes for "hin".
            val bytes = byteArrayOf(0x22, 0xB5.toByte(), 0x9C.toByte(), 0x03) +
                "hin".encodeToByteArray() + ByteArray(16)
            val http = FakeHttp {
                TavroHttpResponse(
                    statusCode = 206,
                    headers = emptyMap(),
                    body = bytes,
                    finalUrl = null,
                )
            }
            AudioLanguageDiscovery.httpOverride = http
            val languages = AudioLanguageDiscovery.probeContainerAudioTracks(
                "https://stream.example.test/movie.mkv",
                headers = mapOf("Range" to "bytes=999-", "X-Test" to "1"),
            )
            assertEquals(listOf("HIN"), languages)
            val request = http.requests.single()
            // Probe Range wins over the caller's, as with the old builder.
            assertEquals("bytes=0-65535", request.headers["Range"])
            assertEquals("1", request.headers["X-Test"])
        } finally {
            AudioLanguageDiscovery.httpOverride = original
        }
    }

    @Test
    fun audioProbeFailureFoldsToEmptyAndCancellationPropagates() = runBlocking {
        val original = AudioLanguageDiscovery.httpOverride
        try {
            AudioLanguageDiscovery.httpOverride = FakeHttp {
                throw TavroHttpException("HTTP GET to stream.example.test failed: IOException")
            }
            assertTrue(
                AudioLanguageDiscovery
                    .probeHlsAudioTracks("https://stream.example.test/wave4/fail.m3u8")
                    .isEmpty(),
            )

            AudioLanguageDiscovery.httpOverride = FakeHttp {
                delay(10_000)
                response(200, "#EXTM3U")
            }
            val job = async {
                AudioLanguageDiscovery.probeHlsAudioTracks("https://stream.example.test/wave4/slow.m3u8")
            }
            delay(50)
            job.cancel()
            try {
                job.await()
                fail("cancellation must propagate, not fold into empty")
            } catch (_: CancellationException) {
                // expected
            }
        } finally {
            AudioLanguageDiscovery.httpOverride = original
        }
    }
}
