// Expert B guard tests (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Guards PlaceholderMigration.kt: V1 DownloadStatus.DONE maps to the real
// persisted DownloadState.COMPLETED, and nothing else is silently invented.
package com.tavro.core.model

import com.tavro.download.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceholderMigrationTest {

    @Test
    fun legacyDoneMapsToCompleted() {
        assertEquals(DownloadState.COMPLETED, downloadStateFromLegacyName("DONE"))
    }

    @Test
    fun everyRealStateNameRoundTrips() {
        for (state in DownloadState.entries) {
            assertEquals(state, downloadStateFromLegacyName(state.name))
        }
    }

    @Test
    fun downloadStateHasNoDoneEntry() {
        // DONE is a legacy V1 name only; re-adding it as a persisted entry
        // would split the completed state in two.
        assertTrue(DownloadState.entries.none { it.name == "DONE" })
        assertEquals(5, DownloadState.entries.size)
    }

    @Test
    fun unknownAndUiLocalNamesMapToNull() {
        // IDLE/STARTING are UI-local StreamDownloadState, never persisted
        // (PlaceholderMigration.kt note); they must not resolve here.
        assertNull(downloadStateFromLegacyName("IDLE"))
        assertNull(downloadStateFromLegacyName("STARTING"))
        assertNull(downloadStateFromLegacyName("done"))
        assertNull(downloadStateFromLegacyName(""))
        assertNull(downloadStateFromLegacyName("NOPE"))
    }

    @Test
    fun mediaKeyIdentityIncludesType() {
        assertEquals(MediaKey("42", MediaType.MOVIE), MediaKey("42", MediaType.MOVIE))
        assertNotEquals(MediaKey("42", MediaType.MOVIE), MediaKey("42", MediaType.TV_SERIES))
        assertNotEquals(MediaKey("42", MediaType.MOVIE), MediaKey("43", MediaType.MOVIE))
    }
}
