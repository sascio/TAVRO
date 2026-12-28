package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Android search cases the spike file did not mirror: decade/classic year
 * filters, genre aliases and sentinels, interleaved grouping order, and
 * ranking tie-breakers / alt-title / corrected-query behaviour.
 */
class SearchSharedMoreTest {

    private fun item(
        id: String,
        title: String = "Title $id",
        type: MediaType = MediaType.MOVIE,
        year: Int? = 2026,
        genres: List<String> = emptyList(),
        rating: String? = null,
        posterUrl: String? = null,
        releaseDate: String? = null,
        provider: String? = null,
        altTitles: List<String> = emptyList(),
    ) = MediaItem(
        id = id,
        title = title,
        url = "",
        posterUrl = posterUrl,
        type = type,
        year = year,
        rating = rating,
        genres = genres,
        releaseDate = releaseDate,
        provider = provider,
        altTitles = altTitles,
    )

    @Test
    fun yearDecadesClassicAndNullYear() {
        assertTrue(matchesSearchYear(2015, "2010s"))
        assertTrue(matchesSearchYear(2019, "2010s"))
        assertFalse(matchesSearchYear(2020, "2010s"))
        assertTrue(matchesSearchYear(2005, "2000s"))
        assertTrue(matchesSearchYear(1995, "1990s"))
        assertTrue(matchesSearchYear(1989, "Classic"))
        assertFalse(matchesSearchYear(1990, "Classic"))
        assertTrue(matchesSearchYear(2026, "2026"))
        assertFalse(matchesSearchYear(2025, "2026"))
        // No year metadata never matches an explicit year filter.
        assertFalse(matchesSearchYear(null, "2026"))
        assertFalse(matchesSearchYear(null, "Classic"))
        // Unknown filter strings do not filter anything out. (The search UI
        // offers individual years 2020-2026 plus decades, so "2020s" is not
        // a value it can currently produce.)
        assertTrue(matchesSearchYear(2015, "2020s"))
    }

    @Test
    fun genreAliasesSentinelsAndMissingMetadata() {
        // Animation / Anime genre filters match the anime type itself.
        assertTrue(matchesSearchGenre(item("x", type = MediaType.ANIME), "Animation"))
        assertTrue(matchesSearchGenre(item("x", type = MediaType.ANIME), "Anime"))
        // Missing genre metadata is not a mismatch (addon-sourced items).
        assertTrue(matchesSearchGenre(item("y"), "Horror"))
        assertFalse(matchesSearchGenre(item("z", genres = listOf("Comedy")), "Horror"))
        // Provider genre names alias to the filter names, case-insensitively.
        assertTrue(matchesSearchGenre(item("a", genres = listOf("Science Fiction")), "Sci-Fi"))
        assertTrue(matchesSearchGenre(item("b", genres = listOf("Sci-Fi & Fantasy")), "Fantasy"))
        assertTrue(matchesSearchGenre(item("c", genres = listOf("Documentary")), "Documentaries"))
        assertTrue(matchesSearchGenre(item("d", genres = listOf("Action & Adventure")), "adventure"))
        assertFalse(matchesSearchGenre(item("e", genres = listOf("Drama")), "Sci-Fi"))

        val items = listOf(
            item("m", type = MediaType.MOVIE, genres = listOf("Action")),
            item("s", type = MediaType.TV_SERIES, genres = listOf("Drama")),
        )
        // Sentinel values mean "no filter".
        assertEquals(2, applySearchFilters(items, null, "All genres", "Any year").size)
        assertEquals(2, applySearchFilters(items, null, "All", "All").size)
        assertEquals(2, applySearchFilters(items, null, "  ", "").size)
        assertEquals(listOf("m"), applySearchFilters(items, MediaType.MOVIE, null, null).map { it.id })
        assertEquals(0, applySearchFilters(emptyList(), MediaType.MOVIE, "Action", "2026").size)
    }

    @Test
    fun groupingInterleavedTypesKeepBestMemberOrder() {
        val rows = buildSearchResultRows(
            listOf(
                item("m1"),
                item("t1", type = MediaType.TV_SERIES),
                item("m2"),
                item("a1", type = MediaType.ANIME),
                item("t2", type = MediaType.TV_SERIES),
            ),
        )
        assertEquals(
            listOf(
                "group_header_MOVIE", "m1", "m2",
                "group_header_TV_SERIES", "t1", "t2",
                "group_header_ANIME", "a1",
            ),
            rows.map { if (it.isHeader) it.key else it.item!!.id },
        )
        // entryIndex is dense over entries; 0 stays the global best match.
        assertEquals(listOf(0, 1, 2, 3, 4), rows.filter { !it.isHeader }.map { it.entryIndex })
        assertEquals("m1", rows.first { !it.isHeader }.item!!.id)
        assertEquals(emptyList(), buildSearchResultRows(emptyList()))
    }

    @Test
    fun sectionTitlesAndRowKeys() {
        assertEquals("Movies", searchSectionTitle(MediaType.MOVIE))
        assertEquals("Series", searchSectionTitle(MediaType.TV_SERIES))
        assertEquals("Anime", searchSectionTitle(MediaType.ANIME))
        assertEquals("Live TV", searchSectionTitle(MediaType.LIVE_TV))
        // Same id from two providers must not collide as a list key.
        val rows = buildSearchResultRows(
            listOf(
                item("same", provider = "tmdb"),
                item("same", type = MediaType.TV_SERIES, provider = "addon"),
            ),
        )
        val keys = rows.filter { !it.isHeader }.map { it.key }
        assertEquals(listOf("same_tmdb", "same_addon"), keys)
    }

    @Test
    fun rankingFullOrderExactThenPrefixThenContains() {
        // Mirrors the Android SearchViewModelTest ordering case.
        val items = listOf(
            item("contains", title = "Jodorowsky's Dune", year = 2013, rating = "8.0", posterUrl = "p", releaseDate = "2013-05-18"),
            // Unrated future stub: same prefix tier, demoted below rated ones.
            item("stub", title = "Dune: Messiah", year = 2027, releaseDate = "2027-12-01"),
            item("old_prefix", title = "Dune: Frank Herbert", type = MediaType.TV_SERIES, year = 2000, rating = "7.4", posterUrl = "p", releaseDate = "2000-12-03"),
            item("exact_old", title = "Dune", year = 1984, rating = "6.3", posterUrl = "p", releaseDate = "1984-12-14"),
            item("new_prefix", title = "Dune: Part Two", year = 2024, rating = "8.3", posterUrl = "p", releaseDate = "2024-02-27"),
            item("exact_new", title = "Dune", year = 2021, rating = "7.8", posterUrl = "p", releaseDate = "2021-09-15"),
        )
        assertEquals(
            listOf("exact_new", "exact_old", "new_prefix", "old_prefix", "stub", "contains"),
            rankSearchResultsBestMatch(items, "dune").map { it.id },
        )
    }

    @Test
    fun rankingAltTitlesHelpButNeverBeatCanonical() {
        val canonical = item("canonical", title = "Naruto", type = MediaType.TV_SERIES, year = 2002)
        val altOnly = item(
            "alt_only",
            title = "Boruto",
            type = MediaType.TV_SERIES,
            year = 2017,
            posterUrl = "p",
            rating = "9.0",
            altTitles = listOf("Naruto Gaiden"),
        )
        assertEquals(
            "canonical",
            rankSearchResultsBestMatch(listOf(altOnly, canonical), "Naruto").first().id,
        )
        assertTrue(matchesSearchTokens("Fullmetal Alchemist", "Hagane", listOf("Hagane no Renkinjutsushi")))
        assertFalse(matchesSearchTokens("Fullmetal Alchemist", "Hagane"))
        assertTrue(matchesSearchTokens("The Matrix", "matrix"))
        assertFalse(matchesSearchTokens("The Matrix", "inception"))
        // Non-Latin alt titles match as-is (Tamil original title case).
        val tamilLeo = item("leo", title = "Leo", altTitles = listOf("லியோ"))
        assertTrue(matchesSearchTokens(tamilLeo.title, "லியோ", tamilLeo.altTitles))
    }

    @Test
    fun rankingAccentedQueryAndCorrectedQuery() {
        assertEquals("amelie", normalizeSearchText("Amélie"))
        assertEquals("pokemon", normalizeSearchText("Pokémon!!"))
        assertEquals("the matrix", normalizeSearchText("  The Matrix  "))
        val accented = listOf(
            item("other", title = "Zodiac", year = 2007),
            item("hit", title = "Amelie", year = 2001),
        )
        assertEquals("hit", rankSearchResultsBestMatch(accented, "Amélie").first().id)
        assertTrue(matchesSearchTokens("Amélie", "amelie"))
        assertTrue(matchesSearchTokens("Amelie", "Amélie"))

        // Without correction the literal typo title wins; with the corrected
        // query the real title must surface first.
        val typo = listOf(
            item("real", title = "Breaking Bad", type = MediaType.TV_SERIES),
            item("literal", title = "Braking Bad Returns", type = MediaType.TV_SERIES),
        )
        assertEquals("literal", rankSearchResultsBestMatch(typo, "braking bad").first().id)
        assertEquals(
            "real",
            rankSearchResultsBestMatch(typo, "braking bad", correctedQuery = "Breaking Bad").first().id,
        )
    }

    @Test
    fun rankingBlankQuerySortsByArtworkRecencyRating() {
        val items = listOf(
            item("old_rated", title = "Old Rated", year = 1990, rating = "9.5", posterUrl = "p"),
            item("new_rated", title = "New Rated", year = 2024, rating = "7.0", posterUrl = "p", releaseDate = "2024-06-01"),
            item("new_unrated", title = "New Unrated", year = 2025),
        )
        // Poster+rating first (newer of those first), then the rest.
        assertEquals(
            listOf("new_rated", "old_rated", "new_unrated"),
            rankSearchResultsBestMatch(items, "").map { it.id },
        )
        assertEquals(
            listOf("new_rated", "old_rated", "new_unrated"),
            rankSearchResultsBestMatch(items, "   ").map { it.id },
        )
        // Degenerate inputs pass through untouched.
        assertEquals(emptyList(), rankSearchResultsBestMatch(emptyList(), "dune"))
        assertEquals(listOf("only"), rankSearchResultsBestMatch(listOf(item("only")), "dune").map { it.id })
    }
}
