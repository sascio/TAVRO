package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.ui.util.UserError

/**
 * Pure derivation slice of the shipped Android `SearchViewModel`
 * (app/.../ui/search/SearchViewModel.kt, 515L) for commonMain.
 *
 * Caller seams (NOT here, by design): repository/plugin-registry flows,
 * preferences/profile recent-search persistence, local-catalog lookup,
 * stale-data tracking, `Throwable -> UserError` mapping, sort label
 * string resources, jobs/debounce/cancellation, and the browse cache map
 * itself (only its key is derived here). The caller owns every
 * StateFlow and applies the values/decisions returned below verbatim.
 *
 * Compile UNVERIFIED (staging only, unwired).
 */

/**
 * Shipped enum minus its Android `@StringRes labelRes`; the caller maps
 * each entry to its label resource. Entry order/names/display names are
 * verbatim — the sort dropdown iterates `entries` in this order.
 */
enum class SearchSortOption(val displayName: String) {
    BEST_MATCH("Best match"),
    RATING("Rating"),
    NEWEST("Newest"),
    A_TO_Z("A to Z"),
}

/** Verbatim shipped UI state; [UserError] is the landed shared type. */
sealed interface SearchUiState {
    data class Trending(val items: List<MediaItem>, val isLoading: Boolean = false) : SearchUiState
    object Searching : SearchUiState
    data class Results(val query: String, val items: List<MediaItem>) : SearchUiState
    data class Empty(val query: String) : SearchUiState
    data class Error(
        val error: UserError = UserError.Unknown,
        val message: String = "",
    ) : SearchUiState
}

/** Shipped initial state before the first trending load lands. */
val initialSearchUiState: SearchUiState =
    SearchUiState.Trending(items = emptyList(), isLoading = true)

// ---------------------------------------------------------------------
// Filter setters / browse derivation
// ---------------------------------------------------------------------

/**
 * Shipped `setGenreFilter` normalisation: exact sentinel match only
 * (no trim, no case fold) — " all " stays a real filter value.
 */
fun normalizeSearchGenreFilter(genre: String?): String? =
    if (genre == "All genres" || genre == "All") null else genre

/** Shipped `setYearFilter` normalisation; same exact-match caveat. */
fun normalizeSearchYearFilter(year: String?): String? =
    if (year == "Any year" || year == "All") null else year

/** Shipped `hasActiveBrowseFilter`: any dropdown narrowing Trending. */
fun hasActiveBrowseFilter(type: MediaType?, genre: String?, year: String?): Boolean =
    type != null || !genre.isNullOrBlank() || !year.isNullOrBlank()

/**
 * Shipped browse-cache key and stale-load guard token. Nulls render as
 * the literal "null", exactly as the shipped string template did.
 */
fun searchBrowseKey(type: MediaType?, genre: String?, year: String?): String =
    "${type?.name}|$genre|$year"

/** True while [key] still matches the live filter selection. */
fun isCurrentSearchBrowseKey(
    key: String,
    type: MediaType?,
    genre: String?,
    year: String?,
): Boolean = searchBrowseKey(type, genre, year) == key

/**
 * Instant local matches must honour a filter change too: shipped
 * `onFiltersChanged` refreshes them only for a typed, unsubmitted query.
 * Browse refresh itself is unconditional (caller always runs it).
 */
fun shouldRefreshLocalMatchesOnFilterChange(
    currentQuery: String,
    isResultsActive: Boolean,
): Boolean = currentQuery.isNotBlank() && !isResultsActive

// ---------------------------------------------------------------------
// Providers / recent searches
// ---------------------------------------------------------------------

/**
 * Shipped `availableProviders` derivation. Caller supplies plugin names
 * and the disabled-name set from the registry flows; blank names and
 * the "No Provider" placeholder drop out, disabled matches ignore case.
 * Order and duplicates are preserved, as shipped.
 */
fun deriveAvailableProviders(
    pluginNames: List<String>,
    disabledNames: Collection<String>,
): List<String> = pluginNames.filter { name ->
    name.isNotBlank() &&
        name != "No Provider" &&
        !disabledNames.any { it.equals(name, ignoreCase = true) }
}

/**
 * Trimmed query worth recording in recents, or null. Shipped threshold
 * is `trim().length >= 2` for both add and commit; a 1-char query can
 * still be submitted, it just never lands in recents.
 */
fun recentSearchToRecord(query: String): String? =
    query.trim().takeIf { it.length >= 2 }

// ---------------------------------------------------------------------
// Query-change / submit / retry decisions
// ---------------------------------------------------------------------

sealed interface SearchQueryChangeDecision {
    /** Blank query: clear refining/expand/corrected/local, then either
     *  show empty Results (results pane active) or reload Trending. */
    data class Blank(val showEmptyResults: Boolean) : SearchQueryChangeDecision

    /** Typed >= 2 chars on the discovery pane: refresh local matches. */
    data class RefreshLocal(val cleanQuery: String) : SearchQueryChangeDecision

    /** 1 char, or typing while results are active: clear local only. */
    object ClearLocalOnly : SearchQueryChangeDecision
}

/** Shipped `onQueryChange` branch selection (query flow set by caller). */
fun decideSearchQueryChange(
    newQuery: String,
    isResultsActive: Boolean,
): SearchQueryChangeDecision {
    val clean = newQuery.trim()
    return when {
        clean.isBlank() -> SearchQueryChangeDecision.Blank(showEmptyResults = isResultsActive)
        clean.length >= 2 && !isResultsActive ->
            SearchQueryChangeDecision.RefreshLocal(clean)
        else -> SearchQueryChangeDecision.ClearLocalOnly
    }
}

sealed interface SearchSubmitDecision {
    /** Blank submit delegates to the clear-and-back transition. */
    object ClearQueryAndBack : SearchSubmitDecision

    /**
     * Launch a zero-debounce global search for [trimmedQuery]: caller
     * clears local matches, sets submitted+current query to it, activates
     * results, clears expand/corrected, cancels the prior job, and
     * records recents only when [recordRecent] is non-null.
     */
    data class Launch(val trimmedQuery: String, val recordRecent: String?) :
        SearchSubmitDecision
}

/** Shipped `submitImmediateSearch` branch selection. */
fun decideSearchSubmit(query: String): SearchSubmitDecision {
    val trimmed = query.trim()
    return if (trimmed.isBlank()) {
        SearchSubmitDecision.ClearQueryAndBack
    } else {
        SearchSubmitDecision.Launch(trimmed, recentSearchToRecord(trimmed))
    }
}

sealed interface SearchRetryDecision {
    data class Resubmit(val trimmedQuery: String) : SearchRetryDecision
    object LoadTrending : SearchRetryDecision
}

/** Shipped `retrySearch`: resubmit the trimmed query, else Trending. */
fun decideSearchRetry(currentQuery: String): SearchRetryDecision {
    val q = currentQuery.trim()
    return if (q.isNotBlank()) SearchRetryDecision.Resubmit(q)
    else SearchRetryDecision.LoadTrending
}

// ---------------------------------------------------------------------
// Local (instant) matches
// ---------------------------------------------------------------------

/**
 * Shipped `refreshLocalMatches`. [catalogHits] is the caller seam for
 * the local-catalog lookup (limit 24 on the shipped side); browse and
 * trending hits are token-filtered here. Merge order is catalog, then
 * browse, then trending, deduped by (type, id) keeping first wins,
 * then the shared filter guard, best-match rank, and the shipped
 * take(8) cap.
 */
fun deriveLocalMatches(
    catalogHits: List<MediaItem>,
    browseItems: List<MediaItem>,
    trendingItems: List<MediaItem>,
    cleanQuery: String,
    type: MediaType?,
    genre: String?,
    year: String?,
    limit: Int = 8,
): List<MediaItem> {
    val trendingHits = trendingItems.filter {
        matchesSearchTokens(it.title, cleanQuery, it.altTitles)
    }
    val browseHits = browseItems.filter {
        matchesSearchTokens(it.title, cleanQuery, it.altTitles)
    }
    val deduped = (catalogHits + browseHits + trendingHits)
        .distinctBy { it.type to it.id }
    val filtered = applySearchFilters(deduped, type, genre, year)
    return rankSearchResultsBestMatch(filtered, cleanQuery).take(limit)
}

// ---------------------------------------------------------------------
// Trending load derivation
// ---------------------------------------------------------------------

/** A trending result may paint only off the active-results pane. */
fun shouldApplyTrendingResult(currentQuery: String, isResultsActive: Boolean): Boolean =
    currentQuery.isBlank() || !isResultsActive

sealed interface SearchTrendingDecision {
    /** Submitted query on the results pane: do not touch state. */
    object Skip : SearchTrendingDecision

    /** Serve the cached trending list immediately, no fetch. */
    data class ShowCached(val items: List<MediaItem>) : SearchTrendingDecision

    /** Show the loading Trending state, then fetch (caller seam). */
    object Fetch : SearchTrendingDecision
}

/** Shipped `loadTrending` pre-fetch branch selection. */
fun decideSearchTrendingLoad(
    currentQuery: String,
    isResultsActive: Boolean,
    cachedTrendingItems: List<MediaItem>,
): SearchTrendingDecision = when {
    currentQuery.isNotBlank() && isResultsActive -> SearchTrendingDecision.Skip
    cachedTrendingItems.isNotEmpty() -> SearchTrendingDecision.ShowCached(cachedTrendingItems)
    else -> SearchTrendingDecision.Fetch
}

/**
 * Shipped trending-fetch failure state: cached items win over the
 * error; [error] is the caller-mapped user error. Caller applies it
 * only when [shouldApplyTrendingResult] holds.
 */
fun deriveTrendingFailureState(
    cachedTrendingItems: List<MediaItem>,
    error: UserError,
): SearchUiState =
    if (cachedTrendingItems.isNotEmpty()) {
        SearchUiState.Trending(items = cachedTrendingItems, isLoading = false)
    } else {
        SearchUiState.Error(error = error, message = "")
    }

// ---------------------------------------------------------------------
// Global / deep search snapshot derivation
// ---------------------------------------------------------------------

/**
 * Caller seam mirroring the shipped progressive-search snapshot fields
 * the ViewModel actually reads. The repository snapshot type itself
 * stays on the caller side.
 */
data class SearchProgressSnapshot(
    val items: List<MediaItem>,
    val isRefining: Boolean,
    val tmdbFailed: Boolean = false,
    val usedDeepCatalog: Boolean = false,
    val correctedQuery: String? = null,
)

/**
 * Request reuse: an identical query that already produced non-empty
 * Results is not re-fetched. Error/Empty/Trending always re-run, so
 * Retry keeps working. Caller clears refining and returns on true.
 */
fun shouldReuseCompletedSearchResults(state: SearchUiState, query: String): Boolean =
    state is SearchUiState.Results && state.query == query && state.items.isNotEmpty()

/**
 * Pre-fetch state for a global search: existing Results stay on screen
 * with the refining indicator (null = keep state, set refining true);
 * anything else flips to Searching once the debounce elapses.
 */
fun deriveGlobalSearchStartState(state: SearchUiState): SearchUiState? =
    if (state is SearchUiState.Results) null else SearchUiState.Searching

data class SearchSnapshotDerivation(
    /** Null = keep the current UI state (still refining, no items). */
    val uiState: SearchUiState?,
    val isRefining: Boolean,
    val canExpandSearch: Boolean,
    val correctedQuery: String?,
    /** False only for the deep pass, which leaves corrected untouched. */
    val updateCorrectedQuery: Boolean = true,
)

/**
 * Shipped progressive-snapshot mapping. Non-empty items always win;
 * a failed canonical leg with no filler is a retryable
 * [UserError.SourceUnavailable], never a misleading Empty; Empty only
 * once refining finishes. Expand is offered only after a finished
 * primary pass that has not already used the deep catalog.
 */
fun deriveGlobalSearchSnapshot(
    query: String,
    snapshot: SearchProgressSnapshot,
): SearchSnapshotDerivation {
    val uiState = when {
        snapshot.items.isNotEmpty() -> SearchUiState.Results(query, snapshot.items)
        snapshot.tmdbFailed && !snapshot.isRefining -> SearchUiState.Error(
            error = UserError.SourceUnavailable,
            message = "",
        )
        !snapshot.isRefining -> SearchUiState.Empty(query)
        else -> null
    }
    return SearchSnapshotDerivation(
        uiState = uiState,
        isRefining = snapshot.isRefining,
        canExpandSearch = !snapshot.isRefining && !snapshot.usedDeepCatalog,
        correctedQuery = snapshot.correctedQuery,
    )
}

/**
 * Query the deep pass runs: corrected title if present, else the
 * submitted query, else whatever is currently typed; trimmed.
 */
fun deriveExpandSearchQuery(
    correctedQuery: String?,
    submittedQuery: String,
    currentQuery: String,
): String =
    (correctedQuery?.takeIf { it.isNotBlank() }
        ?: submittedQuery.ifBlank { currentQuery }).trim()

/** Shipped `expandSearchDeeper` gate. */
fun canExpandSearchDeeper(activeQuery: String, canExpandSearch: Boolean): Boolean =
    activeQuery.isNotBlank() && canExpandSearch

/**
 * Shipped deep-snapshot mapping. Expand never re-offers itself, the
 * corrected query is left untouched (caller keeps it), and an empty
 * finished deep pass only replaces a non-Results state — existing
 * Results are never blanked by it. Result/Empty carry the submitted
 * query when present, else the deep [activeQuery].
 */
fun deriveDeepSearchSnapshot(
    activeQuery: String,
    submittedQuery: String,
    currentState: SearchUiState,
    snapshot: SearchProgressSnapshot,
): SearchSnapshotDerivation {
    val displayQuery = submittedQuery.ifBlank { activeQuery }
    val uiState = when {
        snapshot.items.isNotEmpty() -> SearchUiState.Results(displayQuery, snapshot.items)
        !snapshot.isRefining && currentState !is SearchUiState.Results ->
            SearchUiState.Empty(displayQuery)
        else -> null
    }
    return SearchSnapshotDerivation(
        uiState = uiState,
        isRefining = snapshot.isRefining,
        canExpandSearch = false,
        correctedQuery = null,
        updateCorrectedQuery = false,
    )
}

// ---------------------------------------------------------------------
// Reset transitions (back / clear)
// ---------------------------------------------------------------------

enum class SearchResetFollowUp {
    /** Reload Trending (caller seam). */
    LOAD_TRENDING,

    /** Re-run browse for the live filters (caller seam). */
    REFRESH_BROWSE,

    /** Paint `Results("", emptyList())` on the still-active pane. */
    SHOW_EMPTY_RESULTS,

    NONE,
}

/**
 * Flag set shared by the shipped back/clear transitions. Every variant
 * cancels the search job and clears refining, expand, corrected query
 * and local matches; null fields mean "leave that flow untouched",
 * which is where the shipped variants differ.
 */
data class SearchResetTransition(
    val submittedQuery: String?,
    val currentQuery: String?,
    val isResultsActive: Boolean?,
    val followUp: SearchResetFollowUp,
    /** Second follow-up; only back-to-search chains browse refresh. */
    val alsoRefreshBrowse: Boolean = false,
)

/**
 * Shipped `backToSearch`: query text survives; Trending reloads only
 * when it is blank, browse always refreshes.
 */
fun deriveBackToSearchTransition(currentQuery: String): SearchResetTransition =
    SearchResetTransition(
        submittedQuery = null,
        currentQuery = null,
        isResultsActive = false,
        followUp = if (currentQuery.isBlank()) {
            SearchResetFollowUp.LOAD_TRENDING
        } else {
            SearchResetFollowUp.NONE
        },
        alsoRefreshBrowse = true,
    )

/** Shipped `clearQueryAndBack`: everything clears, Trending reloads. */
val clearQueryAndBackTransition: SearchResetTransition = SearchResetTransition(
    submittedQuery = "",
    currentQuery = "",
    isResultsActive = false,
    followUp = SearchResetFollowUp.LOAD_TRENDING,
)

/**
 * Shipped `clearQuery`: text clears but the results pane stays active
 * (showing empty Results) when it was; otherwise Trending reloads.
 */
fun deriveClearQueryTransition(isResultsActive: Boolean): SearchResetTransition =
    SearchResetTransition(
        submittedQuery = "",
        currentQuery = "",
        isResultsActive = null,
        followUp = if (isResultsActive) {
            SearchResetFollowUp.SHOW_EMPTY_RESULTS
        } else {
            SearchResetFollowUp.LOAD_TRENDING
        },
    )

// ---------------------------------------------------------------------
// Result sorting (sort enum lives in the ViewModel; shipped caller in
// SearchScreen applied it after applySearchFilters)
// ---------------------------------------------------------------------

/**
 * Shipped sort application, verbatim comparators: rating/newest parse
 * failures and missing years sink to 0, A-to-Z is case-insensitive,
 * best-match delegates to the landed shared ranking. Caller filters
 * first, exactly as shipped.
 */
fun sortSearchResults(
    items: List<MediaItem>,
    sort: SearchSortOption,
    activeQuery: String,
    correctedQuery: String?,
): List<MediaItem> = when (sort) {
    SearchSortOption.BEST_MATCH ->
        rankSearchResultsBestMatch(items, activeQuery, correctedQuery)
    SearchSortOption.RATING ->
        items.sortedByDescending { it.rating?.toFloatOrNull() ?: 0f }
    SearchSortOption.NEWEST ->
        items.sortedByDescending { it.year ?: 0 }
    SearchSortOption.A_TO_Z ->
        items.sortedBy { it.title.lowercase() }
}
