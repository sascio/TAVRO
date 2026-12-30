package com.tavro.core.network

import com.tavro.core.BuildConfig
import com.tavro.core.config.TavroConfig
import com.tavro.core.debrid.AllDebridClient
import com.tavro.core.debrid.RealDebridClient
import com.tavro.core.debrid.TorBoxClient
import com.tavro.core.sync.simkl.SimklClient
import com.tavro.core.sync.simkl.SimklScrobbleItem
import com.tavro.core.sync.simkl.SimklScrobblePayload
import com.tavro.core.sync.trakt.TraktClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Wave 2 clients on a fake [TavroHttp]: proves the migrated request
 * shape (method/url/headers/body bytes/content type), parsing and
 * status handling are unchanged without touching the network. Real
 * transport (Ktor over the preconfigured DohDns OkHttpClient) is a
 * separate CI/device claim, not asserted here.
 */
class Wave2ClientsTest {

    private class FakeHttp(
        private val handler: (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests = mutableListOf<TavroHttpRequest>()
        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            return handler(request)
        }
    }

    private fun jsonResponse(status: Int, body: String) = TavroHttpResponse(
        statusCode = status,
        headers = mapOf("Content-Type" to listOf("application/json")),
        body = body.encodeToByteArray(),
        finalUrl = null,
    )

    // -- Form encoding: byte-level pin against the real OkHttp FormBody --

    @Test
    fun formEncoderMatchesOkHttpFormBodyByteForByte() {
        val samples = mutableListOf(
            "",
            "all",
            "magnet:?xt=urn:btih:ABC&dn=My Movie+Plus%20Encoded",
            "https://host.example/file name.mkv?token=a+b&x=1",
            "a b+c%d\"'<>#&=+%",
            "é₹😀\n\t\u0000\u007F",
            // Every ASCII character in one value, and each on its own.
            (0..127).joinToString("") { it.toChar().toString() },
        )
        for (code in 0..127) samples += code.toChar().toString()
        for (sample in samples) {
            val form = FormBody.Builder().add("field name", sample).build()
            val expected = "${form.encodedName(0)}=${form.encodedValue(0)}"
            val actual = encodeFormBody(listOf("field name" to sample)).decodeToString()
            assertEquals(
                "form encoding drift for code points ${sample.map { it.code }}",
                expected,
                actual,
            )
            assertEquals(expected.length.toLong(), form.contentLength())
            assertEquals(FORM_CONTENT_TYPE, form.contentType().toString())
        }
    }

    // -- Trakt --

    @Test
    fun traktProfileSendsSameHeadersAndParses() = runBlocking {
        val http = FakeHttp { jsonResponse(200, """{"username":"u1","name":"U One","vip":true}""") }
        val client = TraktClient(clientId = "cid", clientSecret = "", http = http)
        val result = client.getUserProfile("token-1")
        assertTrue(result.isSuccess)
        assertEquals("u1", result.getOrThrow().username)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals("https://api.trakt.tv/users/me", request.url)
        assertEquals("2", request.headers["trakt-api-version"])
        assertEquals("cid", request.headers["trakt-api-key"])
        assertEquals("Bearer token-1", request.headers["Authorization"])
    }

    @Test
    fun traktPollPendingStaysPendingAuth() = runBlocking {
        val http = FakeHttp { jsonResponse(400, "{}") }
        val client = TraktClient(clientId = "cid", clientSecret = "sec", http = http)
        val result = client.pollAccessToken("device-code")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is TraktClient.PendingAuthException)
        val request = http.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://api.trakt.tv/oauth/device/token", request.url)
        assertEquals("application/json; charset=utf-8", request.contentType)
        assertTrue(request.body!!.decodeToString().contains("\"client_id\":\"cid\""))
    }

    // -- Simkl --

    @Test
    fun simklProfileSendsSameHeadersAndParses() = runBlocking {
        val http = FakeHttp { jsonResponse(200, """{"user":{"name":"S One","id":7}}""") }
        val client = SimklClient(clientId = "sid", http = http)
        val result = client.getUserProfile("token-2")
        assertTrue(result.isSuccess)
        assertEquals("S One", result.getOrThrow().name)
        val request = http.requests.single()
        assertEquals("GET", request.method)
        assertEquals("https://api.simkl.com/users/settings", request.url)
        assertEquals("sid", request.headers["simkl-api-key"])
        assertEquals("Bearer token-2", request.headers["Authorization"])
    }

    @Test
    fun simklScrobblePostsJsonWithSameContentType() = runBlocking {
        val http = FakeHttp { jsonResponse(200, "{}") }
        val client = SimklClient(clientId = "sid", http = http)
        val payload = SimklScrobblePayload(
            movie = SimklScrobbleItem(title = "Dune", year = 2021),
            progress = 10f,
        )
        val result = client.scrobble("start", "token-2", payload)
        assertTrue(result.isSuccess)
        val request = http.requests.single()
        assertEquals("https://api.simkl.com/scrobble/start", request.url)
        assertEquals("application/json; charset=utf-8", request.contentType)
        assertTrue(request.body!!.decodeToString().contains("\"Dune\""))
    }

    // -- RealDebrid --

    @Test
    fun realDebridUnrestrictSendsExactFormBytes() = runBlocking {
        val http = FakeHttp {
            jsonResponse(200, """{"id":"1","filename":"f.mkv","download":"https://dl.example/f"}""")
        }
        val result = RealDebridClient(http).unrestrictLink("key-1", "https://host.example/a b?x=1&y=2")
        assertTrue(result.isSuccess)
        assertEquals("https://dl.example/f", result.getOrThrow().download)
        val request = http.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://api.real-debrid.com/rest/1.0/unrestrict/link", request.url)
        assertEquals("Bearer key-1", request.headers["Authorization"])
        assertEquals(FORM_CONTENT_TYPE, request.contentType)
        assertEquals(
            "link=https%3A%2F%2Fhost.example%2Fa%20b%3Fx%3D1%26y%3D2",
            request.body!!.decodeToString(),
        )
    }

    @Test
    fun realDebridMagnetFlowKeepsRequestSequence() = runBlocking {
        var infoCalls = 0
        val http = FakeHttp { request ->
            when {
                request.url.endsWith("/torrents/addMagnet") ->
                    jsonResponse(200, """{"id":"T1","uri":"https://api.real-debrid.com/rest/1.0/torrents/info/T1"}""")
                request.url.endsWith("/torrents/info/T1") && ++infoCalls == 1 ->
                    jsonResponse(
                        200,
                        """{"id":"T1","files":[
                            {"id":1,"path":"/sample.mp4","bytes":10},
                            {"id":2,"path":"/Movie.2024.mkv","bytes":999}
                        ],"links":[]}""",
                    )
                request.url.endsWith("/torrents/selectFiles/T1") -> jsonResponse(204, "")
                request.url.endsWith("/torrents/info/T1") ->
                    jsonResponse(200, """{"id":"T1","files":[],"links":["https://host.example/movie"]}""")
                request.url.endsWith("/unrestrict/link") ->
                    jsonResponse(200, """{"id":"9","filename":"Movie.2024.mkv","download":"https://dl.example/movie"}""")
                else -> jsonResponse(404, "{}")
            }
        }
        val result = RealDebridClient(http).unrestrictMagnet("key-1", "magnet:?xt=urn:btih:ABC&dn=My Movie")
        assertTrue("magnet flow failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertEquals("https://dl.example/movie", result.getOrThrow().download)
        assertEquals(
            listOf(
                "POST https://api.real-debrid.com/rest/1.0/torrents/addMagnet",
                "GET https://api.real-debrid.com/rest/1.0/torrents/info/T1",
                "POST https://api.real-debrid.com/rest/1.0/torrents/selectFiles/T1",
                "GET https://api.real-debrid.com/rest/1.0/torrents/info/T1",
                "POST https://api.real-debrid.com/rest/1.0/unrestrict/link",
            ),
            http.requests.map { "${it.method} ${it.url}" },
        )
        assertEquals(
            "magnet=magnet%3A%3Fxt%3Durn%3Abtih%3AABC%26dn%3DMy%20Movie",
            http.requests[0].body!!.decodeToString(),
        )
        // Largest video file (id 2) is selected, as before.
        assertEquals("files=2", http.requests[2].body!!.decodeToString())
    }

    @Test
    fun realDebridNonSuccessIsFailureWithStatus() = runBlocking {
        val http = FakeHttp { jsonResponse(401, "{}") }
        val result = RealDebridClient(http).getUserInfo("key-1")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("401"))
    }

    // -- AllDebrid / TorBox --

    @Test
    fun allDebridParsesUserAndKeepsQueryShape() = runBlocking {
        val http = FakeHttp {
            jsonResponse(200, """{"status":"success","data":{"user":{"username":"ad1","isPremium":true}}}""")
        }
        val result = AllDebridClient(http).getUserInfo("key-2")
        assertTrue(result.isSuccess)
        assertEquals("ad1", result.getOrThrow().username)
        assertTrue(result.getOrThrow().isPremium)
        assertEquals(
            "https://api.alldebrid.com/v4/user?agent=tavro&apikey=key-2",
            http.requests.single().url,
        )
    }

    @Test
    fun torBoxParsesUserWithBearerHeader() = runBlocking {
        val http = FakeHttp {
            jsonResponse(200, """{"success":true,"data":{"email":"t@example.com","plan":1}}""")
        }
        val result = TorBoxClient(http).getUserInfo("key-3")
        assertTrue(result.isSuccess)
        assertEquals("t@example.com", result.getOrThrow().email)
        val request = http.requests.single()
        assertEquals("https://api.torbox.app/v1/api/user/me", request.url)
        assertEquals("Bearer key-3", request.headers["Authorization"])
    }

    // -- Cancellation + config seam --

    @Test
    fun cancellationPropagatesInsteadOfFailureResult() {
        val http = FakeHttp { throw CancellationException("cancelled") }
        try {
            runBlocking { RealDebridClient(http).getUserInfo("key-1") }
            fail("cancellation must propagate")
        } catch (e: CancellationException) {
            // expected: never converted into Result.failure
        }
    }

    @Test
    fun tavroConfigDelegatesToBuildConfigOnAndroid() {
        // Equality only — values are never printed or asserted literally.
        assertEquals(BuildConfig.TRAKT_CLIENT_ID, TavroConfig.traktClientId)
        assertEquals(BuildConfig.TRAKT_CLIENT_SECRET, TavroConfig.traktClientSecret)
        assertEquals(BuildConfig.SIMKL_CLIENT_ID, TavroConfig.simklClientId)
        assertEquals(BuildConfig.SUBDL_API_KEY, TavroConfig.subDlApiKey)
        assertEquals(BuildConfig.TMDB_API_BASE_URL, TavroConfig.tmdbApiBaseUrl)
        assertEquals(BuildConfig.IS_SIDELOAD_BUILD, TavroConfig.isSideloadBuild)
        assertEquals(TavroConfig.traktClientId, TraktClient.DEFAULT_CLIENT_ID)
        assertEquals(TavroConfig.simklClientId, SimklClient.DEFAULT_CLIENT_ID)
    }
}
