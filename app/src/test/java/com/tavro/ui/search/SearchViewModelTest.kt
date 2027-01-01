package com.tavro.ui.search

import android.app.Application
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.registry.PluginRegistry
import com.tavro.core.repository.GlobalSearchSnapshot
import com.tavro.core.repository.ProviderRepository
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.preferences.PreferencesRepository
import com.tavro.data.security.TokenCipher
import java.io.File
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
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

    // Isolated DataStore scopes/files created per recent-search test;
    // cancelled/deleted in tearDown so no file lock outlives a test.
    private val isolatedScopes = mutableListOf<CoroutineScope>()
    private val isolatedFiles = mutableListOf<File>()

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        isolatedScopes.forEach { it.cancel() }
        isolatedScopes.clear()
        isolatedFiles.forEach { it.delete() }
        isolatedFiles.clear()
    }

    /**
     * Fresh PreferencesRepository on its own temp-file DataStore.
     *
     * The recent-search tests used to run against the singleton
     * tavro_settings store. In CI they hung inside DataStore edit/first
     * (60s JUnit timeout fired; stack only showed runBlocking waiting):
     * the same store is collected Eagerly by SearchViewModel on the
     * paused Robolectric Main looper while runBlocking blocks the test
     * thread, and parallel forks share the same store name. An isolated
     * store has no ViewModel collector, no other fork, and no legacy
     * migration contention, so edit/first complete on Dispatchers.IO.
     * Feature semantics under test are unchanged.
     */
    private fun isolatedPreferencesRepository(): PreferencesRepository {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File.createTempFile("tavro-search-test-", ".preferences_pb")
        // DataStore requires the file to not pre-exist as an empty file
        // in some versions; delete so it creates it fresh.
        file.delete()
        isolatedScopes += scope
        isolatedFiles += file
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        val identityCipher = object : TokenCipher {
            override fun encrypt(plaintext: String): String = plaintext
            override fun decrypt(stored: String): String = stored
        }
        return PreferencesRepository.createForTesting(app, identityCipher, dataStore)
    }

    @Test(timeout = 60_000)
    fun testRecentSearchesAddClearAndRestore() = runBlocking {
        val prefsRepo = isolatedPreferencesRepository()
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

    @Test(timeout = 60_000)
    fun testRecentSearchesSingleItemRemoval() = runBlocking {
        val prefsRepo = isolatedPreferencesRepository()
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
    fun testPreviouslyReservedKeywordsBehaveAsStandardQueries() {
        val vm = SearchViewModel(app)
        vm.onQueryChange("::private")
        assertEquals("::private", vm.currentQuery.value)

        vm.onQueryChange("::vault")
        assertEquals("::vault", vm.currentQuery.value)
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

    // 60s guard kept on all recent-search tests: if a DataStore hang
    // ever regresses it fails fast with a stack trace instead of
    // stalling CI to the 90m Gradle task timeout. With the isolated
    // store these tests complete in well under a second.
    @Test(timeout = 60_000)
    fun recentSearchesDeduplicateCaseInsensitivelyAndRespectCap() = runBlocking {
        val prefsRepo = isolatedPreferencesRepository()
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

    @Test(timeout = 60_000)
    fun recentSearchesAreStoredPerProfile() = runBlocking {
        val prefsRepo = isolatedPreferencesRepository()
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
    // Stale-query overwrite protection: a superseded search's late
    // emissions must never replace the newer query's results.
    // Pumping uses idleMainLooper() + real delays inside a deadline
    // (the proven-safe pattern from testOnQueryChangeDoesNotSearch...);
    // Robolectric idleFor() deadlocked CI.
    // ---------------------------------------------------------------

    private class ScriptedSearchRepository : ProviderRepository(PluginRegistry()) {
        override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()

        // The slow query emits only after a real delay — a late emission
        // that arrives after supersession would overwrite newer results.
        override fun searchGlobalProgressive(query: String): Flow<GlobalSearchSnapshot> = when (query) {
            "slowquery" -> flow {
                kotlinx.coroutines.delay(1_500L)
                emit(
                    GlobalSearchSnapshot(
                        items = listOf(
                            MediaItem(id = "slow-item", title = "Slow Result", url = "s://1", posterUrl = null, type = MediaType.MOVIE)
                        ),
                        isRefining = false
                    )
                )
            }
            else -> flow {
                emit(
                    GlobalSearchSnapshot(
                        items = listOf(
                            MediaItem(id = "fast-item", title = "Fast Result", url = "f://1", posterUrl = null, type = MediaType.MOVIE)
                        ),
                        isRefining = false
                    )
                )
            }
        }
    }

    @Test
    fun staleQueryDoesNotOverwriteNewerResults() = runBlocking {
        val vm = SearchViewModel(app, ScriptedSearchRepository())

        suspend fun pumpFor(ms: Long) {
            val deadline = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(10L)
            }
        }

        // Start the slow search (emits at +1500ms), then supersede it.
        vm.submitImmediateSearch("slowquery")
        pumpFor(300L)
        vm.submitImmediateSearch("fastquery")
        pumpFor(300L)

        // Wait past the slow emission window: if cancellation failed, the
        // late slow emission would arrive and overwrite the fast results.
        pumpFor(2_000L)

        val state = vm.uiState.value
        assertTrue("expected Results state, got $state", state is SearchUiState.Results)
        state as SearchUiState.Results
        assertEquals("fastquery", state.query)
        assertEquals(listOf("fast-item"), state.items.map { it.id })
    }

    // ---------------------------------------------------------------
    // Category filter on the Trending discovery list: choosing
    // Series/Anime/Live TV must load that category's titles instead
    // of leaving the default movies-only trending list on screen.
    // ---------------------------------------------------------------

    private class BrowseRepository : ProviderRepository(PluginRegistry()) {
        val browseCalls = mutableListOf<Triple<MediaType?, String?, String?>>()

        override suspend fun getCachedTrendingItems(limit: Int): List<MediaItem> = listOf(
            MediaItem(id = "m1", title = "Trending Movie", url = "", posterUrl = null, type = MediaType.MOVIE, year = 2026)
        )

        override suspend fun getSearchBrowseItems(
            type: MediaType?,
            genre: String?,
            year: String?,
            limit: Int
        ): List<MediaItem> {
            browseCalls += Triple(type, genre, year)
            // Deliberately include a movie in every response: the
            // ViewModel guard must never let it leak into another
            // category's Trending list.
            val own = when (type) {
                MediaType.TV_SERIES -> MediaItem(id = "s1", title = "Trending Series", url = "", posterUrl = null, type = MediaType.TV_SERIES, year = 2025, genres = listOf("Action & Adventure"))
                MediaType.ANIME -> MediaItem(id = "a1", title = "Trending Anime", url = "", posterUrl = null, type = MediaType.ANIME, year = 2026, genres = listOf("Animation"))
                MediaType.LIVE_TV -> MediaItem(id = "l1", title = "Live Channel", url = "", posterUrl = null, type = MediaType.LIVE_TV)
                else -> MediaItem(id = "m2", title = "Browse Movie", url = "", posterUrl = null, type = MediaType.MOVIE, year = 2026)
            }
            return listOf(
                MediaItem(id = "leak", title = "Leaked Movie", url = "", posterUrl = null, type = MediaType.MOVIE, year = 2026),
                own
            )
        }
    }

    @Test
    fun categoryFilterLoadsThatCategorysTrendingTitles() = runBlocking {
        val repo = BrowseRepository()
        val vm = SearchViewModel(app, repo)

        suspend fun pumpUntilBrowse(expectedId: String) {
            val deadline = System.currentTimeMillis() + 3_000L
            while (vm.browseItems.value.map { it.id } != listOf(expectedId) &&
                System.currentTimeMillis() < deadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(10L)
            }
            assertEquals(listOf(expectedId), vm.browseItems.value.map { it.id })
        }

        vm.setTypeFilter(MediaType.TV_SERIES)
        pumpUntilBrowse("s1")

        vm.setTypeFilter(MediaType.ANIME)
        pumpUntilBrowse("a1")

        vm.setTypeFilter(MediaType.LIVE_TV)
        pumpUntilBrowse("l1")

        // Genre + year combine with the category.
        vm.setTypeFilter(MediaType.TV_SERIES)
        vm.setGenreFilter("Action")
        vm.setYearFilter("2025")
        pumpUntilBrowse("s1")
        assertTrue(
            repo.browseCalls.contains(Triple(MediaType.TV_SERIES, "Action", "2025"))
        )

        // Clearing filters returns to the default trending list.
        vm.clearFilters()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(vm.browseItems.value.isEmpty())
        assertFalse(vm.hasActiveBrowseFilter)
    }
}
