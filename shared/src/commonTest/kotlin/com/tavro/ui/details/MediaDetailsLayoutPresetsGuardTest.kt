// TAVRO expert AL round9 (sascio): guard test for the pure helpers in
// MediaDetailsLayoutPresets (same batch, base 4f37eff). kotlin-test only;
// composable wiring is not covered here. Compile UNVERIFIED.
package com.tavro.ui.details

import com.tavro.core.model.EpisodeItem
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaDetailsLayoutPresetsGuardTest {

    private fun detail(
        type: MediaType = MediaType.MOVIE,
        url: String = "https://example.com/title/1",
        episodes: List<EpisodeItem> = emptyList()
    ) = MediaDetail(
        id = "1",
        title = "Title",
        url = url,
        posterUrl = null,
        backdropUrl = null,
        type = type,
        year = null,
        synopsis = null,
        episodes = episodes
    )

    private fun episode(season: Int, number: Int) = EpisodeItem(
        id = "s${season}e$number",
        title = "Episode $number",
        seasonNumber = season,
        episodeNumber = number,
        data = "https://example.com/stream/$season/$number"
    )

    @Test
    fun liveTvByTypeAndByStremioUrlMarkers() {
        assertTrue(isLiveTvDetail(detail(type = MediaType.LIVE_TV)))
        assertTrue(isLiveTvDetail(detail(url = "stremio_type:channel:abc")))
        assertTrue(isLiveTvDetail(detail(url = "x?stremio_type:TV_CHANNEL")))
        assertTrue(isLiveTvDetail(detail(url = "stremio_type:live:1")))
        assertFalse(isLiveTvDetail(detail()))
        assertFalse(isLiveTvDetail(detail(type = MediaType.TV_SERIES)))
    }

    @Test
    fun seasonCountPrefersPositiveSeasons() {
        assertEquals(0, resolveDisplaySeasonCount(detail()))
        assertEquals(
            2,
            resolveDisplaySeasonCount(
                detail(episodes = listOf(episode(0, 1), episode(1, 1), episode(1, 2), episode(2, 1)))
            )
        )
        assertEquals(
            1,
            resolveDisplaySeasonCount(detail(episodes = listOf(episode(0, 1), episode(0, 2))))
        )
    }
}
