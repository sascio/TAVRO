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

/**
 * Popularity tie-break score. Missing/invalid popularity scores 0 so a list
 * where nobody carries the signal ranks exactly as before this signal
 * existed; a known-popular item only wins an otherwise-exact tie.
 */
private fun popularityScore(item: MediaItem): Double =
    item.popularity?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0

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
    val hasQuery = normQuery.isNotBlank() || normCorrected.isNotBlank()

    fun matchCanonical(title: String): Int {
        val own = if (normQuery.isNotBlank()) FuzzySearchMatcher.matchTier(title, query) else 0
        // Tier 6 is the ceiling: the corrected query cannot beat it, so
        // its fold + fuzzy work is skipped (same max, less duplicate work).
        if (own >= 6 || normCorrected.isBlank()) return own
        return maxOf(own, FuzzySearchMatcher.matchTier(title, correctedQuery!!))
    }

    fun matchTier(item: MediaItem): Int {
        if (!hasQuery) return 0
        val ownTier = matchCanonical(item.title)
        // An alt title scores at most 6 - 1 = 5 after the penalty, so it
        // cannot change the result once the own title reaches 5.
        if (ownTier >= 5) return ownTier
        var altTier = 0
        for (alt in item.altTitles) {
            val tier = matchCanonical(alt)
            if (tier > altTier) altTier = tier
            if (altTier >= 6) break
        }
        return maxOf(ownTier, (altTier - 1).coerceAtLeast(0))
    }

    // Score every item exactly once, then sort the scores. The previous
    // comparator selectors re-ran matchTier (diacritic fold of query and
    // title plus fuzzy distance), the rating parse and the recency date
    // parse on every comparison — roughly 2 * comparisons / items times
    // per item. Every key here is a pure function of the item and query,
    // so the order is unchanged; the input index makes the old stable
    // sort's full-tie behaviour explicit. Blank-query ranking is the
    // same comparator with every tier 0, which is exactly the old
    // blank-query branch. Popularity stays a tie-break only, after
    // match tier, the poster+rating gate and recency (see
    // docs/SEARCH_POPULARITY_RANKING.md).
    return items
        .mapIndexed { index, item ->
            val rating = item.rating?.toFloatOrNull() ?: 0f
            RankedSearchItem(
                item = item,
                index = index,
                tier = matchTier(item),
                gate = if (!item.posterUrl.isNullOrBlank() && rating > 0f) 1 else 0,
                recency = parseRecencyScore(item),
                popularity = popularityScore(item),
                rating = rating,
                titleLength = item.title.length
            )
        }
        .sortedWith(
            compareByDescending<RankedSearchItem> { it.tier }
                .thenByDescending { it.gate }
                .thenByDescending { it.recency }
                .thenByDescending { it.popularity }
                .thenByDescending { it.rating }
                .thenBy { it.titleLength }
                .thenBy { it.index }
        )
        .map { it.item }
}

/** Precomputed ranking keys for one item; see [rankSearchResultsBestMatch]. */
private data class RankedSearchItem(
    val item: MediaItem,
    val index: Int,
    val tier: Int,
    val gate: Int,
    val recency: Int,
    val popularity: Double,
    val rating: Float,
    val titleLength: Int
)
