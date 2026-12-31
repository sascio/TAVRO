// Expert DR round30 search-slot lane (sascio, 2026-12-31). Head 8e76417
// (PR #40 kmp/shared-integration, draft). Compile UNVERIFIED. UNWIRED:
// feeds TavroAppShellSlots.search only when a caller composes it; entry
// install is NOT bound here (held), TavroApp()/ContentView untouched,
// and no DI (S6a held), secret, GiftModels, StreamModels or draft_*
// reference is introduced. Basis: landed SearchComponents rows
// (Recent/TrendingRanked/BestMatch/Compact/Skeleton + glass dropdown),
// SearchFilters.applySearchFilters, SearchRanking
// .rankSearchResultsBestMatch and SearchGroups.buildSearchResultRows.
// Everything stateful stays caller-resolved: the query field itself
// (text/focus/keyboard/submit) arrives as [SearchScreenAssembly]'s
// querySlot, results/recents/trending are caller lists, and fetching,
// recent-search persistence and navigation never happen here.
package com.tavro.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.ui.components.EmptyState
import com.tavro.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState

/**
 * Caller-resolved filter state. [typeLabel] uses the landed section
 * titles ("Movies"/"Series"/"Anime"/"Live TV", see
 * [searchSectionTitle]); null/"All"/"All types" mean unfiltered.
 * [genre]/[year] pass through to [applySearchFilters] verbatim, which
 * already treats "All genres"/"Any year" as unfiltered.
 */
data class SearchFilterSelection(
    val typeLabel: String? = null,
    val genre: String? = null,
    val year: String? = null,
)

/** One glass-dropdown control; empty [options] hides the control. */
data class SearchFilterControl(
    val label: String,
    val options: List<String>,
    val onSelect: (String) -> Unit,
)

/** Caller-resolved copy; no string resource is invented here. */
data class SearchScreenLabels(
    val recentTitle: String,
    val trendingTitle: String,
    val emptyTitle: String,
    val emptyMessage: String,
)

/** Which pane the assembly renders under the query + filter chrome. */
enum class SearchPane { DISCOVERY, LOADING, RESULTS, EMPTY, ERROR }

/** Inverse of [searchSectionTitle]; unknown/all labels = unfiltered. */
fun searchTypeForFilterLabel(label: String?): MediaType? =
    MediaType.entries.firstOrNull { searchSectionTitle(it) == label?.trim() }

/**
 * Pane derivation. Error wins; a blank query is discovery (recents +
 * trending) unless it is still loading with nothing to show; loading
 * with rows keeps the stale results visible instead of flashing
 * skeletons; empty only for a settled non-blank query with no rows.
 */
fun searchPaneFor(
    query: String,
    isLoading: Boolean,
    hasError: Boolean,
    resultCount: Int,
    discoveryCount: Int,
): SearchPane = when {
    hasError -> SearchPane.ERROR
    query.isBlank() ->
        if (isLoading && discoveryCount == 0) SearchPane.LOADING
        else SearchPane.DISCOVERY
    isLoading && resultCount == 0 -> SearchPane.LOADING
    resultCount == 0 -> SearchPane.EMPTY
    else -> SearchPane.RESULTS
}

/**
 * Submitted/instant results pipeline: filter, then best-match rank,
 * then grouped rows (entryIndex 0 = global best match). Filtering
 * before ranking keeps the hero the best match *within* the chosen
 * type/genre/year, matching the landed filter doc's intent.
 */
fun buildSearchScreenRows(
    items: List<MediaItem>,
    query: String,
    correctedQuery: String?,
    filters: SearchFilterSelection,
): List<SearchResultRow> = buildSearchResultRows(
    rankSearchResultsBestMatch(
        applySearchFilters(
            items,
            searchTypeForFilterLabel(filters.typeLabel),
            filters.genre,
            filters.year,
        ),
        query,
        correctedQuery,
    )
)

/**
 * Discovery trending list: filtered (the landed fix for type chips on
 * the discovery pane) but never re-ranked — caller order is the
 * trending order, and rank numerals follow the filtered positions.
 */
fun searchDiscoveryItems(
    trending: List<MediaItem>,
    filters: SearchFilterSelection,
): List<MediaItem> = applySearchFilters(
    trending,
    searchTypeForFilterLabel(filters.typeLabel),
    filters.genre,
    filters.year,
)

private enum class SearchFilterKind { TYPE, GENRE, YEAR }

/**
 * Search slot content composed entirely from landed rows + pure
 * filter/group/rank. The caller owns: [querySlot] (the query field),
 * [query]/[correctedQuery], [results], [recentSearches] (rendered as
 * supplied — persistence/cap/dedupe stay with their owner),
 * [trending], filter [filters] state + controls, [isLoading]/
 * [hasError] (+ [errorSlot]), and every click. [onPlayItem] is the
 * best-match row's isolated play affordance; other rows only click.
 */
@Composable
fun SearchScreenAssembly(
    query: String,
    labels: SearchScreenLabels,
    onItemClick: (MediaItem) -> Unit,
    onPlayItem: (MediaItem) -> Unit,
    onRecentClick: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    modifier: Modifier = Modifier,
    correctedQuery: String? = null,
    results: List<MediaItem> = emptyList(),
    recentSearches: List<String> = emptyList(),
    trending: List<MediaItem> = emptyList(),
    filters: SearchFilterSelection = SearchFilterSelection(),
    typeControl: SearchFilterControl? = null,
    genreControl: SearchFilterControl? = null,
    yearControl: SearchFilterControl? = null,
    isLoading: Boolean = false,
    hasError: Boolean = false,
    skeletonCount: Int = 6,
    hazeState: HazeState? = null,
    querySlot: @Composable () -> Unit,
    errorSlot: (@Composable () -> Unit)? = null,
    emptySlot: (@Composable () -> Unit)? = null,
) {
    val rows = remember(results, query, correctedQuery, filters) {
        buildSearchScreenRows(results, query, correctedQuery, filters)
    }
    val discovery = remember(trending, filters) {
        searchDiscoveryItems(trending, filters)
    }
    val pane = searchPaneFor(
        query = query,
        isLoading = isLoading,
        hasError = hasError,
        resultCount = rows.count { !it.isHeader },
        discoveryCount = recentSearches.size + discovery.size,
    )
    var expanded by remember { mutableStateOf<SearchFilterKind?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        querySlot()

        val controls = listOfNotNull(
            typeControl?.takeIf { it.options.isNotEmpty() }
                ?.let { SearchFilterKind.TYPE to (it to filters.typeLabel) },
            genreControl?.takeIf { it.options.isNotEmpty() }
                ?.let { SearchFilterKind.GENRE to (it to filters.genre) },
            yearControl?.takeIf { it.options.isNotEmpty() }
                ?.let { SearchFilterKind.YEAR to (it to filters.year) },
        )
        if (controls.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            ) {
                controls.forEachIndexed { index, (kind, controlAndValue) ->
                    val (control, selected) = controlAndValue
                    SearchGlassDropdown(
                        label = control.label,
                        selectedValue = selected,
                        options = control.options,
                        onSelect = {
                            expanded = null
                            control.onSelect(it)
                        },
                        isExpanded = expanded == kind,
                        onToggleExpand = {
                            expanded = if (expanded == kind) null else kind
                        },
                        onDismiss = { expanded = null },
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f),
                        isTrailing = index == controls.lastIndex && controls.size > 1,
                        isCenter = index > 0 && index < controls.lastIndex,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Dimens.spacing20),
        ) {
            when (pane) {
                SearchPane.ERROR -> item(key = "search_error") {
                    // Caller supplies the real error UI; without one the
                    // pane is honestly empty, never a fabricated message.
                    errorSlot?.invoke()
                }
                SearchPane.LOADING -> items(
                    count = skeletonCount.coerceAtLeast(1),
                    key = { "search_skeleton_$it" },
                ) { index ->
                    ResultSkeletonRow(isFirst = index == 0)
                }
                SearchPane.EMPTY -> item(key = "search_empty") {
                    if (emptySlot != null) {
                        emptySlot()
                    } else {
                        EmptyState(
                            title = labels.emptyTitle,
                            message = labels.emptyMessage,
                        )
                    }
                }
                SearchPane.DISCOVERY -> {
                    if (recentSearches.isNotEmpty()) {
                        item(key = "search_recent_header") {
                            SearchSectionHeader(labels.recentTitle)
                        }
                        itemsIndexed(
                            recentSearches,
                            key = { index, recent -> "search_recent_${index}_$recent" },
                        ) { _, recent ->
                            RecentSearchRow(
                                query = recent,
                                onClick = { onRecentClick(recent) },
                                onRemove = { onRemoveRecent(recent) },
                            )
                        }
                    }
                    if (discovery.isNotEmpty()) {
                        item(key = "search_trending_header") {
                            SearchSectionHeader(labels.trendingTitle)
                        }
                        itemsIndexed(
                            discovery,
                            key = { index, item ->
                                "search_trending_${index}_${item.id}"
                            },
                        ) { index, item ->
                            TrendingRankedRow(
                                rank = index + 1,
                                item = item,
                                onClick = { onItemClick(item) },
                            )
                        }
                    }
                }
                SearchPane.RESULTS -> items(
                    rows,
                    key = { row ->
                        if (row.isHeader) row.key
                        else "search_row_${row.entryIndex}_${row.key}"
                    },
                ) { row ->
                    val item = row.item
                    when {
                        row.isHeader -> SearchSectionHeader(row.title.orEmpty())
                        item == null -> Unit // unreachable per SearchGroups
                        row.entryIndex == 0 -> BestMatchResultRow(
                            item = item,
                            onPlay = { onPlayItem(item) },
                            onClick = { onItemClick(item) },
                        )
                        else -> CompactResultRow(
                            item = item,
                            onClick = { onItemClick(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = SearchTokens.SectionLabel,
        modifier = Modifier.padding(
            top = Dimens.spacing16,
            bottom = Dimens.spacing8,
        ),
    )
}

/**
 * Feeder for the shell: `TavroAppShellSlots(search = searchShellSlot(...))`.
 * Constructing the slots/shell (and any entry install) stays with the
 * caller; this factory binds nothing by itself. Parameters mirror
 * [SearchScreenAssembly] minus [modifier] (the shell owns placement).
 */
fun searchShellSlot(
    query: String,
    labels: SearchScreenLabels,
    onItemClick: (MediaItem) -> Unit,
    onPlayItem: (MediaItem) -> Unit,
    onRecentClick: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    correctedQuery: String? = null,
    results: List<MediaItem> = emptyList(),
    recentSearches: List<String> = emptyList(),
    trending: List<MediaItem> = emptyList(),
    filters: SearchFilterSelection = SearchFilterSelection(),
    typeControl: SearchFilterControl? = null,
    genreControl: SearchFilterControl? = null,
    yearControl: SearchFilterControl? = null,
    isLoading: Boolean = false,
    hasError: Boolean = false,
    skeletonCount: Int = 6,
    hazeState: HazeState? = null,
    querySlot: @Composable () -> Unit,
    errorSlot: (@Composable () -> Unit)? = null,
    emptySlot: (@Composable () -> Unit)? = null,
): @Composable () -> Unit = {
    SearchScreenAssembly(
        query = query,
        labels = labels,
        onItemClick = onItemClick,
        onPlayItem = onPlayItem,
        onRecentClick = onRecentClick,
        onRemoveRecent = onRemoveRecent,
        correctedQuery = correctedQuery,
        results = results,
        recentSearches = recentSearches,
        trending = trending,
        filters = filters,
        typeControl = typeControl,
        genreControl = genreControl,
        yearControl = yearControl,
        isLoading = isLoading,
        hasError = hasError,
        skeletonCount = skeletonCount,
        hazeState = hazeState,
        querySlot = querySlot,
        errorSlot = errorSlot,
        emptySlot = emptySlot,
    )
}
