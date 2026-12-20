package com.tavro.ui.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.repository.GlobalSearchSnapshot
import com.tavro.core.repository.ProviderRepository
import java.util.concurrent.atomic.AtomicInteger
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
 * Nuvio-style request deduplication ("canReuseRequestState"): an identical
 * completed query is not re-fetched, while Empty/Error states always re-run
 * (retry + empty-cache recovery stay intact) and different queries fetch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchRequestReuseTest {

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
    }

    private class CountingSearchRepository : ProviderRepository(PluginRegistry()) {
        val calls = AtomicInteger(0)
        var script: (String) -> Flow<GlobalSearchSnapshot> = {
            flow { emit(GlobalSearchSnapshot(items = emptyList(), isRefining = false)) }
        }

        override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()

        override fun searchGlobalProgressive(query: String): Flow<GlobalSearchSnapshot> {
            calls.incrementAndGet()
            return script(query)
        }
    }

    private fun leoItem() = MediaItem(
        id = "949229",
        title = "Leo",
        url = "tmdb://949229",
        posterUrl = null,
        type = MediaType.MOVIE,
        year = 2023,
        provider = "tmdb",
    )

    private suspend fun pumpFor(ms: Long) {
        val deadline = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(10L)
        }
    }

    @Test
    fun identicalCompletedQueryIsNotRefetched() = runBlocking {
        val repo = CountingSearchRepository().apply {
            script = { flow { emit(GlobalSearchSnapshot(items = listOf(leoItem()), isRefining = false)) } }
        }
        val vm = SearchViewModel(app, repo)

        vm.submitImmediateSearch("Leo")
        pumpFor(400L)
        assertTrue(vm.uiState.value is SearchUiState.Results)
        assertEquals(1, repo.calls.get())

        // Same query again → results already on screen → no second request.
        vm.submitImmediateSearch("Leo")
        pumpFor(400L)
        assertTrue(vm.uiState.value is SearchUiState.Results)
        assertEquals("identical completed query must be deduplicated", 1, repo.calls.get())
    }

    @Test
    fun emptyStateRefetchesOnRepeatSubmit() = runBlocking {
        val repo = CountingSearchRepository() // emits genuine empty
        val vm = SearchViewModel(app, repo)

        vm.submitImmediateSearch("Leo")
        pumpFor(400L)
        assertTrue("expected Empty, got ${vm.uiState.value}", vm.uiState.value is SearchUiState.Empty)
        assertEquals(1, repo.calls.get())

        // Empty answers are never cached: repeating the query re-requests.
        vm.submitImmediateSearch("Leo")
        pumpFor(400L)
        assertEquals(2, repo.calls.get())
    }

    @Test
    fun errorStateRefetchesOnRetry() = runBlocking {
        val repo = CountingSearchRepository().apply {
            script = {
                flow {
                    emit(
                        GlobalSearchSnapshot(
                            items = emptyList(),
                            isRefining = false,
                            tmdbFailed = true,
                        ),
                    )
                }
            }
        }
        val vm = SearchViewModel(app, repo)

        vm.submitImmediateSearch("Leo")
        pumpFor(400L)
        assertTrue("expected Error, got ${vm.uiState.value}", vm.uiState.value is SearchUiState.Error)
        assertEquals(1, repo.calls.get())

        vm.retrySearch()
        pumpFor(400L)
        assertTrue(vm.uiState.value is SearchUiState.Error)
        assertEquals("retry must re-issue the request", 2, repo.calls.get())
    }

    @Test
    fun differentQueryAlwaysFetches() = runBlocking {
        val repo = CountingSearchRepository().apply {
            script = { q -> flow { emit(GlobalSearchSnapshot(items = listOf(leoItem().copy(id = q)), isRefining = false)) } }
        }
        val vm = SearchViewModel(app, repo)

        vm.submitImmediateSearch("Leo")
        pumpFor(400L)
        vm.submitImmediateSearch("Beast")
        pumpFor(400L)
        assertEquals(2, repo.calls.get())
        val state = vm.uiState.value
        assertTrue(state is SearchUiState.Results)
        assertEquals("Beast", (state as SearchUiState.Results).query)
    }
}
