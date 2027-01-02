// Expert FO round42 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure derivations + FE/FH/FL slot binding, no key.
package com.tavro.ui.recommender

import androidx.compose.runtime.Composable
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DiscoverSeedFiltersSheetAssemblyTest {

    @Test
    fun seedCountLabelShippedCapAndCoerce() {
        assertEquals(
            "Pick up to 3 titles (0/3)",
            discoverSeedCountLabel(0),
        )
        assertEquals(
            "Pick up to 3 titles (2/3)",
            discoverSeedCountLabel(2),
        )
        // Stale caller counts coerce into the shipped cap range.
        assertEquals(
            "Pick up to 3 titles (3/3)",
            discoverSeedCountLabel(9),
        )
        assertEquals(
            "Pick up to 3 titles (0/3)",
            discoverSeedCountLabel(-1),
        )
    }

    @Test
    fun seedListAndEmptyKindShippedQueryGate() {
        // Trimmed query under 2 chars: library, search hint.
        assertEquals(
            DiscoverSeedListKind.LIBRARY,
            discoverSeedListKind(" a ", isSearching = true),
        )
        assertEquals(
            DiscoverSeedEmptyKind.SEARCH_HINT,
            discoverSeedEmptyKind(""),
        )
        // Search gate passed: searching/results, no-matches empty.
        assertEquals(
            DiscoverSeedListKind.SEARCHING,
            discoverSeedListKind("ab", isSearching = true),
        )
        assertEquals(
            DiscoverSeedListKind.RESULTS,
            discoverSeedListKind(" ab ", isSearching = false),
        )
        assertEquals(
            DiscoverSeedEmptyKind.NO_MATCHES,
            discoverSeedEmptyKind("ab"),
        )
        // List source follows the same gate.
        val hit = SeedMediaItem(id = "1", title = "Hit")
        val hint = SeedMediaItem(id = "2", title = "Hint")
        assertEquals(
            listOf(hit),
            DiscoverSeedPickerState(
                query = "ab",
                searchResults = listOf(hit),
                historySuggestions = listOf(hint),
            ).listItems,
        )
        assertEquals(
            listOf(hint),
            DiscoverSeedPickerState(
                query = "a",
                searchResults = listOf(hit),
                historySuggestions = listOf(hint),
            ).listItems,
        )
    }

    @Test
    fun seedSelectionAndToggleShippedMatching() {
        val selected = listOf(SeedMediaItem(id = "1", title = " Alpha "))
        // Id match and trimmed-lowercase title match both select.
        assertTrue(
            discoverSeedIsSelected(
                SeedMediaItem(id = "1", title = "Other"),
                selected,
            ),
        )
        assertTrue(
            discoverSeedIsSelected(
                SeedMediaItem(id = "9", title = "alpha"),
                selected,
            ),
        )
        assertFalse(
            discoverSeedIsSelected(
                SeedMediaItem(id = "9", title = "Beta"),
                selected,
            ),
        )
        assertEquals(
            DiscoverSeedToggleAction.REMOVE,
            discoverSeedToggleAction(isSelected = true),
        )
        assertEquals(
            DiscoverSeedToggleAction.ADD,
            discoverSeedToggleAction(isSelected = false),
        )
    }

    @Test
    fun seedMetaPartsShippedOrderAndRatingSentinel() {
        assertEquals(
            DiscoverSeedTypeKind.SERIES,
            discoverSeedTypeKind(MediaType.TV_SERIES),
        )
        assertEquals(
            DiscoverSeedTypeKind.ANIME,
            discoverSeedTypeKind(MediaType.ANIME),
        )
        // Shipped else-branch: movie and live TV both read Movie.
        assertEquals(
            DiscoverSeedTypeKind.MOVIE,
            discoverSeedTypeKind(MediaType.LIVE_TV),
        )
        assertEquals(
            listOf("Series", "2024", "★ 8.1", "Watched"),
            discoverSeedMetaParts(
                SeedMediaItem(
                    id = "1",
                    title = "A",
                    year = 2024,
                    type = MediaType.TV_SERIES,
                    rating = "8.1",
                    sourceHint = "Watched",
                ),
                typeLabel = "Series",
            ),
        )
        // "0.0" rating and absent year/hint drop; type always present.
        assertEquals(
            listOf("Movie"),
            discoverSeedMetaParts(
                SeedMediaItem(id = "1", title = "A", rating = "0.0"),
                typeLabel = "Movie",
            ),
        )
    }

    @Test
    fun filtersResetAndHistorySubtitleShippedBranches() {
        assertFalse(discoverFiltersResetVisible(RecommenderMoodState()))
        assertTrue(
            discoverFiltersResetVisible(
                RecommenderMoodState(format = MediaFormatFilter.ANIME),
            ),
        )
        assertEquals(
            DiscoverHistorySubtitleKind.LEARNS,
            discoverHistorySubtitleKind(0),
        )
        assertEquals(
            DiscoverHistorySubtitleKind.ONE_TITLE,
            discoverHistorySubtitleKind(1),
        )
        assertEquals(
            DiscoverHistorySubtitleKind.MANY_TITLES,
            discoverHistorySubtitleKind(7),
        )
        // Negative stale counts read as no history.
        assertEquals(
            DiscoverHistorySubtitleKind.LEARNS,
            discoverHistorySubtitleKind(-2),
        )
    }

    @Test
    fun filterLabelKindsShippedMapping() {
        assertEquals(
            DiscoverFilterLabelKind.ALL,
            discoverFormatLabelKind(MediaFormatFilter.ALL),
        )
        assertEquals(
            DiscoverFilterLabelKind.ANIME,
            discoverFormatLabelKind(MediaFormatFilter.ANIME),
        )
        // ANY overrides to filter_any in both era and runtime.
        assertEquals(
            DiscoverFilterLabelKind.ANY,
            discoverEraLabelKind(EraFilter.ANY),
        )
        assertEquals(
            DiscoverFilterLabelKind.ANY,
            discoverRuntimeLabelKind(RuntimeFilter.ANY),
        )
        // Decades keep shipped label fallback kinds.
        assertEquals(
            DiscoverFilterLabelKind.ERA_FRESH,
            discoverEraLabelKind(EraFilter.FRESH),
        )
        assertEquals(
            DiscoverFilterLabelKind.ERA_MODERN,
            discoverEraLabelKind(EraFilter.MODERN),
        )
        assertEquals(
            DiscoverFilterLabelKind.RUNTIME_LONG,
            discoverRuntimeLabelKind(RuntimeFilter.EPIC),
        )
        // Segmented index + slider clamp shipped guards.
        assertEquals(
            2,
            discoverSegmentedSelectedIndex(
                EraFilter.entries,
                EraFilter.MODERN,
            ),
        )
        assertEquals(
            0,
            discoverSegmentedSelectedIndex(listOf("a", "b"), "stale"),
        )
        assertEquals(1f, discoverFilterSliderValue(1.4f))
        assertEquals(0f, discoverFilterSliderValue(-0.2f))
    }

    @Test
    fun sheetSlotBindingPreservesGlassBase() {
        val background: @Composable () -> Unit = {}
        val keySetup: @Composable () -> Unit = {}
        val base = discoverGlassVisualSlots(
            totalPicks = 6,
            base = DiscoverVisualSlots(
                background = background,
                keySetup = keySetup,
            ),
        )
        val slots = discoverSeedFiltersVisualSlots(base = base)
        assertNotNull(slots.seedPicker)
        assertNotNull(slots.filters)
        // FH/FL glass + caller background/keySetup survive untouched.
        assertSame(base.moodPad, slots.moodPad)
        assertSame(base.hangingCard, slots.hangingCard)
        assertSame(base.focusedPanel, slots.focusedPanel)
        assertSame(background, slots.background)
        assertSame(keySetup, slots.keySetup)
    }

    @Test
    fun glassSheetCompositionBindsAllButCallerSlots() {
        val slots = discoverGlassSheetVisualSlots(totalPicks = 3)
        assertNotNull(slots.moodPad)
        assertNotNull(slots.hangingCard)
        assertNotNull(slots.focusedPanel)
        assertNotNull(slots.seedPicker)
        assertNotNull(slots.filters)
        // Background/atlas + key setup stay caller seams.
        assertNull(slots.background)
        assertNull(slots.keySetup)
    }
}
