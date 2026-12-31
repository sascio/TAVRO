// Expert FW round45 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure derivations + FE slot coverage. Presence
// boolean fixture only -- no key value or masked form anywhere.
package com.tavro.ui.recommender

import androidx.compose.runtime.Composable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DiscoverFullCompositionAssemblyTest {

    private fun state(
        season: RecommenderSeason = RecommenderSeason.WINTER,
        mood: RecommenderMoodState = RecommenderMoodState(
            warmth = 0.8f,
            pace = 0.2f,
        ),
        pickCount: Int = 4,
        hasKey: Boolean = true,
        isFetching: Boolean = false,
    ) = discoverAssemblyState(
        stage = if (isFetching) {
            RecommenderStage.LOADING
        } else {
            RecommenderStage.RESULTS
        },
        isFetching = isFetching,
        pickCount = pickCount,
        season = season,
        mood = mood,
        keyPresence = RecommenderKeyPresence(hasGeminiKey = hasKey),
        activeCardIndex = 1,
    )

    @Test
    fun coverageEmptySlotsAllMissing() {
        val coverage = discoverFullCoverage(DiscoverVisualSlots())
        assertEquals(emptyList(), coverage.bound)
        assertEquals(DiscoverFullSlot.entries, coverage.missing)
        assertEquals(emptyList(), coverage.boundModals)
        assertFalse(coverage.isComplete)
        assertEquals(0, coverage.boundCount)
        assertFalse(discoverFullCompositionComplete(DiscoverVisualSlots()))
    }

    @Test
    fun coveragePartialSlotsAndModals() {
        val slots = DiscoverVisualSlots(
            background = {},
            keySetup = {},
            filters = {},
        )
        val coverage = discoverFullCoverage(slots)
        assertEquals(
            listOf(
                DiscoverFullSlot.BACKGROUND,
                DiscoverFullSlot.KEY_SETUP,
                DiscoverFullSlot.FILTERS,
            ),
            coverage.bound,
        )
        assertEquals(
            listOf(
                DiscoverFullSlot.MOOD_PAD,
                DiscoverFullSlot.HANGING_CARD,
                DiscoverFullSlot.FOCUSED_PANEL,
                DiscoverFullSlot.SEED_PICKER,
            ),
            coverage.missing,
        )
        // Modal audit follows FE lookup order, seed picker unbound.
        assertEquals(
            listOf(DiscoverModal.KEY_SETUP, DiscoverModal.FILTERS),
            coverage.boundModals,
        )
        assertFalse(coverage.isComplete)
    }

    @Test
    fun fullSlotsBindEverySlotWithDefaults() {
        val slots = discoverFullVisualSlots()
        assertNotNull(slots.background)
        assertNotNull(slots.moodPad)
        assertNotNull(slots.hangingCard)
        assertNotNull(slots.focusedPanel)
        assertNotNull(slots.keySetup)
        assertNotNull(slots.seedPicker)
        assertNotNull(slots.filters)
        val coverage = discoverFullCoverage(slots)
        assertTrue(coverage.isComplete)
        assertEquals(7, coverage.boundCount)
        assertEquals(DiscoverModal.entries, coverage.boundModals)
        assertTrue(discoverFullCompositionComplete(slots))
    }

    @Test
    fun fullSlotsFromStateBindEverySlot() {
        val slots = discoverFullVisualSlotsFromState(state())
        assertTrue(discoverFullCompositionComplete(slots))
        DiscoverModal.entries.forEach { modal ->
            assertNotNull(discoverVisualModalSlot(modal, slots))
        }
    }

    @Test
    fun configFromStateDerivesSeasonMoodCountPresence() {
        val mood = RecommenderMoodState(warmth = 0.8f, pace = 0.2f)
        val caller = DiscoverFullCompositionConfig(
            season = RecommenderSeason.SAKURA,
            reduceMotion = true,
            glass = DiscoverFullGlassConfig(totalPicks = 99),
            sheets = DiscoverFullSheetConfig(totalHistorySignals = 7),
            keySetup = DiscoverFullKeySetupConfig(
                hasKey = false,
                entryReady = true,
            ),
        )
        val effective = discoverFullConfigFromState(
            state(mood = mood, pickCount = 4, hasKey = true),
            caller,
        )
        // State-derived fields win over caller placeholders.
        assertEquals(RecommenderSeason.WINTER, effective.season)
        assertEquals(mood, effective.sheets.mood)
        assertEquals(4, effective.glass.totalPicks)
        assertTrue(effective.keySetup.hasKey)
        // Background inputs come from the FP state derivation.
        assertEquals(RecommenderSeason.WINTER, effective.background.inputs.season)
        assertEquals(0.8f, effective.background.inputs.warmth)
        assertEquals(0.2f, effective.background.inputs.pace)
        assertFalse(effective.background.inputs.isGathering)
        // Caller-resolved seams survive untouched.
        assertTrue(effective.reduceMotion)
        assertEquals(7, effective.sheets.totalHistorySignals)
        assertTrue(effective.keySetup.entryReady)
        assertSame(caller.callbacks, effective.callbacks)
        assertSame(caller.pickCallbacks, effective.pickCallbacks)
    }

    @Test
    fun configFromStateFetchingAndAbsentKey() {
        val effective = discoverFullConfigFromState(
            state(pickCount = 0, hasKey = false, isFetching = true),
        )
        assertTrue(effective.background.inputs.isGathering)
        assertFalse(effective.keySetup.hasKey)
        // Zero picks still coerces to the FL sane floor at bind time.
        assertEquals(1, discoverFullTotalPicks(effective))
    }

    @Test
    fun seasonForcedIntoBackgroundInputs() {
        val config = DiscoverFullCompositionConfig(
            season = RecommenderSeason.WINTER,
            background = DiscoverFullBackgroundConfig(
                inputs = DiscoverBackgroundInputs(
                    season = RecommenderSeason.SAKURA,
                    warmth = 0.3f,
                    hangingCount = 3,
                ),
            ),
        )
        val inputs = discoverFullBackgroundInputs(config)
        assertEquals(RecommenderSeason.WINTER, inputs.season)
        // Non-season inputs pass through verbatim.
        assertEquals(0.3f, inputs.warmth)
        assertEquals(3, inputs.hangingCount)
    }

    @Test
    fun countsCoercedAndKeyStateBooleanOnly() {
        val config = DiscoverFullCompositionConfig(
            glass = DiscoverFullGlassConfig(totalPicks = -2),
            sheets = DiscoverFullSheetConfig(totalHistorySignals = -5),
            keySetup = DiscoverFullKeySetupConfig(
                hasKey = true,
                isVerifying = true,
                entryReady = false,
                errorMessage = "Could not verify",
            ),
        )
        assertEquals(1, discoverFullTotalPicks(config))
        assertEquals(0, discoverFullHistorySignals(config))
        val keyState = discoverFullKeySetupState(config)
        assertTrue(keyState.keyPresence.hasGeminiKey)
        assertTrue(keyState.isVerifying)
        assertFalse(keyState.entryReady)
        assertEquals("Could not verify", keyState.errorMessage)
        // Presence boolean drives the FS subtitle kind, nothing else.
        assertEquals(
            DiscoverKeySetupSubtitleKind.SAVED,
            discoverKeySetupSubtitleKind(keyState.keyPresence),
        )
        assertEquals(
            DiscoverKeySetupSubtitleKind.FREE,
            discoverKeySetupSubtitleKind(
                discoverFullKeySetupState(
                    DiscoverFullCompositionConfig(),
                ).keyPresence,
            ),
        )
    }

    @Test
    fun callerSeamsReachComposition() {
        val entryField: @Composable () -> Unit = {}
        val config = DiscoverFullCompositionConfig(
            keySetup = DiscoverFullKeySetupConfig(entryField = entryField),
        )
        // Seam is captured in config; composition still binds fully.
        assertSame(entryField, config.keySetup.entryField)
        assertTrue(
            discoverFullCompositionComplete(discoverFullVisualSlots(config)),
        )
    }
}
