package com.tavro.core.repository

import com.tavro.core.addons.AddonHttpResult
import com.tavro.core.addons.CatalogMetadataMediator
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.model.StreamResult
import com.tavro.core.model.UniversalPlugin
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.util.TmdbBridge
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Regression tests for the search empty-cache bug: an empty or TMDB-failed
 * global search used to be cached for 24h (with the failure flag dropped),
 * so Retry kept replaying "No results" long after the failure cleared.
 *
 * Policy now: failed results are never cached (partial plugin-filled ones
 * included), genuine empty answers get a short TTL, successes keep 24h.
 */
class SearchCacheFixTest {

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
        CatalogMetadataMediator.resetStateForTesting()
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
        CatalogMetadataMediator.resetStateForTesting()
    }

    private val leoPage = """
        {"page":1,"results":[
          {"adult":false,"backdrop_path":"/leo_bd.jpg","genre_ids":[28,80,12],"id":949229,
           "original_language":"ta","original_title":"Leo",
           "overview":"Leo is on the run from a dangerous gang.","popularity":3.5333,
           "poster_path":"/leo_p.jpg","release_date":"2023-09-18","title":"Leo",
           "video":false,"vote_average":7.0,"vote_count":100,"media_type":"movie"}
        ],"total_results":1}
    """.trimIndent()

    private val emptyPage = """{"page":1,"results":[],"total_results":0}"""

    /** TMDB leg whose answer flips per attempt; counts /search/multi calls only. */
    private class FlippingTmdb(
        private val answers: List<Pair<Int, String>>,
    ) {
        val searchCalls = AtomicInteger(0)
        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val (code, body) = if (request.url.encodedPath.contains("/search/multi")) {
                    val attempt = searchCalls.incrementAndGet()
                    answers[(attempt - 1).coerceAtMost(answers.lastIndex)]
                } else {
                    404 to ""
                }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    }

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

    private fun repoWith(tmdb: FlippingTmdb, pluginItems: List<MediaItem> = emptyList()) =
        ProviderRepository(pluginRegistryReturning(pluginItems)).apply {
            metadataClientFactory = { tmdb.client }
            // Primary addon + typo-suggestion legs: deterministic empty, so
            // the TMDB leg is the only variable under test.
            addonHttpGet = { AddonHttpResult(404, "") }
            suggestionHttpGet = { AddonHttpResult(0, "") }
        }

    private fun leoPluginItem() = MediaItem(
        id = "plugin:leo",
        title = "Leo",
        url = "plugin://leo",
        posterUrl = null,
        type = MediaType.MOVIE,
        year = 2023,
        provider = "FixturePlugin",
    )

    // ── TTL policy ────────────────────────────────────────────────────────

    @Test
    fun cacheTtlPolicy_failedNeverCached_emptyShort_successLong() {
        assertNull("failed + empty must not be cached", searchCacheTtlMs(0, tmdbFailed = true))
        assertNull("failed + partial items must not be cached", searchCacheTtlMs(3, tmdbFailed = true))
        assertEquals(SEARCH_EMPTY_CACHE_TTL_MS, searchCacheTtlMs(0, tmdbFailed = false))
        assertTrue(
            "empty TTL must be minutes, not a day",
            SEARCH_EMPTY_CACHE_TTL_MS in 1..(15L * 60L * 1000L),
        )
        assertEquals(SEARCH_CACHE_TTL_MS, searchCacheTtlMs(3, tmdbFailed = false))
    }

    // ── Progressive search ────────────────────────────────────────────────

    @Test
    fun progressiveFailureIsNotCached_retryRecoversWhenTmdbHeals() = runBlocking {
        val tmdb = FlippingTmdb(listOf(500 to "boom", 200 to leoPage))
        val repo = repoWith(tmdb)

        val first = repo.searchGlobalProgressive("Leo").toList().last()
        assertTrue(first.tmdbFailed)
        assertTrue(first.items.isEmpty())

        // The Retry path: same query must re-run the legs, not replay cache.
        val second = repo.searchGlobalProgressive("Leo").toList().last()
        assertFalse("recovered search must not be flagged failed", second.tmdbFailed)
        assertTrue(
            "retry after failure must find results once TMDB heals",
            second.items.any { it.id == "949229" },
        )
        assertEquals("failure must not be served from cache", 2, tmdb.searchCalls.get())
    }

    @Test
    fun progressivePartialFailureIsNotCached_retryGetsCompleteResult() = runBlocking {
        val tmdb = FlippingTmdb(listOf(500 to "boom", 200 to leoPage))
        val repo = repoWith(tmdb, pluginItems = listOf(leoPluginItem()))

        val first = repo.searchGlobalProgressive("Leo").toList().last()
        assertTrue(first.tmdbFailed)
        assertTrue("plugin results still render", first.items.isNotEmpty())

        val second = repo.searchGlobalProgressive("Leo").toList().last()
        assertFalse(second.tmdbFailed)
        assertTrue(
            "retry must re-query TMDB and merge the canonical entry",
            second.items.any { it.id == "949229" },
        )
        assertEquals(2, tmdb.searchCalls.get())
    }

    @Test
    fun progressiveGenuineEmptyIsShortCached_notFlaggedFailed() = runBlocking {
        val tmdb = FlippingTmdb(listOf(200 to emptyPage))
        val repo = repoWith(tmdb)

        val first = repo.searchGlobalProgressive("Zxqwv Nonexistent").toList().last()
        assertFalse(first.tmdbFailed)
        assertTrue(first.items.isEmpty())

        // Immediate repeat is absorbed by the short empty TTL (policy test
        // above pins that TTL to minutes, so this cannot stick for a day).
        val second = repo.searchGlobalProgressive("Zxqwv Nonexistent").toList().last()
        assertFalse(second.tmdbFailed)
        assertTrue(second.items.isEmpty())
        assertEquals(1, tmdb.searchCalls.get())
    }

    @Test
    fun progressiveSuccessIsCached() = runBlocking {
        val tmdb = FlippingTmdb(listOf(200 to leoPage))
        val repo = repoWith(tmdb)

        val first = repo.searchGlobalProgressive("Leo").toList().last()
        val second = repo.searchGlobalProgressive("Leo").toList().last()
        assertTrue(first.items.any { it.id == "949229" })
        assertTrue(second.items.any { it.id == "949229" })
        assertFalse(second.tmdbFailed)
        assertEquals("fresh success must be served from cache", 1, tmdb.searchCalls.get())
    }

    // ── Deep search ───────────────────────────────────────────────────────

    @Test
    fun deepFailureIsFlaggedAndNotCached_retryRecovers() = runBlocking {
        val tmdb = FlippingTmdb(listOf(500 to "boom", 200 to leoPage))
        val repo = repoWith(tmdb)

        val first = repo.searchGlobalDeep("Leo").toList().last()
        assertTrue("deep failure must be flagged, not bare empty", first.tmdbFailed)
        assertTrue(first.items.isEmpty())

        val second = repo.searchGlobalDeep("Leo").toList().last()
        assertFalse(second.tmdbFailed)
        assertTrue(second.items.any { it.id == "949229" })
        assertEquals(2, tmdb.searchCalls.get())
    }

    // ── Non-progressive global search ─────────────────────────────────────

    @Test
    fun globalSearchFailureIsNotCached_retryRecovers() = runBlocking {
        val tmdb = FlippingTmdb(listOf(500 to "boom", 200 to leoPage))
        val repo = repoWith(tmdb)

        val first = repo.search("Leo", isGlobal = true)
        assertTrue(first.isEmpty())

        val second = repo.search("Leo", isGlobal = true)
        assertTrue(second.any { it.id == "949229" })
        assertEquals(2, tmdb.searchCalls.get())
    }
}
