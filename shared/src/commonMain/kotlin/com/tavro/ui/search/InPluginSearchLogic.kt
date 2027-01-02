// TAVRO expert GE round48, FZ slice #4 (sascio): pure derivations extracted
// verbatim-behaviour from shipped InPluginSearchOverlay.kt (363L).
// Compile UNVERIFIED. Unwired staging only.
package com.tavro.ui.search

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType

/** Shipped debounce before a non-immediate (typing) search runs. */
const val PLUGIN_SEARCH_DEBOUNCE_MS = 300L

/** Shipped poster-grid inputs (posterGridColumns call site). */
val PluginSearchGridMinItemWidth: Dp = 115.dp
const val PLUGIN_SEARCH_GRID_MIN_COLS = 3
const val PLUGIN_SEARCH_GRID_MAX_COLS = 6

/** Shipped entrance/exit slide distance. */
val PluginSearchSlideDistance: Dp = 16.dp

/** Shipped body branch, in shipped if/else priority order. */
enum class PluginSearchBody { LOADING, ERROR, EMPTY_RESULTS, PROMPT, RESULTS }

fun pluginSearchBody(
    isLoading: Boolean,
    hasError: Boolean,
    query: String,
    resultCount: Int
): PluginSearchBody = when {
    isLoading -> PluginSearchBody.LOADING
    hasError -> PluginSearchBody.ERROR
    // Shipped quirk kept: a whitespace-only query is isNotEmpty, so with
    // no results it lands here, not on PROMPT.
    query.isNotEmpty() && resultCount == 0 -> PluginSearchBody.EMPTY_RESULTS
    query.isEmpty() -> PluginSearchBody.PROMPT
    else -> PluginSearchBody.RESULTS
}

/** Blank queries never reach the caller search seam; they clear state. */
fun shouldRunPluginSearch(query: String): Boolean = query.isNotBlank()

/** The caller seam receives the trimmed query, exactly as shipped. */
fun normalizedPluginSearchQuery(query: String): String = query.trim()

fun pluginSearchDebounceMs(immediate: Boolean): Long =
    if (immediate) 0L else PLUGIN_SEARCH_DEBOUNCE_MS

/** Clear button + active search-icon tint share the shipped isNotEmpty gate. */
fun pluginSearchClearVisible(query: String): Boolean = query.isNotEmpty()

/** Dismiss animation runs at most once (shipped isDismissing guard). */
fun canStartPluginSearchDismiss(isDismissing: Boolean): Boolean = !isDismissing

/** Reduce-motion starts fully revealed; otherwise the overlay animates in. */
fun pluginSearchInitialAlpha(reduceMotion: Boolean): Float =
    if (reduceMotion) 1f else 0f

/** Shipped translationY factor: (1 - alpha) * slide distance. */
fun pluginSearchSlideFraction(alpha: Float): Float = 1f - alpha

fun pluginSearchPlaceholder(activePluginName: String): String =
    "Search in $activePluginName..."

fun pluginSearchEmptyMessage(query: String, activePluginName: String): String =
    "No matches found for \"$query\" in $activePluginName."

/**
 * Shipped PosterCard type label. Kept literal: shared search_type_movies
 * is "Movies" (plural), shipped label is "Movie"; the other three match
 * their keys but stay together here until an i18n slice binds all four.
 */
fun pluginSearchTypeLabel(type: MediaType): String = when (type) {
    MediaType.MOVIE -> "Movie"
    MediaType.TV_SERIES -> "Series"
    MediaType.ANIME -> "Anime"
    MediaType.LIVE_TV -> "Live TV"
}

/** Shipped poster fallback chain for grid cards. */
fun pluginSearchPosterUrl(item: MediaItem): String? =
    item.posterUrl ?: item.backdropUrl

/** Shipped grid dedupe: first occurrence of each id wins. */
fun distinctPluginSearchResults(results: List<MediaItem>): List<MediaItem> =
    results.distinctBy { it.id }
