package com.tavro.ui.details

import com.tavro.core.anilist.AniListRecommendationEntry
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Details rec-rail merge: TMDB recommendations first (existing behavior),
 * AniList relations/recommendations appended with `anilist:<id>` ids that
 * getDetails resolves — never a fabricated id, never a duplicate title.
 */
class DetailsRecommendationsMergeTest {

    private fun tmdbRec(id: String, title: String) = MediaItem(
        id = id, title = title, url = "tmdb://$id",
        posterUrl = "p-$id.jpg", type = MediaType.TV_SERIES
    )

    private fun detail(
        tmdb: List<MediaItem> = emptyList(),
        anilist: List<AniListRecommendationEntry> = emptyList(),
    ) = MediaDetail(
        id = "42", title = "Main", url = "tmdb://42",
        posterUrl = null, backdropUrl = null, type = MediaType.TV_SERIES,
        year = null, synopsis = null,
        recommendations = tmdb,
        anilistRecommendations = anilist,
    )

    @Test
    fun tmdbRecsComeFirstThenAnilistEntries() {
        val merged = buildDetailRecommendations(
            detail(
                tmdb = listOf(tmdbRec("603", "The Wire")),
                anilist = listOf(AniListRecommendationEntry(5114, "Fullmetal Alchemist", 2009)),
            )
        )
        assertEquals(2, merged.size)
        assertEquals("603", merged[0].id)
        assertEquals("anilist:5114", merged[1].id)
        assertEquals(MediaType.ANIME, merged[1].type)
        assertEquals(2009, merged[1].year)
        assertEquals("https://anilist.co/anime/5114", merged[1].url)
        assertEquals("anilist", merged[1].provider)
    }

    @Test
    fun titleDupIsDedupedCaseInsensitively() {
        val merged = buildDetailRecommendations(
            detail(
                tmdb = listOf(tmdbRec("1399", "Game of Thrones")),
                anilist = listOf(
                    AniListRecommendationEntry(1, "game of thrones"),
                    AniListRecommendationEntry(2, "House of the Dragon"),
                ),
            )
        )
        assertEquals(listOf("1399", "anilist:2"), merged.map { it.id })
    }

    @Test
    fun blankAnilistTitlesAreSkipped() {
        val merged = buildDetailRecommendations(
            detail(anilist = listOf(AniListRecommendationEntry(7, "   ")))
        )
        assertTrue(merged.isEmpty())
    }

    @Test
    fun anilistArtworkAndBannerBecomePosterAndBackdrop() {
        val merged = buildDetailRecommendations(
            detail(
                anilist = listOf(
                    AniListRecommendationEntry(9, "Kept", 2021, posterUrl = "poster.jpg", bannerUrl = "banner.jpg")
                )
            )
        )
        assertEquals("poster.jpg", merged[0].posterUrl)
        assertEquals("banner.jpg", merged[0].backdropUrl)
    }

    @Test
    fun emptyBothSidesIsEmptyList() {
        assertTrue(buildDetailRecommendations(detail()).isEmpty())
    }
}
