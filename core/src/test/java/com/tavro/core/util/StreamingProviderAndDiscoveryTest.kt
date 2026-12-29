package com.tavro.core.util

import com.tavro.core.model.ContentRegionPreset
import com.tavro.core.model.MediaType
import com.tavro.core.model.StreamingProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.CopyOnWriteArrayList

class StreamingProviderAndDiscoveryTest {

    @Test
    fun indiaRegionReturnsIndianServicesAndPrime119() {
        val list = StreamingProvider.forPresets(listOf(ContentRegionPreset.INDIA_ALL))
        assertTrue(StreamingProvider.ALL in list)
        assertTrue(StreamingProvider.NETFLIX in list)
        assertTrue(StreamingProvider.PRIME_VIDEO in list)
        assertTrue(StreamingProvider.JIOHOTSTAR in list)
        assertTrue(StreamingProvider.SONYLIV in list)
        assertTrue(StreamingProvider.ZEE5 in list)
        assertFalse(StreamingProvider.DISNEY_PLUS in list)
        assertFalse(StreamingProvider.HBO_MAX in list)
        assertFalse(StreamingProvider.HULU in list)
        assertFalse(StreamingProvider.PEACOCK in list)
        assertEquals("119", StreamingProvider.PRIME_VIDEO.tmdbProviderIdsFor("IN"))
        assertEquals("2336", StreamingProvider.JIOHOTSTAR.tmdbProviderIdsFor("IN"))
    }

    @Test
    fun usRegionReturnsUsServicesAndPrime9() {
        val list = StreamingProvider.forPresets(listOf(ContentRegionPreset.UNITED_STATES))
        assertTrue(StreamingProvider.NETFLIX in list)
        assertTrue(StreamingProvider.PRIME_VIDEO in list)
        assertTrue(StreamingProvider.DISNEY_PLUS in list)
        assertTrue(StreamingProvider.HBO_MAX in list)
        assertTrue(StreamingProvider.HULU in list)
        assertTrue(StreamingProvider.PARAMOUNT_PLUS in list)
        assertTrue(StreamingProvider.PEACOCK in list)
        assertFalse(StreamingProvider.JIOHOTSTAR in list)
        assertFalse(StreamingProvider.SONYLIV in list)
        assertFalse(StreamingProvider.ZEE5 in list)
        assertEquals("9", StreamingProvider.PRIME_VIDEO.tmdbProviderIdsFor("US"))
        assertEquals("2303|531|2616", StreamingProvider.PARAMOUNT_PLUS.tmdbProviderIdsFor("US"))
    }

    @Test
    fun providerSpecsEncodePipesAndExcludeSoapsOnTv() {
        val specs = TmdbHomeDiscoveryClient.buildProviderRowSpecs(
            provider = StreamingProvider.PARAMOUNT_PLUS,
            watchRegion = "US"
        )
        assertEquals(6, specs.size)
        assertTrue(specs.all { it.url.contains("with_watch_providers=2303%7C531%7C2616") })
        assertTrue(specs.all { it.url.contains("watch_region=US") })
        assertTrue(specs.all { it.url.contains("with_watch_monetization_types=flatrate") })
        assertTrue(specs.filter { it.forcedType == MediaType.TV_SERIES }.all { it.url.contains("without_genres=10766") })
        val actionSpec = specs.first { it.title.startsWith("Action & Thrillers") }
        assertTrue(actionSpec.url.contains("with_genres=28%7C53"))
        val scifiSpec = specs.first { it.title.startsWith("Sci-Fi & Fantasy") }
        assertTrue(scifiSpec.url.contains("with_genres=878%7C14"))
        val crimeTvSpec = specs.first { it.title.startsWith("Crime & Mystery TV") }
        assertTrue(crimeTvSpec.url.contains("with_genres=80%7C9648"))
    }

    @Test
    fun resolveDiscoverUrlCoversCoreProgressiveAnimeRegionalAndProviderRows() {
        val presets = listOf(ContentRegionPreset.GLOBAL)
        assertNotNull(TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Trending Today", StreamingProvider.ALL, presets))
        assertNotNull(TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Popular Movies", StreamingProvider.ALL, presets))
        assertNotNull(TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Popular TV Shows", StreamingProvider.ALL, presets))
        assertNotNull(TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Action & Adventure", StreamingProvider.ALL, presets))
        val animeHit = TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Trending Anime Series", StreamingProvider.ALL, presets)
        assertNotNull(animeHit)
        assertEquals(MediaType.ANIME, animeHit!!.second)
        val crimeSeriesHit = TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Top Rated Crime Series", StreamingProvider.ALL, presets)
        assertNotNull(crimeSeriesHit)
        assertEquals(MediaType.TV_SERIES, crimeSeriesHit!!.second)
        assertTrue(crimeSeriesHit.first.contains("/discover/tv"))
        assertEquals(null, TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow("Custom Stremio Community Picks", StreamingProvider.ALL, presets))
        assertNotNull(
            TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow(
                "Telugu Blockbusters",
                StreamingProvider.ALL,
                listOf(ContentRegionPreset.INDIA_ALL)
            )
        )
        val netflixHit = TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow(
            "Trending Movies on Netflix",
            StreamingProvider.NETFLIX,
            listOf(ContentRegionPreset.UNITED_STATES)
        )
        assertNotNull(netflixHit)
        assertTrue(netflixHit!!.first.contains("with_watch_providers=8"))
        assertEquals(MediaType.MOVIE, netflixHit.second)
        assertEquals(netflixHit, TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow(
            "Popular Movies on Netflix", StreamingProvider.NETFLIX, listOf(ContentRegionPreset.UNITED_STATES)
        ))
        assertEquals(null, TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow(
            "Popular Movies", StreamingProvider.NETFLIX, presets
        ))
        assertEquals(null, TmdbHomeDiscoveryClient.resolveDiscoverUrlForRow(
            "Trending Today", StreamingProvider.PRIME_VIDEO, presets
        ))
    }

    @Test
    fun indianProviderCatalogAndExpandedPageSendKeyAndPreserveFilters() = runBlocking {
        TmdbBridge.clearCachesForTesting()
        TmdbHomeDiscoveryClient.clearAllCaches()
        CatalogV2Client.resetForTesting()
        val key = "fixture-not-a-real-key"
        val requests = CopyOnWriteArrayList<HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request.url)
            val authenticated = request.url.queryParameter("api_key") == key
            // Simulate the official API: unauthenticated discover requests fail.
            val body = if (authenticated) {
                val region = request.url.queryParameter("watch_region")
                val id = if (region == "US") 99102 else 99101
                """{"results":[{"id":$id,"title":"Fixture $region","name":"Fixture $region","poster_path":"/fixture.jpg","release_date":"2020-01-01","first_air_date":"2020-01-01"}]}"""
            } else {
                """{"status_code":7,"status_message":"Invalid API key"}"""
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(if (authenticated) 200 else 401)
                .message(if (authenticated) "OK" else "Unauthorized")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val presets = listOf(ContentRegionPreset.INDIA_ALL)
        try {
            for (provider in StreamingProvider.forPresets(presets).filter { it != StreamingProvider.ALL }) {
                requests.clear()
                val rows = TmdbHomeDiscoveryClient.fetchProviderHomeRows(provider, presets, client, key)
                assertEquals("All six nonempty rails for ${provider.displayName}", 6, rows.size)
                assertTrue(rows.all { it.title.contains(provider.displayName) && it.items.isNotEmpty() })
                assertEquals(6, requests.size)
                assertTrue(requests.all {
                    it.queryParameterValues("api_key") == listOf(key) &&
                        it.queryParameter("watch_region") == "IN" &&
                        it.queryParameter("with_watch_providers") == provider.tmdbProviderIdsFor("IN")
                })
            }
            requests.clear()
            val usPrime = TmdbHomeDiscoveryClient.fetchProviderHomeRows(
                StreamingProvider.PRIME_VIDEO, listOf(ContentRegionPreset.UNITED_STATES), client, key
            )
            assertEquals(6, usPrime.size)
            assertTrue(usPrime.flatMap { it.items }.all { it.id == "99102" })
            assertEquals(6, requests.size)
            assertTrue(requests.all {
                it.queryParameter("watch_region") == "US" && it.queryParameter("with_watch_providers") == "9"
            })
            requests.clear()
            val indiaPrime = TmdbHomeDiscoveryClient.fetchProviderHomeRows(
                StreamingProvider.PRIME_VIDEO, presets, client, key
            )
            assertTrue(indiaPrime.flatMap { it.items }.all { it.id == "99101" })
            assertTrue(requests.isEmpty())
            val expanded = TmdbHomeDiscoveryClient.fetchMoreItemsForRow(
                "Trending Movies on Netflix", StreamingProvider.NETFLIX, presets, 2, client, key
            )
            assertEquals(1, expanded.size)
            assertEquals(1, requests.size)
            val page = requests.single()
            assertEquals("2", page.queryParameter("page"))
            assertEquals("IN", page.queryParameter("watch_region"))
            assertEquals("8", page.queryParameter("with_watch_providers"))
            assertEquals(listOf(key), page.queryParameterValues("api_key"))
        } finally {
            TmdbHomeDiscoveryClient.clearAllCaches()
            TmdbBridge.clearCachesForTesting()
            CatalogV2Client.resetForTesting()
        }
    }

    @Test
    fun catalogAuthenticationDoesNotLeakKeyOrDuplicateAnExplicitKey() {
        val base = TmdbBridge.BASE_URL.trimEnd('/')
        val route = "$base/discover/movie?with_watch_providers=8"
        val authorized = TmdbBridge.authorizeCatalogUrl(route, "fixture key").toHttpUrl()
        assertEquals(listOf("fixture key"), authorized.queryParameterValues("api_key"))
        assertEquals("8", authorized.queryParameter("with_watch_providers"))
        val explicit = "$route&api_key=explicit"
        assertEquals(explicit, TmdbBridge.authorizeCatalogUrl(explicit, "fixture"))
        val unrelated = "https://unrelated.invalid/catalog"
        assertEquals(unrelated, TmdbBridge.authorizeCatalogUrl(unrelated, "fixture"))
        assertEquals(route, TmdbBridge.authorizeCatalogUrl(route, ""))
    }

}
