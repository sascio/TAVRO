// Expert FH round40 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure derivations + FE slot binding, no key at all.
package com.tavro.ui.recommender

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscoverMoodHangingGlassAssemblyTest {

    private fun row(index: Int, focused: Boolean, accent: String? = null) =
        DiscoverPickRow(
            index = index,
            pick = CuratedPick(
                uid = "MOVIE_${index}_0",
                identity = PickMediaIdentity("$index", MediaType.MOVIE, "Title $index"),
                reason = "reason $index",
                accentHex = accent,
            ),
            isActive = focused,
            isFocused = focused,
            accentHex = sanitizedAccentHex(accent),
        )

    @Test
    fun moodPadPointMappingClampAndQuadrant() {
        // Centre: warmth/pace 0.5, neither pole crossed.
        assertEquals(
            DiscoverMoodPadPoint(0.5f, 0.5f, 0),
            discoverMoodPadPoint(50f, 50f, 100, 100),
        )
        // Top-right: light + fast, quadrant 1 + 2.
        assertEquals(
            DiscoverMoodPadPoint(1f, 1f, 3),
            discoverMoodPadPoint(150f, -20f, 100, 100),
        )
        // Bottom-left clamps to dark + slow.
        assertEquals(
            DiscoverMoodPadPoint(0f, 0f, 0),
            discoverMoodPadPoint(-10f, 130f, 100, 100),
        )
        // Unmeasured pad: shipped guard.
        assertNull(discoverMoodPadPoint(10f, 10f, 0, 100))
        assertNull(discoverMoodPadPoint(10f, 10f, 100, 0))
    }

    @Test
    fun moodPadLabelAlphasShippedFormula() {
        val centre = discoverMoodPadLabelAlphas(0.5f, 0.5f)
        assertEquals(0.54f, centre.fast, 0.001f)
        assertEquals(0.54f, centre.slow, 0.001f)
        assertEquals(0.54f, centre.light, 0.001f)
        assertEquals(0.54f, centre.dark, 0.001f)
        val lightFast = discoverMoodPadLabelAlphas(1f, 1f)
        assertEquals(0.98f, lightFast.fast, 0.001f)
        assertEquals(0.98f, lightFast.light, 0.001f)
        assertEquals(0.54f, lightFast.slow, 0.001f)
        assertEquals(0.54f, lightFast.dark, 0.001f)
        // Out-of-range inputs clamp before the formula.
        assertEquals(lightFast, discoverMoodPadLabelAlphas(9f, 9f))
    }

    @Test
    fun hangingGlassStateShippedChrome() {
        val selected = discoverHangingGlassState(1, isSelected = true)
        assertEquals(1.065f, selected.scale)
        assertEquals(1.0f, selected.alpha)
        assertEquals(1.25f, selected.borderWidthDp)
        assertEquals(0.50f, selected.normX)
        assertEquals(3f, selected.zIndex)
        val idle = discoverHangingGlassState(2, isSelected = false)
        assertEquals(0.92f, idle.scale)
        assertEquals(0.72f, idle.alpha)
        assertEquals(0.80f, idle.normX)
        val fetching = discoverHangingGlassState(
            0, isSelected = true, isFetching = true,
        )
        assertEquals(0.96f, fetching.scale)
        assertEquals(0.92f, fetching.alpha)
        assertEquals(0.75f, fetching.borderWidthDp)
        assertEquals(0.20f, fetching.normX)
    }

    @Test
    fun hangingPosterSizeAndSheen() {
        // Shipped clamps: height 78..120, width 54..84.
        assertEquals(
            DiscoverHangingPosterSize(54f, 78f),
            discoverHangingPosterSize(100f),
        )
        val tall = discoverHangingPosterSize(1000f)
        assertEquals(120f, tall.heightDp)
        assertEquals(80.4f, tall.widthDp, 0.001f)
        // Sheen peaks on its own column, fades off-column.
        assertEquals(1f, discoverHangingSheenProximity(0.50f, 1), 0.001f)
        assertEquals(0f, discoverHangingSheenProximity(-0.35f, 2), 0.001f)
        assertTrue(discoverHangingSheenProximity(0.5f, 0) in 0f..1f)
    }

    @Test
    fun hangingTapSelectThenOpenAndAccentParse() {
        assertEquals(
            DiscoverHangingTapAction.SELECT,
            discoverHangingTapAction(row(0, focused = false)),
        )
        assertEquals(
            DiscoverHangingTapAction.OPEN,
            discoverHangingTapAction(row(0, focused = true)),
        )
        assertEquals(0xFFAABBCCL, discoverAccentArgbOrNull("#AABBCC"))
        assertEquals(0x80AABBCCL, discoverAccentArgbOrNull(" #80AABBCC "))
        assertNull(discoverAccentArgbOrNull("AABBCC"))
        assertNull(discoverAccentArgbOrNull("#XYZ"))
        assertNull(discoverAccentArgbOrNull(null))
    }

    @Test
    fun moodHangingSlotsBindOnlyFeMoodAndHanging() {
        val slots = discoverMoodHangingVisualSlots()
        assertNotNull(slots.moodPad)
        assertNotNull(slots.hangingCard)
        // Every other FE slot stays caller-owned / unbound.
        assertNull(slots.background)
        assertNull(slots.focusedPanel)
        DiscoverModal.entries.forEach { modal ->
            assertNull(discoverVisualModalSlot(modal, slots))
        }
        // Base slots survive the copy.
        val base = DiscoverVisualSlots(background = {})
        val merged = discoverMoodHangingVisualSlots(base = base)
        assertNotNull(merged.background)
        assertNotNull(merged.moodPad)
        assertNotNull(merged.hangingCard)
    }
}
