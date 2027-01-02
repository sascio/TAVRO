// Expert FP round42 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure derivations + FE/FL slot binding, no key.
package com.tavro.ui.recommender

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DiscoverBackgroundAtlasAssemblyTest {

    private fun assertClose(expected: Float, actual: Float) {
        assertTrue(
            abs(expected - actual) < 0.0001f,
            "expected $expected, was $actual",
        )
    }

    @Test
    fun skyShippedSeasonAndAmoledMatrix() {
        assertEquals(
            Color(0xFF09070E),
            discoverBackgroundSky(RecommenderSeason.SAKURA, false),
        )
        assertEquals(
            Color(0xFF060B12),
            discoverBackgroundSky(RecommenderSeason.WINTER, false),
        )
        assertEquals(
            Color(0xFF050408),
            discoverBackgroundSky(RecommenderSeason.SAKURA, true),
        )
        assertEquals(
            Color(0xFF03060B),
            discoverBackgroundSky(RecommenderSeason.WINTER, true),
        )
        // Blend endpoints are the shipped skies; out-of-range coerces.
        assertEquals(
            Color(0xFF09070E),
            discoverBackgroundSkyBlended(-1f, false),
        )
        assertEquals(
            Color(0xFF060B12),
            discoverBackgroundSkyBlended(2f, false),
        )
    }

    @Test
    fun tintWarmthSeasonAndAccentGate() {
        val warm = 0.35f + 0.45f * 0.45f
        assertEquals(
            lerp(Color(0xFF6B4158), Color(0xFFD69CB0), warm),
            discoverAtmosphereTint(0f, 0.45f),
        )
        assertEquals(
            lerp(Color(0xFF436582), Color(0xFFA9CCE4), warm),
            discoverAtmosphereTint(1f, 0.45f),
        )
        // Non-finite warmth falls back to shipped 0.5.
        assertEquals(
            discoverAtmosphereTint(0f, 0.5f),
            discoverAtmosphereTint(0f, Float.NaN),
        )
        // Accent mixes only past the shipped 0.01 gate, at mix*0.36.
        val base = discoverAtmosphereTint(0f, 0.45f)
        assertEquals(
            base,
            discoverAtmosphereTint(0f, 0.45f, Color.Red, 0.01f),
        )
        assertEquals(
            lerp(base, Color.Red, 0.36f),
            discoverAtmosphereTint(0f, 0.45f, Color.Red, 1f),
        )
    }

    @Test
    fun moonMistAndVignetteShippedConstants() {
        assertClose(0.16f, discoverMoonWash(false).alpha)
        assertClose(0.25f, discoverMoonWash(true).alpha)
        assertClose(0.72f, discoverMoonWash(false).centerXFraction)
        // Mist hidden until atlas fade passes shipped 0.01 guard.
        assertTrue(discoverMistLayers(false, 0.01f).isEmpty())
        assertTrue(discoverMistLayers(true, 0f).isEmpty())
        val idle = discoverMistLayers(false, 1f)
        assertEquals(2, idle.size)
        assertClose(0.15f, idle[0].alpha)
        assertClose(0.10f, idle[1].alpha)
        assertClose(1.15f, idle[0].scaleX)
        assertClose(0.62f, idle[1].scaleY)
        val gathering = discoverMistLayers(true, 0.5f)
        assertClose(0.12f, gathering[0].alpha)
        assertClose(0.085f, gathering[1].alpha)
        assertEquals(
            listOf(0.0f to 0.40f, 0.22f to 0f, 0.74f to 0f, 1.0f to 0.72f),
            discoverVignetteStops(),
        )
    }

    @Test
    fun smoothingStepsShippedRates() {
        // Winter blend: dt clamped to 0.042, rate 2.6/s.
        assertClose(
            0.042f * 2.6f,
            discoverWinterBlendStep(0f, RecommenderSeason.WINTER, 1f),
        )
        assertClose(
            1f - 0.016f * 2.6f,
            discoverWinterBlendStep(1f, RecommenderSeason.SAKURA, 0.016f),
        )
        // Mood slowEase 2.1/s; non-finite target falls back to 0.5.
        assertClose(
            0.45f + (1f - 0.45f) * 0.016f * 2.1f,
            discoverSmoothedMoodStep(0.45f, 1f, 0.016f),
        )
        assertClose(
            0.45f + (0.5f - 0.45f) * 0.016f * 2.1f,
            discoverSmoothedMoodStep(0.45f, Float.NaN, 0.016f),
        )
        // Accent in 1.5/s, out 1.6/s.
        assertClose(0.016f * 1.5f, discoverAccentMixStep(0f, true, 0.016f))
        assertClose(
            1f - 0.016f * 1.6f,
            discoverAccentMixStep(1f, false, 0.016f),
        )
        // Atlas fade 4.5/s capped at 1, frozen while not ready.
        assertClose(0.016f * 4.5f, discoverAtlasFadeStep(0f, true, 0.016f))
        assertClose(1f, discoverAtlasFadeStep(0.99f, true, 0.042f))
        assertClose(0.3f, discoverAtlasFadeStep(0.3f, false, 0.042f))
        // Time rate: 0.34 + pace*0.22 + gathering 0.34.
        assertClose(0.34f + 0.48f * 0.22f, discoverBackgroundTimeRate(0.48f, false))
        assertClose(
            0.34f + 0.22f + 0.34f,
            discoverBackgroundTimeRate(1f, true),
        )
    }

    @Test
    fun pacingFilamentsAndCanopyZone() {
        assertEquals(
            DiscoverBackgroundPacing.PAUSED,
            discoverBackgroundPacing(true, true, true),
        )
        assertEquals(
            DiscoverBackgroundPacing.STATIC,
            discoverBackgroundPacing(false, true, true),
        )
        assertEquals(
            DiscoverBackgroundPacing.HIGH_RATE,
            discoverBackgroundPacing(false, false, true),
        )
        assertEquals(
            DiscoverBackgroundPacing.AMBIENT,
            discoverBackgroundPacing(false, false, false),
        )
        assertEquals(0, discoverHangingFilamentCount(false, true, 6))
        assertEquals(6, discoverHangingFilamentCount(true, true, 0))
        assertEquals(6, discoverHangingFilamentCount(true, false, 9))
        assertEquals(3, discoverHangingFilamentCount(true, false, 3))
        // Unmeasured zone falls back to shipped fractions.
        val fallback = discoverCanopyZone(0f, 0f, 1000f, 2f)
        assertClose(45f, fallback.topPx)
        assertClose(540f, fallback.bottomPx)
        // Measured zone keeps caller bounds, height floor applies.
        val measured = discoverCanopyZone(100f, 200f, 1000f, 2f)
        assertClose(100f, measured.topPx)
        assertClose(420f, measured.bottomPx)
        assertClose(320f, measured.heightPx)
    }

    @Test
    fun atlasReadinessAndClusterAlphas() {
        assertEquals(
            DiscoverAtlasReadiness.ABSENT,
            discoverAtlasReadiness(DiscoverAtlasCounts()),
        )
        assertEquals(
            DiscoverAtlasReadiness.ABSENT,
            discoverAtlasReadiness(null.toCounts()),
        )
        assertEquals(
            DiscoverAtlasReadiness.MIST_ONLY,
            discoverAtlasReadiness(DiscoverAtlasCounts(hasMist = true)),
        )
        assertEquals(
            DiscoverAtlasReadiness.PARTIAL,
            discoverAtlasReadiness(
                DiscoverAtlasCounts(hasMist = true, sakuraClusters = 4),
            ),
        )
        assertEquals(
            DiscoverAtlasReadiness.FULL,
            discoverAtlasReadiness(
                DiscoverAtlasCounts(
                    hasMist = true,
                    sakuraClusters = 4,
                    sakuraPetals = 2,
                    winterClusters = 4,
                    snowSprites = 3,
                ),
            ),
        )
        val alphas = discoverClusterAlphas(0.25f, 0.8f)
        assertClose(0.6f, alphas.sakura)
        assertClose(0.2f, alphas.winter)
    }

    @Test
    fun inputsFromEyStateAndSlotBindingPreservesBase() {
        val state = discoverAssemblyState(
            stage = RecommenderStage.RESULTS,
            isFetching = false,
            pickCount = 4,
            season = RecommenderSeason.WINTER,
            mood = RecommenderMoodState(warmth = 0.7f, pace = 0.3f),
            keyPresence = RecommenderKeyPresence(),
            activeCardIndex = 2,
        )
        val inputs = discoverBackgroundInputs(state)
        assertEquals(RecommenderSeason.WINTER, inputs.season)
        assertClose(0.7f, inputs.warmth)
        assertClose(0.3f, inputs.pace)
        assertEquals(false, inputs.isGathering)
        assertEquals(4, inputs.hangingCount)
        assertEquals(2, inputs.focusedIndex)

        val mood: @Composable (DiscoverComposerState) -> Unit = {}
        val hanging: @Composable (DiscoverPickRow) -> Unit = {}
        val focused: @Composable (DiscoverPickRow) -> Unit = {}
        val base = DiscoverVisualSlots(
            moodPad = mood,
            hangingCard = hanging,
            focusedPanel = focused,
        )
        val bound = discoverBackgroundVisualSlots(inputs = inputs, base = base)
        assertNotNull(bound.background)
        assertSame(mood, bound.moodPad)
        assertSame(hanging, bound.hangingCard)
        assertSame(focused, bound.focusedPanel)
        assertNull(bound.keySetup)
        assertNull(bound.seedPicker)
        assertNull(bound.filters)
    }

    @Test
    fun completeCompositionBindsBackgroundAndGlass() {
        val bound = discoverCompleteVisualSlots(
            inputs = DiscoverBackgroundInputs(
                season = RecommenderSeason.WINTER,
            ),
            totalPicks = 6,
        )
        assertNotNull(bound.background)
        assertNotNull(bound.moodPad)
        assertNotNull(bound.hangingCard)
        assertNotNull(bound.focusedPanel)
        assertNull(bound.keySetup)
        assertNull(bound.seedPicker)
        assertNull(bound.filters)
    }
}
