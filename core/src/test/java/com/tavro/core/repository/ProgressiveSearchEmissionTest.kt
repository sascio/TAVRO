package com.tavro.core.repository

import com.tavro.core.network.asTavroHttp

import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.model.StreamResult
import com.tavro.core.model.UniversalPlugin
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.util.TmdbBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Pins the two-phase global search emission contract (parity doc D1):
 * while slow providers are still running, the flow emits an isRefining=true
 * snapshot containing only TMDB hits; once they complete it emits a final
 * isRefining=false snapshot merged with their results. Neither this tree nor
 * Euthopiar `e5dbeeb` paginates — the contract above is the whole search shape.
 */
class ProgressiveSearchEmissionTest {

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

    private fun mockTmdbClient(): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrls.add(url)
                val body =
                    """{"results":[{"id":603,"media_type":"movie","title":"The Matrix","release_date":"1999-03-30","genre_ids":[28,878],"vote_average":8.7,"poster_path":"/p.jpg","original_language":"en"}]}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    @Test
    fun twoPhaseEmission_refiningSnapshotThenFinalMerged() = runBlocking {
        val registry = PluginRegistry()
        registry.registerPlugin(
            object : UniversalPlugin {
                override val name = "SlowEmissionPlugin"
                override val mainUrl = "https://slow-emission.local"
                override val supportedTypes = setOf(MediaType.MOVIE)

                override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()

                override suspend fun search(query: String): List<MediaItem> {
                    delay(700)
                    return listOf(
                        MediaItem(
                            id = "slow-1",
                            title = "Slow Hit",
                            url = "https://slow-emission.local/1",
                            posterUrl = null,
                            type = MediaType.MOVIE,
                            provider = "SlowEmissionPlugin",
                        )
                    )
                }

                override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
                    throw UnsupportedOperationException("not used in this test")

                override suspend fun getStreamLinks(episodeData: String): StreamResult =
                    throw UnsupportedOperationException("not used in this test")
            }
        )

        val repo = ProviderRepository(registry).apply { metadataClientFactory = { mockTmdbClient().asTavroHttp() } }

        val snapshots = repo.searchGlobalProgressive("quokka matrix7").toList()

        assertTrue("expected refining + final snapshots, got ${snapshots.size}", snapshots.size >= 2)

        val first = snapshots.first()
        assertTrue("first snapshot must be isRefining=true", first.isRefining)
        assertEquals("first snapshot is TMDB-only (single hit)", 1, first.items.size)
        assertTrue(
            "first snapshot must not contain slow provider results",
            first.items.none { it.id == "slow-1" },
        )

        val last = snapshots.last()
        assertFalse("final snapshot must be isRefining=false", last.isRefining)
        assertTrue("final snapshot must include the slow provider hit", last.items.any { it.id == "slow-1" })
        assertTrue("final snapshot keeps the TMDB hit", last.items.size >= 2)
    }
}
