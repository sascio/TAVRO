package com.tavro.core.repository

import com.tavro.core.network.asTavroHttp

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.util.TmdbBridge
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Regression for the Phase-4 defect (parity doc D4): `fetchEnrichedDetails` must never
 * treat an AniList/MAL *source* id as a TMDB id when the AniZip pre-resolve yields no
 * mapping — that opened an unrelated TMDB details page reachable from the rec-rail.
 * An unmapped id must return null so `getDetails` surfaces the honest AniList fallback;
 * a mapped id must keep enriching through the AniZip-provided TMDB id.
 *
 * Unique anilist ids per test: `aniZipCache` is not cleared by
 * `TmdbBridge.clearCachesForTesting()`.
 */
class AniListDetailsFallbackTest {

    private val requestedUrls = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
        requestedUrls.clear()
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
    }

    private fun clientWith(handler: (String) -> Pair<Int, String>): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrls.add(url)
                val (code, body) = handler(url)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Not Found")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    @Test
    fun anilistIdWithoutTmdbMapping_neverFetchesUnrelatedTmdbEntity() = runBlocking {
        val client = clientWith { _ -> 404 to "{}" }
        val result = TmdbBridge.fetchEnrichedDetails(
            client = client.asTavroHttp(),
            tmdbId = "anilist:999999991",
            isTv = false,
            providerName = "tmdb",
            apiKey = "",
        )
        assertNull("unmapped AniList id must return null, not a wrong-entity TMDB page", result)
        assertTrue("AniZip pre-resolve must still be attempted", requestedUrls.any { it.contains("api.ani.zip") })
        assertTrue(
            "zero TMDB entity fetches allowed for an unmapped source id",
            requestedUrls.none { it.contains("themoviedb.org") },
        )
    }

    @Test
    fun anilistIdWithAniZipMapping_stillEnrichesThroughMappedTmdbId() = runBlocking {
        val client = clientWith { url ->
            when {
                url.contains("api.ani.zip") ->
                    200 to """{"mappings":{"anilist_id":999999992,"mal_id":1,"themoviedb_id":"603"}}"""
                url.contains("themoviedb.org") && url.contains("/movie/603") ->
                    200 to TMDB_MOVIE_JSON
                else -> 404 to "{}"
            }
        }
        val result = TmdbBridge.fetchEnrichedDetails(
            client = client.asTavroHttp(),
            tmdbId = "anilist:999999992",
            isTv = false,
            providerName = "tmdb",
            apiKey = "test-key",
        )
        assertNotNull("mapped id must still enrich via TMDB", result)
        assertEquals("603", result!!.tmdbId)
        assertTrue(
            "mapped path must fetch the AniZip-provided TMDB id",
            requestedUrls.any { it.contains("themoviedb.org") && it.contains("/movie/603") },
        )
    }

    @Test
    fun getDetails_unmappedAnilistId_returnsHonestFallbackWithoutTmdb() = runBlocking {
        val client = clientWith { _ -> 404 to "{}" }
        val repo = ProviderRepository(PluginRegistry()).apply { metadataClientFactory = { client.asTavroHttp() } }
        val detail = repo.getDetails(
            mediaItem = MediaItem(
                id = "anilist:999999993",
                title = "Honest Anime",
                url = "https://anilist.co/anime/999999993",
                posterUrl = "https://anilist.co/cover.jpg",
                type = MediaType.ANIME,
                year = 2024,
                provider = "anilist",
            ),
            providerName = null,
        )
        assertEquals("anilist:999999993", detail.id)
        assertEquals("Honest Anime", detail.title)
        assertEquals("https://anilist.co/anime/999999993", detail.url)
        assertEquals("https://anilist.co/cover.jpg", detail.posterUrl)
        assertEquals(2024, detail.year)
        assertEquals("No synopsis available.", detail.synopsis)
        assertNull("no score without enrichment", detail.anilistScore)
        assertTrue(
            "zero TMDB entity fetches allowed on the honest path",
            requestedUrls.none { it.contains("themoviedb.org") },
        )
    }

    private companion object {
        /** Minimal TMDB movie payload — genres/language keep `isContentAnime` false so the
         *  mapped-path test exercises only AniZip + TMDB, never AniList transport. */
        val TMDB_MOVIE_JSON = """
            {
              "id": 603,
              "title": "The Matrix",
              "original_title": "The Matrix",
              "poster_path": "/p.jpg",
              "backdrop_path": "/b.jpg",
              "overview": "Test overview",
              "vote_average": 8.7,
              "runtime": 136,
              "release_date": "1999-03-30",
              "original_language": "en",
              "genres": [{"id": 28, "name": "Action"}, {"id": 878, "name": "Science Fiction"}],
              "external_ids": {"imdb_id": "tt0133093"},
              "credits": {"cast": [], "crew": []},
              "videos": {"results": []},
              "recommendations": {"results": []},
              "images": {"logos": []}
            }
        """.trimIndent()
    }
}
