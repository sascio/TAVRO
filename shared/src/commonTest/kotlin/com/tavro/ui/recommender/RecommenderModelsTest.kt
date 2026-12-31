// Expert EP round34: shipped-parity pins for RecommenderModels.
// Compile UNVERIFIED, unwired. kotlin-test only.
package com.tavro.ui.recommender

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecommenderModelsTest {

    @Test
    fun defaultsAndSeasonFallback() {
        val s = RecommenderMoodState()
        assertEquals(0.45f, s.warmth)
        assertEquals(0.48f, s.pace)
        assertEquals(0.35f, s.mindBend)
        assertEquals(0.45f, s.discoveryDepth)
        assertFalse(s.moodFieldTouched)
        assertEquals(0, s.activeFilterCount)
        assertEquals(RecommenderSeason.WINTER, RecommenderSeason.fromId("WINTER"))
        assertEquals(RecommenderSeason.SAKURA, RecommenderSeason.fromId(null))
        assertEquals(RecommenderSeason.SAKURA, RecommenderSeason.fromId("bogus"))
    }

    @Test
    fun keyPresenceIsBooleanOnlyGate() {
        assertFalse(RecommenderKeyPresence().canCurate)
        assertTrue(RecommenderKeyPresence(hasGeminiKey = true).canCurate)
    }

    @Test
    fun activeFilterCountThresholds() {
        val s = RecommenderMoodState(
            format = MediaFormatFilter.MOVIES,
            era = EraFilter.FRESH,
            runtime = RuntimeFilter.QUICK,
            mindBend = 0.66f,
            discoveryDepth = 0.17f,
        )
        assertEquals(5, s.activeFilterCount)
        // Boundary values do not count (strict > / < shipped rules).
        assertEquals(
            0,
            RecommenderMoodState(mindBend = 0.65f, discoveryDepth = 0.68f).activeFilterCount,
        )
    }

    @Test
    fun moodTransitionsClampAndResetKeepsMoodAndSeeds() {
        val seed = SeedMediaItem(id = "1", title = "A")
        val s = RecommenderMoodState(seeds = listOf(seed), whisperPrompt = "x")
            .withMoodField(warmth = 2f, pace = -1f)
            .withMindBend(9f)
            .withDiscoveryDepth(-9f)
        assertEquals(1f, s.warmth)
        assertEquals(0f, s.pace)
        assertTrue(s.moodFieldTouched)
        val reset = s.copy(format = MediaFormatFilter.ANIME).withFiltersReset()
        assertEquals(MediaFormatFilter.ALL, reset.format)
        assertEquals(0.35f, reset.mindBend)
        assertEquals(0.45f, reset.discoveryDepth)
        assertEquals(1f, reset.warmth)
        assertEquals(listOf(seed), reset.seeds)
        assertEquals(160, RecommenderMoodState().withWhisperPrompt("y".repeat(200)).whisperPrompt.length)
    }

    @Test
    fun seedAddDedupeCapAndRemove() {
        var s = RecommenderMoodState()
        s = s.withSeedAdded(SeedMediaItem(id = "1", title = " Alpha "))
        s = s.withSeedAdded(SeedMediaItem(id = "2", title = "alpha")) // title dupe
        s = s.withSeedAdded(SeedMediaItem(id = "1", title = "Other")) // id dupe
        assertEquals(1, s.seeds.size)
        s = s.withSeedAdded(SeedMediaItem(id = "2", title = "B"))
            .withSeedAdded(SeedMediaItem(id = "3", title = "C"))
            .withSeedAdded(SeedMediaItem(id = "4", title = "D"))
        assertEquals(listOf("2", "3", "4"), s.seeds.map { it.id }) // takeLast(3)
        assertEquals(listOf("2", "4"), s.withSeedRemoved("3").seeds.map { it.id })
    }

    @Test
    fun refinementNudgesVerbatim() {
        val base = RecommenderMoodState(warmth = 0.1f, discoveryDepth = 0.9f)
        assertEquals(0f, base.withRefinementNudge(RefinementShift.DARKER).warmth)
        assertTrue(base.withRefinementNudge(RefinementShift.DARKER).moodFieldTouched)
        assertEquals(0.35f, base.withRefinementNudge(RefinementShift.WARMER).warmth)
        assertEquals(1f, base.withRefinementNudge(RefinementShift.DEEPER_CUTS).discoveryDepth)
        assertEquals(base, base.withRefinementNudge(RefinementShift.FRESH_WAVE))
    }

    @Test
    fun quickSeedSuggestionsOrderDedupeCapAndTypeMap() {
        val profile = UserTasteProfile(
            completedTitles = listOf(
                TasteTitle(mediaId = "c1", title = " Done ", mediaType = "TV", isCompleted = true),
                TasteTitle(mediaId = "c2", title = "done", mediaType = "MOVIE"),
                TasteTitle(mediaId = "c3", title = "  "),
            ),
            recentWatched = listOf(TasteTitle(mediaId = "r1", title = "Recent", mediaType = "ANIME")),
            savedWatchlist = (1..12).map { TasteTitle(mediaId = "w$it", title = "Wish $it") },
        )
        val seeds = profile.quickSeedSuggestions
        assertEquals(12, seeds.size)
        assertEquals("Done", seeds[0].title)
        assertEquals(MediaType.TV_SERIES, seeds[0].type)
        assertEquals("Watched", seeds[0].sourceHint)
        assertEquals(MediaType.ANIME, seeds[1].type)
        assertEquals("Watchlist", seeds[1].sourceHint)
        assertEquals(15, profile.totalHistorySignals)
    }

    @Test
    fun seedSearchGate() {
        assertNull(seedSearchQueryOrNull(" a "))
        assertEquals("ab", seedSearchQueryOrNull(" ab "))
    }
}
