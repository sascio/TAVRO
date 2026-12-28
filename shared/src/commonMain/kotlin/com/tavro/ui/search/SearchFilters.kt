package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType

/**
 * Shared type/genre/year filtering for every search-screen list:
 * submitted results, instant local matches, and the Trending
 * discovery list. Previously only submitted results were filtered,
 * so choosing Series/Anime/Live TV on the discovery pane kept
 * showing the default (movies-only) trending list.
 */
fun applySearchFilters(
    items: List<MediaItem>,
    type: MediaType?,
    genre: String?,
    year: String?
): List<MediaItem> {
    var list = items
    if (type != null) {
        list = list.filter { it.type == type }
    }
    if (!genre.isNullOrBlank() && genre != "All genres" && genre != "All") {
        list = list.filter { matchesSearchGenre(it, genre) }
    }
    if (!year.isNullOrBlank() && year != "Any year" && year != "All") {
        list = list.filter { matchesSearchYear(it.year, year) }
    }
    return list
}

fun matchesSearchGenre(item: MediaItem, genre: String): Boolean {
    val wanted = genre.trim()
    if (wanted.equals("Animation", ignoreCase = true) && item.type == MediaType.ANIME) {
        return true
    }
    if (wanted.equals("Anime", ignoreCase = true) && item.type == MediaType.ANIME) {
        return true
    }
    val aliases = when {
        wanted.equals("Documentaries", ignoreCase = true) ->
            listOf("Documentaries", "Documentary")
        wanted.equals("Sci-Fi", ignoreCase = true) ->
            listOf("Sci-Fi", "Science Fiction", "Sci-Fi & Fantasy")
        wanted.equals("Action", ignoreCase = true) ->
            listOf("Action", "Action & Adventure")
        wanted.equals("Adventure", ignoreCase = true) ->
            listOf("Adventure", "Action & Adventure")
        wanted.equals("Fantasy", ignoreCase = true) ->
            listOf("Fantasy", "Sci-Fi & Fantasy")
        else -> listOf(wanted)
    }
    // Addon-sourced items often carry no genre metadata; absence of
    // metadata is not a mismatch (the browse query already enforced
    // the genre server-side where the source supports it).
    if (item.genres.isEmpty()) return true
    return item.genres.any { g -> aliases.any { it.equals(g, ignoreCase = true) } }
}

fun matchesSearchYear(itemYear: Int?, yearFilter: String): Boolean {
    val y = itemYear ?: return false
    return when (yearFilter.trim()) {
        "2010s" -> y in 2010..2019
        "2000s" -> y in 2000..2009
        "1990s" -> y in 1990..1999
        "Classic" -> y < 1990
        else -> yearFilter.trim().toIntOrNull()?.let { y == it } ?: true
    }
}
