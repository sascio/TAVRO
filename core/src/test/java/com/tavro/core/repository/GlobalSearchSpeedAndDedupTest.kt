package com.tavro.core.repository

import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.model.StreamResult
import com.tavro.core.model.UniversalPlugin
import com.tavro.core.registry.PluginRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchSpeedAndDedupTest {

    @Test
    fun deduplicateSearchResults_prefersFirstCanonicalEntryAndDeduplicatesCrossSourceDuplicates() {
        val tmdbMatrix = MediaItem(
            id = "603",
            title = "The Matrix",
            url = "tmdb://603",
            posterUrl = "https://image.tmdb.org/t/p/w780/matrix.jpg",
            type = MediaType.MOVIE,
            year = 1999,
            provider = "tmdb"
        )
        val stremioMatrix = MediaItem(
            id = "tt0133093",
            title = "The Matrix:",
            url = "tt0133093",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1999,
            provider = "Cinemeta"
        )
        val pluginTmdbPrefixed = MediaItem(
            id = "tmdb:603",
            title = "The Matrix",
            url = "https://plugin.example/matrix",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1999,
            provider = "PluginA"
        )
        val dune1984 = MediaItem(
            id = "841",
            title = "Dune",
            url = "tmdb://841",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1984,
            provider = "tmdb"
        )
        val dune2021 = MediaItem(
            id = "438631",
            title = "Dune",
            url = "tmdb://438631",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2021,
            provider = "tmdb"
        )
        val batmanSeries = MediaItem(
            id = "2098",
            title = "The Batman",
            url = "tmdb://2098",
            posterUrl = null,
            type = MediaType.TV_SERIES,
            year = 2004,
            provider = "tmdb"
        )
        val batmanMovie = MediaItem(
            id = "414906",
            title = "The Batman",
            url = "tmdb://414906",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2022,
            provider = "tmdb"
        )
        val undatedLiveTv1 = MediaItem(
            id = "ch-1",
            title = "Sports HD",
            url = "live://1",
            posterUrl = null,
            type = MediaType.LIVE_TV,
            year = null,
            provider = "LiveAddon"
        )
        val undatedLiveTv2 = MediaItem(
            id = "ch-2",
            title = "Sports HD",
            url = "live://2",
            posterUrl = null,
            type = MediaType.LIVE_TV,
            year = null,
            provider = "BackupAddon"
        )

        val deduped = deduplicateSearchResults(
            listOf(
                tmdbMatrix,
                stremioMatrix,
                pluginTmdbPrefixed,
                dune1984,
                dune2021,
                batmanSeries,
                batmanMovie,
                undatedLiveTv1,
                undatedLiveTv2
            )
        )

        assertEquals(7, deduped.size)
        assertEquals(listOf("603", "841", "438631", "2098", "414906", "ch-1", "ch-2"), deduped.map { it.id })
    }

    @Test
    fun deduplicateSearchResults_keepsDistinctSameProviderFilmsSharingTitleAndYear() {
        // Exact TMDB /search/multi page-1 order for query "Leo" (page-probe,
        // PR #22 comment 7777943420): the animated "Leo" (1075794, 2023-11-17)
        // precedes Vijay's "Leo" (949229, 2023-09-18). Both are distinct movies
        // from the SAME provider — the title+year rule must only collapse
        // cross-source duplicates, never silently discard one of them.
        fun tmdbItem(id: String, title: String, year: Int?, type: MediaType) = MediaItem(
            id = id,
            title = title,
            url = "tmdb://$id",
            posterUrl = null,
            type = type,
            year = year,
            provider = "tmdb",
        )
        val ultramanLeo = tmdbItem("5157", "Ultraman Leo", 1974, MediaType.TV_SERIES)
        val animatedLeo = tmdbItem("1075794", "Leo", 2023, MediaType.MOVIE)
        val georgeAndLeo = tmdbItem("16913", "George & Leo", 1997, MediaType.TV_SERIES)
        val vijayLeo = tmdbItem("949229", "Leo", 2023, MediaType.MOVIE)

        val deduped = deduplicateSearchResults(
            listOf(ultramanLeo, animatedLeo, georgeAndLeo, vijayLeo),
        )

        assertEquals(
            "every distinct work in the probe order must survive dedup",
            listOf("5157", "1075794", "16913", "949229"),
            deduped.map { it.id },
        )
    }

    @Test
    fun globalSearch_doesNotHangPastSecondaryCap_whenPluginStalls() = runBlocking {
        val registry = PluginRegistry()
        registry.registerPlugin(object : UniversalPlugin {
            override val name = "FastLive"
            override val mainUrl = "https://fast.local"
            override val supportedTypes = setOf(MediaType.LIVE_TV)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> = listOf(
                MediaItem(id = "fast-1", title = "Fast Live Channel", url = "https://fast.local/1", posterUrl = null, type = MediaType.LIVE_TV)
            )
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
        })
        registry.registerPlugin(object : UniversalPlugin {
            override val name = "HangingPlugin"
            override val mainUrl = "https://hang.local"
            override val supportedTypes = setOf(MediaType.MOVIE)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> {
                delay(20_000L)
                return emptyList()
            }
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
        })

        val repo = ProviderRepository(registry)
        val startMs = System.currentTimeMillis()
        val results = repo.search("Fast", isGlobal = true)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue("Expected fast plugin item to survive despite slow peer", results.any { it.id == "fast-1" })
        assertTrue("Expected bounded wait well under 10s, took ${elapsedMs}ms", elapsedMs < 9_500L)
    }

    @Test
    fun globalSearch_oneProviderThrowingDoesNotKillTheOthers() = runBlocking {
        val registry = PluginRegistry()
        registry.registerPlugin(object : UniversalPlugin {
            override val name = "BoomPlugin"
            override val mainUrl = "https://boom.local"
            override val supportedTypes = setOf(MediaType.MOVIE)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> =
                throw IllegalStateException("provider exploded")
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
        })
        registry.registerPlugin(object : UniversalPlugin {
            override val name = "HealthyPlugin"
            override val mainUrl = "https://healthy.local"
            override val supportedTypes = setOf(MediaType.MOVIE)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> = listOf(
                MediaItem(id = "ok-1", title = "Healthy Hit", url = "https://healthy.local/1", posterUrl = null, type = MediaType.MOVIE)
            )
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
        })

        val repo = ProviderRepository(registry)
        val finalSnapshot = repo.searchGlobalProgressive("anything").last()

        assertTrue(
            "Healthy provider's item must survive a peer throwing",
            finalSnapshot.items.any { it.id == "ok-1" }
        )
        assertFalse("Flow must complete with isRefining=false", finalSnapshot.isRefining)
    }
}
