package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the popularity tie-break contract (docs/SEARCH_POPULARITY_RANKING.md):
 * popularity sits after match tier, the poster+rating gate and recency, and
 * before rating. It never overrides fuzzy match quality, the gate, or
 * recency, and a list where nobody carries the signal ranks exactly as it
 * did before the signal existed.
 */
class SearchRankingPopularityTest {

    private fun item(
        id: String,
        title: String,
        popularity: Double? = null,
        releaseDate: String? = "2023-09-18",
        rating: String? = "7.0",
        posterUrl: String? = "https://example.invalid/p.jpg",
        altTitles: List<String> = emptyList()
    ) = MediaItem(
        id = id,
        title = title,
        url = "tmdb://$id",
        posterUrl = posterUrl,
        type = MediaType.MOVIE,
        year = releaseDate?.take(4)?.toIntOrNull(),
        rating = rating,
        releaseDate = releaseDate,
        popularity = popularity,
        altTitles = altTitles
    )

    @Test
    fun popularityNeverOverridesMatchTier() {
        val exactObscure = item("1", "Leo", popularity = 0.5)
        val containsPopular = item("2", "Ultraman Leo", popularity = 500.0)
        val ranked = rankSearchResultsBestMatch(listOf(containsPopular, exactObscure), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun popularityNeverOverridesPosterRatingGate() {
        val gated = item("1", "Leo", popularity = 0.5)
        val ungatedPopular = item("2", "Leo", popularity = 500.0, posterUrl = null)
        val ranked = rankSearchResultsBestMatch(listOf(ungatedPopular, gated), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun popularityNeverOverridesRecency() {
        val newerObscure = item("1", "Leo", popularity = 0.5, releaseDate = "2024-01-01")
        val olderPopular = item("2", "Leo", popularity = 500.0, releaseDate = "1990-01-01")
        val ranked = rankSearchResultsBestMatch(listOf(olderPopular, newerObscure), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun popularityBreaksExactTieBeforeRating() {
        val popularLowerRated = item("1", "Leo", popularity = 50.0, rating = "6.0")
        val obscureHigherRated = item("2", "Leo", popularity = 1.0, rating = "9.0")
        val ranked = rankSearchResultsBestMatch(listOf(obscureHigherRated, popularLowerRated), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun missingPopularityEverywhereKeepsOldOrder() {
        // Same tier/gate/recency, nobody carries popularity: rating decides,
        // then shorter title — the pre-popularity order, unchanged.
        val higherRated = item("1", "Leo", rating = "9.0")
        val lowerRated = item("2", "Leo", rating = "6.0")
        val ranked = rankSearchResultsBestMatch(listOf(lowerRated, higherRated), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun knownPopularityWinsExactTieOverMissing() {
        val known = item("1", "Leo", popularity = 0.5, rating = "6.0")
        val unknown = item("2", "Leo", popularity = null, rating = "9.0")
        val ranked = rankSearchResultsBestMatch(listOf(unknown, known), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun invalidPopularityScoresAsMissing() {
        val nan = item("1", "Leo", popularity = Double.NaN, rating = "9.0")
        val negative = item("2", "Leo", popularity = -5.0, rating = "6.0")
        val ranked = rankSearchResultsBestMatch(listOf(negative, nan), "Leo")
        // Both score 0, so rating decides as before.
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun blankQueryUsesSameTieBreak() {
        val popular = item("1", "Beast", popularity = 50.0, rating = "6.0")
        val obscure = item("2", "Leo", popularity = 1.0, rating = "9.0")
        val ranked = rankSearchResultsBestMatch(listOf(obscure, popular), "")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun fullTieKeepsInputOrder() {
        val first = item("1", "Leo", popularity = 10.0)
        val second = item("2", "Leo", popularity = 10.0)
        val ranked = rankSearchResultsBestMatch(listOf(first, second), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    // --- Score-once refactor pins (2026-12-29): ranking keys are now
    // precomputed once per item instead of re-run per comparison. These
    // pin the order the old comparator produced, including the alt-title
    // penalty and corrected-query tier the early exits rely on.

    @Test
    fun exactOwnTitleBeatsExactAltTitleDespiteTieBreaks() {
        // Own exact = tier 6; alt exact = 6 - 1 penalty = 5. The alt item
        // wins every later tie-break and still ranks second.
        val ownExact = item("1", "Leo", popularity = 0.5, releaseDate = "1990-01-01", rating = "6.0")
        val altExact = item(
            "2", "Something Else", popularity = 500.0,
            releaseDate = "2024-01-01", rating = "9.0", altTitles = listOf("Leo")
        )
        val ranked = rankSearchResultsBestMatch(listOf(altExact, ownExact), "Leo")
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun ownPrefixTierTiesAltExactAfterPenalty() {
        // Own word-boundary prefix = tier 5; alt exact penalised = 5.
        // Equal tier, so the popularity tie-break decides.
        val ownPrefix = item("1", "Leo Returns", popularity = 0.5)
        val altExact = item("2", "Something Else", popularity = 50.0, altTitles = listOf("Leo"))
        val ranked = rankSearchResultsBestMatch(listOf(ownPrefix, altExact), "Leo")
        assertEquals(listOf("2", "1"), ranked.map { it.id })
    }

    @Test
    fun correctedQueryTierCountsWhenQueryMisses() {
        val correctedExact = item("1", "Interstellar", popularity = 0.5)
        val containsOnly = item("2", "Interstelar Tales", popularity = 500.0)
        val ranked = rankSearchResultsBestMatch(
            listOf(containsOnly, correctedExact), "interstelar", correctedQuery = "Interstellar"
        )
        assertEquals(listOf("1", "2"), ranked.map { it.id })
    }

    @Test
    fun manyFullTiesKeepInputOrder() {
        val items = (1..30).map { item(it.toString(), "Leo", popularity = 10.0) }
        val ranked = rankSearchResultsBestMatch(items, "Leo")
        assertEquals(items.map { it.id }, ranked.map { it.id })
    }

    @Test
    fun emptyAndSingleItemListsAreUnchanged() {
        assertEquals(emptyList<String>(), rankSearchResultsBestMatch(emptyList(), "Leo").map { it.id })
        val only = item("1", "Leo")
        assertEquals(listOf("1"), rankSearchResultsBestMatch(listOf(only), "Leo").map { it.id })
    }
}
