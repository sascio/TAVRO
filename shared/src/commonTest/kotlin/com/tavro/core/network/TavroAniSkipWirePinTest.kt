// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the AniSkip request shape and response field names exactly as
 * the Android owner already sends and reads them. Hosts, title
 * cleaning, caching and the intro/outro mapping stay with their
 * owners and are deliberately not repeated here, so the two cannot
 * drift.
 */
class TavroAniSkipWirePinTest {

    @Test
    fun relativePathsArePinnedWithoutHosts() {
        assertEquals("v2/skip-times", TavroAniSkipWirePin.SKIP_TIMES_PATH)
        assertEquals("v4/anime", TavroAniSkipWirePin.TITLE_SEARCH_PATH)
        assertFalse(TavroAniSkipWirePin.SKIP_TIMES_PATH.contains("://"))
        assertFalse(TavroAniSkipWirePin.TITLE_SEARCH_PATH.contains("://"))
    }

    @Test
    fun segmentTypesArePinnedInRequestOrder() {
        assertEquals(listOf("op", "ed"), TavroAniSkipWirePin.allTypes)
        assertEquals(2, TavroAniSkipWirePin.allTypes.toSet().size)
        assertTrue(TavroAniSkipWirePin.isKnownSkipType("op"))
        assertTrue(TavroAniSkipWirePin.isKnownSkipType("ed"))
        assertFalse(TavroAniSkipWirePin.isKnownSkipType("OP"))
        assertFalse(TavroAniSkipWirePin.isKnownSkipType("intro"))
        assertFalse(TavroAniSkipWirePin.isKnownSkipType(""))
    }

    @Test
    fun skipTimesRelativeUrlMatchesTheShippedShape() {
        assertEquals(
            "v2/skip-times/123/4?types=op&types=ed&episodeLength=0",
            TavroAniSkipWirePin.skipTimesRelativeUrl(malId = 123L, episodeNumber = 4),
        )
        assertEquals(
            "v2/skip-times/1/1?types=op&types=ed&episodeLength=0",
            TavroAniSkipWirePin.skipTimesRelativeUrl(malId = 1L, episodeNumber = 1),
        )
        assertEquals(
            listOf("types", "types", "episodeLength"),
            TavroAniSkipWirePin.skipTimesQueryParams,
        )
        assertEquals(0, TavroAniSkipWirePin.EPISODE_LENGTH_QUERY_VALUE)
    }

    @Test
    fun skipTimesRelativeUrlRefusesNonPositiveIds() {
        assertFailsWith<IllegalArgumentException> {
            TavroAniSkipWirePin.skipTimesRelativeUrl(malId = 0L, episodeNumber = 4)
        }
        assertFailsWith<IllegalArgumentException> {
            TavroAniSkipWirePin.skipTimesRelativeUrl(malId = -1L, episodeNumber = 4)
        }
        assertFailsWith<IllegalArgumentException> {
            TavroAniSkipWirePin.skipTimesRelativeUrl(malId = 123L, episodeNumber = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            TavroAniSkipWirePin.skipTimesRelativeUrl(malId = 123L, episodeNumber = -2)
        }
    }

    @Test
    fun titleSearchRelativeUrlMatchesTheShippedShape() {
        assertEquals(
            "v4/anime?q=Some+Title&limit=1",
            TavroAniSkipWirePin.titleSearchRelativeUrl("Some+Title"),
        )
        assertEquals(
            listOf("q", "limit"),
            TavroAniSkipWirePin.titleSearchQueryParams,
        )
        assertEquals(1, TavroAniSkipWirePin.TITLE_SEARCH_LIMIT)
    }

    @Test
    fun titleSearchRelativeUrlRefusesUnencodedQueries() {
        for (bad in listOf("", " ", "Some Title", "a&limit=9", "a#frag", "a?b", "a\tb")) {
            assertFailsWith<IllegalArgumentException> {
                TavroAniSkipWirePin.titleSearchRelativeUrl(bad)
            }
        }
    }

    @Test
    fun responseFieldNamesArePinnedInModelOrder() {
        assertEquals(
            listOf(
                "found",
                "results",
                "skipType",
                "interval",
                "episodeLength",
                "startTime",
                "endTime",
            ),
            TavroAniSkipWirePin.allSkipTimesResponseFields,
        )
        assertEquals(
            TavroAniSkipWirePin.allSkipTimesResponseFields.size,
            TavroAniSkipWirePin.allSkipTimesResponseFields.toSet().size,
        )
        assertEquals("mal_id", TavroAniSkipWirePin.MAL_ID_FIELD)
        assertFalse(
            TavroAniSkipWirePin.MAL_ID_FIELD in
                TavroAniSkipWirePin.allSkipTimesResponseFields,
        )
    }

    @Test
    fun privacyAndAuthAsymmetriesStayPinned() {
        assertTrue(TavroAniSkipWirePin.SENDS_NO_AUTH_OR_KEY)
        assertTrue(TavroAniSkipWirePin.TITLE_SEARCH_SENDS_TITLE_TEXT)
        // The id lookup carries no title text: its wire shape is
        // numeric ids and the two type ids only.
        val url = TavroAniSkipWirePin.skipTimesRelativeUrl(malId = 123L, episodeNumber = 4)
        assertFalse(url.contains("q="))
    }
}
