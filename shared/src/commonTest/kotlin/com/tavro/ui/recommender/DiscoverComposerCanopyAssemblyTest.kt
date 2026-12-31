// Expert EY round37 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; key presence is a boolean fixture, no secret.
package com.tavro.ui.recommender

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscoverComposerCanopyAssemblyTest {

    @Test
    fun stageMappingIsIdentity() {
        assertEquals(DiscoverStage.COMPOSER, RecommenderStage.COMPOSER.toDiscoverStage())
        assertEquals(DiscoverStage.LOADING, RecommenderStage.LOADING.toDiscoverStage())
        assertEquals(DiscoverStage.RESULTS, RecommenderStage.RESULTS.toDiscoverStage())
        assertEquals(DiscoverStage.ERROR, RecommenderStage.ERROR.toDiscoverStage())
    }

    @Test
    fun primaryActionKeyGateWinsOverFormat() {
        val noKey = discoverComposerState(
            RecommenderSeason.SAKURA,
            RecommenderMoodState(format = MediaFormatFilter.MOVIES),
            RecommenderKeyPresence(hasGeminiKey = false),
        )
        assertEquals(DiscoverPrimaryAction.CONNECT_KEY, noKey.primaryAction)
        assertEquals(
            DiscoverPrimaryDispatch.OPEN_KEY_SETUP_THEN_CURATE,
            noKey.primaryDispatch,
        )
        assertFalse(noKey.canCurate)

        val withKey = RecommenderKeyPresence(hasGeminiKey = true)
        fun action(format: MediaFormatFilter) = discoverComposerState(
            RecommenderSeason.WINTER,
            RecommenderMoodState(format = format),
            withKey,
        ).primaryAction
        assertEquals(DiscoverPrimaryAction.FIND_MOVIES, action(MediaFormatFilter.MOVIES))
        assertEquals(DiscoverPrimaryAction.FIND_SERIES, action(MediaFormatFilter.SERIES))
        assertEquals(DiscoverPrimaryAction.FIND_ANIME, action(MediaFormatFilter.ANIME))
        assertEquals(DiscoverPrimaryAction.FIND_SOMETHING, action(MediaFormatFilter.ALL))
        assertEquals(
            DiscoverPrimaryDispatch.CURATE,
            discoverComposerState(
                RecommenderSeason.SAKURA,
                RecommenderMoodState(),
                withKey,
            ).primaryDispatch,
        )
    }

    @Test
    fun composerCountsPassThroughEpModels() {
        val mood = RecommenderMoodState(
            format = MediaFormatFilter.ANIME,
            whisperPrompt = "rainy",
            seeds = listOf(SeedMediaItem(id = "1", title = "A")),
        )
        val state = discoverComposerState(
            RecommenderSeason.SAKURA,
            mood,
            RecommenderKeyPresence(),
        )
        assertEquals(mood.activeFilterCount, state.activeFilterCount)
        assertEquals(1, state.seedCount)
        assertTrue(state.whisperPresent)
        assertFalse(
            discoverComposerState(
                RecommenderSeason.SAKURA,
                RecommenderMoodState(),
                RecommenderKeyPresence(),
            ).whisperPresent,
        )
    }

    @Test
    fun seasonReselectIsNoOp() {
        assertNull(discoverSeasonChange(RecommenderSeason.SAKURA, RecommenderSeason.SAKURA))
        assertEquals(
            RecommenderSeason.WINTER,
            discoverSeasonChange(RecommenderSeason.SAKURA, RecommenderSeason.WINTER),
        )
    }

    @Test
    fun canopyFetchingHangsSixAndHidesChrome() {
        val state = discoverCanopyState(
            stage = DiscoverStage.LOADING,
            isFetching = true,
            pickCount = 0,
            activeCardIndex = 3,
            canGoToPreviousWave = true,
        )
        assertEquals(DiscoverPane.CANOPY, state.pane)
        assertEquals(6, state.hangingCount)
        assertEquals(0, state.visiblePickCount)
        assertEquals(0, state.activeIndex)
        assertEquals(-1, state.focusedIndex)
        assertFalse(state.showAdjustMood)
        assertFalse(state.showPreviousWave)
        assertTrue(state.showKeyTile)
        assertTrue(state.refinementRefreshing)
    }

    @Test
    fun canopyResultsCapsVisibleAndCoercesIndex() {
        val state = discoverCanopyState(
            stage = DiscoverStage.RESULTS,
            isFetching = false,
            pickCount = 9,
            activeCardIndex = 99,
            canGoToPreviousWave = true,
        )
        assertEquals(6, state.visiblePickCount)
        assertEquals(6, state.hangingCount)
        // Shipped coercion is against the uncapped count.
        assertEquals(8, state.activeIndex)
        assertEquals(8, state.focusedIndex)
        assertTrue(state.showAdjustMood)
        assertTrue(state.showPreviousWave)
        assertFalse(state.showKeyTile)
        assertEquals(RefinementShift.entries, state.refinementShifts)
    }

    @Test
    fun emptyResultsFallBackToComposerChrome() {
        val state = discoverCanopyState(
            stage = DiscoverStage.RESULTS,
            isFetching = false,
            pickCount = 0,
            activeCardIndex = 0,
            canGoToPreviousWave = false,
        )
        assertEquals(DiscoverPane.COMPOSER, state.pane)
        assertEquals(0, state.hangingCount)
        assertEquals(-1, state.focusedIndex)
        assertTrue(state.showKeyTile)
    }

    @Test
    fun refinementDirectionAndErrorActions() {
        assertEquals(1f, discoverRefinementDirectionSign(RefinementShift.WARMER))
        assertEquals(-1f, discoverRefinementDirectionSign(RefinementShift.DARKER))
        assertEquals(-1f, discoverRefinementDirectionSign(RefinementShift.FRESH_WAVE))
        assertEquals(
            listOf(
                DiscoverErrorAction.OPEN_KEY_SETUP,
                DiscoverErrorAction.RETRY,
                DiscoverErrorAction.BACK_TO_COMPOSER,
            ),
            discoverErrorActions(needsKeySetup = true),
        )
        assertEquals(
            listOf(DiscoverErrorAction.RETRY, DiscoverErrorAction.BACK_TO_COMPOSER),
            discoverErrorActions(needsKeySetup = false),
        )
    }

    @Test
    fun modalRequestsCarryShippedSideEffectFlags() {
        val seeds = discoverOpenSeedsRequest()
        assertEquals(DiscoverModal.SEED_PICKER, seeds.modal)
        assertTrue(seeds.clearSeedSearch)
        assertNull(seeds.keySetupIntent)

        val key = discoverOpenKeySetupRequest(DiscoverKeySetupIntent.SETTINGS_ONLY)
        assertEquals(DiscoverModal.KEY_SETUP, key.modal)
        assertTrue(key.clearKeyFeedback)
        assertEquals(DiscoverKeySetupIntent.SETTINGS_ONLY, key.keySetupIntent)
        assertEquals(DiscoverModal.FILTERS, discoverOpenFiltersRequest().modal)
    }

    @Test
    fun assemblyStateFeedsDzSlotParams() {
        val state = discoverAssemblyState(
            stage = RecommenderStage.RESULTS,
            isFetching = false,
            pickCount = 4,
            season = RecommenderSeason.WINTER,
            mood = RecommenderMoodState(),
            keyPresence = RecommenderKeyPresence(hasGeminiKey = true),
            activeCardIndex = 2,
            openModal = DiscoverModal.FILTERS,
        )
        assertEquals(DiscoverStage.RESULTS, state.stage)
        assertEquals(DiscoverPane.CANOPY, state.pane)
        assertEquals(DiscoverBackAction.DISMISS_MODAL, state.backAction)
        assertEquals(2, state.canopy.focusedIndex)
        assertEquals(DiscoverKeyDot.PRESENT, state.keyDot)
        // Default callbacks are inert no-ops.
        DiscoverAssemblyCallbacks().onRefine(RefinementShift.DARKER)
    }
}
