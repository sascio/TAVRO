package com.tavro.core.util

import com.tavro.core.network.TavroHttp
import com.tavro.core.network.asTavroHttp

import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.model.StreamResult
import com.tavro.core.model.UniversalPlugin
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.repository.ProviderRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Regression tests for the reported production failure: popular Tamil movies
 * ("Leo" 2023, "Beast" 2022) returned no search results.
 *
 * Fixtures are DETERMINISTIC and based on verified raw TMDB `/search/multi`
 * responses captured from the configured integration (sanitized probe posted
 * as PR #22 comment): Leo (2023) = id 949229, original_title "லியோ"
 * (U+0BB2 U+0BBF U+0BAF U+0BCB), original_language ta, release 2023-09-18;
 * Beast (2022) = id 760741, release 2022-08-11. No live network in unit tests.
 *
 * Root cause covered here: a keyless/failed TMDB leg used to degrade to a
 * silent empty list (indistinguishable from "no matches"). The pipeline now
 * reports failure explicitly ([TmdbBridge.TmdbSearchResult.failed] /
 * [com.tavro.core.repository.GlobalSearchSnapshot.tmdbFailed]), retries with a
 * simplified query on genuine empty answers, and preserves original-language
 * titles as alternate titles.
 */
class TmdbRegionalSearchRegressionTest {

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
    }

    // ── Probe-verified raw TMDB payloads (public metadata only) ──────────────

    private val leoPage = """
        {"page":1,"results":[
          {"adult":false,"backdrop_path":"/leo_bd.jpg","genre_ids":[28,80,12],"id":949229,
           "original_language":"ta","original_title":"லியோ",
           "overview":"Leo is on the run from a dangerous gang.","popularity":3.5333,
           "poster_path":"/leo_p.jpg","release_date":"2023-09-18","title":"Leo",
           "video":false,"vote_average":7.0,"vote_count":100,"media_type":"movie"},
          {"adult":false,"backdrop_path":"/leoa_bd.jpg","genre_ids":[16,35],"id":1075794,
           "original_language":"en","original_title":"Leo",
           "overview":"Animated coming-of-age.","popularity":5.3622,
           "poster_path":"/leoa_p.jpg","release_date":"2023-11-17","title":"Leo",
           "video":false,"vote_average":7.4,"vote_count":50,"media_type":"movie"},
          {"id":5157,"media_type":"tv","name":"Ultraman Leo",
           "original_name":"ウルトラマンレオ","original_language":"ja",
           "first_air_date":"1974-04-12","genre_ids":[10759,18],
           "vote_average":8.0,"poster_path":"/ultra_p.jpg","popularity":11.4672,
           "overview":"Ultraman series."},
          {"id":900001,"media_type":"person","name":"Leo","profile_path":"/person.jpg",
           "known_for_department":"Acting","popularity":2.1}
        ],"total_results":10000}
    """.trimIndent()

    private val beastPage = """
        {"page":1,"results":[
          {"adult":false,"backdrop_path":"/beast_bd.jpg","genre_ids":[28,35,12],"id":760741,
           "original_language":"en","original_title":"Beast",
           "overview":"A lone former RAW agent fights a group of armed mercenaries.",
           "popularity":5.5742,"poster_path":"/beast_p.jpg","release_date":"2022-08-11",
           "title":"Beast","video":false,"vote_average":6.4,"vote_count":80,"media_type":"movie"},
          {"id":249522,"media_type":"tv","name":"Beast Games","original_name":"Beast Games",
           "original_language":"en","first_air_date":"2024-12-19","genre_ids":[10764],
           "vote_average":7.1,"poster_path":"/bg_p.jpg","popularity":14.7495,"overview":"Games."}
        ],"total_results":1484}
    """.trimIndent()

    private val animeTvPage = """
        {"page":1,"results":[
          {"id":999001,"media_type":"tv","name":"Nihon Anime Show",
           "original_name":"日本アニメ","original_language":"ja",
           "first_air_date":"2020-04-05","genre_ids":[16,35],
           "vote_average":8.2,"poster_path":"/anime_p.jpg","popularity":42.0,
           "overview":"Animated series."}
        ],"total_results":1}
    """.trimIndent()

    private val emptyPage = """{"page":1,"results":[],"total_results":0}"""

    private val invalidKeyBody =
        """{"success":false,"status_code":7,"status_message":"Invalid API key: You must be granted a valid key."}"""

    /**
     * Probe-verified regional fixtures (PR #22 comment "Regional search probe",
     * captured via the configured integration; public metadata only):
     * Manjummel Boys (ml), Kantara + K.G.F: Chapter 2 (kn), RRR (te),
     * Jawan (hi), Jailer 2 (ta), Vikram (ta). Original titles are written as
     * JSON \\u escapes so the exact codepoints can never drift.
     */
    private val regionalPage = """
        {"page":1,"results":[
          {"id":1069945,"media_type":"movie","adult":false,"original_language":"ml",
           "original_title":"\u0D2E\u0D1E\u0D4D\u0D1E\u0D41\u0D2E\u0D4D\u0D2E\u0D32\u0D4D\u200D\u0020\u0042\u004F\u0059\u0053",
           "title":"Manjummel Boys","release_date":"2024-02-22","genre_ids":[35,27,53],
           "popularity":18.4,"vote_average":8.1,"poster_path":"/mb.jpg","video":false,
           "overview":"Six friends on a trek.","backdrop_path":"/mb_bd.jpg"},
          {"id":858485,"media_type":"movie","adult":false,"original_language":"kn",
           "original_title":"\u0C95\u0CBE\u0C82\u0CA4\u0CBE\u0CB0",
           "title":"Kantara","release_date":"2022-09-30","genre_ids":[28,12,14],
           "popularity":24.9,"vote_average":8.2,"poster_path":"/kantara.jpg","video":false,
           "overview":"A forest dispute.","backdrop_path":"/kantara_bd.jpg"},
          {"id":579974,"media_type":"movie","adult":false,"original_language":"te",
           "original_title":"\u0C30\u0C4C\u0C26\u0C4D\u0C30\u0C02 \u0C30\u0C23\u0C02 \u0C41\u0C27\u0C3F\u0C30\u0C02",
           "title":"RRR","release_date":"2022-03-24","genre_ids":[28,12,18],
           "popularity":31.2,"vote_average":7.8,"poster_path":"/rrr.jpg","video":false,
           "overview":"Two revolutionaries.","backdrop_path":"/rrr_bd.jpg"},
          {"id":872906,"media_type":"movie","adult":false,"original_language":"hi",
           "original_title":"\u091C\u0935\u093E\u0928",
           "title":"Jawan","release_date":"2023-09-07","genre_ids":[28,53,18],
           "popularity":44.1,"vote_average":7.1,"poster_path":"/jawan.jpg","video":false,
           "overview":"A man's mission.","backdrop_path":"/jawan_bd.jpg"},
          {"id":743563,"media_type":"movie","adult":false,"original_language":"ta",
           "original_title":"\u0BB5\u0BBF\u0B95\u0BCD\u0BB0\u0BAE\u0BCD",
           "title":"Vikram","release_date":"2022-06-02","genre_ids":[28,80,53],
           "popularity":27.7,"vote_average":8.0,"poster_path":"/vikram.jpg","video":false,
           "overview":"A special cell hunts drug networks.","backdrop_path":"/vikram_bd.jpg"},
          {"id":1234139,"media_type":"movie","adult":false,"original_language":"ta",
           "original_title":"\u0B9C\u0BC6\u0BAF\u0BBF\u0BB2\u0BB0\u0BCD \u0032",
           "title":"Jailer 2","release_date":"2026-10-14","genre_ids":[28,35],
           "popularity":9.9,"vote_average":6.9,"poster_path":"/jailer2.jpg","video":false,
           "overview":"Sequel.","backdrop_path":"/jailer2_bd.jpg"},
          {"id":5157,"media_type":"tv","name":"Ultraman Leo","original_name":"\u30A6\u30EB\u30BF\u30E9\u30DE\u30F3\u30EC\u30AA",
           "original_language":"ja","first_air_date":"1974-04-12","genre_ids":[10759,18],
           "vote_average":8.0,"poster_path":"/ultra_p.jpg","popularity":11.4,"overview":"Ultraman series."}
        ],"total_results":7}
    """.trimIndent()

    /**
     * Exact TMDB `/search/multi` page-1 ORDER for query "Leo" (page-probe,
     * PR #22 comment 7777943420): the animated "Leo" (1075794, 2023-11-17)
     * precedes Vijay's "Leo" (949229, 2023-09-18) at index 4. The lossy
     * title+year dedup used to discard 949229 here; both must now survive.
     */
    private val leoProbeOrderPage = """
        {"page":1,"results":[
          {"id":5157,"media_type":"tv","name":"Ultraman Leo",
           "original_name":"ウルトラマンレオ","original_language":"ja",
           "first_air_date":"1974-04-12","genre_ids":[10759,18],
           "vote_average":8.0,"poster_path":"/ultra_p.jpg","popularity":11.4672,
           "overview":"Ultraman series."},
          {"adult":false,"backdrop_path":"/leoa_bd.jpg","genre_ids":[16,35],"id":1075794,
           "original_language":"en","original_title":"Leo",
           "overview":"Animated coming-of-age.","popularity":5.3622,
           "poster_path":"/leoa_p.jpg","release_date":"2023-11-17","title":"Leo",
           "video":false,"vote_average":7.4,"vote_count":50,"media_type":"movie"},
          {"id":81840,"media_type":"tv","name":"Léo",
           "original_name":"Léo","original_language":"fr",
           "first_air_date":"2018-11-15","genre_ids":[35],
           "vote_average":7.0,"poster_path":"/leo_fr.jpg","popularity":8.4254,
           "overview":"French series."},
          {"id":16913,"media_type":"tv","name":"George & Leo",
           "original_name":"George & Leo","original_language":"en",
           "first_air_date":"1997-09-15","genre_ids":[35],
           "vote_average":6.5,"poster_path":"/gl.jpg","popularity":9.5282,
           "overview":"Sitcom."},
          {"adult":false,"backdrop_path":"/leo_bd.jpg","genre_ids":[28,80,12],"id":949229,
           "original_language":"ta","original_title":"\u0BB2\u0BBF\u0BAF\u0BCB",
           "overview":"Leo is on the run from a dangerous gang.","popularity":3.5333,
           "poster_path":"/leo_p.jpg","release_date":"2023-09-18","title":"Leo",
           "video":false,"vote_average":7.0,"vote_count":100,"media_type":"movie"}
        ],"total_results":18}
    """.trimIndent()

    /**
     * Exact TMDB `/search/multi` page-1 order for query "Beast" (same probe):
     * Vijay's "Beast" (760741, 2022-08-11) sits at index 7 behind a different
     * 2026 "Beast", a "The Beast" and TV entries; a person result trails the
     * page. The whole page must flow through the global pipeline untouched.
     */
    private val beastProbeOrderPage = """
        {"page":1,"results":[
          {"adult":false,"genre_ids":[28,12,18],"id":1263337,
           "original_language":"en","original_title":"Heart of the Beast",
           "popularity":54.446,"poster_path":"/hotb.jpg","release_date":"2026-09-23",
           "title":"Heart of the Beast","video":false,"vote_average":7.2,
           "vote_count":120,"media_type":"movie"},
          {"id":249522,"media_type":"tv","name":"Beast Games","original_name":"Beast Games",
           "original_language":"en","first_air_date":"2024-12-19","genre_ids":[10764],
           "vote_average":7.1,"poster_path":"/bg_p.jpg","popularity":14.7495,
           "overview":"Games."},
          {"id":44606,"media_type":"tv","name":"Beauty and the Beast",
           "original_name":"Beauty and the Beast","original_language":"en",
           "first_air_date":"2012-10-11","genre_ids":[18,10759],
           "vote_average":8.2,"poster_path":"/batb.jpg","popularity":24.4922,
           "overview":"Series."},
          {"id":958,"media_type":"tv","name":"Beast Wars: Transformers",
           "original_name":"Beast Wars: Transformers","original_language":"en",
           "first_air_date":"1996-04-22","genre_ids":[16,10759],
           "vote_average":8.0,"poster_path":"/bw.jpg","popularity":16.2912,
           "overview":"Animated series."},
          {"adult":false,"genre_ids":[27,878],"id":1185344,
           "original_language":"en","original_title":"The Beast",
           "popularity":13.0067,"poster_path":"/tb26.jpg","release_date":"2026-10-08",
           "title":"The Beast","video":false,"vote_average":6.9,
           "vote_count":40,"media_type":"movie"},
          {"adult":false,"genre_ids":[28,12],"id":1292415,
           "original_language":"en","original_title":"Beast",
           "popularity":7.3368,"poster_path":"/beast26.jpg","release_date":"2026-04-10",
           "title":"Beast","video":false,"vote_average":6.1,
           "vote_count":30,"media_type":"movie"},
          {"adult":false,"genre_ids":[10751,18],"id":10020,
           "original_language":"en","original_title":"Beauty and the Beast",
           "popularity":17.5898,"poster_path":"/batb91.jpg","release_date":"1991-10-22",
           "title":"Beauty and the Beast","video":false,"vote_average":7.6,
           "vote_count":9000,"media_type":"movie"},
          {"adult":false,"backdrop_path":"/beast_bd.jpg","genre_ids":[28,35,12],"id":760741,
           "original_language":"en","original_title":"Beast",
           "overview":"A lone former RAW agent fights a group of armed mercenaries.",
           "popularity":5.5742,"poster_path":"/beast_p.jpg","release_date":"2022-08-11",
           "title":"Beast","video":false,"vote_average":6.4,"vote_count":80,
           "media_type":"movie"},
          {"id":2995934,"media_type":"person","name":"Beast","profile_path":"/p.jpg",
           "known_for_department":"Acting","popularity":0.2173}
        ],"total_results":19}
    """.trimIndent()

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun jsonResponse(request: Request, code: Int, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    /** Client whose responder is chosen from the decoded `query` parameter. */
    private fun clientResponding(responder: (String) -> Pair<Int, String>): TavroHttp =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val q = chain.request().url.queryParameter("query") ?: ""
                val (code, body) = responder(q)
                jsonResponse(chain.request(), code, body)
            }
            .build()
            .asTavroHttp()

    private fun leoPluginItem(id: String = "tmdb:949229", title: String = "Leo"): MediaItem =
        MediaItem(
            id = id,
            title = title,
            url = "plugin://$id",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2023,
            provider = "FixturePlugin",
        )

    private fun pluginRegistryReturning(items: List<MediaItem>): PluginRegistry {
        val registry = PluginRegistry()
        registry.registerPlugin(
            object : UniversalPlugin {
                override val name = "FixturePlugin"
                override val mainUrl = "https://fixture.local"
                override val supportedTypes = setOf(MediaType.MOVIE)

                override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()

                override suspend fun search(query: String): List<MediaItem> = items

                override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
                    throw UnsupportedOperationException("not used")

                override suspend fun getStreamLinks(episodeData: String): StreamResult =
                    throw UnsupportedOperationException("not used")
            }
        )
        return registry
    }

    // ── 1. Leo / Beast: raw-response parse + classification ──────────────────

    @Test
    fun leoTamilMovieReturnsAsMoviePreservingTamilOriginalTitle() = runBlocking {
        val items = TmdbBridge.searchMultiDetailed(
            clientResponding { 200 to leoPage },
            "Leo",
        )

        assertFalse("a healthy TMDB answer must not be flagged failed", items.failed)
        val leo = items.items.firstOrNull { it.id == "949229" }
        assertNotNull("Leo (2023) id 949229 must be present in results", leo)
        leo!!
        assertEquals(MediaType.MOVIE, leo.type)
        assertEquals("Leo", leo.title)
        assertEquals(2023, leo.year)
        assertEquals("2023-09-18", leo.releaseDate)
        assertEquals("tmdb", leo.provider)
        assertEquals("https://image.tmdb.org/t/p/w780/leo_p.jpg", leo.posterUrl)
        // Original-language (Tamil) title preserved as an alternate title.
        assertTrue(
            "Tamil original_title must be preserved in altTitles, got ${leo.altTitles}",
            leo.altTitles.any { it.codePoints().toArray().contentEquals(intArrayOf(0xBB2, 0xBBF, 0xBAF, 0xBCB)) },
        )
        // Same-title animated movie must ALSO survive (no title-based filtering).
        assertTrue(items.items.any { it.id == "1075794" && it.type == MediaType.MOVIE })
        // TV and person entries classified/skipped correctly.
        val ultraman = items.items.firstOrNull { it.id == "5157" }
        assertNotNull("TV entry must be parsed", ultraman)
        assertEquals(MediaType.TV_SERIES, ultraman!!.type)
        assertTrue("person results must be skipped", items.items.none { it.id == "900001" })
    }

    @Test
    fun beast2022ReturnsAsMovieAndBeastGamesAsTv() = runBlocking {
        val result = TmdbBridge.searchMultiDetailed(
            clientResponding { 200 to beastPage },
            "Beast",
        )

        assertFalse(result.failed)
        val beast = result.items.firstOrNull { it.id == "760741" }
        assertNotNull("Beast (2022) id 760741 must be present", beast)
        beast!!
        assertEquals(MediaType.MOVIE, beast.type)
        assertEquals("Beast", beast.title)
        assertEquals(2022, beast.year)
        assertEquals("2022-08-11", beast.releaseDate)

        val games = result.items.firstOrNull { it.id == "249522" }
        assertNotNull(games)
        assertEquals("TV series must stay TV, not MOVIE/ANIME", MediaType.TV_SERIES, games!!.type)
    }

    @Test
    fun tamilMovieWithActionGenresNeverClassifiedAsTvOrAnime() = runBlocking {
        val result = TmdbBridge.searchMultiDetailed(
            clientResponding { 200 to leoPage },
            "Leo",
        )
        // Only the anime rule can produce ANIME (tv + genre 16 + ja); a ta-language
        // movie must be MOVIE even with action/crime/adventure genre ids.
        assertTrue(result.items.filter { it.id == "949229" }.all { it.type == MediaType.MOVIE })
        assertTrue(result.items.none { it.type == MediaType.ANIME })
    }

    @Test
    fun japaneseAnimatedTvStillClassifiedAsAnimeRegressionGuard() = runBlocking {
        val result = TmdbBridge.searchMultiDetailed(
            clientResponding { 200 to animeTvPage },
            "anime show",
        )
        val anime = result.items.firstOrNull { it.id == "999001" }
        assertNotNull(anime)
        assertEquals(MediaType.ANIME, anime!!.type)
    }

    // ── 2. Correct TMDB request parameters ───────────────────────────────────

    @Test
    fun searchRequestUsesMultiEndpointAdultFilterAndLanguage() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.toString())
                jsonResponse(chain.request(), 200, leoPage)
            }
            .build()

        TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Leo", apiKey = "test-key")

        assertEquals(1, requested.size)
        val url = requested.first()
        assertTrue("must hit /search/multi: $url", url.contains("/search/multi?"))
        assertTrue("query must be URL-encoded: $url", url.contains("query=Leo"))
        assertTrue("include_adult=false required: $url", url.contains("include_adult=false"))
        assertTrue("explicit language=en-US required: $url", url.contains("language=en-US"))
        assertTrue("configured API key must be sent: $url", url.contains("api_key=test-key"))
    }

    @Test
    fun titlePlusYearQueryIsForwardedVerbatim() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.queryParameter("query") ?: "")
                jsonResponse(chain.request(), 200, leoPage)
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Leo 2023")
        assertFalse(result.failed)
        assertTrue(result.items.any { it.id == "949229" })
        assertEquals(listOf("Leo 2023"), requested.toList())
    }

    // ── 3. Failure signaling (root cause: keyless 401 used to look like Empty) ─

    @Test
    fun http401ReportsFailureInsteadOfGenuineEmpty() = runBlocking {
        val client = clientResponding { 401 to invalidKeyBody }

        val detailed = TmdbBridge.searchMultiDetailed(client, "Leo", apiKey = "")
        assertTrue("HTTP 401 must be flagged failed", detailed.failed)
        assertTrue("no items on failure without cache", detailed.items.isEmpty())

        // Back-compat wrapper keeps returning a plain (empty) list.
        val legacy = TmdbBridge.searchMulti(client, "Leo", apiKey = "")
        assertTrue(legacy.isEmpty())
    }

    @Test
    fun http500ReportsFailureAndDoesNotTriggerQueryFallback() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.queryParameter("query") ?: "")
                jsonResponse(chain.request(), 500, "Internal Server Error")
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Leo (2023)")
        assertTrue(result.failed)
        assertTrue(result.items.isEmpty())
        assertEquals(
            "HTTP failures must not retry with a rewritten query",
            listOf("Leo (2023)"),
            requested.toList(),
        )
    }

    @Test
    fun genuineEmptyAnswerStaysEmptyWithFailedFalse() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.queryParameter("query") ?: "")
                jsonResponse(chain.request(), 200, emptyPage)
            }
            .build()

        // Multi-word query without year/parentheses noise → no fallback rewrite.
        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Thalapathy Leo")
        assertFalse("200 + empty results is a genuine no-match, not a failure", result.failed)
        assertTrue(result.items.isEmpty())
        assertEquals(listOf("Thalapathy Leo"), requested.toList())
    }

    // ── 4. Sensible fallback query ───────────────────────────────────────────

    @Test
    fun simplifySearchQueryStripsParentheticalsAndYears() {
        assertEquals("Leo", TmdbBridge.simplifySearchQuery("Leo (2023)"))
        assertEquals("Beast", TmdbBridge.simplifySearchQuery("Beast 2022"))
        assertEquals("Thalapathy Leo", TmdbBridge.simplifySearchQuery("Thalapathy Leo (2023)"))
        // No noise to strip → null (caller must not retry).
        assertEquals(null, TmdbBridge.simplifySearchQuery("Thalapathy Leo"))
        assertEquals(null, TmdbBridge.simplifySearchQuery("Leo"))
        // Never simplify into a too-short or empty query.
        assertEquals(null, TmdbBridge.simplifySearchQuery("(2023)"))
    }

    @Test
    fun noisyQueryFallsBackToSimplifiedQueryAndFindsLeo() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val q = chain.request().url.queryParameter("query") ?: ""
                requested.add(q)
                val body = if (q == "Leo (2023)") emptyPage else leoPage
                jsonResponse(chain.request(), 200, body)
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Leo (2023)")
        assertFalse(result.failed)
        assertTrue("fallback must find Leo id 949229", result.items.any { it.id == "949229" })
        assertEquals(listOf("Leo (2023)", "Leo"), requested.toList())
    }

    @Test
    fun noisyYearQueryFallsBackAndFindsBeast() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val q = chain.request().url.queryParameter("query") ?: ""
                requested.add(q)
                val body = if (q == "Beast 2022") emptyPage else beastPage
                jsonResponse(chain.request(), 200, body)
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Beast 2022")
        assertFalse(result.failed)
        assertTrue(result.items.any { it.id == "760741" })
        assertEquals(listOf("Beast 2022", "Beast"), requested.toList())
    }

    // ── 5. Empty-cache recovery (empty answers are never cached) ─────────────

    @Test
    fun emptyAnswerIsNotCachedAndNextSuccessRecovers() = runBlocking {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val attempt = calls.incrementAndGet()
                // "Thalapathy Leo" has no simplifiable noise → no fallback rewrite,
                // so each call is exactly one HTTP attempt.
                val body = if (attempt == 1) emptyPage else leoPage
                jsonResponse(chain.request(), 200, body)
            }
            .build()

        val first = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Thalapathy Leo")
        assertTrue(first.items.isEmpty())
        assertFalse(first.failed)

        val second = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Thalapathy Leo")
        assertTrue(
            "a previously-empty query must re-request and recover when TMDB has results",
            second.items.any { it.id == "949229" },
        )
        assertEquals("empty answers must never be cached", 2, calls.get())
    }

    @Test
    fun healthyAnswerIsServedFromCacheWithoutRepeatingTheRequest() = runBlocking {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls.incrementAndGet()
                jsonResponse(chain.request(), 200, leoPage)
            }
            .build()

        val first = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Leo")
        val second = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Leo")
        assertTrue(first.items.isNotEmpty())
        assertTrue(second.items.isNotEmpty())
        assertEquals("fresh results must be served from cache", 1, calls.get())
    }

    // ── 6. Global pipeline: failure vs partial success vs dedup ──────────────

    @Test
    fun progressiveSearchKeepsPluginResultsWhenTmdbFails() = runBlocking {
        val failingTmdb = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 401, invalidKeyBody) }
            .build()
        val repo = ProviderRepository(pluginRegistryReturning(listOf(leoPluginItem()))).apply {
            metadataClientFactory = { failingTmdb.asTavroHttp() }
        }

        val snapshots = repo.searchGlobalProgressive("Leo").toList()
        val last = snapshots.last()
        assertTrue("TMDB failure must be flagged", last.tmdbFailed)
        assertTrue(
            "provider results must survive a failed TMDB leg",
            last.items.any { it.id == "tmdb:949229" },
        )
        assertFalse(last.isRefining)
    }

    @Test
    fun progressiveSearchFlagsFailureWhenEverySourceComesUpEmpty() = runBlocking {
        val failingTmdb = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 500, "boom") }
            .build()
        val repo = ProviderRepository(pluginRegistryReturning(emptyList())).apply {
            metadataClientFactory = { failingTmdb.asTavroHttp() }
        }

        val snapshots = repo.searchGlobalProgressive("Leo").toList()
        val last = snapshots.last()
        assertTrue(last.tmdbFailed)
        assertTrue(last.items.isEmpty())
        assertFalse("failure must reach the consumer as a final snapshot", last.isRefining)
    }

    @Test
    fun progressiveSearchSuccessIsNotFlaggedFailed() = runBlocking {
        val healthy = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 200, leoPage) }
            .build()
        val repo = ProviderRepository(pluginRegistryReturning(emptyList())).apply {
            metadataClientFactory = { healthy.asTavroHttp() }
        }

        val snapshots = repo.searchGlobalProgressive("Leo").toList()
        val last = snapshots.last()
        assertFalse(last.tmdbFailed)
        assertTrue(last.items.any { it.id == "949229" })
    }

    @Test
    fun deduplicationKeepsTmdbMovieAndDropsPluginDuplicate() = runBlocking {
        val healthy = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 200, leoPage) }
            .build()
        // Plugin echoes the same TMDB id (different providers must not double-list).
        val repo = ProviderRepository(pluginRegistryReturning(listOf(leoPluginItem()))).apply {
            metadataClientFactory = { healthy.asTavroHttp() }
        }

        val items = repo.search("Leo", isGlobal = true)
        val leoCopies = items.filter {
            it.id.removePrefix("tmdb:").removePrefix("tmdb/") == "949229"
        }
        assertEquals("exactly one Leo entry after dedup", 1, leoCopies.size)
        assertEquals("canonical TMDB entry must win", "tmdb", leoCopies.first().provider)
    }

    @Test
    fun nonGlobalSearchStaysScopedToActivePlugin() = runBlocking {
        val repo = ProviderRepository(pluginRegistryReturning(listOf(leoPluginItem())))
        val items = repo.search("Leo", isGlobal = false)
        assertEquals(listOf("tmdb:949229"), items.map { it.id })
        assertEquals(listOf("FixturePlugin"), items.map { it.provider })
    }

    // ── Regional-language coverage (probe-verified fixtures) ─────────────────

    @Test
    fun regionalRomanizedQueriesResolveToCorrectMovies() = runBlocking {
        val result = TmdbBridge.searchMultiDetailed(
            clientResponding { 200 to regionalPage },
            "Manjummel Boys",
        )
        assertFalse(result.failed)

        // Malayalam
        val manjummel = result.items.firstOrNull { it.id == "1069945" }
        assertNotNull("Manjummel Boys must be present", manjummel)
        assertEquals(MediaType.MOVIE, manjummel!!.type)
        assertEquals(2024, manjummel.year)
        assertEquals("2024-02-22", manjummel.releaseDate)
        // Original Malayalam title preserved (exact probe codepoints incl. ZWJ).
        val expectedMalayalam = "\u0D2E\u0D1E\u0D4D\u0D1E\u0D41\u0D2E\u0D4D\u0D2E\u0D32\u0D4D\u200D\u0020\u0042\u004F\u0059\u0053"
        assertTrue(
            "Malayalam original title must be preserved as an alternate title",
            manjummel.altTitles.any {
                it.codePoints().toArray().contentEquals(expectedMalayalam.codePoints().toArray())
            },
        )

        // Kannada, Telugu, Hindi, Tamil — all movie-typed, none dropped.
        for (id in listOf("858485", "579974", "872906", "743563", "1234139")) {
            val m = result.items.firstOrNull { it.id == id }
            assertNotNull("regional movie $id must be present", m)
            assertEquals(MediaType.MOVIE, m!!.type)
        }
        // TV entry still classified as TV inside a mixed regional page.
        assertEquals(MediaType.TV_SERIES, result.items.first { it.id == "5157" }.type)
    }

    @Test
    fun malayalamNativeScriptQueryIsForwardedIntactAndMatches() = runBlocking {
        // Exact native-script query with the probe's Malayalam codepoints
        // (U+0D2E…U+200D U+0020 BOYS) — never re-typed glyphs.
        val nativeQuery = "\u0D2E\u0D1E\u0D4D\u0D1E\u0D41\u0D2E\u0D4D\u0D2E\u0D32\u0D4D\u200D\u0020\u0042\u004F\u0059\u0053"
        val seenQueries = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                seenQueries.add(chain.request().url.queryParameter("query") ?: "")
                jsonResponse(chain.request(), 200, regionalPage)
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), nativeQuery)
        assertFalse(result.failed)
        assertEquals(listOf(nativeQuery), seenQueries.toList())
        assertTrue("native-script query must find Manjummel Boys", result.items.any { it.id == "1069945" })
    }

    @Test
    fun thalapathyLeoResolvesToLeo2023Movie() = runBlocking {
        // Probe: "Thalapathy Leo" → total 1 → movie id 949229.
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.queryParameter("query") ?: "")
                jsonResponse(chain.request(), 200, leoPage)
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Thalapathy Leo")
        assertFalse(result.failed)
        assertTrue("Thalapathy Leo must resolve to the 2023 movie", result.items.any { it.id == "949229" })
        assertEquals(listOf("Thalapathy Leo"), requested.toList())
    }

    @Test
    fun titlePlusYearQueriesResolveAcrossLanguages() = runBlocking {
        // "Vikram 2022" style queries keep the year and still hit the fixture.
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.queryParameter("query") ?: "")
                jsonResponse(chain.request(), 200, regionalPage)
            }
            .build()

        val result = TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Kantara 2022")
        assertFalse(result.failed)
        assertTrue(result.items.any { it.id == "858485" })
        assertEquals(listOf("Kantara 2022"), requested.toList())
    }

    // ── 8. Page-order regression (probe 7777943420): the two reported Vijay
    //       movies must survive the FULL pipeline in TMDB's exact order ─────

    @Test
    fun leoProbeOrderKeepsBoth2023LeosThroughTheGlobalPipeline() = runBlocking {
        val healthy = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 200, leoProbeOrderPage) }
            .build()
        val repo = ProviderRepository(pluginRegistryReturning(emptyList())).apply {
            metadataClientFactory = { healthy.asTavroHttp() }
        }

        val items = repo.search("Leo", isGlobal = true)

        assertTrue(
            "Vijay's Leo (949229) must survive when the animated Leo (1075794) precedes it",
            items.any { it.id == "949229" },
        )
        assertTrue(
            "the earlier same-title film must also stay — no title-based filtering",
            items.any { it.id == "1075794" },
        )
        assertEquals(
            "two distinct 2023 movies titled Leo must both render",
            2,
            items.count { it.title == "Leo" && it.type == MediaType.MOVIE },
        )
        // Same-title works with different years/types all remain distinct rows.
        assertTrue(items.any { it.id == "5157" && it.type == MediaType.TV_SERIES })
        assertTrue(items.any { it.id == "16913" && it.type == MediaType.TV_SERIES })
    }

    @Test
    fun progressiveLeoProbeOrderKeepsBothLeosInFinalSnapshot() = runBlocking {
        val healthy = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 200, leoProbeOrderPage) }
            .build()
        val repo = ProviderRepository(pluginRegistryReturning(emptyList())).apply {
            metadataClientFactory = { healthy.asTavroHttp() }
        }

        val snapshots = repo.searchGlobalProgressive("Leo").toList()
        val last = snapshots.last()

        assertFalse(last.tmdbFailed)
        assertFalse(last.isRefining)
        assertTrue(
            "progressive final snapshot must keep Vijay's Leo (949229)",
            last.items.any { it.id == "949229" },
        )
        assertTrue(
            "progressive final snapshot must keep the earlier same-title film (1075794)",
            last.items.any { it.id == "1075794" },
        )
        // Every progressive emission must already respect the rule (first + final send).
        assertTrue(snapshots.all { snap -> snap.items.count { it.id == "949229" } <= 1 })
    }

    @Test
    fun beastProbeOrderKeepsVijayBeastThroughTheGlobalPipeline() = runBlocking {
        val healthy = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain.request(), 200, beastProbeOrderPage) }
            .build()
        val repo = ProviderRepository(pluginRegistryReturning(emptyList())).apply {
            metadataClientFactory = { healthy.asTavroHttp() }
        }

        val items = repo.search("Beast", isGlobal = true)

        assertTrue(
            "Vijay's Beast (760741) must be present for the exact query \"Beast\"",
            items.any { it.id == "760741" },
        )
        assertTrue(
            "the distinct 2026 Beast (1292415) must also stay",
            items.any { it.id == "1292415" },
        )
        assertEquals(
            "two distinct movies titled Beast must both render",
            2,
            items.count { it.title == "Beast" && it.type == MediaType.MOVIE },
        )
        assertTrue("person results must be skipped", items.none { it.id == "2995934" })
        assertTrue(items.any { it.id == "249522" && it.type == MediaType.TV_SERIES })
    }

    @Test
    fun searchRequestHasNoRegionOrOriginalLanguageRestriction() = runBlocking {
        val requested = CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requested.add(chain.request().url.toString())
                jsonResponse(chain.request(), 200, beastPage)
            }
            .build()

        TmdbBridge.searchMultiDetailed(client.asTavroHttp(), "Beast", apiKey = "test-key")

        assertEquals(1, requested.size)
        val url = requested.first()
        assertFalse("no region filter may be sent: $url", url.contains("region="))
        assertFalse(
            "no original-language filter may restrict discovery: $url",
            url.contains("with_original_language"),
        )
        assertEquals(
            "language=en-US is a translation preference, the only language param allowed",
            1,
            Regex("language=").findAll(url).count(),
        )
        assertTrue(url.contains("language=en-US"))
    }

    @Test
    fun snapshotsFromOlderSchemaVersionsAreIgnoredAndFreshOnesRoundTrip() = runBlocking {
        val tempDir = Files.createTempDirectory("search_schema_test").toFile()
        try {
            TmdbBridge.clearCachesForTesting()
            TmdbBridge.initDiskCache(tempDir)
            val calls = AtomicInteger(0)
            val healthy = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    calls.incrementAndGet()
                    jsonResponse(chain.request(), 200, leoProbeOrderPage)
                }
                .build()

            val first = TmdbBridge.searchMultiDetailed(healthy.asTavroHttp(), "Leo")
            assertTrue(first.items.any { it.id == "949229" })
            assertEquals(1, calls.get())

            // Move this build's snapshot to the PRE-SCHEMA filename (plain
            // SHA-256 of the query) to emulate a file left behind by an older
            // app version — only the schema prefix distinguishes the two.
            val searchDir = File(tempDir, "${TmdbBridge.DISK_CACHE_DIR_NAME}/search")
            val written = searchDir.listFiles()?.singleOrNull()
            assertNotNull("exactly one snapshot must have been written", written)
            val oldStyleFile = File(
                searchDir,
                MessageDigest.getInstance("SHA-256")
                    .digest("leo".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) } + ".json",
            )
            assertTrue("rename must emulate an old-schema file", written!!.renameTo(oldStyleFile))
            assertTrue(oldStyleFile.exists())
            assertEquals(1, searchDir.listFiles()!!.size)

            // Simulate process restart: RAM cache gone, disk re-attached.
            TmdbBridge.clearCachesForTesting()
            TmdbBridge.initDiskCache(tempDir)

            TmdbBridge.searchMultiDetailed(healthy.asTavroHttp(), "Leo")
            assertEquals(
                "an old-schema snapshot must be ignored: the query must hit the network again",
                2,
                calls.get(),
            )

            // The new-schema snapshot written by that fetch round-trips from disk.
            TmdbBridge.clearCachesForTesting()
            TmdbBridge.initDiskCache(tempDir)
            val third = TmdbBridge.searchMultiDetailed(healthy.asTavroHttp(), "Leo")
            assertEquals("new-schema snapshots must be served from disk", 2, calls.get())
            assertTrue(third.items.any { it.id == "949229" })
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
