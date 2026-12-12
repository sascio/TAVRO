package com.tavro.core.anilist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Relations + recommendations projection for the details rec-rail:
 * ordering, dedup, blank-title skipping, artwork/year passthrough, and the
 * query contract that feeds it.
 */
class AniListRecommendationsTest {

    private fun node(
        id: Int,
        romaji: String?,
        year: Int? = 2020,
        extraLarge: String? = null,
        banner: String? = null,
        format: String? = "TV",
    ) = AniListMedia(
        id = id,
        format = format,
        title = AniListTitle(romaji = romaji),
        coverImage = AniListImage(extraLarge = extraLarge, large = "large-$id.jpg"),
        startDate = AniListDate(year = year),
        bannerImage = banner,
    )

    @Test
    fun relationsComeBeforeRecommendationsAndDedupById() {
        val media = AniListMedia(
            id = 1,
            relations = AniListConnections(
                edges = listOf(AniListRelationEdge(relationType = "SEQUEL", node = node(2, "Sequel Show")))
            ),
            recommendations = AniListConnections(
                nodes = listOf(
                    AniListRecommendationNode(media = node(2, "Sequel Show")), // dup id
                    AniListRecommendationNode(media = node(3, "Other Show")),
                )
            ),
        )
        val entries = media.relatedAndRecommendedEntries()
        assertEquals(listOf(2, 3), entries.map { it.anilistId })
        assertEquals("Sequel Show", entries[0].title)
    }

    @Test
    fun blankTitlesAreSkippedAndArtworkYearFlowThrough() {
        val media = AniListMedia(
            id = 1,
            recommendations = AniListConnections(
                nodes = listOf(
                    AniListRecommendationNode(media = node(4, "   ")),
                    AniListRecommendationNode(media = node(5, "Kept", year = 2019, extraLarge = "xl.jpg", banner = "bn.jpg")),
                )
            ),
        )
        val entries = media.relatedAndRecommendedEntries()
        assertEquals(1, entries.size)
        val e = entries[0]
        assertEquals(5, e.anilistId)
        assertEquals(2019, e.year)
        assertEquals("xl.jpg", e.posterUrl)   // extraLarge preferred over large
        assertEquals("bn.jpg", e.bannerUrl)
        assertEquals("TV", e.format)
    }

    @Test
    fun nativeOnlyTitlesStillProduceEntries() {
        val media = AniListMedia(
            id = 9,
            recommendations = AniListConnections(
                nodes = listOf(
                    AniListRecommendationNode(
                        media = AniListMedia(id = 6, title = AniListTitle(native = "呪術廻戦"))
                    )
                )
            ),
        )
        val entries = media.relatedAndRecommendedEntries()
        assertEquals(1, entries.size)
        assertEquals("呪術廻戦", entries[0].title)
        assertEquals(6, entries[0].anilistId)
    }

    @Test
    fun queriesRequestTheFieldsTheRailAndChipDependOn() {
        // Search queries need description/banner (they already do — covered
        // by AniListClientTest); the details rail additionally needs the
        // relations + recommendations connections on the by-id query.
        for (q in listOf(AniListClient.SEARCH_QUERY, AniListClient.BY_ID_QUERY)) {
            assertTrue(q.contains("description"))
            assertTrue(q.contains("bannerImage"))
        }
        val byId = AniListClient.BY_ID_QUERY
        assertTrue(byId.contains("recommendations"))
        assertTrue(byId.contains("relations"))
    }

    @Test
    fun noConnectionsMeansEmptyNotError() {
        assertTrue(AniListMedia(id = 1).relatedAndRecommendedEntries().isEmpty())
        assertTrue(
            AniListMedia(id = 1, relations = AniListConnections(), recommendations = AniListConnections())
                .relatedAndRecommendedEntries().isEmpty()
        )
    }
}
