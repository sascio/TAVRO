package com.tavro.glassspike

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Runs on the iOS simulator via :glass-spike:iosSimulatorArm64Test.
 * This proves the spike module's test binary builds and runs on iOS;
 * it does not prove rendering — that needs a screenshot.
 */
class GlassSpikeTokensTest {

    @Test
    fun glassParametersMatchAppTokens() {
        assertEquals(2.8.dp, GlassSpikeTokens.crystalBlurRadius)
        assertEquals(8.dp, GlassSpikeTokens.overlayBlurRadius)
        assertEquals(36.dp, GlassSpikeTokens.frostedBlurRadius)
        assertEquals(0f, GlassSpikeTokens.crystalNoiseFactor)
        assertEquals(0.022f, GlassSpikeTokens.frostedNoiseFactor)
        assertEquals(40.dp, GlassSpikeTokens.orbSize)
        assertEquals(2, GlassSpikeTokens.crystalTints().size)
        assertEquals(2, GlassSpikeTokens.frostedThinTints().size)
    }
}
