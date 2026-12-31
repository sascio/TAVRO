// Expert AS round11 (sascio): pins PlayerControlsLogic against the
// :app PlayerControls.kt inline semantics it was extracted from.
// kotlin-test only. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerControlsLogicTest {

    @Test
    fun subtitleLineTvFull() {
        assertEquals(
            "S2 E4 — The Episode — ServerA — 1080p",
            playerTopBarSubtitleLine(true, 2, 4, "The Episode", "ServerA", "1080p")
        )
    }

    @Test
    fun subtitleLineDefaultsSeasonEpisodeToOne() {
        assertEquals(
            "S1 E1",
            playerTopBarSubtitleLine(true, null, null, null, null, null)
        )
    }

    @Test
    fun subtitleLineMovieDropsBlankAndDuplicateParts() {
        assertEquals(
            "ServerA",
            playerTopBarSubtitleLine(false, null, null, "  ", "ServerA", "")
        )
        // Duplicate of the S/E part and of the server name are dropped;
        // resolution is never deduped in the app code.
        assertEquals(
            "S1 E2 — 720p",
            playerTopBarSubtitleLine(true, 1, 2, "S1 E2", "S1 E2", "720p")
        )
    }

    @Test
    fun subtitleLineEmptyWhenNothingToShow() {
        assertEquals("", playerTopBarSubtitleLine(false, null, null, null, null, null))
    }

    @Test
    fun activeFractionDragWinsAndClamps() {
        assertEquals(0.5f, playerScrubberActiveFraction(true, 0.5f, 0L, 1000L))
        assertEquals(0.25f, playerScrubberActiveFraction(false, 0.9f, 250L, 1000L))
        assertEquals(1f, playerScrubberActiveFraction(false, 0f, 5000L, 1000L))
        assertEquals(0f, playerScrubberActiveFraction(false, 0f, -100L, 1000L))
    }

    @Test
    fun displayPositionPriorityDragThenScrubThenLive() {
        assertEquals(500L, playerScrubberDisplayPositionMs(true, 0.5f, true, 900L, 100L, 1000L))
        assertEquals(900L, playerScrubberDisplayPositionMs(false, 0.5f, true, 900L, 100L, 1000L))
        assertEquals(100L, playerScrubberDisplayPositionMs(false, 0.5f, false, 900L, 100L, 1000L))
    }

    @Test
    fun bufferedFractionClamps() {
        assertEquals(0.4f, playerScrubberBufferedFraction(400L, 1000L))
        assertEquals(1f, playerScrubberBufferedFraction(4000L, 1000L))
    }

    @Test
    fun deltaLabelSignAndHours() {
        assertEquals("+01:30", playerScrubberDeltaLabel(190_000L, 100_000L, hasHours = false))
        assertEquals("-00:45", playerScrubberDeltaLabel(55_000L, 100_000L, hasHours = false))
        assertEquals("+00:00", playerScrubberDeltaLabel(100_000L, 100_000L, hasHours = false))
        assertEquals("+1:00:00", playerScrubberDeltaLabel(3_700_000L, 100_000L, hasHours = true))
    }
}
