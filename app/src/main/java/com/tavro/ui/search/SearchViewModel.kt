package com.tavro.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.repository.ProviderRepository
import com.tavro.core.util.StaleDataTracker
import com.tavro.data.preferences.PreferencesRepository
import com.tavro.data.profile.ProfileManager
import com.tavro.ui.util.UserError
import com.tavro.ui.util.toUserError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class SearchSortOption(
    val displayName: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    BEST_MATCH("Best match", com.tavro.R.string.search_sort_best_match),
    RATING("Rating", com.tavro.R.string.search_sort_rating),
    NEWEST("Newest", com.tavro.R.string.search_sort_newest),
    A_TO_Z("A to Z", com.tavro.R.string.search_sort_a_to_z)
}

sealed interface SearchUiState {
    data class Trending(val items: List<MediaItem>, val isLoading: Boolean = false) : SearchUiState
    object Searching : SearchUiState
    data class Results(val query: String, val items: List<MediaItem>) : SearchUiState
    data class Empty(val query: String) : SearchUiState
    data class Error(
        val error: UserError = UserError.Unknown,
        val message: String = ""
    ) : SearchUiState
}

class SearchViewModel(
    application: Application,
    private val repository: ProviderRepository = ProviderRepository.Default
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, ProviderRepository.Default)

    private val preferencesRepository = PreferencesRepository.getInstance(application)
    private val profileManager = ProfileManager.getInstance(application)

    @OptIn(ExperimentalCoroutinesApi::class)
    val recentSearches: StateFlow<List<String>> = profileManager.activeProfile
        .flatMapLatest { profile ->
            preferencesRepository.recentSearchesForProfile(profile.id)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyList()
        )

    val availableProviders: StateFlow<List<String>> = combine(
        repository.registry.plugins,
        repository.registry.disabledPlugins
    ) { plugins, disabled ->
        plugins
            .filter { plugin ->
                plugin.name.isNotBlank() &&
                plugin.name != "No Provider" &&
                !disabled.any { it.equals(plugin.name, ignoreCase = true) }
            }
            .map { it.name }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Trending(items = emptyList(), isLoading = true))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val currentQuery = MutableStateFlow("")

    // Screen navigation state: whether currently showing the Results screen
    val isResultsActive = MutableStateFlow(false)

    // Background refinement indicator for live debounce without flashing skeletons
    val isRefining = MutableStateFlow(false)

    // True when primary addon search finished and Cloudflare deep search hasn't run yet
    val canExpandSearch = MutableStateFlow(false)

    // Non-null when typo/spacing auto-correction resolved results for a canonical title
    val correctedQuery = MutableStateFlow<String?>(null)

    // Three core filter dropdowns + Sort
    val selectedTypeFilter = MutableStateFlow<MediaType?>(null)
    val selectedGenreFilter = MutableStateFlow<String?>(null)
    val selectedYearFilter = MutableStateFlow<String?>(null)
    val selectedSort = MutableStateFlow(SearchSortOption.BEST_MATCH)

    // Kept for backward compatibility
    val selectedProviderFilter = MutableStateFlow<String?>(null)
    val selectedQualityFilter = MutableStateFlow<String?>(null)

    // Cached trending items for suggestions during No Results
    private val _cachedTrendingItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val cachedTrendingItems: StateFlow<List<MediaItem>> = _cachedTrendingItems.asStateFlow()

    private val _localMatches = MutableStateFlow<List<MediaItem>>(emptyList())
    val localMatches: StateFlow<List<MediaItem>> = _localMatches.asStateFlow()

    private val _submittedQuery = MutableStateFlow("")
    val submittedQuery: StateFlow<String> = _submittedQuery.asStateFlow()

    // True when the last search served stale (disk) data after a network
    // failure — surfaced as a "cached results" notice with a retry action.
    private val _staleResults = MutableStateFlow(false)
    val staleResults: StateFlow<Boolean> = _staleResults.asStateFlow()

    private var searchJob: Job? = null

    // Trending-list titles for the selected category/genre/year when
    // no query is submitted. Without this the discovery pane only
    // ever showed the default trending row (movies), whatever
    // category was chosen.
    private val _browseItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val browseItems: StateFlow<List<MediaItem>> = _browseItems.asStateFlow()
    val isBrowseLoading = MutableStateFlow(false)
    private var browseJob: Job? = null
    private val browseCache = mutableMapOf<String, List<MediaItem>>()

    /** True when any dropdown filter is narrowing the Trending list. */
    val hasActiveBrowseFilter: Boolean
        get() = selectedTypeFilter.value != null ||
            !selectedGenreFilter.value.isNullOrBlank() ||
            !selectedYearFilter.value.isNullOrBlank()

    init {
        loadTrending()
    }

    fun setTypeFilter(type: MediaType?) {
        selectedTypeFilter.value = type
        onFiltersChanged()
    }

    fun setGenreFilter(genre: String?) {
        selectedGenreFilter.value = if (genre == "All genres" || genre == "All") null else genre
        onFiltersChanged()
    }

    fun setYearFilter(year: String?) {
        selectedYearFilter.value = if (year == "Any year" || year == "All") null else year
        onFiltersChanged()
    }

    private fun onFiltersChanged() {
        // Instant local matches must honour the new filter too.
        if (currentQuery.value.isNotBlank() && !isResultsActive.value) {
            refreshLocalMatches(currentQuery.value.trim())
        }
        refreshBrowseItems()
    }

    /**
     * Loads Trending titles for the current filter combination.
     * No filter = the default trending list (unchanged). Any filter
     * = that category's own titles from the repository, then the
     * shared client-side filter as a guard so another category's
     * titles can never leak in.
     */
    fun refreshBrowseItems() {
        if (!hasActiveBrowseFilter) {
            browseJob?.cancel()
            isBrowseLoading.value = false
            _browseItems.value = emptyList()
            return
        }
        val type = selectedTypeFilter.value
        val genre = selectedGenreFilter.value
        val year = selectedYearFilter.value
        val key = "${type?.name}|$genre|$year"
        browseCache[key]?.let {
            _browseItems.value = it
            isBrowseLoading.value = false
            return
        }
        browseJob?.cancel()
        isBrowseLoading.value = true
        browseJob = viewModelScope.launch {
            try {
                val fetched = repository.getSearchBrowseItems(type, genre, year, limit = 20)
                // A newer filter selection supersedes this load.
                if ("${selectedTypeFilter.value?.name}|${selectedGenreFilter.value}|${selectedYearFilter.value}" != key) {
                    return@launch
                }
                val filtered = applySearchFilters(fetched, type, genre, year)
                browseCache[key] = filtered
                _browseItems.value = filtered
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                android.util.Log.w("SearchViewModel", "Browse load failed for $key", e)
                _browseItems.value = emptyList()
            } finally {
                if ("${selectedTypeFilter.value?.name}|${selectedGenreFilter.value}|${selectedYearFilter.value}" == key) {
                    isBrowseLoading.value = false
                }
            }
        }
    }

    fun setSort(sort: SearchSortOption) {
        selectedSort.value = sort
    }

    fun clearFilters() {
        selectedTypeFilter.value = null
        selectedGenreFilter.value = null
        selectedYearFilter.value = null
        selectedProviderFilter.value = null
        selectedQualityFilter.value = null
        // Note: Preserves selectedSort so user preference remains intact
        onFiltersChanged()
    }

    fun setProviderFilter(provider: String?) {
        selectedProviderFilter.value = provider
    }

    fun setQualityFilter(quality: String?) {
        selectedQualityFilter.value = quality
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length >= 2) {
            viewModelScope.launch {
                val profileId = profileManager.activeProfile.value.id
                preferencesRepository.addRecentSearchForProfile(profileId, clean)
            }
        }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch {
            val profileId = profileManager.activeProfile.value.id
            preferencesRepository.removeRecentSearchForProfile(profileId, query)
        }
    }

    fun commitSearch(query: String) {
        val clean = query.trim()
        if (clean.length >= 2) {
            addRecentSearch(clean)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            val profileId = profileManager.activeProfile.value.id
            preferencesRepository.clearRecentSearchesForProfile(profileId)
        }
    }

    fun undoClearRecentSearches(items: List<String>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val profileId = profileManager.activeProfile.value.id
            preferencesRepository.restoreRecentSearchesForProfile(profileId, items)
        }
    }

    fun loadTrending() {
        viewModelScope.launch {
            if (currentQuery.value.isNotBlank() && isResultsActive.value) return@launch
            val cached = _cachedTrendingItems.value
            if (cached.isNotEmpty()) {
                if (currentQuery.value.isBlank() || !isResultsActive.value) {
                    _uiState.value = SearchUiState.Trending(items = cached, isLoading = false)
                }
                return@launch
            }
            _uiState.value = SearchUiState.Trending(
                items = emptyList(),
                isLoading = true
            )
            try {
                val trendingItems = repository.getCachedTrendingItems(limit = 20)
                _cachedTrendingItems.value = trendingItems
                if (currentQuery.value.isBlank() || !isResultsActive.value) {
                    _uiState.value = SearchUiState.Trending(items = trendingItems, isLoading = false)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                android.util.Log.w("SearchViewModel", "Failed to load trending items", e)
                if (currentQuery.value.isBlank() || !isResultsActive.value) {
                    val currentItems = _cachedTrendingItems.value
                    if (currentItems.isNotEmpty()) {
                        _uiState.value = SearchUiState.Trending(items = currentItems, isLoading = false)
                    } else {
                        _uiState.value = SearchUiState.Error(
                            error = e.toUserError(),
                            message = ""
                        )
                    }
                }
            }
        }
    }

    fun submitImmediateSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            clearQueryAndBack()
            return
        }
        _localMatches.value = emptyList()
        _submittedQuery.value = trimmed
        currentQuery.value = trimmed
        isResultsActive.value = true
        canExpandSearch.value = false
        correctedQuery.value = null
        searchJob?.cancel()
        commitSearch(trimmed)
        searchJob = launchGlobalSearch(query = trimmed, debounceMs = 0L)
    }

    fun onQueryChange(newQuery: String) {
        currentQuery.value = newQuery
        searchJob?.cancel()

        val clean = newQuery.trim()
        if (clean.isBlank()) {
            isRefining.value = false
            canExpandSearch.value = false
            correctedQuery.value = null
            _localMatches.value = emptyList()
            if (isResultsActive.value) {
                _uiState.value = SearchUiState.Results("", emptyList())
            } else {
                loadTrending()
            }
            return
        }

        if (clean.length >= 2 && !isResultsActive.value) {
            refreshLocalMatches(clean)
        } else {
            _localMatches.value = emptyList()
        }
    }

    private fun refreshLocalMatches(clean: String) {
        val catalogHits = com.tavro.core.util.TmdbBridge.searchLocalCachedCatalogs(clean, limit = 24)
        val trendingHits = _cachedTrendingItems.value.filter {
            matchesSearchTokens(it.title, clean, it.altTitles)
        }
        val browseHits = _browseItems.value.filter {
            matchesSearchTokens(it.title, clean, it.altTitles)
        }
        val deduped = (catalogHits + browseHits + trendingHits).distinctBy { it.type to it.id }
        val filtered = applySearchFilters(
            deduped,
            selectedTypeFilter.value,
            selectedGenreFilter.value,
            selectedYearFilter.value
        )
        _localMatches.value = rankSearchResultsBestMatch(filtered, clean).take(8)
    }

    private fun launchGlobalSearch(query: String, debounceMs: Long): Job = viewModelScope.launch {
        // Nuvio-style request reuse: an identical query that already produced
        // results is not re-fetched (search requests are deduplicated).
        // Error/Empty/Trending states always re-run, so Retry keeps working.
        val completed = _uiState.value
        if (completed is SearchUiState.Results &&
            completed.query == query &&
            completed.items.isNotEmpty()
        ) {
            isRefining.value = false
            return@launch
        }
        val hasExistingResults = _uiState.value is SearchUiState.Results
        if (hasExistingResults) {
            isRefining.value = true
        }
        if (debounceMs > 0L) {
            delay(debounceMs)
        }
        if (!hasExistingResults && _uiState.value !is SearchUiState.Results) {
            _uiState.value = SearchUiState.Searching
        }
        val staleBaseline = StaleDataTracker.lastMarkMs("search") ?: 0L
        try {
            repository.searchGlobalProgressive(query).collect { snapshot ->
                isRefining.value = snapshot.isRefining
                correctedQuery.value = snapshot.correctedQuery
                canExpandSearch.value = !snapshot.isRefining && !snapshot.usedDeepCatalog
                when {
                    snapshot.items.isNotEmpty() -> {
                        _uiState.value = SearchUiState.Results(query, snapshot.items)
                    }
                    // TMDB leg failed (HTTP/parse) and no provider filled the gap:
                    // surface a retryable error instead of a misleading "No results".
                    snapshot.tmdbFailed && !snapshot.isRefining -> {
                        _uiState.value = SearchUiState.Error(
                            error = com.tavro.ui.util.UserError.SourceUnavailable,
                            message = "",
                        )
                    }
                    !snapshot.isRefining -> {
                        _uiState.value = SearchUiState.Empty(query)
                    }
                }
            }
            _staleResults.value = StaleDataTracker.servedStaleSince("search", staleBaseline)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            isRefining.value = false
               _staleResults.value = false
               canExpandSearch.value = false
               correctedQuery.value = null
            android.util.Log.w("SearchViewModel", "Search failed for query '$query'", e)
            _uiState.value = SearchUiState.Error(
                error = e.toUserError(),
                message = ""
            )
        }
    }

    fun expandSearchDeeper() {
        val activeQuery = (correctedQuery.value?.takeIf { it.isNotBlank() }
            ?: _submittedQuery.value.ifBlank { currentQuery.value }).trim()
        if (activeQuery.isBlank() || !canExpandSearch.value) return
        searchJob?.cancel()
        canExpandSearch.value = false
        isRefining.value = true
        searchJob = viewModelScope.launch {
            try {
                repository.searchGlobalDeep(activeQuery).collect { snapshot ->
                    isRefining.value = snapshot.isRefining
                    canExpandSearch.value = false
                    if (snapshot.items.isNotEmpty()) {
                        _uiState.value = SearchUiState.Results(
                            _submittedQuery.value.ifBlank { activeQuery },
                            snapshot.items
                        )
                    } else if (snapshot.tmdbFailed && !snapshot.isRefining &&
                        _uiState.value !is SearchUiState.Results
                    ) {
                        // Deep leg failed with nothing to show: retryable
                        // error, never a bare "No results" (same contract
                        // as the progressive search above).
                        _uiState.value = SearchUiState.Error(
                            error = com.tavro.ui.util.UserError.SourceUnavailable,
                            message = "",
                        )
                    } else if (!snapshot.isRefining && _uiState.value !is SearchUiState.Results) {
                        _uiState.value = SearchUiState.Empty(_submittedQuery.value.ifBlank { activeQuery })
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                isRefining.value = false
            }
        }
    }

    fun backToSearch() {
        searchJob?.cancel()
        isRefining.value = false
        canExpandSearch.value = false
        correctedQuery.value = null
        _localMatches.value = emptyList()
        isResultsActive.value = false
        if (currentQuery.value.isBlank()) {
            loadTrending()
        }
        refreshBrowseItems()
    }

    fun clearQueryAndBack() {
        searchJob?.cancel()
        isRefining.value = false
        canExpandSearch.value = false
        correctedQuery.value = null
        _localMatches.value = emptyList()
        _submittedQuery.value = ""
        currentQuery.value = ""
        isResultsActive.value = false
        loadTrending()
    }

    fun retrySearch() {
        val q = currentQuery.value.trim()
        if (q.isNotBlank()) {
            submitImmediateSearch(q)
        } else {
            loadTrending()
        }
    }

    fun clearQuery() {
        searchJob?.cancel()
        isRefining.value = false
        canExpandSearch.value = false
        correctedQuery.value = null
        _localMatches.value = emptyList()
        _submittedQuery.value = ""
        currentQuery.value = ""
        if (isResultsActive.value) {
            _uiState.value = SearchUiState.Results("", emptyList())
        } else {
            loadTrending()
        }
    }
}
