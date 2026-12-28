package com.tavro.core.anilist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-logic tests for AniListClient: query construction, response parsing
 * (including missing-field tolerance), the title-match confidence gate, and
 * retry math. No network access — transport is covered by the runtime
 * integration through TmdbBridge.fetchAniListGraphQL.
 */
class AniListClientTest {

    // ------------------------------------------------------------------
    // Query construction
    // ------------------------------------------------------------------

    @Test
    fun searchQueryRequestsAllRequiredMetadataFields() {
        val q = AniListClient.SEARCH_QUERY
        // identifiers
        assertTrue(q.contains("id\n"))
        assertTrue(q.contains("idMal"))
        // format/status/season/year/episodes
        assertTrue(q.contains("format"))
        assertTrue(q.contains("status"))
        assertTrue(q.contains("season"))
        assertTrue(q.contains("seasonYear"))
        assertTrue(q.contains("episodes"))
        // description/genres/score
        assertTrue(q.contains("genres"))
        assertTrue(q.contains("description"))
        assertTrue(q.contains("averageScore"))
        // artwork
        assertTrue(q.contains("coverImage"))
        assertTrue(q.contains("bannerImage"))
        // titles incl. synonyms (romaji/english/native are in title selection)
        assertTrue(q.contains("synonyms"))
        assertTrue(q.contains("romaji"))
        assertTrue(q.contains("english"))
        assertTrue(q.contains("native"))
        // official endpoint contract: ANIME type + search argument
        assertTrue(q.contains("type: ANIME"))
        assertTrue(q.contains("search:"))
    }

    @Test
    fun byIdQueryRequestsRelationsRecommendationsAndRelationType() {
        val q = AniListClient.BY_ID_QUERY
        assertTrue(q.contains("idMal"))
        assertTrue(q.contains("recommendations"))
        assertTrue(q.contains("relations"))
        assertTrue(q.contains("relationType"))
        assertTrue(q.contains("Media(id:"))
    }

    @Test
    fun searchVariablesJsonEncodesQueryPaging() {
        val vars = AniListClient.searchVariablesJson("Fullmetal Alchemist", page = 2, perPage = 15)
        assertTrue(vars.contains("\"search\":\"Fullmetal Alchemist\""))
        assertTrue(vars.contains("\"page\":2"))
        assertTrue(vars.contains("\"perPage\":15"))
    }

    @Test
    fun byIdVariablesJsonIncludesOnlyProvidedIds() {
        val both = AniListClient.byIdVariablesJson(id = 100, idMal = 200)
        assertTrue(both.contains("\"id\":100"))
        assertTrue(both.contains("\"idMal\":200"))
        val onlyMal = AniListClient.byIdVariablesJson(id = null, idMal = 50)
        assertFalse(onlyMal.contains("\"id\":"))
        assertTrue(onlyMal.contains("\"idMal\":50"))
        val empty = AniListClient.byIdVariablesJson(id = null, idMal = null)
        assertEquals("{}", empty)
    }

    @Test
    fun requestBodyEmbedsQueryAndVariablesObject() {
        val body = AniListClient.requestBody(
            AniListClient.SEARCH_QUERY,
            AniListClient.searchVariablesJson("Naruto"),
        )
        assertTrue(body.contains("\"query\":"))
        assertTrue(body.contains("\"variables\":"))
        assertTrue(body.contains("\"search\":\"Naruto\""))
    }

    // ------------------------------------------------------------------
    // Response parsing — happy path, missing fields, malformed input
    // ------------------------------------------------------------------

    private fun fullMediaJson(): String = """
        {"data":{"Page":{"media":[
          {
            "id": 5114,
            "idMal": 20,
            "format": "TV",
            "status": "FINISHED",
            "season": "SPRING",
            "seasonYear": 2009,
            "episodes": 51,
            "duration": 24,
            "genres": ["Action", "Adventure", "Drama"],
            "description": "Two brothers search for the Philosopher's Stone.",
            "averageScore": 91,
            "meanScore": 90.5,
            "popularity": 1234567,
            "countryOfOrigin": "JP",
            "source": "MANGA",
            "bannerImage": "https://s4.anilist.co/banner/5114.jpg",
            "coverImage": {"large": "https://s4.anilist.co/l.jpg", "extraLarge": "https://s4.anilist.co/xl.jpg", "color": "#de3d3d"},
            "title": {"romaji": "Hagane no Renkinjutsushi", "english": "Fullmetal Alchemist", "native": "鋼の錬金術師"},
            "synonyms": ["FMA", "Fullmetal Alchemist"],
            "startDate": {"year": 2009, "month": 4, "day": 5},
            "endDate": {"year": 2010, "month": 3, "day": 5}
          }
        ]}}}
    """.trimIndent()

    @Test
    fun parseMediaListReadsFullRecord() {
        val media = AniListClient.parseMediaList(fullMediaJson())
        assertEquals(1, media.size)
        val m = media.first()
        assertEquals(5114, m.id)
        assertEquals(20, m.idMal)
        assertEquals("TV", m.format)
        assertEquals("FINISHED", m.status)
        assertEquals("SPRING", m.season)
        assertEquals(2009, m.seasonYear)
        assertEquals(51, m.episodes)
        assertEquals(listOf("Action", "Adventure", "Drama"), m.genres)
        assertNotNull(m.description)
        assertEquals(91.0, m.averageScore!!, 0.01)
        assertEquals("Hagane no Renkinjutsushi", m.title?.romaji)
        assertEquals("Fullmetal Alchemist", m.title?.english)
        assertEquals("鋼の錬金術師", m.title?.native)
        assertEquals(listOf("FMA", "Fullmetal Alchemist"), m.synonyms)
        assertEquals(2009, m.year)
        assertEquals("https://s4.anilist.co/xl.jpg", m.coverUrl)
        assertEquals(91.0, m.scorePercent!!, 0.01)
    }

    @Test
    fun parseMediaListToleratesMissingAndNullFields() {
        val minimal = """
            {"data":{"Page":{"media":[{"id": 42, "title": null, "episodes": null,
              "averageScore": null, "genres": null, "synonyms": null}]}}}
        """.trimIndent()
        val media = AniListClient.parseMediaList(minimal)
        assertEquals(1, media.size)
        val m = media.first()
        assertEquals(42, m.id)
        assertNull(m.title)
        assertNull(m.episodes)
        assertNull(m.averageScore)
        assertTrue(m.genres.isEmpty())
        assertTrue(m.synonyms.isEmpty())
        assertNull(m.primaryTitle())
        assertNull(m.year)
    }

    @Test
    fun parseMediaListSkipsMalformedNodesButKeepsValidOnes() {
        val mixed = """
            {"data":{"Page":{"media":[
              {"id": 1, "title": {"romaji": "Ok"}},
              {"id": "not-an-int"},
              {"id": 2, "genres": "not-an-array"},
              {"id": 3}
            ]}}}
        """.trimIndent()
        val media = AniListClient.parseMediaList(mixed)
        val ids = media.map { it.id }
        assertTrue("valid nodes must survive: $ids", ids.contains(1))
        assertTrue("valid nodes must survive: $ids", ids.contains(3))
        assertFalse("non-int id must be skipped: $ids", ids.contains(2))
    }

    @Test
    fun parseMediaListRejectsGarbageAndErrorPayloads() {
        assertTrue(AniListClient.parseMediaList("").isEmpty())
        assertTrue(AniListClient.parseMediaList("not json at all").isEmpty())
        assertTrue(
            AniListClient.parseMediaList("""{"errors":[{"message":"Too Many Requests"}]}""").isEmpty(),
        )
        assertTrue(
            AniListClient.parseMediaList("""{"data":{"Page":{"media":null}}}""").isEmpty(),
        )
        assertTrue(AniListClient.parseMediaList("""{"data":{}}""").isEmpty())
    }

    @Test
    fun parseMediaByIdReadsRelationsAndRecommendations() {
        val body = """
            {"data":{"Media":{
              "id": 5114, "idMal": 20, "format": "TV",
              "title": {"romaji": "Hagane no Renkinjutsushi", "english": "Fullmetal Alchemist"},
              "synonyms": ["FMA"],
              "seasonYear": 2009,
              "recommendations": {"nodes": [
                {"media": {"id": 2001, "title": {"romaji": "Naruto"}}}
              ]},
              "relations": {"edges": [
                {"relationType": "SEQUEL", "node": {"id": 5115, "title": {"romaji": "Brotherhood"}}},
                {"relationType": "PREQUEL", "node": {"id": 5113, "title": {"romaji": "2003"}}}
              ]}
            }}}
        """.trimIndent()
        val m = AniListClient.parseMediaById(body)
        assertNotNull(m)
        assertEquals(5114, m!!.id)
        val recs = m.recommendations?.mediaNodes().orEmpty()
        assertEquals(listOf(2001), recs.map { it.id })
        val edges = m.relations?.edges.orEmpty()
        assertEquals(2, edges.size)
        assertEquals("SEQUEL", edges[0].relationType)
        assertEquals(5115, edges[0].node?.id)
        // relationType survives conversion for season inference
        assertEquals("PREQUEL", edges[1].relationType)
    }

    @Test
    fun parseMediaByIdReturnsNullWhenMediaMissing() {
        assertNull(AniListClient.parseMediaById(""))
        assertNull(AniListClient.parseMediaById("nope"))
        assertNull(AniListClient.parseMediaById("""{"data":{"Page":{}}}"""))
        assertNull(AniListClient.parseMediaById("""{"errors":[{"message":"Not Found"}]}"""))
    }

    // ------------------------------------------------------------------
    // Confidence gate — never adopt unrelated first hits
    // ------------------------------------------------------------------

    private fun candidate(
        id: Int = 1,
        romaji: String? = null,
        english: String? = null,
        native: String? = null,
        synonyms: List<String> = emptyList(),
    ) = AniListMedia(
        id = id,
        title = AniListTitle(romaji = romaji, english = english, native = native),
        synonyms = synonyms,
    )

    @Test
    fun gatePassesExactAndNearExactTitles() {
        assertTrue(
            AniListClient.gatePasses(
                "Fullmetal Alchemist",
                candidate(english = "Fullmetal Alchemist"),
            ),
        )
        assertTrue(
            AniListClient.gatePasses(
                "fullmetal alchemist",
                candidate(romaji = "Hagane no Renkinjutsushi", english = "Fullmetal Alchemist"),
            ),
        )
        // diacritic-insensitive: scorer normalization folds accents
        assertTrue(
            AniListClient.gatePasses("Pokemon", candidate(english = "Pokémon")),
        )
    }

    @Test
    fun gatePassesWhenQueryIsContainedInAlternateTitle() {
        // AniList's own search returns romaji for an english query and vice versa
        assertTrue(
            AniListClient.gatePasses(
                "Frieren",
                candidate(romaji = "Sousou no Frieren", english = "Frieren: Beyond Journey's End"),
            ),
        )
        assertTrue(
            AniListClient.gatePasses(
                "Sousou no Frieren",
                candidate(romaji = "Sousou no Frieren"),
            ),
        )
        // synonym match
        assertTrue(
            AniListClient.gatePasses("FMA", candidate(english = "Fullmetal Alchemist", synonyms = listOf("FMA"))),
        )
    }

    @Test
    fun gateRejectsUnrelatedTitles() {
        assertFalse(
            AniListClient.gatePasses(
                "Fullmetal Alchemist",
                candidate(english = "Cowboy Bebop"),
            ),
        )
        assertFalse(
            AniListClient.gatePasses(
                "Naruto",
                candidate(english = "One Piece", romaji = "One Piece"),
            ),
        )
        assertFalse(AniListClient.gatePasses("Naruto", candidate()))
        assertFalse(AniListClient.gatePasses("", candidate(english = "Anything")))
        // too-short queries must not gate on trivial substrings
        assertFalse(
            AniListClient.gatePasses(
                "ha",
                candidate(english = "Attack on Titan"),
            ),
        )
    }

    // ------------------------------------------------------------------
    // Retry math + cache keys
    // ------------------------------------------------------------------

    @Test
    fun retryDelayHonorsRetryAfterAndCaps() {
        // No Retry-After: exponential backoff 400ms * attempt, capped at 5s
        // (same cadence TmdbBridge uses for TMDB 429 retries).
        assertEquals(400L, AniListClient.retryDelayMs(attempt = 1, retryAfterSeconds = null))
        assertEquals(800L, AniListClient.retryDelayMs(attempt = 2, retryAfterSeconds = null))
        assertEquals(5_000L, AniListClient.retryDelayMs(attempt = 99, retryAfterSeconds = null))
        // Retry-After header wins (and is capped at 30s)
        assertEquals(10_000L, AniListClient.retryDelayMs(attempt = 1, retryAfterSeconds = 10))
        assertEquals(30_000L, AniListClient.retryDelayMs(attempt = 2, retryAfterSeconds = 3600))
        // Absent/zero header falls back to backoff, never a zero-delay hot loop
        assertEquals(400L, AniListClient.retryDelayMs(attempt = 1, retryAfterSeconds = 0))
    }

    @Test
    fun searchCacheKeyNormalizesForDeduplication() {
        assertEquals(
            AniListClient.searchCacheKey("  Fullmetal   Alchemist "),
            AniListClient.searchCacheKey("fullmetal alchemist"),
        )
        assertEquals(
            AniListClient.searchCacheKey("NARUTO"),
            AniListClient.searchCacheKey("naruto"),
        )
        // distinct queries keep distinct keys
        assertFalse(
            AniListClient.searchCacheKey("naruto") == AniListClient.searchCacheKey("naruto shippuden"),
        )
    }
}
