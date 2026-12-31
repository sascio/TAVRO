// TAVRO expert AP round10 (sascio): guard test, base b663ec4.
// Pure buildDetailRecommendations only; kotlin-test, no compose.
package com.tavro.ui.details

import com.tavro.core.anilist.AniListRecommendationEntry
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MediaDetailsSectionsGuardTest {

    private fun detail(
        recommendations: List<MediaItem> = emptyList(),
        anilist: List<AniListRecommendationEntry> = emptyList()
    ) = MediaDetail(
        id = "1", title = "T", url = "u", posterUrl = null,
        backdropUrl = null, type = MediaType.ANIME, year = 2024,
        synopsis = null, recommendations = recommendations,
        anilistRecommendations = anilist
    )

    @Test
    fun anilistRecsDedupedAgainstTmdbTitlesCaseInsensitively() {
        val tmdb = MediaItem(
            id = "tmdb:1", title = "Frieren", url = "u",
            posterUrl = null, type = MediaType.ANIME
        )
        val result = buildDetailRecommendations(
            detail(
                recommendations = listOf(tmdb),
                anilist = listOf(
                    AniListRecommendationEntry(anilistId = 10, title = " frieren "),
                    AniListRecommendationEntry(
                        anilistId = 11, title = "Bocchi", year = 2022,
                        posterUrl = "p", bannerUrl = "b"
                    ),
                    AniListRecommendationEntry(anilistId = 12, title = "  ")
                )
            )
        )
        assertEquals(2, result.size)
        assertEquals("tmdb:1", result[0].id)
        assertEquals("anilist:11", result[1].id)
        assertEquals("https://anilist.co/anime/11", result[1].url)
        assertEquals(MediaType.ANIME, result[1].type)
        assertEquals("anilist", result[1].provider)
        assertEquals("p", result[1].posterUrl)
        assertEquals("b", result[1].backdropUrl)
        assertEquals(2022, result[1].year)
    }

    @Test
    fun emptyRecommendationsStayEmpty() {
        assertTrue(buildDetailRecommendations(detail()).isEmpty())
    }
}
