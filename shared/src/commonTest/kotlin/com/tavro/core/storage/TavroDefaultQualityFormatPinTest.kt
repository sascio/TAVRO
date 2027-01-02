// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the default-quality preference key and value vocabulary
 * exactly as onboarding and playback settings write them and the
 * player and download planners read them. Height mapping, stream
 * scoring and selection, bandwidth estimation and download planning
 * stay with their owners and are deliberately not repeated here, so
 * the two cannot drift.
 */
class TavroDefaultQualityFormatPinTest {

    @Test
    fun keyAndValuesArePinnedExactly() {
        assertEquals("default_quality", TavroDefaultQualityFormatPin.KEY_NAME)
        assertEquals("Auto", TavroDefaultQualityFormatPin.AUTO)
        assertEquals("4K", TavroDefaultQualityFormatPin.Q_4K)
        assertEquals("1080p", TavroDefaultQualityFormatPin.Q_1080P)
        assertEquals("720p", TavroDefaultQualityFormatPin.Q_720P)
        assertEquals("480p", TavroDefaultQualityFormatPin.Q_480P)
        assertEquals("Best", TavroDefaultQualityFormatPin.BATCH_BEST)
    }

    @Test
    fun settingsOptionsHaveNo4k() {
        assertEquals(
            listOf("Auto", "1080p", "720p", "480p"),
            TavroDefaultQualityFormatPin.SETTINGS_OPTIONS,
        )
        assertFalse(TavroDefaultQualityFormatPin.isSettingsOption("4K"))
        assertTrue(TavroDefaultQualityFormatPin.isSettingsOption("480p"))
    }

    @Test
    fun onboardingOptionsHaveNo480p() {
        assertEquals(
            listOf("Auto", "4K", "1080p", "720p"),
            TavroDefaultQualityFormatPin.ONBOARDING_OPTIONS,
        )
        assertFalse(TavroDefaultQualityFormatPin.isOnboardingOption("480p"))
        assertTrue(TavroDefaultQualityFormatPin.isOnboardingOption("4K"))
    }

    @Test
    fun batchOptionsUseBestAndHaveNo4kOrAuto() {
        assertEquals(
            listOf("Best", "1080p", "720p", "480p"),
            TavroDefaultQualityFormatPin.BATCH_OPTIONS,
        )
    }

    @Test
    fun knownValuesAreTheUnionHighestFirst() {
        assertEquals(
            listOf("Auto", "4K", "1080p", "720p", "480p"),
            TavroDefaultQualityFormatPin.KNOWN_VALUES,
        )
        for (value in TavroDefaultQualityFormatPin.KNOWN_VALUES) {
            assertTrue(TavroDefaultQualityFormatPin.isKnownValue(value))
        }
    }

    @Test
    fun knownValueCheckIsExact() {
        assertFalse(TavroDefaultQualityFormatPin.isKnownValue("auto"))
        assertFalse(TavroDefaultQualityFormatPin.isKnownValue("1080P"))
        assertFalse(TavroDefaultQualityFormatPin.isKnownValue(" 720p"))
        assertFalse(TavroDefaultQualityFormatPin.isKnownValue("2160p"))
        assertFalse(TavroDefaultQualityFormatPin.isKnownValue("Best"))
        assertFalse(TavroDefaultQualityFormatPin.isKnownValue(""))
    }

    @Test
    fun requireKnownValueReturnsKnownAndRefusesUnknown() {
        assertEquals("4K", TavroDefaultQualityFormatPin.requireKnownValue("4K"))
        assertEquals("Auto", TavroDefaultQualityFormatPin.requireKnownValue("Auto"))
        assertFailsWith<IllegalArgumentException> {
            TavroDefaultQualityFormatPin.requireKnownValue("2160p")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroDefaultQualityFormatPin.requireKnownValue("Best")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(TavroDefaultQualityFormatPin.SETTINGS_AND_ONBOARDING_OPTIONS_DIFFER)
        assertTrue(TavroDefaultQualityFormatPin.HEIGHT_PARSER_IS_SUBSTRING_NOT_EXACT)
        assertTrue(TavroDefaultQualityFormatPin.BATCH_VOCABULARY_DIFFERS)
    }
}
