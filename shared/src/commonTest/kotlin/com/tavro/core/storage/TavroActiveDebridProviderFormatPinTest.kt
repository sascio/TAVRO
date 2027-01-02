// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the active-debrid-provider preference key and both
 * vocabularies that spell it today — the settings option ids
 * and the core enum entry names — exactly as shipped.
 * Provider selection, key handling and labels stay with their
 * owners and are deliberately not repeated here, so the two
 * cannot drift.
 */
class TavroActiveDebridProviderFormatPinTest {

    @Test
    fun keyNameAndBothVocabulariesArePinnedExactly() {
        assertEquals(
            "active_debrid_provider",
            TavroActiveDebridProviderFormatPin.KEY_NAME,
        )
        assertEquals(
            "realdebrid",
            TavroActiveDebridProviderFormatPin.SETTINGS_REAL_DEBRID_ID,
        )
        assertEquals(
            "alldebrid",
            TavroActiveDebridProviderFormatPin.SETTINGS_ALL_DEBRID_ID,
        )
        assertEquals(
            "torbox",
            TavroActiveDebridProviderFormatPin.SETTINGS_TORBOX_ID,
        )
        assertEquals(
            "NONE",
            TavroActiveDebridProviderFormatPin.ENUM_NONE,
        )
        assertEquals(
            "REAL_DEBRID",
            TavroActiveDebridProviderFormatPin.ENUM_REAL_DEBRID,
        )
        assertEquals(
            "ALL_DEBRID",
            TavroActiveDebridProviderFormatPin.ENUM_ALL_DEBRID,
        )
        assertEquals(
            "TORBOX",
            TavroActiveDebridProviderFormatPin.ENUM_TORBOX,
        )
    }

    @Test
    fun settingsOptionsArePinnedInSettingsOrderWithoutNone() {
        assertEquals(
            listOf("realdebrid", "alldebrid", "torbox"),
            TavroActiveDebridProviderFormatPin.SETTINGS_OPTIONS,
        )
        assertFalse(
            TavroActiveDebridProviderFormatPin.isSettingsOption("NONE"),
        )
        assertFalse(
            TavroActiveDebridProviderFormatPin.isSettingsOption("none"),
        )
    }

    @Test
    fun enumNamesArePinnedInDeclarationOrder() {
        assertEquals(
            listOf("NONE", "REAL_DEBRID", "ALL_DEBRID", "TORBOX"),
            TavroActiveDebridProviderFormatPin.ENUM_NAMES,
        )
    }

    @Test
    fun vocabulariesDoNotOverlapAsShipped() {
        // The shipped asymmetry, pinned as data: no settings id
        // is spelled like an enum name. Torbox differs only by
        // case; real/all-debrid also lack the underscore.
        for (id in TavroActiveDebridProviderFormatPin.SETTINGS_OPTIONS) {
            assertFalse(TavroActiveDebridProviderFormatPin.isEnumName(id))
        }
        for (name in TavroActiveDebridProviderFormatPin.ENUM_NAMES) {
            assertFalse(
                TavroActiveDebridProviderFormatPin.isSettingsOption(name),
            )
        }
        assertEquals(
            TavroActiveDebridProviderFormatPin.ENUM_TORBOX.lowercase(),
            TavroActiveDebridProviderFormatPin.SETTINGS_TORBOX_ID,
        )
    }

    @Test
    fun defaultsAndInitialsArePinnedAsShipped() {
        assertEquals(
            "NONE",
            TavroActiveDebridProviderFormatPin.DEFAULT_WHEN_MISSING,
        )
        assertEquals(
            "realdebrid",
            TavroActiveDebridProviderFormatPin.SETTINGS_INITIAL,
        )
        assertEquals(
            "NONE",
            TavroActiveDebridProviderFormatPin.DOWNLOAD_SHEET_INITIAL,
        )
    }

    @Test
    fun membershipIsExactAndCaseSensitive() {
        for (id in TavroActiveDebridProviderFormatPin.SETTINGS_OPTIONS) {
            assertTrue(
                TavroActiveDebridProviderFormatPin.isSettingsOption(id),
            )
        }
        for (name in TavroActiveDebridProviderFormatPin.ENUM_NAMES) {
            assertTrue(TavroActiveDebridProviderFormatPin.isEnumName(name))
        }
        assertFalse(
            TavroActiveDebridProviderFormatPin.isSettingsOption(""),
        )
        assertFalse(
            TavroActiveDebridProviderFormatPin.isSettingsOption("TorBox"),
        )
        assertFalse(
            TavroActiveDebridProviderFormatPin.isSettingsOption(" torbox"),
        )
        assertFalse(TavroActiveDebridProviderFormatPin.isEnumName(""))
        assertFalse(
            TavroActiveDebridProviderFormatPin.isEnumName("real_debrid"),
        )
        assertFalse(
            TavroActiveDebridProviderFormatPin.isEnumName("REALDEBRID"),
        )
    }

    @Test
    fun requireSettingsOptionReturnsKnownAndRefusesUnknown() {
        assertEquals(
            "realdebrid",
            TavroActiveDebridProviderFormatPin
                .requireSettingsOption("realdebrid"),
        )
        assertEquals(
            "torbox",
            TavroActiveDebridProviderFormatPin
                .requireSettingsOption("torbox"),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroActiveDebridProviderFormatPin.requireSettingsOption("")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroActiveDebridProviderFormatPin.requireSettingsOption("NONE")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroActiveDebridProviderFormatPin
                .requireSettingsOption("REAL_DEBRID")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(
            TavroActiveDebridProviderFormatPin
                .SETTINGS_IDS_DO_NOT_MATCH_ENUM_NAMES,
        )
        assertTrue(
            TavroActiveDebridProviderFormatPin
                .SETTINGS_INITIAL_DIFFERS_FROM_STORED_DEFAULT,
        )
        assertTrue(
            TavroActiveDebridProviderFormatPin
                .SETTER_AND_BACKUP_ACCEPT_ANY_STRING,
        )
        assertTrue(
            TavroActiveDebridProviderFormatPin
                .NOT_NONE_CHECKS_COUNT_UNRECOGNIZED_VALUES_AS_ACTIVE,
        )
        assertTrue(
            TavroActiveDebridProviderFormatPin
                .ONLY_SOME_PATHS_FALL_BACK_TO_ANOTHER_PROVIDER,
        )
    }
}
