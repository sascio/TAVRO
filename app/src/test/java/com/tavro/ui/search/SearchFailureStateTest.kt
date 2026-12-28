package com.tavro.ui.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.repository.GlobalSearchSnapshot
import com.tavro.core.repository.ProviderRepository
import com.tavro.ui.util.UserError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression tests for the reported "Leo / Beast return no results" failure at
 * the ViewModel layer: a FAILED TMDB leg must surface as a retryable Error
 * state — never as a misleading "No results" Empty state — while genuine
 * no-match answers stay Empty and partial successes still render results.
 *
 * Also pins best-match ranking for the verified Leo fixture set: exact-title
 * matches rank above same-word TV entries and nothing is dropped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchFailureStateTest {

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
    }

    // deepScript first so existing trailing-lambda call sites still bind
    // to `script`; null deepScript reuses the progressive script.
    private class ScriptedSearchRepository(
        private val deepScript: ((String) -> Flow<GlobalSearchSnapshot>)? = null,
        private val script: (String) -> Flow<GlobalSearchSnapshot>,
    ) : ProviderRepository(PluginRegistry()) {
        override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
        override fun searchGlobalProgressive(query: String): Flow<GlobalSearchSnapshot> = script(query)
        override fun searchGlobalDeep(query: String): Flow<GlobalSearchSnapshot> =
            (deepScript ?: script)(query)
    }

    // Same pumping pattern as SearchViewModelTest (Robolectric idleFor() deadlocked CI).
    private suspend fun pumpFor(ms: Long) {
        val deadline = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(10L)
        }
    }

    private suspend fun searchAndPump(vm: SearchViewModel, query: String) {
        vm.submitImmediateSearch(query)
        pumpFor(400L)
    }

    @Test
    fun tmdbFailureWithNoOtherSourcesSurfacesRetryableErrorNotNoResults() = runBlocking {
        val vm = SearchViewModel(
            app,
            ScriptedSearchRepository {
                flow {
                    emit(
                        GlobalSearchSnapshot(
                            items = emptyList(),
                            isRefining = false,
                            tmdbFailed = true,
                        )
                    )
                }
            },
        )

        searchAndPump(vm, "Leo")

        val state = vm.uiState.value
        assertTrue(
            "HTTP-failed search must render Error (retryable), got $state",
            state is SearchUiState.Error,
        )
        state as SearchUiState.Error
        assertEquals(UserError.SourceUnavailable, state.error)
    }

    @Test
    fun genuineNoMatchStaysEmptyState() = runBlocking {
        val vm = SearchViewModel(
            app,
            ScriptedSearchRepository {
                flow {
                    emit(
                        GlobalSearchSnapshot(
                            items = emptyList(),
                            isRefining = false,
                            tmdbFailed = false,
                        )
                    )
                }
            },
        )

        searchAndPump(vm, "Leo")

        val state = vm.uiState.value
        assertTrue("healthy empty answer must stay Empty, got $state", state is SearchUiState.Empty)
        state as SearchUiState.Empty
        assertEquals("Leo", state.query)
    }

    @Test
    fun deepSearchFailureSurfacesRetryableErrorNotNoResults() = runBlocking {
        val vm = SearchViewModel(
            app,
            ScriptedSearchRepository(
                script = {
                    flow {
                        emit(
                            GlobalSearchSnapshot(
                                items = emptyList(),
                                isRefining = false,
                                tmdbFailed = false,
                                usedDeepCatalog = false,
                            )
                        )
                    }
                },
                deepScript = {
                    flow {
                        emit(
                            GlobalSearchSnapshot(
                                items = emptyList(),
                                isRefining = false,
                                tmdbFailed = true,
                                usedDeepCatalog = true,
                            )
                        )
                    }
                },
            ),
        )

        searchAndPump(vm, "Leo")
        assertTrue(vm.uiState.value is SearchUiState.Empty)

        vm.expandSearchDeeper()
        pumpFor(400L)

        val state = vm.uiState.value
        assertTrue(
            "failed deep search must render Error (retryable), got $state",
            state is SearchUiState.Error,
        )
        state as SearchUiState.Error
        assertEquals(UserError.SourceUnavailable, state.error)
    }

    @Test
    fun partialSuccessWithPluginResultsRendersResultsEvenWhenTmdbFailed() = runBlocking {
        val leo = MediaItem(
            id = "949229",
            title = "Leo",
            url = "tmdb://949229",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2023,
            provider = "tmdb",
        )
        val vm = SearchViewModel(
            app,
            ScriptedSearchRepository {
                flow {
                    emit(
                        GlobalSearchSnapshot(
                            items = listOf(leo),
                            isRefining = false,
                            tmdbFailed = true,
                        )
                    )
                }
            },
        )

        searchAndPump(vm, "Leo")

        val state = vm.uiState.value
        assertTrue("partial success must render results, got $state", state is SearchUiState.Results)
        state as SearchUiState.Results
        assertEquals(listOf("949229"), state.items.map { it.id })
    }

    @Test
    fun bestMatchRanksExactLeoTitleAboveTvAndDropsNothing() = runBlocking {
        val tamilLeo = MediaItem(
            id = "949229",
            title = "Leo",
            url = "tmdb://949229",
            posterUrl = "https://image.tmdb.org/t/p/w780/leo_p.jpg",
            type = MediaType.MOVIE,
            year = 2023,
            releaseDate = "2023-09-18",
            rating = "7.0",
        )
        val animatedLeo = MediaItem(
            id = "1075794",
            title = "Leo",
            url = "tmdb://1075794",
            posterUrl = "https://image.tmdb.org/t/p/w780/leoa_p.jpg",
            type = MediaType.MOVIE,
            year = 2023,
            releaseDate = "2023-11-17",
            rating = "7.4",
        )
        val ultramanLeo = MediaItem(
            id = "5157",
            title = "Ultraman Leo",
            url = "tmdb://5157",
            posterUrl = null,
            type = MediaType.TV_SERIES,
            year = 1974,
            releaseDate = "1974-04-12",
        )

        val ranked = rankSearchResultsBestMatch(listOf(ultramanLeo, animatedLeo, tamilLeo), "Leo")

        assertEquals("ranking must never drop results", 3, ranked.size)
        assertEquals("exact-title match must rank first", "Leo", ranked.first().title)
        assertTrue(ranked.first().id == "949229" || ranked.first().id == "1075794")
        assertEquals("TV same-word entry ranks last", "5157", ranked.last().id)
    }

    @Test
    fun leoSuggestionsMatchTamilAltTitleThroughLocalRanking() = runBlocking {
        val tamilLeo = MediaItem(
            id = "949229",
            title = "Leo",
            url = "tmdb://949229",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2023,
            altTitles = listOf("\u0BB2\u0BBF\u0BAF\u0BCB"),
        )
        assertTrue(matchesSearchTokens(tamilLeo.title, "Leo", tamilLeo.altTitles))
        assertTrue(
            "Tamil original title must count as a match",
            matchesSearchTokens(tamilLeo.title, "\u0BB2\u0BBF\u0BAF\u0BCB", tamilLeo.altTitles),
        )
        val ranked = rankSearchResultsBestMatch(listOf(tamilLeo), "\u0BB2\u0BBF\u0BAF\u0BCB")
        assertEquals(listOf("949229"), ranked.map { it.id })
    }
}
