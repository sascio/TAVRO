// Expert FL round41 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure derivations + FE/FH slot binding, no key.
package com.tavro.ui.recommender

import androidx.compose.runtime.Composable
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class DiscoverFocusedGlassPanelAssemblyTest {

    @Test
    fun typeKindShippedMapping() {
        assertEquals(
            DiscoverFocusedTypeKind.SERIES,
            discoverFocusedTypeKind(MediaType.TV_SERIES),
        )
        assertEquals(
            DiscoverFocusedTypeKind.ANIME,
            discoverFocusedTypeKind(MediaType.ANIME),
        )
        // Shipped else-branch: movie and live TV both read Movie.
        assertEquals(
            DiscoverFocusedTypeKind.MOVIE,
            discoverFocusedTypeKind(MediaType.MOVIE),
        )
        assertEquals(
            DiscoverFocusedTypeKind.MOVIE,
            discoverFocusedTypeKind(MediaType.LIVE_TV),
        )
    }

    @Test
    fun metaPartsShippedOrderAndRatingSentinel() {
        assertEquals(
            listOf("2024", "Series", "★ 8.1", "2/6"),
            discoverFocusedMetaParts(
                DiscoverFocusedPickMeta(year = 2024, rating = "8.1"),
                typeLabel = "Series",
                index = 1,
                totalPicks = 6,
            ),
        )
        // "0.0" rating and absent year drop; position always present.
        assertEquals(
            listOf("Movie", "1/1"),
            discoverFocusedMetaParts(
                DiscoverFocusedPickMeta(rating = "0.0"),
                typeLabel = "Movie",
                index = 0,
                totalPicks = 1,
            ),
        )
        // Position coerces into range for stale caller counts.
        assertEquals("6/6", discoverFocusedPositionLabel(9, 6))
        assertEquals("1/1", discoverFocusedPositionLabel(-1, 0))
    }

    @Test
    fun ticksShippedChromeAndSinglePickGuard() {
        assertEquals(emptyList(), discoverFocusedTicks(0, 1))
        assertEquals(emptyList(), discoverFocusedTicks(0, 0))
        val ticks = discoverFocusedTicks(index = 1, totalPicks = 3)
        assertEquals(3, ticks.size)
        assertEquals(DiscoverFocusedTick(8f, 0.22f, false), ticks[0])
        assertEquals(DiscoverFocusedTick(22f, 0.85f, true), ticks[1])
        assertEquals(DiscoverFocusedTick(8f, 0.22f, false), ticks[2])
    }

    @Test
    fun layoutCompactAndNormalShippedMetrics() {
        assertEquals(
            DiscoverFocusedPanelLayout(12f, 6f, 17f, 21f, 42f),
            discoverFocusedPanelLayout(isCompactHeight = true),
        )
        assertEquals(
            DiscoverFocusedPanelLayout(15f, 8f, 19f, 23f, 46f),
            discoverFocusedPanelLayout(isCompactHeight = false),
        )
    }

    @Test
    fun swipeThresholdAndBoundsShipped() {
        // Past -70 next, past +70 previous (strict, shipped).
        assertEquals(
            DiscoverFocusedSwipeAction.NEXT,
            discoverFocusedSwipeAction(-71f, index = 1, totalPicks = 6),
        )
        assertEquals(
            DiscoverFocusedSwipeAction.PREVIOUS,
            discoverFocusedSwipeAction(71f, index = 1, totalPicks = 6),
        )
        assertEquals(
            DiscoverFocusedSwipeAction.NONE,
            discoverFocusedSwipeAction(-70f, index = 1, totalPicks = 6),
        )
        assertEquals(
            DiscoverFocusedSwipeAction.NONE,
            discoverFocusedSwipeAction(70f, index = 1, totalPicks = 6),
        )
        // Bounds: no next past last, no previous before first.
        assertEquals(
            DiscoverFocusedSwipeAction.NONE,
            discoverFocusedSwipeAction(-200f, index = 5, totalPicks = 6),
        )
        assertEquals(
            DiscoverFocusedSwipeAction.NONE,
            discoverFocusedSwipeAction(200f, index = 0, totalPicks = 6),
        )
    }

    @Test
    fun focusedSlotBindingPreservesFhBase() {
        val background: @Composable () -> Unit = {}
        val base = discoverMoodHangingVisualSlots(
            base = DiscoverVisualSlots(background = background),
        )
        val slots = discoverFocusedPanelVisualSlots(
            totalPicks = 6,
            isBookmarked = { it.identity.mediaId == "42" },
            base = base,
        )
        assertNotNull(slots.focusedPanel)
        // FH mood/hanging + caller background survive untouched.
        assertSame(base.moodPad, slots.moodPad)
        assertSame(base.hangingCard, slots.hangingCard)
        assertSame(background, slots.background)
        // Modal slots stay caller's (unbound here).
        assertNull(slots.keySetup)
        assertNull(slots.seedPicker)
        assertNull(slots.filters)
    }

    @Test
    fun glassCompositionBindsMoodHangingAndFocused() {
        val slots = discoverGlassVisualSlots(totalPicks = 3)
        assertNotNull(slots.moodPad)
        assertNotNull(slots.hangingCard)
        assertNotNull(slots.focusedPanel)
        assertNull(slots.background)
        assertNull(slots.keySetup)
        assertNull(slots.seedPicker)
        assertNull(slots.filters)
    }
}
