package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import java.util.Locale

private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
private val MULTI_SPACE_REGEX = Regex("\\s+")

/**
 * Locale-independent diacritic fold (NFD + combining-mark removal) so
 * accented and ASCII query/title forms compare equal ("Amélie" ≈ "amelie").
 */
internal fun foldDiacritics(input: String): String =
    java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""), "")
        .replace('ø', 'o')
        .replace('Ø', 'O')
        .replace('ł', 'l')
        .replace('Ł', 'L')
        .replace("ß", "ss")

internal fun normalizeSearchText(input: String): String =
    input.trim()
        .lowercase(Locale.US)
        .let { foldDiacritics(it) }
        .replace(NON_ALNUM_REGEX, " ")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

internal fun matchesSearchTokens(
    title: String,
    query: String,
    altTitles: List<String> = emptyList(),
): Boolean {
    val rawQuery = query.trim().lowercase(Locale.US)
    val normQuery = normalizeSearchText(query)
    if (normQuery.length < 2 && rawQuery.length < 2) return false
    if (titleMatchesQuery(title, rawQuery, normQuery)) return true
    // Alternate/original/romaji/synonym titles count as matches too.
    return altTitles.any { titleMatchesQuery(it, rawQuery, normQuery) }
}

private fun titleMatchesQuery(title: String, rawQuery: String, normQuery: String): Boolean {
    val rawTitle = title.trim().lowercase(Locale.US)
    val normTitle = normalizeSearchText(title)
    if (normQuery.isNotBlank() && normTitle.contains(normQuery)) return true
    if (rawQuery.isNotBlank() && rawTitle.contains(rawQuery)) return true
    val tokens = normQuery.split(' ').filter { it.isNotBlank() }
    return tokens.isNotEmpty() && tokens.all { normTitle.contains(it) }
}

private fun parseRecencyScore(item: MediaItem): Int {
    val date = item.releaseDate?.trim()
    if (!date.isNullOrBlank() && date.length >= 4) {
        val parts = date.split('-')
        val year = parts.getOrNull(0)?.toIntOrNull()
        if (year != null && year in 1800..2200) {
            val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 12) ?: 0
            val day = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 31) ?: 0
            return year * 10000 + month * 100 + day
        }
    }
    return (item.year ?: 0) * 10000
}

fun rankSearchResultsBestMatch(items: List<MediaItem>, query: String): List<MediaItem> {
    if (items.size <= 1) return items
    val rawQuery = query.trim().lowercase(Locale.US)
    val normQuery = normalizeSearchText(query)
    if (normQuery.isBlank()) {
        return items.sortedWith(
            compareByDescending<MediaItem> { if (!it.posterUrl.isNullOrBlank() && (it.rating?.toFloatOrNull() ?: 0f) > 0f) 1 else 0 }
                .thenByDescending { parseRecencyScore(it) }
                .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
                .thenBy { it.title.length }
        )
    }
    val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }

    fun tierFor(normTitle: String, rawTitle: String): Int = when {
        normTitle == normQuery -> 4
        normTitle.startsWith("$normQuery ") -> 3
        normTitle.startsWith(normQuery) -> 2
        (queryTokens.isNotEmpty() && queryTokens.all { normTitle.contains(it) }) ||
            (rawQuery.isNotBlank() && rawTitle.contains(rawQuery)) -> 1
        else -> 0
    }

    fun matchTier(item: MediaItem): Int {
        val ownTier = tierFor(
            normalizeSearchText(item.title),
            item.title.trim().lowercase(Locale.US),
        )
        if (ownTier >= 4) return ownTier
        // Alternate/original/romaji/synonym titles compete at one tier lower
        // so canonical-title matches still win deterministically.
        val altTier = item.altTitles.maxOfOrNull { alt ->
            tierFor(normalizeSearchText(alt), alt.trim().lowercase(Locale.US))
        } ?: 0
        return maxOf(ownTier, if (altTier > 0) altTier - 1 else 0)
    }

    return items.sortedWith(
        compareByDescending<MediaItem> { matchTier(it) }
            .thenByDescending { if (!it.posterUrl.isNullOrBlank() && (it.rating?.toFloatOrNull() ?: 0f) > 0f) 1 else 0 }
            .thenByDescending { parseRecencyScore(it) }
            .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
            .thenBy { it.title.length }
    )
}
