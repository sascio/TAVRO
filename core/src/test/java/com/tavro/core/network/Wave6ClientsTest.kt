package com.tavro.core.network

import com.tavro.core.js.network.FetchBridge
import com.tavro.core.js.network.PluginFetchConsentContext
import com.tavro.core.js.network.PluginFetchIdentity
import com.tavro.core.js.network.httpRequestRaw
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Collections

/**
 * Wave 6 plugin fetch on a fake [TavroHttp]: HttpRequestRaw's manual
 * redirect loop with the Security policy hook on every hop,
 * FetchBridge consent-identity plumbing, and failure sanitization.
 *
 * Pins, per the task list: redirect chain checked hop by hop,
 * HTTPS->HTTP downgrade refused in both opt-in states, cross-host
 * credential strip (headers + api_key), private-host block lifted
 * only by the opt-in, hop limit, cancellation propagation, and
 * sanitized failure (host only — a token never surfaces).
 *
 * The fake honours the seam's body-cap / discard-predicate contract
 * the way KtorTavroHttp does, so the binary-video guard and 10MB cap
 * are pinned at this level; the real streaming read is pinned in
 * commonTest on MockEngine. Real transport (Ktor over the derived
 * DohDns client) and device behaviour are separate CI/device claims,
 * not asserted here.
 */
class Wave6ClientsTest {

    private class FakeHttp(
        private val handler: suspend (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests: MutableList<TavroHttpRequest> =
            Collections.synchronizedList(mutableListOf())

        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            val response = handler(request)
            // Simulate the seam contract: discard predicate first,
            // then the body cap, both before the caller sees bytes.
            val discard = request.discardBodyIf
                ?.invoke(response.statusCode, response.headers) == true
            val capped = when {
                discard -> ByteArray(0)
                request.maxResponseBodyBytes != null ->
                    response.body.copyOf(
                        minOf(response.body.size, request.maxResponseBodyBytes)
                    )
                else -> response.body
            }
            return TavroHttpResponse(
                statusCode = response.statusCode,
                headers = response.headers,
                body = capped,
                finalUrl = response.finalUrl ?: request.url,
                statusText = response.statusText,
            )
        }
    }

    private fun response(
        status: Int,
        body: String = "",
        headers: Map<String, List<String>> = emptyMap(),
        statusText: String = "",
    ) = TavroHttpResponse(
        statusCode = status,
        headers = headers,
        body = body.encodeToByteArray(),
        finalUrl = null,
        statusText = statusText,
    )

    private fun redirect(location: String, status: Int = 302) =
        response(status, headers = mapOf("Location" to listOf(location)))

    // -- redirect chain, every hop through the hook --

    @Test
    fun redirectChainFollowsHopByHop() = runBlocking {
        val http = FakeHttp { request ->
            when (request.url) {
                "https://cdn.example.com/a" -> redirect("https://mirror.example.com/b")
                "https://mirror.example.com/b" -> redirect("/c")
                "https://mirror.example.com/c" ->
                    response(200, "done", statusText = "OK")
                else -> fail("unexpected ${request.url}").let { response(500) }
            }
        }
        val result = httpRequestRaw(
            "GET", "https://cdn.example.com/a", emptyMap(), "",
            followRedirects = true, http = http,
        )
        assertEquals(200, result.status)
        assertEquals("OK", result.statusText)
        assertEquals("done", result.body)
        assertEquals("https://mirror.example.com/c", result.url)
        assertEquals(
            listOf(
                "https://cdn.example.com/a",
                "https://mirror.example.com/b",
                "https://mirror.example.com/c",
            ),
            http.requests.map { it.url },
        )
    }

    @Test
    fun followRedirectsFalseReturnsRedirectAsIs() = runBlocking {
        val http = FakeHttp { redirect("https://other.example.com/b") }
        val result = httpRequestRaw(
            "GET", "https://cdn.example.com/a", emptyMap(), "",
            followRedirects = false, http = http,
        )
        assertEquals(302, result.status)
        assertEquals("https://other.example.com/b", result.headers["location"])
        assertEquals(1, http.requests.size)
    }

    @Test
    fun downgradeRefusedInBothOptInStates() = runBlocking {
        for (allow in listOf(false, true)) {
            val http = FakeHttp { request ->
                if (request.url.startsWith("https://")) {
                    redirect("http://cdn.example.com/b")
                } else {
                    response(200, "cleartext")
                }
            }
            val result = httpRequestRaw(
                "GET", "https://cdn.example.com/a", emptyMap(), "",
                followRedirects = true, allowPrivateHosts = allow, http = http,
            )
            assertEquals("allow=$allow", 0, result.status)
            assertTrue(result.statusText.contains("downgrade"))
            // The downgrade hop was never requested.
            assertEquals(1, http.requests.size)
        }
    }

    @Test
    fun crossHostHopStripsCredentialsSameHostKeeps() = runBlocking {
        val headers = mapOf(
            "Authorization" to "Bearer SECRET-VALUE",
            "Cookie" to "session=SECRET-VALUE",
            "X-Keep" to "1",
        )
        val http = FakeHttp { request ->
            when {
                request.url.contains("cdn.example.com") ->
                    redirect("https://other.example.com/b?api_key=SECRET-VALUE&keep=2")
                else -> response(200, "ok")
            }
        }
        val result = httpRequestRaw(
            "GET", "https://cdn.example.com/a?api_key=SECRET-VALUE", headers, "",
            followRedirects = true, http = http,
        )
        assertEquals(200, result.status)
        val second = http.requests[1]
        assertEquals("https://other.example.com/b?keep=2", second.url)
        assertFalse(second.headers.containsKey("Authorization"))
        assertFalse(second.headers.containsKey("Cookie"))
        assertEquals("1", second.headers["X-Keep"])

        // Same-host relative hop keeps credentials and api_key.
        val sameHost = FakeHttp { request ->
            if (request.url.endsWith("/a?api_key=SECRET-VALUE")) {
                redirect("/b?api_key=SECRET-VALUE")
            } else {
                response(200, "ok")
            }
        }
        httpRequestRaw(
            "GET", "https://cdn.example.com/a?api_key=SECRET-VALUE", headers, "",
            followRedirects = true, http = sameHost,
        )
        assertEquals("Bearer SECRET-VALUE", sameHost.requests[1].headers["Authorization"])
        assertTrue(sameHost.requests[1].url.contains("api_key=SECRET-VALUE"))
    }

    @Test
    fun privateHostBlockLiftedOnlyByOptIn() = runBlocking {
        // Initial private URL: blocked without opt-in, no request made.
        val blockedHttp = FakeHttp { response(200, "lan") }
        val blocked = httpRequestRaw(
            "GET", "http://192.168.1.1/a", emptyMap(), "",
            followRedirects = true, allowPrivateHosts = false, http = blockedHttp,
        )
        assertEquals(0, blocked.status)
        assertTrue(blocked.statusText.contains("local/private"))
        assertEquals(0, blockedHttp.requests.size)

        // With the opt-in the same initial URL proceeds.
        val allowedHttp = FakeHttp { response(200, "lan") }
        val allowed = httpRequestRaw(
            "GET", "http://192.168.1.1/a", emptyMap(), "",
            followRedirects = true, allowPrivateHosts = true, http = allowedHttp,
        )
        assertEquals(200, allowed.status)
        assertEquals("lan", allowed.body)

        // Public -> private hop: refused without opt-in at that hop,
        // proceeds with it (same scheme; downgrade still refused
        // above even with the opt-in).
        for (allow in listOf(false, true)) {
            val http = FakeHttp { request ->
                if (request.url.contains("cdn.example.com")) {
                    redirect("http://192.168.1.1/b")
                } else {
                    response(200, "lan")
                }
            }
            val result = httpRequestRaw(
                "GET", "http://cdn.example.com/a", emptyMap(), "",
                followRedirects = true, allowPrivateHosts = allow, http = http,
            )
            if (allow) {
                assertEquals(200, result.status)
                assertEquals(2, http.requests.size)
            } else {
                assertEquals(0, result.status)
                assertEquals(1, http.requests.size)
            }
        }
    }

    @Test
    fun hopLimitBounded() = runBlocking {
        val http = FakeHttp { request ->
            val n = request.url.substringAfterLast('/').toInt()
            redirect("https://cdn.example.com/${n + 1}")
        }
        val result = httpRequestRaw(
            "GET", "https://cdn.example.com/0", emptyMap(), "",
            followRedirects = true, http = http,
        )
        assertEquals(0, result.status)
        assertEquals("Too many redirects", result.statusText)
        // 10 hops followed, the 11th redirect response refused.
        assertEquals(11, http.requests.size)
    }

    @Test
    fun methodRewrite303And307() = runBlocking {
        val http303 = FakeHttp { request ->
            if (request.method == "POST") redirect("/done", status = 303)
            else response(200, "ok")
        }
        httpRequestRaw(
            "POST", "https://cdn.example.com/submit",
            mapOf("Content-Type" to "application/json"), """{"a":1}""",
            followRedirects = true, http = http303,
        )
        assertEquals("POST", http303.requests[0].method)
        assertEquals("application/json", http303.requests[0].contentType)
        assertEquals("GET", http303.requests[1].method)
        assertEquals(null, http303.requests[1].body)
        assertEquals(null, http303.requests[1].contentType)

        val http307 = FakeHttp { request ->
            if (request.url.endsWith("/submit")) redirect("/again", status = 307)
            else response(200, "ok")
        }
        httpRequestRaw(
            "POST", "https://cdn.example.com/submit", emptyMap(), "a=1",
            followRedirects = true, http = http307,
        )
        assertEquals("POST", http307.requests[1].method)
        assertEquals("a=1", http307.requests[1].body!!.decodeToString())
        assertEquals(
            "application/x-www-form-urlencoded",
            http307.requests[1].contentType,
        )
    }

    @Test
    fun httpsOnlyInitialAndAcceptEncodingStrip() = runBlocking {
        val http = FakeHttp { response(200, "ok") }
        val blocked = httpRequestRaw(
            "GET", "http://cdn.example.com/a", emptyMap(), "",
            followRedirects = true, httpsOnly = true, http = http,
        )
        assertEquals(0, blocked.status)
        assertEquals(0, http.requests.size)

        httpRequestRaw(
            "GET", "https://cdn.example.com/a",
            mapOf("Accept-Encoding" to "identity", "X-A" to "1"), "",
            followRedirects = true, http = http,
        )
        assertFalse(http.requests.single().headers.containsKey("Accept-Encoding"))
        assertEquals("1", http.requests.single().headers["X-A"])
        // Seam contract fields are set for the cap/guard.
        assertEquals(10 * 1024 * 1024, http.requests.single().maxResponseBodyBytes)
        assertTrue(http.requests.single().discardBodyIf != null)
    }

    @Test
    fun binaryVideoGuardAndBodyCap() = runBlocking {
        val video = FakeHttp {
            response(
                200, "x".repeat(100),
                headers = mapOf("Content-Type" to listOf("video/mp4")),
            )
        }
        val guarded = httpRequestRaw(
            "GET", "https://cdn.example.com/stream.mp4", emptyMap(), "",
            followRedirects = true, http = video,
        )
        assertEquals(200, guarded.status)
        assertTrue(guarded.body.contains("\"synthetic\":true"))
        assertTrue(guarded.body.contains("https://cdn.example.com/stream.mp4"))

        val big = FakeHttp { response(200, "y".repeat(100)) }
        val capped = httpRequestRaw(
            "GET", "https://cdn.example.com/big", emptyMap(), "",
            followRedirects = true, maxResponseBodyBytes = 10, http = big,
        )
        assertEquals(10, capped.bodyBytes.size)
    }

    // -- cancellation + sanitized failure --

    @Test
    fun cancellationPropagates() = runBlocking {
        val http = FakeHttp {
            delay(10_000)
            response(200, "late")
        }
        val job = async {
            httpRequestRaw(
                "GET", "https://cdn.example.com/slow", emptyMap(), "",
                followRedirects = true, http = http,
            )
        }
        delay(50)
        job.cancel()
        try {
            job.await()
            fail("cancellation must propagate, not fold into status 0")
        } catch (expected: CancellationException) {
            // expected
        }
    }

    @Test
    fun sanitizedFailureHostOnlyTokenNeverSurfaces() = runBlocking {
        // Seam failure (already sanitized) passes through as status 0.
        val seamFail = FakeHttp {
            throw TavroHttpException(
                "HTTP GET to cdn.example.com failed: ConnectException"
            )
        }
        val r1 = httpRequestRaw(
            "GET", "https://cdn.example.com/a?api_key=SECRET-VALUE",
            emptyMap(), "", followRedirects = true, http = seamFail,
        )
        assertEquals(0, r1.status)
        assertTrue(r1.statusText.contains("cdn.example.com"))
        assertFalse(r1.statusText.contains("SECRET-VALUE"))

        // A raw transport exception whose message embeds the full URL
        // must not surface its message either.
        val rawFail = FakeHttp {
            throw RuntimeException(
                "failed https://cdn.example.com/a?api_key=SECRET-VALUE"
            )
        }
        val r2 = httpRequestRaw(
            "GET", "https://cdn.example.com/a?api_key=SECRET-VALUE",
            emptyMap(), "", followRedirects = true, http = rawFail,
        )
        assertEquals(0, r2.status)
        assertTrue(r2.statusText.contains("cdn.example.com"))
        assertFalse(r2.statusText.contains("SECRET-VALUE"))
        assertFalse(r2.statusText.contains("api_key"))
    }

    // -- FetchBridge identity plumbing + consent context --

    @Test
    fun fetchBridgeIdentityReachesConsentContext() = runBlocking {
        val contexts = mutableListOf<PluginFetchConsentContext>()
        val http = FakeHttp { response(200, """{"ok":true}""", statusText = "OK") }
        val bridge = FetchBridge(
            fetchIdentity = PluginFetchIdentity(
                pluginId = "scraper-a", repoId = "repo-1",
            ),
            onFetchContext = { contexts += it },
            http = http,
        )
        // Public cleartext fetch: behaviour unchanged (consent not
        // implemented — owner decision), identity recorded.
        val raw = bridge.performNativeFetch(
            url = "http://cdn.example.com/data?token=SECRET-VALUE",
            method = "GET",
            headersJson = "{}",
            bodyKind = "none",
            body = "",
            followRedirects = true,
        )
        val result = Json.parseToJsonElement(raw).jsonObject
        assertEquals(200, result["status"]?.jsonPrimitive?.content?.toInt())
        assertEquals(1, contexts.size)
        val context = contexts.single()
        assertEquals("scraper-a", context.identity.pluginId)
        assertEquals("repo-1", context.identity.repoId)
        assertEquals("http", context.scheme)
        assertEquals("cdn.example.com", context.host)
        assertFalse(context.httpsOnly)
        // The context carries no path/query, so no token can ride it.
        assertFalse(context.toString().contains("SECRET-VALUE"))
    }

    @Test
    fun fetchBridgeTmdbHttpsOnlyAndApiKeyScrubbed() = runBlocking {
        val contexts = mutableListOf<PluginFetchConsentContext>()
        val http = FakeHttp { request ->
            // TMDB-routed URL carries the host-injected key (or not,
            // when blank in tests); the response URL must never hand
            // an api_key value back to the plugin.
            assertTrue(request.url.startsWith("https://"))
            response(200, """{"id":1}""", statusText = "OK")
        }
        val bridge = FetchBridge(
            fetchIdentity = PluginFetchIdentity(pluginId = "scraper-b"),
            onFetchContext = { contexts += it },
            http = http,
        )
        val raw = bridge.performNativeFetch(
            url = "https://api.themoviedb.org/3/movie/1?api_key=SECRET-VALUE&append_to_response=credits",
            method = "GET",
            headersJson = "{}",
            bodyKind = "none",
            body = "",
            followRedirects = true,
        )
        assertFalse(raw.contains("SECRET-VALUE"))
        assertEquals(1, contexts.size)
        assertTrue(contexts.single().httpsOnly)
        assertEquals("scraper-b", contexts.single().identity.pluginId)
    }

    @Test
    fun fetchBridgePrivateHostBlockedByDefaultOptInLifts() = runBlocking {
        val http = FakeHttp { response(200, "lan") }
        val bridgeOff = FetchBridge(http = http)
        val blockedRaw = bridgeOff.performNativeFetch(
            url = "http://192.168.1.1/data",
            method = "GET",
            headersJson = "{}",
            bodyKind = "none",
            body = "",
            followRedirects = true,
        )
        val blocked = Json.parseToJsonElement(blockedRaw).jsonObject
        assertEquals(0, blocked["status"]?.jsonPrimitive?.content?.toInt())
        assertEquals(0, http.requests.size)

        val bridgeOn = FetchBridge(allowPrivateHosts = { true }, http = http)
        val allowedRaw = bridgeOn.performNativeFetch(
            url = "http://192.168.1.1/data",
            method = "GET",
            headersJson = "{}",
            bodyKind = "none",
            body = "",
            followRedirects = true,
        )
        val allowed = Json.parseToJsonElement(allowedRaw).jsonObject
        assertEquals(200, allowed["status"]?.jsonPrimitive?.content?.toInt())
    }
}
