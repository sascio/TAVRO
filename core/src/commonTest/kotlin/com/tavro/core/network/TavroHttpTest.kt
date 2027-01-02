package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Seam contract tests on MockEngine — these run on Android unit tests and
 * the iOS simulator, proving the common API behaves identically above
 * either engine. Real-engine behaviour (OkHttp/Darwin) is a separate
 * CI/device claim and is not asserted here.
 */
class TavroHttpTest {

    @Test
    fun getReturnsStatusHeadersAndBody() = runTest {
        val engine = MockEngine { request ->
            assertEquals("GET", request.method.value)
            assertEquals("tavro-test", request.headers["X-Tavro-Probe"])
            respond(
                content = """{"ok":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "GET",
                url = "https://example.com/probe",
                headers = mapOf("X-Tavro-Probe" to "tavro-test"),
            ),
        )
        assertEquals(200, response.statusCode)
        assertTrue(response.isSuccessful)
        assertEquals("""{"ok":true}""", response.bodyText())
        assertTrue(response.header("content-type")!!.contains("application/json"))
        assertEquals("https://example.com/probe", response.finalUrl)
    }

    @Test
    fun postSendsBodyAndContentType() = runTest {
        var seenContentType: String? = null
        val engine = MockEngine { request ->
            assertEquals("POST", request.method.value)
            seenContentType = request.body.contentType?.toString()
            respond(content = "accepted", status = HttpStatusCode.Created)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "POST",
                url = "https://example.com/submit",
                body = """{"a":1}""".encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            ),
        )
        assertEquals(201, response.statusCode)
        assertEquals("accepted", response.bodyText())
        assertTrue(seenContentType!!.contains("application/json"))
    }

    @Test
    fun nonSuccessStatusIsDataNotException() = runTest {
        val engine = MockEngine {
            respond(content = "nope", status = HttpStatusCode.Unauthorized)
        }
        val http = KtorTavroHttp(HttpClient(engine).configured(TavroHttpProfile()))
        val response = http.execute(
            TavroHttpRequest(method = "GET", url = "https://example.com/private"),
        )
        assertEquals(401, response.statusCode)
        assertEquals(false, response.isSuccessful)
        assertEquals("nope", response.bodyText())
    }

    @Test
    fun transportFailureIsSanitizedAndNeverCarriesTheUrl() = runTest {
        // Ktor timeout/IO exceptions embed the full URL; some of our URLs
        // carry a credential in the query string. The seam must convert
        // the failure so neither the message nor a cause chain leaks it.
        val engine = MockEngine { request ->
            throw IllegalStateException("Socket timeout has expired [url=${request.url}]")
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val failure = assertFailsWith<TavroHttpException> {
            http.execute(
                TavroHttpRequest(
                    method = "GET",
                    url = "https://api.example.com/v1/search?api_key=SECRET-VALUE&q=x",
                ),
            )
        }
        assertTrue(failure.message!!.contains("api.example.com"))
        assertTrue(!failure.message!!.contains("SECRET-VALUE"))
        assertTrue(!failure.message!!.contains("api_key"))
        // Cause preserved in sanitized form: class name only, no original
        // message (hence no URL/credential) anywhere in the chain. Ktor
        // may wrap the engine failure in an extra layer of the same class,
        // so assert every link is the sanitized class name rather than an
        // exact chain depth.
        val cause = assertNotNull(failure.cause)
        assertEquals("IllegalStateException", cause.message)
        var link: Throwable? = cause
        while (link != null) {
            assertTrue(link.message in setOf("IllegalStateException", "CancellationException"))
            assertTrue(!link.message!!.contains("SECRET-VALUE"))
            assertTrue(!link.message!!.contains("api_key"))
            link = link.cause
        }
    }

    @Test
    fun internalCancellationWithCauseIsFailureNotCallerCancellation() = runTest {
        // Ktor's request timeout cancels its execution context with the
        // timeout exception as cause; that can surface as a
        // CancellationException while the caller is still active. It must
        // become a (sanitized) transport failure, not silent cancellation,
        // and the nested cause class must survive sanitization.
        val engine = MockEngine { request ->
            throw CancellationException("cancelled [url=${request.url}]", IllegalStateException("timeout [url=${request.url}]"))
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val failure = assertFailsWith<TavroHttpException> {
            http.execute(
                TavroHttpRequest(
                    method = "GET",
                    url = "https://api.example.com/v1/search?api_key=SECRET-VALUE",
                ),
            )
        }
        assertTrue(failure.message!!.contains("IllegalStateException"))
        // Ktor/coroutine machinery unwraps a CancellationException to its
        // cause before it reaches the seam, so the sanitized chain starts
        // at the nested IllegalStateException (possibly with an extra
        // same-class wrapper layer) — the contract is that it becomes a
        // TavroHttpException with the cause class preserved and no leak,
        // not an exact chain shape.
        val chainMessages = mutableListOf<String?>()
        var link: Throwable? = failure.cause
        while (link != null) {
            assertTrue(!link.message!!.contains("SECRET-VALUE"))
            assertTrue(!link.message!!.contains("api_key"))
            chainMessages += link.message
            link = link.cause
        }
        assertTrue(chainMessages.isNotEmpty())
        assertTrue(chainMessages.first() in setOf("CancellationException", "IllegalStateException"))
        assertTrue("IllegalStateException" in chainMessages)
    }

    @Test
    fun callerCancellationIsNotConvertedToTransportFailure() = runTest {
        // The caller's own timeout/cancel must stay cancellation (identity
        // of structured concurrency), never a TavroHttpException.
        val engine = MockEngine {
            delay(10_000)
            respond(content = "late", status = HttpStatusCode.OK)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val result = withTimeoutOrNull(50) {
            http.execute(TavroHttpRequest(method = "GET", url = "https://example.com/slow"))
        }
        assertNull(result)
    }

    @Test
    fun wave1ProfilesMatchPreMigrationClientsAndHaveNoRequestCap() {
        // DohDns.createOkHttpClient() defaults (AniSkip/SubDl).
        assertEquals(30_000, TavroHttpProfiles.metadata.connectTimeoutMs)
        assertEquals(45_000, TavroHttpProfiles.metadata.socketTimeoutMs)
        // FeedbackHubClient's plain OkHttpClient.
        assertEquals(8_000, TavroHttpProfiles.support.connectTimeoutMs)
        assertEquals(12_000, TavroHttpProfiles.support.socketTimeoutMs)
        // The old clients had no overall request timeout; gaining one
        // silently would be a behaviour change.
        assertNull(TavroHttpProfiles.metadata.requestTimeoutMs)
        assertNull(TavroHttpProfiles.support.requestTimeoutMs)
        assertNull(TavroHttpProfile().connectTimeoutMs)
        assertNull(TavroHttpProfile().socketTimeoutMs)
        assertNull(TavroHttpProfile().requestTimeoutMs)
    }

    @Test
    fun wave4ProfilesMatchPreMigrationClients() {
        // DohDns.metadataClient shared base (TmdbBridge/ProviderRepository).
        assertEquals(15_000, TavroHttpProfiles.tmdbMetadata.connectTimeoutMs)
        assertEquals(25_000, TavroHttpProfiles.tmdbMetadata.socketTimeoutMs)
        // TmdbMediaExtrasClient's derived metadata client.
        assertEquals(8_000, TavroHttpProfiles.tmdbExtras.connectTimeoutMs)
        assertEquals(10_000, TavroHttpProfiles.tmdbExtras.socketTimeoutMs)
        // AudioLanguageDiscovery's plain probe client.
        assertEquals(5_000, TavroHttpProfiles.audioProbe.connectTimeoutMs)
        assertEquals(8_000, TavroHttpProfiles.audioProbe.socketTimeoutMs)
        // No profile-level request cap: Wave 4 caps (static 9s,
        // AniZip/Jikan 2.5s) are per-request, as the old derived-client
        // callTimeout was.
        assertNull(TavroHttpProfiles.tmdbMetadata.requestTimeoutMs)
        assertNull(TavroHttpProfiles.tmdbExtras.requestTimeoutMs)
        assertNull(TavroHttpProfiles.audioProbe.requestTimeoutMs)
    }

    @Test
    fun wave5ExtractorProfileMatchesPreMigrationClients() {
        // FilemoonExtractor / StreamTapeExtractor plain client: 10s/10s,
        // redirects followed, no request cap (none before Wave 5 either).
        assertEquals(10_000, TavroHttpProfiles.extractor.connectTimeoutMs)
        assertEquals(10_000, TavroHttpProfiles.extractor.socketTimeoutMs)
        assertNull(TavroHttpProfiles.extractor.requestTimeoutMs)
        assertEquals(true, TavroHttpProfiles.extractor.followRedirects)
    }

    @Test
    fun perRequestTimeoutCapFiresAndFailureStaysSanitized() = runTest {
        val engine = MockEngine {
            delay(10_000)
            respond(content = "late", status = HttpStatusCode.OK)
        }
        val http = KtorTavroHttp(HttpClient(engine).configured(TavroHttpProfiles.tmdbMetadata))
        val failure = assertFailsWith<TavroHttpException> {
            http.execute(
                TavroHttpRequest(
                    method = "GET",
                    url = "https://api.example.com/v1/search?api_key=SECRET-VALUE",
                    requestTimeoutMs = 50,
                ),
            )
        }
        assertTrue(failure.message!!.contains("api.example.com"))
        assertTrue(!failure.message!!.contains("SECRET-VALUE"))
        assertTrue(!failure.message!!.contains("api_key"))
        // Sanitized cause present (timeout class name), no leaked URL.
        val cause = assertNotNull(failure.cause)
        assertTrue(!cause.message!!.contains("SECRET-VALUE"))
        assertTrue(!cause.message!!.contains("api_key"))
    }

    @Test
    fun wave6PluginRawProfileMatchesPreMigrationClient() {
        // httpRequestRaw derived DohDns client: connect 15s, read 28s,
        // call cap 28s, engine redirects OFF (manual per-hop policy
        // loop in the caller, Security hook on every hop).
        assertEquals(15_000, TavroHttpProfiles.pluginRaw.connectTimeoutMs)
        assertEquals(28_000, TavroHttpProfiles.pluginRaw.socketTimeoutMs)
        assertEquals(28_000, TavroHttpProfiles.pluginRaw.requestTimeoutMs)
        assertEquals(false, TavroHttpProfiles.pluginRaw.followRedirects)
    }

    @Test
    fun wave6BodyCapTruncatesWhileReading() = runTest {
        val engine = MockEngine {
            respond(content = "0123456789abcdef", status = HttpStatusCode.OK)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "GET",
                url = "https://example.com/big",
                maxResponseBodyBytes = 10,
            ),
        )
        assertEquals("0123456789", response.bodyText())
        assertEquals("OK", response.statusText)
    }

    @Test
    fun wave6DiscardBodyPredicateSkipsBody() = runTest {
        val engine = MockEngine {
            respond(
                content = "video-bytes",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "video/mp4"),
            )
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "GET",
                url = "https://example.com/stream",
                discardBodyIf = { _, headers ->
                    headers.entries.any {
                        it.key.equals("Content-Type", ignoreCase = true) &&
                            it.value.firstOrNull()?.startsWith("video/") == true
                    }
                },
            ),
        )
        assertEquals(200, response.statusCode)
        assertEquals(0, response.body.size)
    }

    @Test
    fun wave6BodyCapAssemblesAcrossDelayedChunks() = runTest {
        // Body arrives in chunks with gaps: the capped reader must park
        // for content (awaitContent) instead of treating "nothing yet"
        // as EOF or busy-spinning, and must assemble across chunk and
        // buffer boundaries up to the cap.
        val channel = ByteChannel(autoFlush = true)
        val writer = async {
            channel.writeFully("0123".encodeToByteArray())
            delay(1_000)
            channel.writeFully("4567".encodeToByteArray())
            delay(1_000)
            channel.writeFully("89abcdef".encodeToByteArray())
            channel.flushAndClose()
        }
        val engine = MockEngine {
            respond(content = channel, status = HttpStatusCode.OK)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "GET",
                url = "https://example.com/chunked",
                maxResponseBodyBytes = 12,
            ),
        )
        assertEquals("0123456789ab", response.bodyText())
        writer.cancel()
    }

    @Test
    fun wave6BodyCapZeroReturnsEmptyWithoutReading() = runTest {
        // Exercises the cap==0 cancel(null) path (Ktor 3.0.3
        // ByteReadChannel.cancel requires an explicit cause argument).
        val engine = MockEngine {
            respond(content = "0123456789", status = HttpStatusCode.OK)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "GET",
                url = "https://example.com/big",
                maxResponseBodyBytes = 0,
            ),
        )
        assertEquals(200, response.statusCode)
        assertEquals(0, response.body.size)
    }

    @Test
    fun wave6BodyCapMidBodyFailureIsSanitizedTransportFailure() = runTest {
        // Channel fails mid-body: the capped reader must cancel the
        // half-read channel and surface a sanitized TavroHttpException
        // (class names only), never the credential-bearing URL.
        val channel = ByteChannel(autoFlush = true)
        val writer = async {
            channel.writeFully("0123".encodeToByteArray())
            channel.cancel(IllegalStateException("reset [url=https://api.example.com/?api_key=SECRET-VALUE]"))
        }
        val engine = MockEngine {
            respond(content = channel, status = HttpStatusCode.OK)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val failure = assertFailsWith<TavroHttpException> {
            http.execute(
                TavroHttpRequest(
                    method = "GET",
                    url = "https://api.example.com/v1/search?api_key=SECRET-VALUE",
                    maxResponseBodyBytes = 64,
                ),
            )
        }
        assertTrue(failure.message!!.contains("api.example.com"))
        var link: Throwable? = failure
        while (link != null) {
            assertTrue(!link.message!!.contains("SECRET-VALUE"))
            assertTrue(!link.message!!.contains("api_key"))
            link = link.cause
        }
        writer.cancel()
    }
}
