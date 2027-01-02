// CI round21 (sascio): mediator seam tests, written from plain reading of
// the shipped :core original. Compile UNVERIFIED; exact-head CI is the gate.
package com.tavro.core.addons

import com.tavro.core.model.CatalogRow
import com.tavro.core.model.ContentRegionPreset
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class CatalogMetadataMediatorTest {

    private var nowMs = 1_000_000L

    @BeforeTest
    fun setUp() {
        CatalogMetadataMediator.resetStateForTesting()
        nowMs = 1_000_000L
        CatalogMetadataMediator.nowMsProvider = { nowMs }
    }

    @AfterTest
    fun tearDown() {
        CatalogMetadataMediator.resetStateForTesting()
    }

    private fun item(
        id: String,
        title: String,
        type: MediaType = MediaType.MOVIE,
        year: Int? = 2020,
        rating: String? = "7.0",
        genres: List<String> = emptyList(),
        logoUrl: String? = null,
        posterUrl: String? = "https://img.example/p.jpg"
    ) = MediaItem(
        id = id,
        title = title,
        url = "tmdb://$id",
        posterUrl = posterUrl,
        type = type,
        year = year,
        rating = rating,
        logoUrl = logoUrl,
        genres = genres
    )

    private fun detail(
        id: String = "693134",
        title: String = "Dune: Part Two",
        type: MediaType = MediaType.MOVIE,
        genres: List<String> = listOf("Science Fiction", "Adventure"),
        imdbId: String? = "tt15239678"
    ) = MediaDetail(
        id = id,
        title = title,
        url = "tmdb://$id",
        posterUrl = "https://img.example/p.jpg",
        backdropUrl = "https://img.example/b.jpg",
        type = type,
        year = 2024,
        synopsis = "Paul unites with Chani.",
        genres = genres,
        imdbId = imdbId
    )

    // ---- base URL resolution ----

    @Test
    fun resolveBaseUrlDefaultsToBareNuvio() {
        assertEquals(
            "https://catalog.nuvio.tv",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(emptyList())
        )
        // Bare manifest addon does not change the base.
        assertEquals(
            "https://catalog.nuvio.tv",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(
                listOf(ManagedAddon(manifestUrl = "https://catalog.nuvio.tv/manifest.json"))
            )
        )
        // Disabled configured addon is ignored.
        assertEquals(
            "https://catalog.nuvio.tv",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(
                listOf(
                    ManagedAddon(
                        manifestUrl = "https://catalog.nuvio.tv/abc123/manifest.json",
                        enabled = false
                    )
                )
            )
        )
    }

    @Test
    fun resolveBaseUrlUsesConfiguredNuvioAddonTransport() {
        assertEquals(
            "https://catalog.nuvio.tv/abc123",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(
                listOf(ManagedAddon(manifestUrl = "https://catalog.nuvio.tv/abc123/manifest.json"))
            )
        )
    }

    @Test
    fun resolveBaseUrlEncodesLocaleConfigLikeShippedUrlEncoder() {
        CatalogMetadataMediator.updateLocaleAndRegion("hi", listOf(ContentRegionPreset.INDIA_ALL))
        assertEquals("hi-IN", CatalogMetadataMediator.activeLanguageTag)
        assertEquals("IN", CatalogMetadataMediator.activeRegionCode)
        assertEquals(
            "https://catalog.nuvio.tv/" +
                "%7B%22language%22%3A%22hi-IN%22%2C%22region%22%3A%22IN%22%7D",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(emptyList())
        )
    }

    @Test
    fun resolveBaseUrlUsesCustomPrimaryOnlyWithSearchAndMetaResources() {
        val manifest = AddonManifest(
            id = "custom",
            name = "Custom",
            resources = listOf(
                AddonResource(name = "meta", types = listOf("movie", "series")),
                AddonResource(name = "catalog", types = listOf("movie", "series"))
            ),
            catalogs = listOf(
                AddonCatalog(
                    type = "movie",
                    id = "movies-search",
                    name = "Movies",
                    extra = listOf(AddonExtraProperty(name = "search"))
                )
            )
        )
        assertEquals(
            "https://addons.example/custom",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(
                listOf(
                    ManagedAddon(
                        manifestUrl = "https://addons.example/custom/manifest.json",
                        manifest = manifest
                    )
                )
            )
        )
        // Without meta resources the custom addon is not primary.
        val noMeta = manifest.copy(resources = listOf(AddonResource(name = "catalog")))
        assertEquals(
            "https://catalog.nuvio.tv",
            CatalogMetadataMediator.resolvePrimaryCatalogBaseUrl(
                listOf(
                    ManagedAddon(
                        manifestUrl = "https://addons.example/custom/manifest.json",
                        manifest = noMeta
                    )
                )
            )
        )
    }

    @Test
    fun updateLocaleAndRegionMapsLanguagesAndPresets() {
        CatalogMetadataMediator.updateLocaleAndRegion("es_MX", listOf(ContentRegionPreset.SPANISH_LATAM))
        assertEquals("es-ES", CatalogMetadataMediator.activeLanguageTag)
        assertEquals("MX", CatalogMetadataMediator.activeRegionCode)

        CatalogMetadataMediator.updateLocaleAndRegion("pt", listOf(ContentRegionPreset.BRAZIL))
        assertEquals("pt-BR", CatalogMetadataMediator.activeLanguageTag)
        assertEquals("BR", CatalogMetadataMediator.activeRegionCode)

        // Unknown language + no presets falls back to en-US / GLOBAL(US).
        CatalogMetadataMediator.updateLocaleAndRegion("xx", emptyList())
        assertEquals("en-US", CatalogMetadataMediator.activeLanguageTag)
        assertEquals("US", CatalogMetadataMediator.activeRegionCode)
    }

    // ---- search ----

    @Test
    fun searchBlankQueryFailsWithoutHttp() = runTest {
        var calls = 0
        val result = CatalogMetadataMediator.searchPrimaryAddon("   ", emptyList()) {
            calls++
            AddonHttpResult(200, "{}")
        }
        assertFalse(result.succeeded)
        assertTrue(result.items.isEmpty())
        assertEquals(0, calls)
    }

    @Test
    fun searchInterleavesMovieAndSeriesAndEncodesQuery() = runTest {
        val urls = mutableListOf<String>()
        val moviePayload = """
            {"metas":[
              {"id":"tt1160419","type":"movie","name":"Dune","poster":"https://img.example/d.jpg"},
              {"id":"tt15239678","type":"movie","name":"Dune: Part Two","poster":"https://img.example/d2.jpg"}
            ]}
        """.trimIndent()
        val seriesPayload = """
            {"metas":[
              {"id":"tt0142032","type":"series","name":"Frank Herbert's Dune","poster":"https://img.example/f.jpg"}
            ]}
        """.trimIndent()
        val result = CatalogMetadataMediator.searchPrimaryAddon("Dune Part", emptyList()) { url ->
            urls.add(url)
            if (url.contains("/catalog/movie/")) {
                AddonHttpResult(200, moviePayload)
            } else {
                AddonHttpResult(200, seriesPayload)
            }
        }
        assertTrue(result.succeeded)
        assertEquals(listOf("tt1160419", "tt0142032", "tt15239678"), result.items.map { it.id })
        assertEquals(2, urls.size)
        assertTrue(urls.all { it.contains("search=Dune%20Part.json") })
        assertTrue(urls.any { it.contains("/catalog/movie/popular-movies/") })
        assertTrue(urls.any { it.contains("/catalog/series/popular-series/") })
        assertFalse(CatalogMetadataMediator.isPrimaryCircuitOpen())
    }

    @Test
    fun searchImmediateTripOpensCircuitAndSkipsNextSearch() = runTest {
        var calls = 0
        val failed = CatalogMetadataMediator.searchPrimaryAddon("Dune", emptyList()) {
            calls++
            AddonHttpResult(503, "Service Unavailable")
        }
        assertFalse(failed.succeeded)
        assertEquals(2, calls)
        assertTrue(CatalogMetadataMediator.isPrimaryCircuitOpen())

        val skipped = CatalogMetadataMediator.searchPrimaryAddon("Dune", emptyList()) {
            calls++
            AddonHttpResult(200, "{}")
        }
        assertFalse(skipped.succeeded)
        assertEquals(2, calls)

        // Backoff is 3 minutes on the injected clock.
        nowMs += 3L * 60L * 1000L + 1L
        assertFalse(CatalogMetadataMediator.isPrimaryCircuitOpen())
    }

    @Test
    fun searchDouble404DoesNotTripCircuit() = runTest {
        val result = CatalogMetadataMediator.searchPrimaryAddon("Nope", emptyList()) {
            AddonHttpResult(404, "")
        }
        assertFalse(result.succeeded)
        assertFalse(CatalogMetadataMediator.isPrimaryCircuitOpen())
    }

    @Test
    fun searchHttpExceptionIsTreatedAsFailureNotThrow() = runTest {
        val result = CatalogMetadataMediator.searchPrimaryAddon("Dune", emptyList()) {
            throw IllegalStateException("boom")
        }
        assertFalse(result.succeeded)
        assertTrue(result.items.isEmpty())
    }

    // ---- meta fetch ----

    private val duneMetaPayload = """
        {"meta":{
          "id":"tt15239678","imdb_id":"tt15239678","type":"movie",
          "name":"Dune: Part Two",
          "poster":"https://img.example/d2.jpg",
          "background":"https://img.example/d2b.jpg",
          "logo":"https://img.example/d2logo.png",
          "description":"Paul unites with Chani.",
          "releaseInfo":"2024","imdbRating":"8.5",
          "genres":["Science Fiction","Adventure"]
        }}
    """.trimIndent()

    @Test
    fun fetchMetaNumericIdPreservesIdCachesAndFiresSeamOnlyWhenSet() = runTest {
        val urls = mutableListOf<String>()
        val mappings = mutableListOf<Triple<String, String, Boolean>>()
        // Default seam is null: fetch works, nothing fires, no secret bind.
        val first = CatalogMetadataMediator.fetchPrimaryAddonMeta("693134", false, emptyList()) { url ->
            urls.add(url)
            AddonHttpResult(200, duneMetaPayload)
        }
        assertEquals("693134", first?.id)
        assertEquals("tt15239678", first?.imdbId)
        assertTrue(urls.single().endsWith("/meta/movie/tmdb:693134.json"))
        assertTrue(mappings.isEmpty())
        // Logo is cached under both numeric and imdb ids.
        assertEquals("https://img.example/d2logo.png", CatalogMetadataMediator.getCachedLogoUrl("tmdb:693134"))
        assertEquals("https://img.example/d2logo.png", CatalogMetadataMediator.getCachedLogoUrl("tt15239678"))

        // Second fetch is served from the 24h cache: no http, seam not fired.
        CatalogMetadataMediator.onIdMapping = { tmdb, imdb, isTv -> mappings.add(Triple(tmdb, imdb, isTv)) }
        val second = CatalogMetadataMediator.fetchPrimaryAddonMeta("693134", false, emptyList()) { url ->
            urls.add(url)
            AddonHttpResult(200, duneMetaPayload)
        }
        assertEquals("693134", second?.id)
        assertEquals(1, urls.size)
        assertTrue(mappings.isEmpty())

        // After TTL expiry on the injected clock it refetches and fires the seam.
        nowMs += 24L * 60L * 60L * 1000L + 1L
        val third = CatalogMetadataMediator.fetchPrimaryAddonMeta("693134", false, emptyList()) { url ->
            urls.add(url)
            AddonHttpResult(200, duneMetaPayload)
        }
        assertEquals("693134", third?.id)
        assertEquals(2, urls.size)
        assertEquals(listOf(Triple("693134", "tt15239678", false)), mappings)
    }

    @Test
    fun fetchMetaRejectsUnsupportedIdsWithoutHttp() = runTest {
        var calls = 0
        val http: suspend (String) -> AddonHttpResult = {
            calls++
            AddonHttpResult(200, duneMetaPayload)
        }
        assertNull(CatalogMetadataMediator.fetchPrimaryAddonMeta("", false, emptyList(), http))
        assertNull(CatalogMetadataMediator.fetchPrimaryAddonMeta("mal:123", false, emptyList(), http))
        assertNull(CatalogMetadataMediator.fetchPrimaryAddonMeta("some-slug", false, emptyList(), http))
        assertEquals(0, calls)
    }

    @Test
    fun fetchMeta404ReturnsNullAndKeepsCircuitClosed() = runTest {
        assertNull(
            CatalogMetadataMediator.fetchPrimaryAddonMeta("tt0000001", false, emptyList()) {
                AddonHttpResult(404, "")
            }
        )
        assertFalse(CatalogMetadataMediator.isPrimaryCircuitOpen())
    }

    @Test
    fun fetchMetaWithoutArtworkReturnsNull() = runTest {
        val noArt = """{"meta":{"id":"tt0000002","type":"movie","name":"No Art"}}"""
        assertNull(
            CatalogMetadataMediator.fetchPrimaryAddonMeta("tt0000002", false, emptyList()) {
                AddonHttpResult(200, noArt)
            }
        )
    }

    @Test
    fun fetchMetaSeriesWithoutEpisodesReturnsNull() = runTest {
        val seriesNoEpisodes = """
            {"meta":{"id":"tt0903747","type":"series","name":"Breaking Bad",
             "poster":"https://img.example/bb.jpg"}}
        """.trimIndent()
        assertNull(
            CatalogMetadataMediator.fetchPrimaryAddonMeta("tt0903747", true, emptyList()) {
                AddonHttpResult(200, seriesNoEpisodes)
            }
        )
    }

    // ---- related pool / logo cache ----

    @Test
    fun buildLocalRelatedOrdersByGenreOverlapThenRating() {
        CatalogMetadataMediator.registerMediaItems(
            listOf(
                item("1", "Comedy One", genres = listOf("Comedy"), rating = "9.9"),
                item("2", "SciFi Low", genres = listOf("Science Fiction"), rating = "6.0"),
                item("3", "SciFi Adventure High", genres = listOf("Science Fiction", "Adventure"), rating = "8.7"),
                item("693134", "Dune: Part Two", genres = listOf("Science Fiction", "Adventure")),
                item("tt15239678", "Dune Part Two Alt", genres = listOf("Science Fiction", "Adventure"))
            )
        )
        val related = CatalogMetadataMediator.buildLocalRelatedItems(detail(), limit = 12)
        // Self (numeric + imdb) excluded; overlap 2 first, then 1, then 0.
        assertEquals(listOf("3", "2", "1"), related.map { it.id })
    }

    @Test
    fun buildLocalRelatedDedupsTitleYearAndRespectsTypeCompatibility() {
        CatalogMetadataMediator.registerMediaItems(
            listOf(
                item("10", "Same Title", type = MediaType.TV_SERIES, year = 2021, genres = listOf("Drama")),
                item("11", "same title!", type = MediaType.TV_SERIES, year = 2021, genres = listOf("Drama")),
                item("12", "Anime Pick", type = MediaType.ANIME, genres = listOf("Drama")),
                item("13", "Movie Pick", type = MediaType.MOVIE, genres = listOf("Drama"))
            )
        )
        val seriesDetail = detail(
            id = "99",
            title = "Main Series",
            type = MediaType.TV_SERIES,
            genres = listOf("Drama"),
            imdbId = null
        )
        val related = CatalogMetadataMediator.buildLocalRelatedItems(seriesDetail, limit = 12)
        // Duplicate title+year collapses to the first; anime is
        // series-compatible, movie is not. Equal overlap/rating -> year desc.
        assertEquals(listOf("10", "12"), related.map { it.id })
        assertTrue(CatalogMetadataMediator.buildLocalRelatedItems(seriesDetail, limit = 0).isEmpty())
    }

    @Test
    fun registerSkipsLiveTvAndArtlessItemsAndEnrichesExisting() {
        CatalogMetadataMediator.registerCatalogItems(
            listOf(
                CatalogRow(
                    title = "Row",
                    items = listOf(
                        item("20", "Live Channel", type = MediaType.LIVE_TV, logoUrl = "https://img.example/live.png"),
                        item("21", "Artless", posterUrl = null),
                        item("22", "Enrich Me")
                    )
                )
            )
        )
        // Shipped quirk, pinned as-is: LIVE_TV is skipped from the related
        // pool (putItemIntoPoolLocked), but registerCatalogItems records
        // every non-blank logoUrl into the logo cache unconditionally, so
        // the live channel's logo IS cached. Same in shipped :core; making
        // LIVE_TV logos uncached would be a behaviour change, not a fix.
        assertEquals("https://img.example/live.png", CatalogMetadataMediator.getCachedLogoUrl("20"))
        assertNull(CatalogMetadataMediator.getCachedLogoUrl("21")) // artless, no logo to record
        CatalogMetadataMediator.registerMediaItems(
            listOf(item("22", "Enrich Me", logoUrl = "https://img.example/enriched.png"))
        )
        assertEquals("https://img.example/enriched.png", CatalogMetadataMediator.getCachedLogoUrl("22"))
        assertNull(CatalogMetadataMediator.getCachedLogoUrl("   "))
        assertNull(CatalogMetadataMediator.getCachedLogoUrl("unknown-id"))
    }

    @Test
    fun resetStateForTestingClearsPoolsCircuitAndSeams() = runTest {
        CatalogMetadataMediator.registerMediaItems(
            listOf(item("30", "Reset Me", logoUrl = "https://img.example/r.png"))
        )
        CatalogMetadataMediator.searchPrimaryAddon("Dune", emptyList()) {
            AddonHttpResult(500, "err")
        }
        assertTrue(CatalogMetadataMediator.isPrimaryCircuitOpen())

        CatalogMetadataMediator.resetStateForTesting()
        assertFalse(CatalogMetadataMediator.isPrimaryCircuitOpen())
        assertNull(CatalogMetadataMediator.getCachedLogoUrl("30"))
        assertNull(CatalogMetadataMediator.onIdMapping)
        assertEquals("en-US", CatalogMetadataMediator.activeLanguageTag)
        assertEquals("US", CatalogMetadataMediator.activeRegionCode)
    }
}
