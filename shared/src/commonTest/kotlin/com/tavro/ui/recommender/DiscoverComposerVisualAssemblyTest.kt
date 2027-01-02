// Expert FE round39 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure visual derivations, key boolean fixture only.
package com.tavro.ui.recommender

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscoverComposerVisualAssemblyTest {

    private fun state(
        stage: RecommenderStage = RecommenderStage.COMPOSER,
        isFetching: Boolean = false,
        pickCount: Int = 0,
        activeCardIndex: Int = 0,
        canGoToPreviousWave: Boolean = false,
        hasKey: Boolean = false,
    ) = discoverAssemblyState(
        stage = stage,
        isFetching = isFetching,
        pickCount = pickCount,
        season = RecommenderSeason.SAKURA,
        mood = RecommenderMoodState(),
        keyPresence = RecommenderKeyPresence(hasGeminiKey = hasKey),
        activeCardIndex = activeCardIndex,
        canGoToPreviousWave = canGoToPreviousWave,
    )

    private fun pick(id: String, accent: String? = null) = CuratedPick(
        uid = "MOVIE_${id}_0",
        identity = PickMediaIdentity(id, MediaType.MOVIE, "Title $id"),
        reason = "reason $id",
        accentHex = accent,
    )

    @Test
    fun headerChromeComposerShowsSeasonAndKeyTile() {
        assertEquals(
            listOf(DiscoverHeaderChrome.SEASON, DiscoverHeaderChrome.KEY_TILE),
            discoverHeaderChrome(state()),
        )
        // Fetching canopy is not idle: key tile stays.
        assertEquals(
            listOf(DiscoverHeaderChrome.SEASON, DiscoverHeaderChrome.KEY_TILE),
            discoverHeaderChrome(
                state(RecommenderStage.LOADING, isFetching = true, pickCount = 3),
            ),
        )
    }

    @Test
    fun headerChromeIdleCanopyReplacesKeyTile() {
        assertEquals(
            listOf(
                DiscoverHeaderChrome.SEASON,
                DiscoverHeaderChrome.PREVIOUS_WAVE,
                DiscoverHeaderChrome.ADJUST_MOOD,
            ),
            discoverHeaderChrome(
                state(
                    RecommenderStage.RESULTS,
                    pickCount = 3,
                    canGoToPreviousWave = true,
                ),
            ),
        )
        assertEquals(
            listOf(DiscoverHeaderChrome.SEASON, DiscoverHeaderChrome.ADJUST_MOOD),
            discoverHeaderChrome(state(RecommenderStage.RESULTS, pickCount = 3)),
        )
    }

    @Test
    fun pickRowsDedupeCapAndFocus() {
        val picks = listOf(pick("1"), pick("1"), pick("2", " #AABBCC "),
            pick("3"), pick("4"), pick("5"), pick("6"), pick("7"))
        val rows = discoverPickRows(
            state(RecommenderStage.RESULTS, pickCount = 7, activeCardIndex = 1),
            picks,
        )
        assertEquals(6, rows.size)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), rows.map { it.index })
        assertTrue(rows[1].isActive && rows[1].isFocused)
        assertEquals("#AABBCC", rows[1].accentHex)
        assertEquals("2", discoverFocusedRow(
            state(RecommenderStage.RESULTS, pickCount = 7, activeCardIndex = 1),
            picks,
        )?.pick?.identity?.mediaId)
    }

    @Test
    fun pickRowsEmptyWhileFetchingOrOffCanopy() {
        val picks = listOf(pick("1"))
        assertTrue(
            discoverPickRows(
                state(RecommenderStage.LOADING, isFetching = true, pickCount = 1),
                picks,
            ).isEmpty(),
        )
        assertTrue(discoverPickRows(state(pickCount = 1), picks).isEmpty())
        assertNull(
            discoverFocusedRow(
                state(RecommenderStage.LOADING, isFetching = true, pickCount = 1),
                picks,
            ),
        )
    }

    @Test
    fun modalSlotsUnboundByDefault() {
        val slots = DiscoverVisualSlots()
        DiscoverModal.entries.forEach { modal ->
            assertNull(discoverVisualModalSlot(modal, slots))
        }
    }

    @Test
    fun keyBooleanOnlyDrivesGateAndDot() {
        val noKey = state(hasKey = false)
        assertEquals(DiscoverKeyDot.ABSENT, noKey.keyDot)
        assertEquals(
            DiscoverPrimaryAction.CONNECT_KEY,
            noKey.composer.primaryAction,
        )
        val withKey = state(hasKey = true)
        assertEquals(DiscoverKeyDot.PRESENT, withKey.keyDot)
        assertTrue(withKey.composer.canCurate)
    }
}
