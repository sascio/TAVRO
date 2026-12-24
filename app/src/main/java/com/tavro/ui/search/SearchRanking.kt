package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.util.FuzzySearchMatcher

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
    FuzzySearchMatcher.normalize(input)

internal fun matchesSearchTokens(title: String, query: String, altTitles: List<String> = emptyList()): Boolean =
    FuzzySearchMatcher.matches(title, query) || altTitles.any { FuzzySearchMatcher.matches(it, query) }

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

fun rankSearchResultsBestMatch(
    items: List<MediaItem>,
    query: String,
    correctedQuery: String? = null
): List<MediaItem> {
    if (items.size <= 1) return items
    val normQuery = FuzzySearchMatcher.normalize(query)
    val normCorrected = correctedQuery?.let { FuzzySearchMatcher.normalize(it) }.orEmpty()
    if (normQuery.isBlank() && normCorrected.isBlank()) {
        return items.sortedWith(
            compareByDescending<MediaItem> { if (!it.posterUrl.isNullOrBlank() && (it.rating?.toFloatOrNull() ?: 0f) > 0f) 1 else 0 }
                .thenByDescending { parseRecencyScore(it) }
                .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
                .thenBy { it.title.length }
        )
    }

    fun matchTier(item: MediaItem): Int {
        fun matchCanonical(title: String): Int = maxOf(
            if (normQuery.isNotBlank()) FuzzySearchMatcher.matchTier(title, query) else 0,
            if (normCorrected.isNotBlank()) FuzzySearchMatcher.matchTier(title, correctedQuery!!) else 0
        )
        val ownTier = matchCanonical(item.title)
        val altTier = item.altTitles.maxOfOrNull(::matchCanonical) ?: 0
        return maxOf(ownTier, (altTier - 1).coerceAtLeast(0))
    }

    return items.sortedWith(
        compareByDescending<MediaItem> { matchTier(it) }
            .thenByDescending { if (!it.posterUrl.isNullOrBlank() && (it.rating?.toFloatOrNull() ?: 0f) > 0f) 1 else 0 }
            .thenByDescending { parseRecencyScore(it) }
            .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
            .thenBy { it.title.length }
    )
}
