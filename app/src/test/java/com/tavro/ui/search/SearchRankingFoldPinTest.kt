package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.util.FuzzySearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behaviour pin for the search fold + best-match ranking, written BEFORE the
 * S0-5/S0-6 dedup move (FuzzySearchMatcher / SearchRanking into commonMain).
 *
 * The pin that matters most: the two folds in the shipped app DIVERGE on ß.
 *  - [foldDiacritics] (this file's neighbour in SearchRanking.kt) maps ß -> ss,
 *    like MatchScorer.foldDiacritics in :core.
 *  - [FuzzySearchMatcher.foldDiacritics] maps ß -> s, and ranking actually
 *    goes through FuzzySearchMatcher (normalizeSearchText / matchTier), so
 *    "Straße" normalizes to "strase", NOT "strasse".
 * Whichever way the dedup resolves this, one of these assertions must change
 * on purpose, in the open — never silently as a side effect of the move.
 * Same for ø/ł (both folds agree: o/l, no oe/l-with-stroke expansion) and
 * for the letters neither fold touches (æ, œ, đ, ð, þ stay as they are in
 * SearchRanking/Fuzzy; MatchScorer additionally folds đ/ð/þ).
 */
class SearchRankingFoldPinTest {

    private fun item(
        id: String,
        title: String,
        year: Int? = null,
        releaseDate: String? = null,
        rating: String? = null,
        posterUrl: String? = null,
        altTitles: List<String> = emptyList(),
    ) = MediaItem(
        id = id,
        title = title,
        url = "tmdb://$id",
        posterUrl = posterUrl,
        type = MediaType.MOVIE,
        year = year,
        rating = rating,
        releaseDate = releaseDate,
        altTitles = altTitles,
    )

    private fun ids(items: List<MediaItem>) = items.map { it.id }

    // ---------------------------------------------------------------
    // Fold tables, pinned exactly as shipped
    // ---------------------------------------------------------------

    @Test
    fun searchRankingFoldMapsSharpSToDoubleS() {
        assertEquals("Strasse", foldDiacritics("Straße"))
        assertEquals("ss", foldDiacritics("ß"))
        // Capital sharp S (U+1E9E) is NOT folded by either table.
        assertEquals("ẞ", foldDiacritics("ẞ"))
    }

    @Test
    fun fuzzyFoldMapsSharpSToSingleS_theDivergence() {
        assertEquals("Strase", FuzzySearchMatcher.foldDiacritics("Straße"))
        assertEquals("s", FuzzySearchMatcher.foldDiacritics("ß"))
        // Ranking normalizes through Fuzzy, so this is the shipped behaviour:
        assertEquals("strase", normalizeSearchText("Straße"))
        assertEquals("strasse", normalizeSearchText("Strasse"))
        assertTrue(normalizeSearchText("Straße") != normalizeSearchText("Strasse"))
    }

    @Test
    fun bothFoldsMapOStrokeAndLStrokeToPlainLetters() {
        for (fold in listOf<(String) -> String>(::foldDiacritics, FuzzySearchMatcher::foldDiacritics)) {
            assertEquals("Soren", fold("Søren"))
            assertEquals("ORE", fold("ØRE"))
            assertEquals("Lodz", fold("Łódź"))
            assertEquals("l", fold("ł"))
            // No digraph expansion: ø is o, never oe.
            assertEquals("o", fold("ø"))
        }
        assertEquals("soren", normalizeSearchText("Søren"))
        assertEquals("lodz", normalizeSearchText("Łódź"))
    }

    @Test
    fun foldPreservesCaseAndHandlesNfdInput() {
        assertEquals("Amelie", foldDiacritics("Amélie"))
        assertEquals("AMELIE", foldDiacritics("AMÉLIE"))
        val nfd = java.text.Normalizer.normalize("Amélie", java.text.Normalizer.Form.NFD)
        assertEquals("Amelie", foldDiacritics(nfd))
        assertEquals("Amelie", FuzzySearchMatcher.foldDiacritics(nfd))
    }

    @Test
    fun lettersNeitherFoldTouchesStayUntouched() {
        // æ/œ have no NFD decomposition and no table entry in either fold.
        assertEquals("Æsop", foldDiacritics("Æsop"))
        assertEquals("Æsop", FuzzySearchMatcher.foldDiacritics("Æsop"))
        assertEquals("Œuvre", foldDiacritics("Œuvre"))
        // đ/ð/þ: MatchScorer folds these, SearchRanking/Fuzzy do not.
        assertEquals("đðþ", foldDiacritics("đðþ"))
        assertEquals("đðþ", FuzzySearchMatcher.foldDiacritics("đðþ"))
        // Dotless ı: only Fuzzy folds it (Turkish titles); İ decomposes to I in both.
        assertEquals("ı", foldDiacritics("ı"))
        assertEquals("i", FuzzySearchMatcher.foldDiacritics("ı"))
        assertEquals("I", foldDiacritics("İ"))
        assertEquals("I", FuzzySearchMatcher.foldDiacritics("İ"))
    }

    // ---------------------------------------------------------------
    // Fold behaviour as ranking sees it
    // ---------------------------------------------------------------

    @Test
    fun sharpSTitleRanksAsSingleSNotDoubleS() {
        val sharp = item("sharp", "Straße", year = 2024, rating = "9.0", posterUrl = "p")
        val doubleS = item("double", "Strasse", year = 1990)
        // Query "strasse": the ASCII double-s title is the exact match and
        // wins despite being older, posterless and unrated; the ß title only
        // fuzzy-matches (tier 1). If dedup flips ß -> ss, this order flips.
        assertEquals(
            listOf("double", "sharp"),
            ids(rankSearchResultsBestMatch(listOf(sharp, doubleS), "strasse")),
        )
        // Query "strase" (single s): now the ß title is exact and wins.
        assertEquals(
            listOf("sharp", "double"),
            ids(rankSearchResultsBestMatch(listOf(doubleS, sharp), "strase")),
        )
        // Query typed with ß behaves like the single-s query.
        assertEquals(
            listOf("sharp", "double"),
            ids(rankSearchResultsBestMatch(listOf(doubleS, sharp), "straße")),
        )
        // Token matching still finds it either way (fuzzy tier), so the
        // divergence shows in ORDER, not in visibility.
        assertTrue(matchesSearchTokens("Straße", "strasse"))
        assertTrue(matchesSearchTokens("Straße", "strase"))
        // A lone ß query is too short to match anything (compact length 1).
        assertFalse(matchesSearchTokens("Straße", "ß"))
    }

    @Test
    fun oStrokeAndLStrokeTitlesRankAsAsciiExact() {
        val soren = item("soren", "Søren", year = 1990)
        val soeren = item("soeren", "Soeren", year = 2024, rating = "9.0", posterUrl = "p")
        // "soren" is exact for Søren; "Soeren" only fuzzy-matches it.
        assertEquals(
            listOf("soren", "soeren"),
            ids(rankSearchResultsBestMatch(listOf(soeren, soren), "soren")),
        )
        // And the digraph query is exact for the digraph title only.
        assertEquals(
            listOf("soeren", "soren"),
            ids(rankSearchResultsBestMatch(listOf(soren, soeren), "soeren")),
        )

        val lodz = item("lodz", "Łódź", year = 1990)
        val other = item("other", "Lodz Stories", year = 2024, rating = "9.0", posterUrl = "p")
        assertEquals(
            listOf("lodz", "other"),
            ids(rankSearchResultsBestMatch(listOf(other, lodz), "lodz")),
        )
        assertTrue(matchesSearchTokens("Łódź", "lodz"))
        assertTrue(matchesSearchTokens("Søren", "soren"))
    }

    // ---------------------------------------------------------------
    // Ranking tie-breaks (tier > poster+rating gate > recency > rating > length)
    // ---------------------------------------------------------------

    @Test
    fun matchTierBeatsPosterRecencyAndRating() {
        val exactOld = item("exact", "Dune", year = 1984)
        val prefixNew = item("prefix", "Dune Part Two", year = 2024, rating = "9.0", posterUrl = "p")
        assertEquals(
            listOf("exact", "prefix"),
            ids(rankSearchResultsBestMatch(listOf(prefixNew, exactOld), "dune")),
        )
    }

    @Test
    fun altTitleTierIsDiscountedByOne() {
        // Canonical exact (tier 6) beats alt exact (6 - 1 = 5) even when the
        // alt item is newer, rated and has a poster.
        val canonical = item("canonical", "Naruto", year = 2002)
        val altExact = item(
            "alt", "Boruto", year = 2024, rating = "9.0", posterUrl = "p",
            altTitles = listOf("Naruto"),
        )
        assertEquals(
            listOf("canonical", "alt"),
            ids(rankSearchResultsBestMatch(listOf(altExact, canonical), "naruto")),
        )
        // Alt exact (5) ties canonical word-prefix (5); then the
        // poster+rating gate decides.
        val canonicalPrefix = item("prefix", "Naruto Gaiden", year = 2024)
        assertEquals(
            listOf("alt", "prefix"),
            ids(rankSearchResultsBestMatch(listOf(canonicalPrefix, altExact), "naruto")),
        )
    }

    @Test
    fun correctedQueryTierCountsLikeTheQuery() {
        // A title spelled exactly like the typo is the exact match for the
        // raw query; the correctly-spelled title only fuzzy-matches it.
        val typoSpelled = item("typo_spelled", "Interstelar", year = 1990)
        val correct = item("correct", "Interstellar", year = 2024, rating = "9.0", posterUrl = "p")
        assertEquals(
            listOf("typo_spelled", "correct"),
            ids(rankSearchResultsBestMatch(listOf(correct, typoSpelled), "interstelar")),
        )
        // With the corrected query both are exact (tier 6), so the
        // poster+rating gate flips the order.
        assertEquals(
            listOf("correct", "typo_spelled"),
            ids(
                rankSearchResultsBestMatch(
                    listOf(typoSpelled, correct), "interstelar",
                    correctedQuery = "interstellar",
                ),
            ),
        )
    }

    @Test
    fun blankQueryOrdersByPosterRatingGateThenRecency() {
        val gatedOld = item("gated", "Old Film", year = 1990, rating = "7.0", posterUrl = "p")
        val newNoPoster = item("new", "New Film", year = 2024, rating = "9.5")
        val posterNoRating = item("poster_only", "Poster Only", year = 2023, posterUrl = "p")
        val posterZeroRating = item("zero", "Zero Rated", year = 2022, rating = "0", posterUrl = "p")
        // Gate needs BOTH poster and rating > 0; the rest fall to recency.
        assertEquals(
            listOf("gated", "new", "poster_only", "zero"),
            ids(
                rankSearchResultsBestMatch(
                    listOf(posterZeroRating, newNoPoster, posterNoRating, gatedOld), "",
                ),
            ),
        )
        // Punctuation-only query normalizes to blank and orders the same way.
        assertEquals(
            listOf("gated", "new"),
            ids(rankSearchResultsBestMatch(listOf(newNoPoster, gatedOld), "!!!")),
        )
    }

    @Test
    fun recencyUsesFullReleaseDateThenYearFallback() {
        val dec = item("dec", "Same", releaseDate = "2020-12-01")
        val jan = item("jan", "Same", releaseDate = "2020-01-15")
        val yearOnly = item("year", "Same", year = 2020)
        assertEquals(
            listOf("dec", "jan", "year"),
            ids(rankSearchResultsBestMatch(listOf(yearOnly, jan, dec), "")),
        )
        // Malformed / out-of-range releaseDate falls back to the year field.
        val malformed = item("bad", "Same", year = 2021, releaseDate = "not-a-date")
        val outOfRange = item("oor", "Same", year = 2019, releaseDate = "1500-06-01")
        assertEquals(
            listOf("bad", "dec", "oor"),
            ids(rankSearchResultsBestMatch(listOf(outOfRange, dec, malformed), "")),
        )
        // Out-of-range month/day are clamped, not rejected (13 -> 12, 40 -> 31),
        // so this beats a real 2020-12-30. Pin, don't "fix" silently in dedup.
        val clamped = item("clamped", "Same", releaseDate = "2020-13-40")
        val realDec30 = item("dec30", "Same", releaseDate = "2020-12-30")
        assertEquals(
            listOf("clamped", "dec30"),
            ids(rankSearchResultsBestMatch(listOf(realDec30, clamped), "")),
        )
        // No date and no year counts as recency 0, below any dated item.
        val undated = item("undated", "Same")
        assertEquals(
            listOf("year", "undated"),
            ids(rankSearchResultsBestMatch(listOf(undated, yearOnly), "")),
        )
    }

    @Test
    fun ratingThenShorterTitleBreakRemainingTies() {
        val high = item("high", "Longer Title Here", year = 2020, rating = "8.5")
        val low = item("low", "Short", year = 2020, rating = "7.0")
        assertEquals(
            listOf("high", "low"),
            ids(rankSearchResultsBestMatch(listOf(low, high), "")),
        )
        val short = item("short", "Dune", year = 2020, rating = "8.0")
        val long = item("long", "Dune Extended Cut", year = 2020, rating = "8.0")
        assertEquals(
            listOf("short", "long"),
            ids(rankSearchResultsBestMatch(listOf(long, short), "")),
        )
        // Unparseable rating counts as 0.
        val garbled = item("garbled", "Dune", year = 2020, rating = "N/A")
        assertEquals(
            listOf("short", "garbled"),
            ids(rankSearchResultsBestMatch(listOf(garbled, short), "")),
        )
    }

    @Test
    fun fullTieKeepsInputOrderAndSingleItemPassesThrough() {
        val a = item("a", "Same Title", year = 2020, rating = "8.0")
        val b = item("b", "Same Title", year = 2020, rating = "8.0")
        assertEquals(listOf("a", "b"), ids(rankSearchResultsBestMatch(listOf(a, b), "same")))
        assertEquals(listOf("b", "a"), ids(rankSearchResultsBestMatch(listOf(b, a), "same")))
        assertEquals(listOf("a"), ids(rankSearchResultsBestMatch(listOf(a), "anything")))
        assertEquals(emptyList<String>(), ids(rankSearchResultsBestMatch(emptyList(), "x")))
    }
}
