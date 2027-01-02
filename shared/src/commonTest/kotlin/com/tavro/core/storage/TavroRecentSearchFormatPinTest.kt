// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the recent-search storage names and separator exactly as the
 * Android owners write and read them. The preferences store, profile
 * migration, cap, de-duplication and ordering stay with their owners
 * and are deliberately not repeated here, so the two cannot drift.
 */
class TavroRecentSearchFormatPinTest {

    @Test
    fun namesAndSeparatorArePinnedExactly() {
        assertEquals("recent_searches_csv", TavroRecentSearchFormatPin.LEGACY_KEY_NAME)
        assertEquals("\u001F", TavroRecentSearchFormatPin.SEPARATOR)
        assertEquals(0x1F, TavroRecentSearchFormatPin.SEPARATOR_CODE_POINT)
        assertEquals("__global__", TavroRecentSearchFormatPin.GLOBAL_BACKUP_SECTION_NAME)
    }

    @Test
    fun separatorIsUnitSeparatorNotComma() {
        assertEquals(1, TavroRecentSearchFormatPin.SEPARATOR.length)
        assertEquals(
            TavroRecentSearchFormatPin.SEPARATOR_CODE_POINT,
            TavroRecentSearchFormatPin.SEPARATOR[0].code,
        )
        assertFalse(TavroRecentSearchFormatPin.SEPARATOR.contains(","))
    }

    @Test
    fun profileKeyNameIsLegacyNameUnderscoreIdVerbatim() {
        assertEquals(
            "recent_searches_csv_profile-1",
            TavroRecentSearchFormatPin.profileKeyName("profile-1"),
        )
        assertEquals(
            "recent_searches_csv_",
            TavroRecentSearchFormatPin.profileKeyName(""),
        )
    }

    @Test
    fun keyNameCheckIsExactAndCaseSensitive() {
        assertTrue(TavroRecentSearchFormatPin.isRecentSearchKeyName("recent_searches_csv"))
        assertTrue(
            TavroRecentSearchFormatPin.isRecentSearchKeyName("recent_searches_csv_abc"),
        )
        assertFalse(TavroRecentSearchFormatPin.isRecentSearchKeyName("recent_searches_csv_"))
        assertFalse(TavroRecentSearchFormatPin.isRecentSearchKeyName("Recent_searches_csv"))
        assertFalse(TavroRecentSearchFormatPin.isRecentSearchKeyName("recent_searches"))
        assertFalse(TavroRecentSearchFormatPin.isRecentSearchKeyName(""))
    }

    @Test
    fun wellFormedEntryIsNonBlankAndSeparatorFree() {
        assertTrue(TavroRecentSearchFormatPin.isWellFormedEntry("dune"))
        assertTrue(TavroRecentSearchFormatPin.isWellFormedEntry("dune, part two"))
        assertFalse(TavroRecentSearchFormatPin.isWellFormedEntry(""))
        assertFalse(TavroRecentSearchFormatPin.isWellFormedEntry("   "))
        assertFalse(TavroRecentSearchFormatPin.isWellFormedEntry("a\u001Fb"))
    }

    @Test
    fun requireWellFormedEntryReturnsStorableEntriesVerbatim() {
        assertEquals("dune", TavroRecentSearchFormatPin.requireWellFormedEntry("dune"))
        assertEquals(
            "dune, part two",
            TavroRecentSearchFormatPin.requireWellFormedEntry("dune, part two"),
        )
    }

    @Test
    fun requireWellFormedEntryRefusesEntriesThatCannotRoundTrip() {
        assertFailsWith<IllegalArgumentException> {
            TavroRecentSearchFormatPin.requireWellFormedEntry("")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroRecentSearchFormatPin.requireWellFormedEntry("a\u001Fb")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(
            TavroRecentSearchFormatPin
                .KEY_NAME_SAYS_CSV_BUT_SEPARATOR_IS_UNIT_SEPARATOR,
        )
        assertTrue(TavroRecentSearchFormatPin.RESTORE_JOIN_APPLIES_NO_CAP_TRIM_OR_DEDUPE)
        assertTrue(TavroRecentSearchFormatPin.CLEAR_WRITES_EMPTY_STRING_NOT_KEY_REMOVAL)
    }
}
