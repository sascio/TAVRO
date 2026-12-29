package com.tavro.core.network

import com.tavro.core.dsl.DeclarativePlugin
import com.tavro.core.dsl.getHtml
import com.tavro.core.dsl.getJson
import com.tavro.core.dsl.getString
import com.tavro.core.dsl.httpPost
import com.tavro.core.dsl.str
import com.tavro.core.dsl.textOrNull
import com.tavro.core.extractor.FilemoonExtractor
import com.tavro.core.extractor.StreamTapeExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Collections

/**
 * Wave 5 clients on a fake [TavroHttp]: FilemoonExtractor,
 * StreamTapeExtractor and the ScraperDsl transport extensions.
 * Pins per client: request shape (method/url/headers, caller-header
 * override), failure handling without credential leakage (embed and
 * scraper URLs can carry tokens — nothing past the host may surface),
 * and cancellation propagation (the seam is cancellable where OkHttp
 * `execute()` was not; folding cancellation into an empty result would
 * break structured concurrency).
 *
 * Real transport (Ktor over the plain preconfigured OkHttp client) is a
 * separate CI/device claim, not asserted here.
 */
class Wave5ClientsTest {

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

    private val browserUa =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    // -- FilemoonExtractor --

    @Test
    fun filemoonRequestShapeAndParse() = runBlocking {
        val html = """<script>var player = {file: "https://cdn.example.invalid/v/master.m3u8?tok=abc"};</script>"""
        val http = FakeHttp { response(200, html) }
        val sources = FilemoonExtractor(http).extract(
            embedUrl = "https://filemoon.sx/e/xyz",
            referer = "https://site.example.invalid/watch",
            headers = mapOf("X-Extra" to "1"),
        )
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals("https://filemoon.sx/e/xyz", request.url)
        assertEquals(browserUa, request.headers["User-Agent"])
        assertEquals("https://site.example.invalid/watch", request.headers["Referer"])
        assertEquals("1", request.headers["X-Extra"])
        assertEquals(null, request.body)
        assertEquals(1, sources.size)
        assertEquals("https://cdn.example.invalid/v/master.m3u8?tok=abc", sources[0].url)
        assertTrue(sources[0].isM3u8)
        assertEquals("https://filemoon.sx", sources[0].headers["Origin"])
        assertEquals("https://filemoon.sx/e/xyz", sources[0].headers["Referer"])
    }

    @Test
    fun filemoonCallerHeaderOverridesUserAgentAndReferer() = runBlocking {
        val http = FakeHttp { response(200, "<html></html>") }
        FilemoonExtractor(http).extract(
            embedUrl = "https://filemoon.sx/e/xyz",
            referer = "https://site.example.invalid/",
            headers = mapOf("User-Agent" to "CustomUA", "Referer" to "https://other.example.invalid/"),
        )
        val headers = http.requests.single().headers
        assertEquals("CustomUA", headers["User-Agent"])
        assertEquals("https://other.example.invalid/", headers["Referer"])
    }

    @Test
    fun filemoonNon2xxAndTransportFailureAreEmpty() = runBlocking {
        val notFound = FakeHttp { response(404, "nope") }
        assertTrue(FilemoonExtractor(notFound).extract("https://filemoon.sx/e/x").isEmpty())

        // Sanitized seam failure (host only): swallowed into empty, and
        // the token in the embed URL never reaches the caller.
        val failing = FakeHttp {
            throw TavroHttpException("HTTP GET to filemoon.sx failed: ConnectTimeoutException")
        }
        assertTrue(
            FilemoonExtractor(failing)
                .extract("https://filemoon.sx/e/x?token=SECRETVALUE")
                .isEmpty()
        )
    }

    @Test
    fun filemoonCancellationPropagates() = runBlocking {
        val http = FakeHttp { delay(10_000); response(200, "") }
        val job = async { FilemoonExtractor(http).extract("https://filemoon.sx/e/x") }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into an empty result")
        } catch (_: CancellationException) {
            // expected
        }
    }

    // -- StreamTapeExtractor --

    @Test
    fun streamTapeRequestShapeAndParse() = runBlocking {
        val html = """
            <script>
            document.getElementById('robotlink').innerHTML = '//streamtape.com/get_video?id=abc' + ('xx&token=tok123').substring(2);
            </script>
        """.trimIndent()
        val http = FakeHttp { response(200, html) }
        val sources = StreamTapeExtractor(http).extract(
            embedUrl = "https://streamtape.com/e/abc",
            referer = "https://site.example.invalid/watch",
        )
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals(browserUa, request.headers["User-Agent"])
        assertEquals("https://site.example.invalid/watch", request.headers["Referer"])
        assertEquals(1, sources.size)
        assertEquals("https://streamtape.com/get_video?id=abc&token=tok123", sources[0].url)
        assertFalse(sources[0].isM3u8)
        assertEquals("https://streamtape.com/e/abc", sources[0].headers["Referer"])
    }

    @Test
    fun streamTapeNon2xxAndTransportFailureAreEmpty() = runBlocking {
        val forbidden = FakeHttp { response(403, "nope") }
        assertTrue(StreamTapeExtractor(forbidden).extract("https://streamtape.com/e/x").isEmpty())

        val failing = FakeHttp {
            throw TavroHttpException("HTTP GET to streamtape.com failed: IOException")
        }
        assertTrue(
            StreamTapeExtractor(failing)
                .extract("https://streamtape.com/e/x?token=SECRETVALUE")
                .isEmpty()
        )
    }

    @Test
    fun streamTapeCancellationPropagates() = runBlocking {
        val http = FakeHttp { delay(10_000); response(200, "") }
        val job = async { StreamTapeExtractor(http).extract("https://streamtape.com/e/x") }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into an empty result")
        } catch (_: CancellationException) {
            // expected
        }
    }

    // -- ScraperDsl transport --

    @Test
    fun scraperGetStringShapeAndBody() = runBlocking {
        val http = FakeHttp { response(200, "hello") }
        val text = http.getString(
            "https://scraper.example.invalid/page",
            headers = mapOf("Accept" to "text/html"),
        )
        assertEquals("hello", text)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals("text/html", request.headers["Accept"])
    }

    @Test
    fun scraperGetStringFailureMessageIsHostOnly() = runBlocking {
        val http = FakeHttp { response(500, "boom") }
        try {
            http.getString("https://scraper.example.invalid/page?api_key=SECRETVALUE")
            fail("non-2xx must throw")
        } catch (e: IllegalStateException) {
            assertEquals("HTTP 500 for scraper.example.invalid", e.message)
            assertFalse(e.message!!.contains("SECRETVALUE"))
            assertFalse(e.message!!.contains("api_key"))
        }
    }

    @Test
    fun scraperHttpPostCarriesBodyAndContentType() = runBlocking {
        val http = FakeHttp { response(201, "{}") }
        val resp = http.httpPost(
            url = "https://scraper.example.invalid/submit",
            body = """{"q":"x"}""".encodeToByteArray(),
            contentType = "application/json; charset=utf-8",
            headers = mapOf("X-Extra" to "1"),
        )
        assertEquals(201, resp.statusCode)
        val request = http.requests.single()
        assertEquals("POST", request.method)
        assertEquals("""{"q":"x"}""", request.body!!.decodeToString())
        assertEquals("application/json; charset=utf-8", request.contentType)
        assertEquals("1", request.headers["X-Extra"])
    }

    @Test
    fun scraperGetJsonAndGetHtmlParse() = runBlocking {
        val jsonHttp = FakeHttp { response(200, """{"title":"Dune"}""") }
        assertEquals("Dune", jsonHttp.getJson("https://scraper.example.invalid/api").str("title"))

        val htmlHttp = FakeHttp {
            response(200, """<div class="card"><a href="/movie/1">Dune</a></div>""")
        }
        val doc = htmlHttp.getHtml("https://scraper.example.invalid/list")
        assertEquals("Dune", doc.textOrNull(".card a"))
        // Base URI is the fetched URL, so relative hrefs resolve.
        assertEquals(
            "https://scraper.example.invalid/movie/1",
            doc.selectFirst(".card a")!!.absUrl("href"),
        )
    }

    @Test
    fun scraperCancellationPropagates() = runBlocking {
        val http = FakeHttp { delay(10_000); response(200, "") }
        val job = async { http.getString("https://scraper.example.invalid/page") }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into a failure result")
        } catch (_: CancellationException) {
            // expected
        }
    }

    @Test
    fun declarativePluginFetchesThroughSeam() = runBlocking {
        val http = FakeHttp { response(200, """<h1 class="t">Hi</h1>""") }
        val plugin = object : DeclarativePlugin("TestPlugin", "https://scraper.example.invalid", http) {
            override val supportedTypes = setOf(com.tavro.core.model.MediaType.MOVIE)
            override suspend fun getHomeCatalog() = emptyList<com.tavro.core.model.CatalogRow>()
            override suspend fun search(query: String) = emptyList<com.tavro.core.model.MediaItem>()
            override suspend fun getDetails(mediaItem: com.tavro.core.model.MediaItem) =
                throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String) =
                com.tavro.core.model.StreamResult(emptyList(), emptyList())

            suspend fun title(): String? = fetchHtml("$mainUrl/").textOrNull(".t")
            suspend fun raw(): String = fetchString("$mainUrl/raw")
        }
        assertEquals("Hi", plugin.title())
        // Second fetch hits the same fake; shape only.
        plugin.raw()
        assertEquals(2, http.requests.size)
        assertEquals("https://scraper.example.invalid/", http.requests[0].url)
        assertEquals("https://scraper.example.invalid/raw", http.requests[1].url)
    }
}
