package com.tavro.core.sync

import com.tavro.core.debrid.DebridManager
import com.tavro.core.debrid.DebridProviderType
import com.tavro.core.sync.simkl.*
import com.tavro.core.sync.trakt.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class TraktAndDebridTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun testTraktClientDeviceCodeInitialization() = runBlocking {
        val client = TraktClient.getInstance()
        val result = client.generateDeviceCode()
        if (result.isSuccess) {
            val code = result.getOrNull()
            assertNotNull(code)
            assertTrue(code!!.deviceCode.isNotBlank())
            assertTrue(code.userCode.isNotBlank())
            assertTrue(code.verificationUrl.contains("trakt"))
        } else {
            assertNotNull(result.exceptionOrNull())
        }
    }

    @Test
    fun testTraktScrobblePayloadConstruction() {
        val movie = TraktMovie(
            title = "Fight Club",
            year = 1999,
            ids = TraktIds(tmdb = 550, imdb = "tt0137523")
        )
        val body = TraktScrobbleBody(movie = movie, progress = 45.5f)
        assertEquals(45.5f, body.progress, 0.01f)
        assertEquals("Fight Club", body.movie?.title)
        assertEquals(550L, body.movie?.ids?.tmdb)
    }

    @Test
    fun testTraktAuthorizationUrlPkce() {
        val client = TraktClient.getInstance()
        val authUrl = client.getAuthorizationUrl()
        assertTrue(authUrl.startsWith("https://trakt.tv/oauth/authorize"))
        assertTrue(authUrl.contains("response_type=code"))
        assertTrue(authUrl.contains("client_id="))
        assertTrue(authUrl.contains("code_challenge_method=S256"))
        assertTrue(authUrl.contains("code_challenge="))
        assertTrue(authUrl.contains("redirect_uri=https%3A%2F%2Fsascio.github.io%2FTAVRO%2Fauth%2Ftrakt%2F"))
        assertNotNull(client.pendingCodeVerifier)
        assertTrue(client.pendingCodeVerifier!!.length >= 32)
        assertTrue(TraktClient.DEFAULT_CLIENT_ID.isNotBlank())
        assertTrue(TraktClient.DEFAULT_CLIENT_SECRET.isBlank())
    }

    @Test
    fun testTraktSyncPayloadSerialization() {
        val payload = TraktSyncItemsPayload(
            movies = listOf(TraktMovie(title = "Inception", year = 2010, ids = TraktIds(tmdb = 27205, imdb = "tt1375666"))),
            shows = listOf(TraktShow(title = "Breaking Bad", year = 2008, ids = TraktIds(tmdb = 1396, imdb = "tt0903747")))
        )
        val encoded = json.encodeToString(payload)
        assertTrue(encoded.contains("Inception"))
        assertTrue(encoded.contains("27205"))
        assertTrue(encoded.contains("Breaking Bad"))
        assertTrue(encoded.contains("1396"))

        val decoded = json.decodeFromString<TraktSyncItemsPayload>(encoded)
        assertEquals(1, decoded.movies.size)
        assertEquals("Inception", decoded.movies[0].title)
        assertEquals(1, decoded.shows.size)
        assertEquals("Breaking Bad", decoded.shows[0].title)
    }

    @Test
    fun testTraktPlaybackProgressItemDeserialization() {
        val raw = """
            [
                {
                    "id": 1001,
                    "progress": 72.5,
                    "paused_at": "2026-11-04T12:00:00.000Z",
                    "type": "movie",
                    "movie": {
                        "title": "Interstellar",
                        "year": 2014,
                        "ids": { "tmdb": 157336, "imdb": "tt0816692" }
                    }
                }
            ]
        """.trimIndent()
        val items = json.decodeFromString<List<TraktPlaybackProgressItem>>(raw)
        assertEquals(1, items.size)
        assertEquals(1001L, items[0].id)
        assertEquals(72.5f, items[0].progress, 0.01f)
        assertEquals("Interstellar", items[0].movie?.title)
        assertEquals(157336L, items[0].movie?.ids?.tmdb)
    }

    @Test
    fun testSimklAuthorizationUrlPkce() {
        val client = SimklClient.getInstance()
        val authUrl = client.getAuthorizationUrl()
        assertTrue(authUrl.startsWith("https://simkl.com/oauth2/authorize"))
        assertTrue(authUrl.contains("response_type=code"))
        assertTrue(authUrl.contains("client_id="))
        assertTrue(authUrl.contains("code_challenge_method=S256"))
        assertTrue(authUrl.contains("code_challenge="))
        assertNotNull(client.pendingCodeVerifier)
        assertTrue(client.pendingCodeVerifier!!.length >= 32)
    }

    @Test
    fun testSimklSyncPayloadSerialization() {
        val payload = SimklSyncPayload(
            movies = listOf(SimklSyncItem(title = "Dune", to = "plantowatch", ids = SimklIds(tmdb = 438631, imdb = "tt1160419"))),
            shows = listOf(SimklSyncItem(title = "Severance", to = "watching", ids = SimklIds(tmdb = 95396, imdb = "tt11280740")))
        )
        val encoded = json.encodeToString(payload)
        assertTrue(encoded.contains("Dune"))
        assertTrue(encoded.contains("plantowatch"))
        assertTrue(encoded.contains("Severance"))
        assertTrue(encoded.contains("watching"))

        val decoded = json.decodeFromString<SimklSyncPayload>(encoded)
        assertEquals(1, decoded.movies.size)
        assertEquals(1, decoded.shows.size)
        assertEquals(438631L, decoded.movies[0].ids?.tmdb)
    }

    @Test
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    fun testEpisodeLevelHistoryPayloadsEncodeSeasonsAndOmitNulls() {
        val omitNullsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

        val traktPayload = TraktHistoryPayload(
            movies = listOf(TraktMovie(title = "Inception", ids = TraktIds(tmdb = 27205))),
            shows = listOf(
                TraktHistoryShow(
                    title = "Severance",
                    ids = TraktIds(tmdb = 95396),
                    seasons = listOf(
                        TraktSyncSeason(
                            number = 1,
                            episodes = listOf(TraktSyncEpisode(number = 4), TraktSyncEpisode(number = 5))
                        )
                    )
                ),
                TraktHistoryShow(
                    title = "Dark",
                    ids = TraktIds(tmdb = 70523),
                    seasons = null
                )
            )
        )
        val encodedTrakt = omitNullsJson.encodeToString(traktPayload)
        assertTrue(encodedTrakt.contains("\"seasons\""))
        assertTrue(encodedTrakt.contains("\"episodes\""))
        assertFalse("Null seasons property must be omitted for whole-show entries", encodedTrakt.contains("\"seasons\":null"))

        val simklPayload = SimklHistoryPayload(
            shows = listOf(
                SimklHistoryShow(
                    title = "Severance",
                    ids = SimklIds(tmdb = 95396),
                    seasons = listOf(
                        SimklHistorySeason(
                            number = 2,
                            episodes = listOf(SimklHistoryEpisode(number = 1))
                        )
                    )
                )
            )
        )
        val encodedSimkl = omitNullsJson.encodeToString(simklPayload)
        assertTrue(encodedSimkl.contains("\"seasons\""))
        assertTrue(encodedSimkl.contains("\"number\":2"))
        assertTrue(encodedSimkl.contains("\"number\":1"))
    }

    @Test
    fun testDebridManagerValidationDisabled() = runBlocking {
        val manager = DebridManager.getInstance()
        val res = manager.verifyAccount(DebridProviderType.NONE, "")
        assertTrue(res.isFailure)
    }

    @Test
    fun testDebridEmptyKeyFailsSafely() = runBlocking {
        val manager = DebridManager.getInstance()
        val res = manager.verifyAccount(DebridProviderType.REAL_DEBRID, "")
        assertTrue(res.isFailure)
    }

    @Test
    fun testDebridResolveStreamBlankApiKeyReturnsFailure() = runBlocking {
        val manager = DebridManager.getInstance()
        val res = manager.resolveStream(
            providerType = DebridProviderType.REAL_DEBRID,
            apiKey = "",
            linkOrMagnet = "magnet:?xt=urn:btih:test",
            originalResolutionLabel = "4K UHD",
            originalQuality = "2160p"
        )
        assertTrue("Blank API key must return failure Result", res.isFailure)
    }

    private fun mockTraktClient(handler: (okhttp3.Request, Int) -> Response): TraktClient {
        val counter = java.util.concurrent.atomic.AtomicInteger(0)
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                handler(chain.request(), counter.incrementAndGet())
            })
            .build()
        return TraktClient(clientId = "test-client", clientSecret = "", httpClient = okHttp)
    }

    private fun jsonResponse(request: okhttp3.Request, code: Int, body: String, headers: Map<String, String> = emptyMap()): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaType()))
        headers.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    @Test
    fun testGetWatchlistPaginatedMultiPageAndDedupe() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val client = mockTraktClient { req, _ ->
            requestedUrls.add(req.url.toString())
            when (req.url.queryParameter("page")) {
                "1" -> jsonResponse(
                    req,
                    200,
                    """[{"id":1,"type":"movie","movie":{"title":"Dune","year":2021,"ids":{"trakt":10,"tmdb":438631}}}]""",
                    mapOf("X-Pagination-Page-Count" to "2", "X-Pagination-Limit" to "1")
                )
                else -> jsonResponse(
                    req,
                    200,
                    """[
                        {"id":1,"type":"movie","movie":{"title":"Dune","year":2021,"ids":{"trakt":10,"tmdb":438631}}},
                        {"id":2,"type":"show","show":{"title":"Severance","year":2022,"ids":{"trakt":20,"tmdb":95396}}}
                    ]""",
                    mapOf("X-Pagination-Page-Count" to "2", "X-Pagination-Limit" to "1")
                )
            }
        }
        val res = client.getWatchlistPaginated(accessToken = "tok", pageLimit = 250, maxPages = 10)
        assertTrue(res.isSuccess)
        val page = res.getOrThrow()
        assertFalse(page.isTruncated)
        assertEquals(2, page.items.size)
        assertEquals(2, requestedUrls.size)
        assertTrue(requestedUrls[0].contains("page=1&limit=250"))
        assertTrue(requestedUrls[1].contains("page=2&limit=250"))
    }

    @Test
    fun testGetWatchlistPaginatedHandlesZeroPageCountAndTruncation() = runBlocking {
        var zeroCalls = 0
        val emptyClient = mockTraktClient { req, _ ->
            zeroCalls++
            jsonResponse(req, 200, "[]", mapOf("X-Pagination-Page-Count" to "0", "X-Pagination-Limit" to "250"))
        }
        val emptyRes = emptyClient.getWatchlistPaginated("tok")
        assertTrue(emptyRes.isSuccess)
        assertEquals(1, zeroCalls)
        assertTrue(emptyRes.getOrThrow().items.isEmpty())
        assertFalse(emptyRes.getOrThrow().isTruncated)

        val truncClient = mockTraktClient { req, _ ->
            val p = req.url.queryParameter("page")?.toInt() ?: 1
            jsonResponse(
                req,
                200,
                """[{"id":$p,"type":"movie","movie":{"title":"M$p","year":2020,"ids":{"trakt":$p,"tmdb":$p}}}]""",
                mapOf("X-Pagination-Page-Count" to "5", "X-Pagination-Limit" to "1")
            )
        }
        val truncRes = truncClient.getWatchlistPaginated("tok", pageLimit = 1, maxPages = 2)
        assertTrue(truncRes.isSuccess)
        assertTrue(truncRes.getOrThrow().isTruncated)
        assertEquals(2, truncRes.getOrThrow().items.size)
    }

    @Test
    fun testGetWatchlistPaginatedFailsHardOnPage2Unauthorized() = runBlocking {
        val client = mockTraktClient { req, _ ->
            if (req.url.queryParameter("page") == "1") {
                jsonResponse(
                    req,
                    200,
                    """[{"id":1,"type":"movie","movie":{"title":"Dune","year":2021,"ids":{"trakt":10,"tmdb":438631}}}]""",
                    mapOf("X-Pagination-Page-Count" to "2", "X-Pagination-Limit" to "1")
                )
            } else {
                jsonResponse(req, 401, """{"error":"expired"}""")
            }
        }
        val res = client.getWatchlistPaginated("tok")
        assertTrue(res.isFailure)
        val err = res.exceptionOrNull()
        assertTrue(err is TraktClient.TraktHttpException)
        assertEquals(401, (err as TraktClient.TraktHttpException).code)
    }

    @Test
    fun testRefreshTokenRetriesSlashOnlyOn4xxRedirectUriMismatch() = runBlocking {
        var redirectCalls = 0
        val redirectClient = mockTraktClient { req, n ->
            redirectCalls = n
            if (n == 1) {
                jsonResponse(req, 401, """{"error":"invalid_grant","error_description":"Invalid redirect_uri"}""")
            } else {
                jsonResponse(
                    req,
                    200,
                    """{"access_token":"new_acc","token_type":"bearer","expires_in":86400,"refresh_token":"new_ref","scope":"public","created_at":1700000000}"""
                )
            }
        }
        val okRes = redirectClient.refreshToken("old_ref")
        assertTrue(okRes.isSuccess)
        assertEquals(2, redirectCalls)
        assertEquals("new_acc", okRes.getOrThrow().accessToken)

        var serverErrCalls = 0
        val serverErrClient = mockTraktClient { req, n ->
            serverErrCalls = n
            jsonResponse(req, 500, """{"error":"redirect_uri mentioned in 500"}""")
        }
        val errRes = serverErrClient.refreshToken("old_ref")
        assertTrue(errRes.isFailure)
        assertEquals(1, serverErrCalls)
        assertEquals(500, (errRes.exceptionOrNull() as TraktClient.TraktHttpException).code)

        // Verify IOException never retries (protects single-use refresh token)
        var ioCalls = 0
        val ioClient = mockTraktClient { _, n ->
            ioCalls = n
            throw java.io.IOException("timeout")
        }
        val ioRes = ioClient.refreshToken("old_ref")
        assertTrue(ioRes.isFailure)
        assertEquals(1, ioCalls)
    }

    @Test
    fun testRefreshTokenOmitsClientSecretAndTogglesTrailingSlash() = runBlocking {
        val bodies = mutableListOf<String>()
        val client = mockTraktClient { req, n ->
            val buf = okio.Buffer()
            req.body?.writeTo(buf)
            bodies.add(buf.readUtf8())
            if (n == 1) {
                jsonResponse(req, 400, """{"error_description":"invalid redirect_uri"}""")
            } else {
                jsonResponse(
                    req,
                    200,
                    """{"access_token":"ok","token_type":"bearer","expires_in":86400,"refresh_token":"ok2","scope":"public","created_at":1700000000}"""
                )
            }
        }
        val res = client.refreshToken("old_ref", redirectUri = "https://example.com/auth/")
        assertTrue(res.isSuccess)
        assertEquals(2, bodies.size)
        assertFalse(bodies[0].contains("client_secret"))
        assertTrue(bodies[0].contains("\"redirect_uri\":\"https://example.com/auth/\""))
        assertTrue(bodies[1].contains("\"redirect_uri\":\"https://example.com/auth\""))
    }

    @Test
    fun testGetListItemsPaginatedWithoutPageCountHeaderAndDedupe() = runBlocking {
        val urls = mutableListOf<String>()
        val client = mockTraktClient { req, _ ->
            urls.add(req.url.toString())
            when (req.url.queryParameter("page")) {
                "1" -> jsonResponse(
                    req,
                    200,
                    """[
                        {"id":101,"type":"movie","movie":{"title":"A","year":2020,"ids":{"trakt":1,"tmdb":1}}},
                        {"id":102,"type":"movie","movie":{"title":"B","year":2021,"ids":{"trakt":2,"tmdb":2}}}
                    ]"""
                )
                else -> jsonResponse(
                    req,
                    200,
                    """[{"id":102,"type":"movie","movie":{"title":"B","year":2021,"ids":{"trakt":2,"tmdb":2}}}]"""
                )
            }
        }
        val res = client.getListItemsPaginated("tok", "favorites", pageLimit = 2, maxPages = 5)
        assertTrue(res.isSuccess)
        assertEquals(2, urls.size)
        assertTrue(urls[0].contains("/users/me/lists/favorites/items?page=1&limit=2"))
        assertEquals(2, res.getOrThrow().items.size)
        assertFalse(res.getOrThrow().isTruncated)
    }
}
