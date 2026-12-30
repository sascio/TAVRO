package com.tavro.ui.onboarding

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.model.MediaType
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.TavroHttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var application: Application

    /**
     * Synchronous fake transport (sascio): returns on the test dispatcher, so
     * runTest/advanceUntilIdle drains the whole load deterministically. The old
     * OkHttp-interceptor mock went through Ktor's OkHttp engine after the
     * TavroHttp migration, which resumes on real OkHttp dispatcher threads
     * outside the test scheduler -- advanceUntilIdle could return while the
     * load was still in flight (isLoading still true, CI failure at :171).
     */
    private fun fakeClient(handler: (url: String) -> Pair<Int, String>): TavroHttp =
        object : TavroHttp {
            override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
                val (code, body) = handler(request.url)
                return TavroHttpResponse(
                    statusCode = code,
                    headers = emptyMap(),
                    body = body.encodeToByteArray(),
                    finalUrl = request.url,
                )
            }
        }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        application = ApplicationProvider.getApplicationContext()
        com.tavro.core.util.TmdbBridge.clearCachesForTesting()
        com.tavro.core.util.TmdbBridge.configureStaticCatalog("")
    }

    @After
    fun tearDown() {
        com.tavro.core.util.TmdbBridge.clearCachesForTesting()
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialStateHasFallbackPosters() = runTest(testDispatcher) {
        val mockClient = fakeClient { 200 to """{"results": []}""" }

        val viewModel = OnboardingViewModel(application, mockClient, testDispatcher)
        // Before coroutines advance, initial state has fallback posters and isLoading = true
        val state = viewModel.postersState.value
        assertEquals(ShowcaseRowTop.size, state.topRowPosters.size)
        assertEquals(ShowcaseRowBottom.size, state.bottomRowPosters.size)
        assertTrue(state.isLoading)
    }

    @Test
    fun testSuccessfulPosterLoadPopulatesDynamicPosters() = runTest(testDispatcher) {
        val mockClient = fakeClient { url ->
            val body = when {
                url.contains("/trending/movie/day") -> """
                    {
                        "results": [
                            {
                                "id": 1001,
                                "title": "Dynamic Movie 1",
                                "poster_path": "/dyn_movie_1.jpg",
                                "release_date": "2026-01-01"
                                }
                            ]
                        }
                    """.trimIndent()
                    url.contains("/trending/tv/day") -> """
                        {
                            "results": [
                                {
                                    "id": 2001,
                                    "name": "Dynamic TV 1",
                                    "poster_path": "/dyn_tv_1.jpg",
                                    "first_air_date": "2026-02-01"
                                }
                            ]
                        }
                    """.trimIndent()
                    else -> """
                        {
                            "results": [
                                {
                                    "id": 3001,
                                    "title": "Top Ten All 1",
                                    "media_type": "movie",
                                    "poster_path": "/dyn_top_1.jpg",
                                    "release_date": "2026-03-01"
                                }
                            ]
                        }
                    """.trimIndent()
            }
            200 to body
        }

        val viewModel = OnboardingViewModel(application, mockClient, testDispatcher)
        advanceUntilIdle()

        val state = viewModel.postersState.value
        assertFalse(state.isLoading)
        assertTrue(state.isSuccess)
        assertNull(state.errorMessage)

        // Top row contains dynamic movie poster & top ten item
        assertTrue(state.topRowPosters.any { it.title == "Dynamic Movie 1" })
        assertTrue(state.topRowPosters.any { it.title == "Top Ten All 1" })
        assertTrue(state.topRowPosters[0].posterUrl.contains("/dyn_movie_1.jpg"))

        // Bottom row contains dynamic TV poster & top ten item
        assertTrue(state.bottomRowPosters.any { it.title == "Dynamic TV 1" })
        assertTrue(state.bottomRowPosters.any { it.title == "Top Ten All 1" })
        assertTrue(state.bottomRowPosters[0].posterUrl.contains("/dyn_tv_1.jpg"))

        // Preview posters contain mixed items
        assertTrue(state.previewPosters.isNotEmpty())
        assertTrue(state.previewPosters.any { it.title == "Top Ten All 1" })
        assertTrue(state.previewPosters.any { it.title == "Dynamic Movie 1" })
    }

    @Test
    fun testNetworkErrorGracefullyFallsBackToDefaults() = runTest(testDispatcher) {
        val mockClient = fakeClient { 500 to "{}" }

        val viewModel = OnboardingViewModel(application, mockClient, testDispatcher)
        advanceUntilIdle()

        val state = viewModel.postersState.value
        assertFalse(state.isLoading)
        assertFalse(state.isSuccess)
        // Fallback to default Showcase rows
        assertEquals(ShowcaseRowTop.size, state.topRowPosters.size)
        assertEquals(ShowcaseRowBottom.size, state.bottomRowPosters.size)
        assertEquals(5, state.previewPosters.size)
    }

    @Test
    fun testToShowcasePosterItemMapping() {
        val itemWithPoster = com.tavro.core.model.MediaItem(
            id = "123",
            title = "Test Movie",
            url = "",
            posterUrl = "https://image.tmdb.org/t/p/w780/test.jpg",
            type = MediaType.MOVIE,
            year = 2026
        )

        val showcaseItem = itemWithPoster.toShowcasePosterItem()
        assertNotNull(showcaseItem)
        assertEquals("Test Movie", showcaseItem?.title)
        assertEquals("Movie", showcaseItem?.genre)
        assertEquals("2026", showcaseItem?.year)
        assertEquals("https://image.tmdb.org/t/p/w780/test.jpg", showcaseItem?.posterUrl)
        assertNull(showcaseItem?.fallbackDrawableRes)

        val tvItemWithPoster = com.tavro.core.model.MediaItem(
            id = "125",
            title = "Test TV",
            url = "",
            posterUrl = "https://image.tmdb.org/t/p/w780/tv.jpg",
            type = MediaType.TV_SERIES,
            year = 2026
        )
        val tvShowcase = tvItemWithPoster.toShowcasePosterItem()
        assertNull(tvShowcase?.fallbackDrawableRes)

        val itemWithoutPoster = com.tavro.core.model.MediaItem(
            id = "124",
            title = "No Poster",
            url = "",
            posterUrl = null,
            type = MediaType.TV_SERIES,
            year = 2025
        )
        assertNull(itemWithoutPoster.toShowcasePosterItem())
    }
}
