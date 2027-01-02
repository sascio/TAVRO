// Expert BQ round17 (sascio): pins app PlayerScreen HUD derivations
// (L530-532 / L818) as staged in PlayerHudDerivationLogic.
// kotlin-test only.
package com.tavro.ui.player

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerHudDerivationLogicTest {

    @Test
    fun multiEpisodeTvAlwaysAnimeOnlyWithSeasonOrEpisodes() {
        assertTrue(
            playerIsMultiEpisode(MediaType.TV_SERIES, seasonNumber = null, hasAvailableEpisodes = false)
        )
        assertTrue(
            playerIsMultiEpisode(MediaType.ANIME, seasonNumber = 1, hasAvailableEpisodes = false)
        )
        assertTrue(
            playerIsMultiEpisode(MediaType.ANIME, seasonNumber = null, hasAvailableEpisodes = true)
        )
        assertFalse(
            playerIsMultiEpisode(MediaType.ANIME, seasonNumber = null, hasAvailableEpisodes = false)
        )
        assertFalse(
            playerIsMultiEpisode(MediaType.MOVIE, seasonNumber = 1, hasAvailableEpisodes = true)
        )
        assertFalse(
            playerIsMultiEpisode(MediaType.LIVE_TV, seasonNumber = 1, hasAvailableEpisodes = true)
        )
    }

    @Test
    fun episodeOverlayNeedsMultiOpenAndUnlocked() {
        assertTrue(
            playerIsEpisodeOverlayActive(
                isMultiEpisode = true,
                isEpisodeSelectorOpen = true,
                isScreenLocked = false,
            )
        )
        assertFalse(
            playerIsEpisodeOverlayActive(
                isMultiEpisode = false,
                isEpisodeSelectorOpen = true,
                isScreenLocked = false,
            )
        )
        assertFalse(
            playerIsEpisodeOverlayActive(
                isMultiEpisode = true,
                isEpisodeSelectorOpen = false,
                isScreenLocked = false,
            )
        )
        assertFalse(
            playerIsEpisodeOverlayActive(
                isMultiEpisode = true,
                isEpisodeSelectorOpen = true,
                isScreenLocked = true,
            )
        )
    }

    @Test
    fun showHudNeedsControlsUnlockedAndNoOverlay() {
        assertTrue(
            playerShowHud(
                controlsVisible = true,
                isScreenLocked = false,
                isEpisodeOverlayActive = false,
            )
        )
        assertFalse(
            playerShowHud(
                controlsVisible = false,
                isScreenLocked = false,
                isEpisodeOverlayActive = false,
            )
        )
        assertFalse(
            playerShowHud(
                controlsVisible = true,
                isScreenLocked = true,
                isEpisodeOverlayActive = false,
            )
        )
        assertFalse(
            playerShowHud(
                controlsVisible = true,
                isScreenLocked = false,
                isEpisodeOverlayActive = true,
            )
        )
    }
}
