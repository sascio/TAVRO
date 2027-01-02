// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the episode-data separator, segment order and anime markers
 * exactly as the Android builders write them and the parsers read
 * them. Stream resolution, provider and plugin execution, download
 * planning and history storage stay with their owners and are
 * deliberately not repeated here, so the two cannot drift.
 */
class TavroEpisodeDataFormatPinTest {

    @Test
    fun separatorAndMarkersArePinnedExactly() {
        assertEquals(":", TavroEpisodeDataFormatPin.SEPARATOR)
        assertEquals(":anime:", TavroEpisodeDataFormatPin.ANIME_INFIX_MARKER)
        assertEquals("anime:", TavroEpisodeDataFormatPin.ANIME_PREFIX_MARKER)
    }

    @Test
    fun episodeDataIsIdSeasonEpisodeVerbatim() {
        assertEquals("123:1:2", TavroEpisodeDataFormatPin.episodeData("123", 1, 2))
        assertEquals(
            "kitsu:123:2:10",
            TavroEpisodeDataFormatPin.episodeData("kitsu:123", 2, 10),
        )
    }

    @Test
    fun wellFormedEpisodeDataNeedsIntegerTailSegments() {
        assertTrue(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("123:1:2"))
        assertTrue(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("kitsu:123:1:2"))
        assertTrue(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("123:anime:1:2"))
        assertFalse(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("123"))
        assertFalse(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("1:2"))
        assertFalse(TavroEpisodeDataFormatPin.isWellFormedEpisodeData(":1:2"))
        assertFalse(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("123::2"))
        assertFalse(TavroEpisodeDataFormatPin.isWellFormedEpisodeData("123:1:"))
        assertFalse(TavroEpisodeDataFormatPin.isWellFormedEpisodeData(""))
    }

    @Test
    fun builtEpisodeDataIsWellFormed() {
        assertTrue(
            TavroEpisodeDataFormatPin.isWellFormedEpisodeData(
                TavroEpisodeDataFormatPin.episodeData("123", 1, 1),
            ),
        )
    }

    @Test
    fun explicitAnimeMarkerIsInfixOrPrefixOnly() {
        assertTrue(TavroEpisodeDataFormatPin.hasExplicitAnimeMarker("123:anime:1:2"))
        assertTrue(TavroEpisodeDataFormatPin.hasExplicitAnimeMarker("anime:123:1:2"))
        assertFalse(TavroEpisodeDataFormatPin.hasExplicitAnimeMarker("123:1:2"))
        assertFalse(TavroEpisodeDataFormatPin.hasExplicitAnimeMarker("123:anime"))
        assertFalse(TavroEpisodeDataFormatPin.hasExplicitAnimeMarker("Anime:123:1:2"))
    }

    @Test
    fun requireWellFormedEpisodeDataReturnsEpisodeFormVerbatim() {
        assertEquals(
            "123:1:2",
            TavroEpisodeDataFormatPin.requireWellFormedEpisodeData("123:1:2"),
        )
    }

    @Test
    fun requireWellFormedEpisodeDataRefusesNonEpisodeForm() {
        assertFailsWith<IllegalArgumentException> {
            TavroEpisodeDataFormatPin.requireWellFormedEpisodeData("123")
        }
        assertFailsWith<IllegalArgumentException> {
            TavroEpisodeDataFormatPin.requireWellFormedEpisodeData("123:one:2")
        }
    }

    @Test
    fun asymmetriesArePinnedAsShipped() {
        assertTrue(TavroEpisodeDataFormatPin.MOVIE_FORM_IS_BARE_MEDIA_ID)
        assertTrue(TavroEpisodeDataFormatPin.PARSERS_DISAGREE_FRONT_VS_TAIL_ANCHOR)
        assertTrue(TavroEpisodeDataFormatPin.TMDB_PREFIX_STRIP_NOT_UNIFORM)
    }
}
