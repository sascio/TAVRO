// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the subtitle-mode preference key and its four stored
 * values exactly as playback settings writes them, the setter
 * validates them and the player matches them. Subtitle selection,
 * language matching, labels and setter normalization stay with
 * their owners and are deliberately not repeated here, so the
 * two cannot drift.
 */
class TavroSubtitleModeFormatPinTest {

    @Test
    fun keyNameAndValuesArePinnedExactly() {
        assertEquals("subtitle_mode", TavroSubtitleModeFormatPin.KEY_NAME)
        assertEquals(
            "subtitle_mode",
            TavroSubtitleModeFormatPin.SETTINGS_SEARCH_ID,
        )
        assertEquals("OFF", TavroSubtitleModeFormatPin.OFF)
        assertEquals(
            "PREFERRED_LANGUAGE",
            TavroSubtitleModeFormatPin.PREFERRED_LANGUAGE,
        )
        assertEquals(
            "ORIGINAL_LANGUAGE",
            TavroSubtitleModeFormatPin.ORIGINAL_LANGUAGE,
        )
        assertEquals(
            "FIRST_AVAILABLE",
            TavroSubtitleModeFormatPin.FIRST_AVAILABLE,
        )
    }

    @Test
    fun validValuesArePinnedInSetterOrder() {
        assertEquals(
            listOf(
                "OFF", "PREFERRED_LANGUAGE", "ORIGINAL_LANGUAGE",
                "FIRST_AVAILABLE",
            ),
            TavroSubtitleModeFormatPin.VALID_VALUES,
        )
    }

    @Test
    fun settingsOptionsAreSameValuesInSettingsOrder() {
        assertEquals(
            listOf(
                "FIRST_AVAILABLE", "PREFERRED_LANGUAGE",
                "ORIGINAL_LANGUAGE", "OFF",
            ),
            TavroSubtitleModeFormatPin.SETTINGS_OPTIONS,
        )
        assertEquals(
            TavroSubtitleModeFormatPin.VALID_VALUES.toSet(),
            TavroSubtitleModeFormatPin.SETTINGS_OPTIONS.toSet(),
        )
    }

    @Test
    fun defaultsAndFallbacksArePinnedAsShipped() {
        assertEquals(
            "FIRST_AVAILABLE",
            TavroSubtitleModeFormatPin.DEFAULT_WHEN_MISSING,
        )
        assertEquals(
            "FIRST_AVAILABLE",
            TavroSubtitleModeFormatPin.RESET_VALUE,
        )
        assertEquals(
            "FIRST_AVAILABLE",
            TavroSubtitleModeFormatPin.PLAYER_INITIAL,
        )
        assertEquals("OFF", TavroSubtitleModeFormatPin.SETTINGS_INITIAL)
        assertEquals(
            "OFF",
            TavroSubtitleModeFormatPin.INVALID_SETTER_FALLBACK,
        )
        assertEquals(
            "OFF",
            TavroSubtitleModeFormatPin.BLANK_PLAYER_FALLBACK,
        )
    }

    @Test
    fun membershipIsExactAndCaseSensitive() {
        for (value in TavroSubtitleModeFormatPin.VALID_VALUES) {
            assertTrue(TavroSubtitleModeFormatPin.isValidMode(value))
            assertTrue(TavroSubtitleModeFormatPin.isSettingsOption(value))
        }
        assertFalse(TavroSubtitleModeFormatPin.isValidMode(""))
        assertFalse(TavroSubtitleModeFormatPin.isValidMode("off"))
        assertFalse(TavroSubtitleModeFormatPin.isValidMode(" OFF"))
        assertFalse(
            TavroSubtitleModeFormatPin.isValidMode("first_available"),
        )
        assertFalse(TavroSubtitleModeFormatPin.isSettingsOption(""))
        assertFalse(TavroSubtitleModeFormatPin.isSettingsOption("AUTO"))
    }

    @Test
    fun requireValidModeReturnsKnownAndRefusesUnknown() {
        assertEquals("OFF", TavroSubtitleModeFormatPin.requireValidMode("OFF"))
        assertEquals(
            "FIRST_AVAILABLE",
            TavroSubtitleModeFormatPin.requireValidMode("FIRST_AVAILABLE"),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroSubtitleModeFormatPin.requireValidMode("")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroSubtitleModeFormatPin.requireValidMode("off")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroSubtitleModeFormatPin.requireValidMode("AUTO")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(
            TavroSubtitleModeFormatPin
                .SETTINGS_INITIAL_DIFFERS_FROM_STORED_DEFAULT,
        )
        assertTrue(
            TavroSubtitleModeFormatPin
                .BLANK_PASSES_THROUGH_PREFS_BUT_PLAYER_MAPS_TO_OFF,
        )
        assertTrue(
            TavroSubtitleModeFormatPin
                .BACKUP_IMPORT_BYPASSES_SETTER_VALIDATION,
        )
        assertTrue(
            TavroSubtitleModeFormatPin
                .UNKNOWN_VALUE_BEHAVES_AS_FIRST_AVAILABLE_IN_PLAYER,
        )
    }
}
