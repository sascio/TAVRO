package com.tavro.ui.search

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.repository.GlobalSearchSnapshot
import com.tavro.core.repository.ProviderRepository
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.preferences.PreferencesRepository
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchViewModelTest {

    private lateinit var app: Application
    private lateinit var prefsRepo: PreferencesRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        prefsRepo = PreferencesRepository.getInstance(app)
    }

    @Test
    fun testRecentSearchesAddClearAndRestore() = runBlocking {
        prefsRepo.clearRecentSearches()
        prefsRepo.addRecentSearch("Batman")
        prefsRepo.addRecentSearch("Superman")

        val recents = prefsRepo.recentSearches.first()
        assertTrue(recents.contains("Superman"))
        assertTrue(recents.contains("Batman"))

        // Simulate "Clear all"
        val savedBackup = recents
        prefsRepo.clearRecentSearches()
        val emptyRecents = prefsRepo.recentSearches.first()
        assertTrue(emptyRecents.isEmpty())

        // Simulate "Undo" via restoreRecentSearches
        prefsRepo.restoreRecentSearches(savedBackup)
        val restoredRecents = prefsRepo.recentSearches.first()
        assertEquals(savedBackup, restoredRecents)
    }

    @Test
    fun testRecentSearchesSingleItemRemoval() = runBlocking {
        prefsRepo.clearRecentSearches()
        prefsRepo.addRecentSearch("Inception")
        prefsRepo.addRecentSearch("Interstellar")

        val recentsBefore = prefsRepo.recentSearches.first()
        assertEquals(2, recentsBefore.size)

        // Remove "Inception"
        prefsRepo.removeRecentSearch("Inception")
        val recentsAfter = prefsRepo.recentSearches.first()
        assertEquals(1, recentsAfter.size)
        assertFalse(recentsAfter.contains("Inception"))
        assertTrue(recentsAfter.contains("Interstellar"))
    }

    @Test
    fun testContinueWatchingTagFormattingForSeriesAndMovies() {
        // 1. Series with Season and Episode
        val seriesItem = PlaybackHistoryEntity(
            id = "default_user::test::show_1::3::7",
            mediaId = "show_1",
            title = "Breaking Bad",
            episodeTitle = "Fly",
            seasonNumber = 3,
            episodeNumber = 7,
            posterUrl = "https://example.com/bb_poster.jpg",
            backdropUrl = "https://example.com/bb_backdrop.jpg",
            currentPositionMs = 1200000L,
            durationMs = 2800000L,
            mediaType = "tv"
        )

        val isSeries = seriesItem.seasonNumber != null || seriesItem.episodeNumber != null ||
            seriesItem.mediaType?.contains("tv", ignoreCase = true) == true
        val seasonNum = seriesItem.seasonNumber ?: 1
        val episodeNum = seriesItem.episodeNumber ?: 1
        val tagText = if (isSeries) "S$seasonNum · E$episodeNum" else "Movie"
        assertEquals("S3 · E7", tagText)
        assertTrue(isSeries)

        // 2. Movie entity
        val movieItem = PlaybackHistoryEntity(
            id = "default_user::test::mov_1",
            mediaId = "mov_1",
            title = "Oppenheimer",
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            posterUrl = "https://example.com/opp_poster.jpg",
            backdropUrl = "https://example.com/opp_backdrop.jpg",
            currentPositionMs = 3600000L,
            durationMs = 10800000L,
            mediaType = "movie"
        )

        val isMovieSeries = movieItem.seasonNumber != null || movieItem.episodeNumber != null ||
            movieItem.mediaType?.contains("tv", ignoreCase = true) == true
        val movieTagText = if (isMovieSeries) "S${movieItem.seasonNumber ?: 1} · E${movieItem.episodeNumber ?: 1}" else "Movie"
        assertEquals("Movie", movieTagText)
        assertFalse(isMovieSeries)

        // 3. Subline logic: should use episodeTitle when present to avoid duplicate "S1:E1"
        val sublineText = if (!seriesItem.episodeTitle.isNullOrBlank()) {
            seriesItem.episodeTitle
        } else if (seriesItem.seasonNumber != null && seriesItem.episodeNumber != null) {
            "S${seriesItem.seasonNumber}:E${seriesItem.episodeNumber}"
        } else {
            "Continue watching"
        }
        assertEquals("Fly", sublineText)

        // When episodeTitle is missing, falls back cleanly
        val noEpisodeTitleItem = seriesItem.copy(episodeTitle = null)
        val fallbackSubline = if (!noEpisodeTitleItem.episodeTitle.isNullOrBlank()) {
            noEpisodeTitleItem.episodeTitle
        } else if (noEpisodeTitleItem.seasonNumber != null && noEpisodeTitleItem.episodeNumber != null) {
            "S${noEpisodeTitleItem.seasonNumber}:E${noEpisodeTitleItem.episodeNumber}"
        } else {
            "Continue watching"
        }
        assertEquals("S3:E7", fallbackSubline)
    }

    @Test
    fun testSearchSortBestMatchComparator() {
        val query = "star"
        val items = listOf(
            MediaItem(id = "1", title = "The Star", url = "https://example.com/1", posterUrl = null, type = MediaType.MOVIE, rating = "6.5"),
            MediaItem(id = "2", title = "Star", url = "https://example.com/2", posterUrl = null, type = MediaType.MOVIE, rating = "7.0"), // Exact match
            MediaItem(id = "3", title = "Star Wars", url = "https://example.com/3", posterUrl = null, type = MediaType.MOVIE, rating = "8.6"), // Prefix match
            MediaItem(id = "4", title = "A Star Is Born", url = "https://example.com/4", posterUrl = null, type = MediaType.MOVIE, rating = "7.8")
        )

        val q = query.trim().lowercase()
        val sorted = items.sortedWith(
            compareByDescending<MediaItem> { it.title.trim().lowercase() == q }
                .thenByDescending { it.title.trim().lowercase().startsWith(q) }
                .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
        )

        assertEquals("Star", sorted[0].title)
        assertEquals("Star Wars", sorted[1].title)
        assertEquals("A Star Is Born", sorted[2].title)
        assertEquals("The Star", sorted[3].title)
    }

    @Test
    fun testSearchFilterLogic() {
        val movies = listOf(
            MediaItem(id = "1", title = "Dune", url = "", posterUrl = null, type = MediaType.MOVIE, year = 2021),
            MediaItem(id = "2", title = "Dune: Part Two", url = "", posterUrl = null, type = MediaType.MOVIE, year = 2024),
            MediaItem(id = "3", title = "Arcane", url = "", posterUrl = null, type = MediaType.ANIME, year = 2021),
            MediaItem(id = "4", title = "Severance", url = "", posterUrl = null, type = MediaType.TV_SERIES, year = 2022)
        )

        // Filter by Type
        val moviesOnly = movies.filter { it.type == MediaType.MOVIE }
        assertEquals(2, moviesOnly.size)

        // Filter by Year
        val year2024 = movies.filter { it.year == 2024 }
        assertEquals(1, year2024.size)
        assertEquals("Dune: Part Two", year2024.first().title)

        // Filter by Decade "2020s"
        val decade2020s = movies.filter { (it.year ?: 0) in 2020..2029 }
        assertEquals(4, decade2020s.size)
    }

    @Test
    fun testPreviouslyReservedKeywordsBehaveAsStandardQueries() {
        val vm = SearchViewModel(app)
        vm.onQueryChange("::private")
        assertEquals("::private", vm.currentQuery.value)

        vm.onQueryChange("::vault")
        assertEquals("::vault", vm.currentQuery.value)
    }

    @Test
    fun testSearchGenreFilterMatchesExplicitGenresAndFallback() {
        val items = listOf(
            MediaItem(id = "1", title = "The Dark Knight", url = "", posterUrl = null, type = MediaType.MOVIE, genres = listOf("Action", "Crime", "Drama")),
            MediaItem(id = "2", title = "Superbad", url = "", posterUrl = null, type = MediaType.MOVIE, genres = listOf("Comedy")),
            MediaItem(id = "3", title = "Action Movie Without Genre Tag", url = "", posterUrl = null, type = MediaType.MOVIE, genres = emptyList())
        )

        val selectedGenre = "Action"
        val filtered = items.filter { item ->
            item.genres.any { it.equals(selectedGenre, ignoreCase = true) } ||
            item.title.contains(selectedGenre, ignoreCase = true) ||
            item.quality?.contains(selectedGenre, ignoreCase = true) == true ||
            (selectedGenre.equals("Anime", ignoreCase = true) && item.type == MediaType.ANIME)
        }

        assertEquals(2, filtered.size)
        assertTrue(filtered.any { it.id == "1" }) // matched via genres
        assertTrue(filtered.any { it.id == "3" }) // matched via title
        assertFalse(filtered.any { it.id == "2" })
    }

    @Test
    fun testClearQueryMaintainsResultsActiveStateWhenInResultsMode() {
        val vm = SearchViewModel(app)
        vm.isResultsActive.value = true
        vm.onQueryChange("Dune")
        assertEquals("Dune", vm.currentQuery.value)

        vm.clearQuery()
        assertEquals("", vm.currentQuery.value)
        assertTrue("Results mode must stay active when clearQuery() is called in results mode", vm.isResultsActive.value)
        assertFalse(vm.isRefining.value)
        val state = vm.uiState.value
        assertTrue("uiState must be Results with empty list when query is cleared in results mode", state is SearchUiState.Results && state.items.isEmpty())
    }

    @Test
    fun testOnQueryChangeBlankClearsResultsInResultsMode() {
        val vm = SearchViewModel(app)
        vm.isResultsActive.value = true
        vm.onQueryChange("Batman")
        assertEquals("Batman", vm.currentQuery.value)

        // Backspacing to blank
        vm.onQueryChange("")
        assertEquals("", vm.currentQuery.value)
        assertTrue(vm.isResultsActive.value)
        assertFalse(vm.isRefining.value)
        val state = vm.uiState.value
        assertTrue("uiState must be Results with empty list when query is blank in results mode", state is SearchUiState.Results && state.items.isEmpty())
    }

    @Test
    fun testBackToSearchResetsResultsActiveAndRefining() {
        val vm = SearchViewModel(app)
        vm.isResultsActive.value = true
        vm.isRefining.value = true

        vm.backToSearch()
        assertFalse(vm.isResultsActive.value)
        assertFalse(vm.isRefining.value)
    }

    @Test
    fun testOnQueryChangeDoesNotSearchOnlineUntilSubmitted() = runBlocking {
        val searchCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val fakeRepo = object : com.tavro.core.repository.ProviderRepository(com.tavro.core.registry.PluginRegistry()) {
            override fun searchGlobalProgressive(query: String): kotlinx.coroutines.flow.Flow<com.tavro.core.repository.GlobalSearchSnapshot> {
                searchCalls.incrementAndGet()
                return kotlinx.coroutines.flow.flowOf(
                    com.tavro.core.repository.GlobalSearchSnapshot(
                        items = listOf(
                            MediaItem(
                                id = "66732",
                                title = "Stranger Things",
                                url = "tmdb://66732",
                                posterUrl = "https://image.tmdb.org/t/p/w780/st.jpg",
                                type = MediaType.TV_SERIES,
                                year = 2016,
                                rating = "8.6"
                            )
                        ),
                        isRefining = false
                    )
                )
            }
        }

        val vm = SearchViewModel(app, fakeRepo)
        vm.onQueryChange("stranger")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        kotlinx.coroutines.delay(700L)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(0, searchCalls.get())
        assertFalse(vm.isResultsActive.value)

        vm.submitImmediateSearch("stranger")
        val deadline = System.currentTimeMillis() + 2000L
        while (searchCalls.get() == 0 && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(20L)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(1, searchCalls.get())
        assertTrue(vm.isResultsActive.value)
        assertEquals("stranger", vm.submittedQuery.value)
    }

    @Test
    fun testRankSearchResultsBestMatchOrdersExactPrefixLatestAndDemotesUnratedStubs() {
        val items = listOf(
            MediaItem(
                id = "stub",
                title = "Dune: Messiah",
                url = "tmdb://stub",
                posterUrl = null,
                type = MediaType.MOVIE,
                year = 2027,
                rating = null,
                releaseDate = "2027-12-01"
            ),
            MediaItem(
                id = "old_prefix",
                title = "Dune: Frank Herbert",
                url = "tmdb://old",
                posterUrl = "https://image.tmdb.org/t/p/w780/old.jpg",
                type = MediaType.TV_SERIES,
                year = 2000,
                rating = "7.4",
                releaseDate = "2000-12-03"
            ),
            MediaItem(
                id = "new_prefix",
                title = "Dune: Part Two",
                url = "tmdb://new",
                posterUrl = "https://image.tmdb.org/t/p/w780/new.jpg",
                type = MediaType.MOVIE,
                year = 2024,
                rating = "8.3",
                releaseDate = "2024-02-27"
            ),
            MediaItem(
                id = "exact_old",
                title = "Dune",
                url = "tmdb://1984",
                posterUrl = "https://image.tmdb.org/t/p/w780/1984.jpg",
                type = MediaType.MOVIE,
                year = 1984,
                rating = "6.3",
                releaseDate = "1984-12-14"
            ),
            MediaItem(
                id = "exact_new",
                title = "Dune",
                url = "tmdb://2021",
                posterUrl = "https://image.tmdb.org/t/p/w780/2021.jpg",
                type = MediaType.MOVIE,
                year = 2021,
                rating = "7.8",
                releaseDate = "2021-09-15"
            ),
            MediaItem(
                id = "contains",
                title = "Jodorowsky's Dune",
                url = "tmdb://doc",
                posterUrl = "https://image.tmdb.org/t/p/w780/doc.jpg",
                type = MediaType.MOVIE,
                year = 2013,
                rating = "8.0",
                releaseDate = "2013-05-18"
            )
        )

        val ranked = rankSearchResultsBestMatch(items, "dune")
        assertEquals(
            listOf("exact_new", "exact_old", "new_prefix", "old_prefix", "stub", "contains"),
            ranked.map { it.id }
        )
    }

    @Test
    fun normalizeSearchTextFoldsDiacritics() {
        assertEquals("amelie", normalizeSearchText("Amélie"))
        assertEquals("pokemon", normalizeSearchText("Pokémon!!"))
        // Decomposed (NFD) input folds identically to precomposed (NFC).
        val nfd = java.text.Normalizer.normalize(
            "Amélie",
            java.text.Normalizer.Form.NFD,
        )
        assertEquals("amelie", normalizeSearchText(nfd))
        // ASCII behavior is unchanged.
        assertEquals("the matrix", normalizeSearchText("  The Matrix  "))
    }

    @Test
    fun matchesSearchTokensFindsAlternateTitles() {
        val withAlt = listOf("Hagane no Renkinjutsushi")
        // canonical title miss, alternate title hit
        org.junit.Assert.assertFalse(matchesSearchTokens("Fullmetal Alchemist", "Hagane"))
        org.junit.Assert.assertTrue(
            matchesSearchTokens("Fullmetal Alchemist", "Hagane", withAlt),
        )
        // original title hit for anime queries
        org.junit.Assert.assertTrue(
            matchesSearchTokens("Frieren: Beyond Journey's End", "sousou", listOf("Sousou no Frieren")),
        )
        // empty alts behave exactly as before
        org.junit.Assert.assertTrue(matchesSearchTokens("The Matrix", "matrix"))
        org.junit.Assert.assertFalse(matchesSearchTokens("The Matrix", "inception"))
    }

    @Test
    fun rankSearchResultsUsesAltTitlesWithoutBeatingCanonicalMatches() {
        val canonical = MediaItem(
            id = "canonical",
            title = "Naruto",
            url = "tmdb://1",
            posterUrl = null,
            type = MediaType.TV_SERIES,
            year = 2002,
        )
        val altOnly = MediaItem(
            id = "alt_only",
            title = "Boruto",
            url = "tmdb://2",
            posterUrl = null,
            type = MediaType.TV_SERIES,
            year = 2017,
            altTitles = listOf("Naruto Gaiden"),
        )
        val ranked = rankSearchResultsBestMatch(listOf(altOnly, canonical), "Naruto")
        // canonical exact match still wins over an alternate-title match
        assertEquals("canonical", ranked.first().id)

        // but an alternate title CAN surface a result that would rank 0 otherwise
        val rankedAlts = rankSearchResultsBestMatch(listOf(altOnly), "Naruto Gaiden")
        assertEquals("alt_only", rankedAlts.first().id)
        assertEquals(1, rankedAlts.size)
    }

    @Test
    fun recentSearchesDeduplicateCaseInsensitivelyAndRespectCap() = runBlocking {
        prefsRepo.clearRecentSearches()
        prefsRepo.addRecentSearch("Dune")
        prefsRepo.addRecentSearch("dune") // duplicate — case-insensitive
        prefsRepo.addRecentSearch("DUNE")
        val afterDupes = prefsRepo.recentSearches.first()
        assertEquals(listOf("DUNE"), afterDupes)

        // Cap: newest first, maximum 10 entries
        for (i in 1..12) {
            prefsRepo.addRecentSearch("Query $i")
        }
        val capped = prefsRepo.recentSearches.first()
        assertEquals(10, capped.size)
        assertEquals("Query 12", capped.first())
        assertTrue("older entries must age out: $capped", !capped.contains("Query 1"))

        prefsRepo.clearRecentSearches()
    }

    @Test
    fun recentSearchesAreStoredPerProfile() = runBlocking {
        prefsRepo.clearRecentSearchesForProfile("profile_a")
        prefsRepo.clearRecentSearchesForProfile("profile_b")
        prefsRepo.addRecentSearchForProfile("profile_a", "Alpha Query")
        prefsRepo.addRecentSearchForProfile("profile_b", "Beta Query")

        val a = prefsRepo.recentSearchesForProfile("profile_a").first()
        val b = prefsRepo.recentSearchesForProfile("profile_b").first()
        assertTrue(a.contains("Alpha Query"))
        assertTrue(!a.contains("Beta Query"))
        assertTrue(b.contains("Beta Query"))
        assertTrue(!b.contains("Alpha Query"))

        // Removing from one profile must not touch the other
        prefsRepo.removeRecentSearchForProfile("profile_a", "Alpha Query")
        assertTrue(prefsRepo.recentSearchesForProfile("profile_a").first().isEmpty())
        assertTrue(prefsRepo.recentSearchesForProfile("profile_b").first().contains("Beta Query"))

        prefsRepo.clearRecentSearchesForProfile("profile_a")
        prefsRepo.clearRecentSearchesForProfile("profile_b")
    }

    @Test
    fun rankSearchResultsMatchesAccentedQueryToAsciiTitles() {
        val items = listOf(
            MediaItem(
                id = "accented_hit",
                title = "Amelie",
                url = "tmdb://19404",
                posterUrl = null,
                type = MediaType.MOVIE,
                year = 2001,
            ),
            MediaItem(
                id = "other",
                title = "Zodiac",
                url = "tmdb://z",
                posterUrl = null,
                type = MediaType.MOVIE,
                year = 2007,
            ),
        )
        val ranked = rankSearchResultsBestMatch(items, "Amélie")
        assertEquals("accented_hit", ranked.first().id)
        assertTrue(matchesSearchTokens("Amélie", "amelie"))
        assertTrue(matchesSearchTokens("Amelie", "Amélie"))
    }

    // ---------------------------------------------------------------
    // Stale-query overwrite protection: a superseded in-flight search
    // must never clobber results that a newer query already produced.
    // Runs fully inline on Robolectric's main thread (Main.immediate);
    // looper pumping previously deadlocked CI, so there is none here.
    // ---------------------------------------------------------------

    private class ScriptedSearchRepository(
        private val responses: Map<String, List<MediaItem>>
    ) : com.tavro.data.repository.SearchRepository {
        val slowGate = kotlinx.coroutines.CompletableDeferred<Unit>()
        override suspend fun globalSearch(query: String, mediaTypes: List<MediaItem.MediaType>): List<MediaItem> {
            if (query.startsWith("slow")) slowGate.await()
            return responses[query] ?: emptyList()
        }

        override suspend fun searchByAniListId(
            id: String,
            mediaType: MediaItem.MediaType,
            title: String
        ): MediaItem? = responses[id]?.firstOrNull()

        override suspend fun getDetails(id: String, provider: String): MediaDetails? = null
        override suspend fun getHomeCatalog(): List<com.tavro.data.models.CatalogRow> = emptyList()
        override suspend fun getTrending(): List<MediaItem> = emptyList()
        override suspend fun getPopularMovies(): List<MediaItem> = emptyList()
        override suspend fun getPopularTv(): List<MediaItem> = emptyList()
        override suspend fun getTopRatedMovies(): List<MediaItem> = emptyList()
        override suspend fun getUpcomingMovies(): List<MediaItem> = emptyList()
        override suspend fun getAiringTodayTv(): List<MediaItem> = emptyList()
        override suspend fun getOnTheAirTv(): List<MediaItem> = emptyList()
        override suspend fun getAnimeTrending(): List<MediaItem> = emptyList()
        override suspend fun getAnimePopular(): List<MediaItem> = emptyList()
        override suspend fun getAnimeTopRated(): List<MediaItem> = emptyList()
        override suspend fun getAnimeUpcoming(): List<MediaItem> = emptyList()
        override suspend fun getMovieProviders(): List<com.tavro.data.models.ProviderItem> = emptyList()
        override suspend fun getTvProviders(): List<com.tavro.data.models.ProviderItem> = emptyList()
        override suspend fun getAnimeProviders(): List<com.tavro.data.models.ProviderItem> = emptyList()
        override suspend fun getHomeProviders(): List<com.tavro.data.models.ProviderItem> = emptyList()
        override suspend fun getAllProviders(): List<com.tavro.data.models.ProviderItem> = emptyList()
        override suspend fun discoverMedia(id: String, provider: String): com.tavro.data.models.DiscoverMediaResult? = null
        override suspend fun findMatchingProvider(
            id: String,
            mediaType: MediaItem.MediaType,
            title: String,
            year: Int?
        ): com.tavro.data.models.ProviderItem? = null
        override suspend fun getProvidersForMediaType(mediaType: MediaItem.MediaType): List<com.tavro.data.models.ProviderItem> = emptyList()
    }

    @Test
    fun staleQueryDoesNotOverwriteNewerResults() = runBlocking {
        val fastResult = MediaItem(
            id = "tmdb:fast", title = "Fast Result",
            mediaType = MediaItem.MediaType.TV_SERIES, year = 2024
        )
        val slowResult = MediaItem(
            id = "tmdb:slow", title = "Slow Result",
            mediaType = MediaItem.MediaType.TV_SERIES, year = 2024
        )
        val repository = ScriptedSearchRepository(
            mapOf("slowquery" to listOf(slowResult), "fastquery" to listOf(fastResult))
        )
        val vm = SearchViewModel(application, repository)

        vm.submitImmediateSearch("slowquery")
        vm.submitImmediateSearch("fastquery")
        repository.slowGate.complete(Unit) // released AFTER the newer query finished

        val state = vm.uiState.value
        assertTrue(
            "superseded slow query must not overwrite newer results: $state",
            state is SearchViewModel.SearchUiState.Results &&
                state.query == "fastquery" &&
                state.items.map { it.id } == listOf("tmdb:fast")
        )
    }
}
