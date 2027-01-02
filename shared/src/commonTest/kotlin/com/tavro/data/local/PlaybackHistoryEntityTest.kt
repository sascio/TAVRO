// Expert B guard tests (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Guards PlaybackHistoryEntity identity (buildId) and the 0.90 completion
// threshold. NOTE: the entity itself has NO threshold/auto-complete logic;
// the ratio lives in SessionResumeGuard.COMPLETION_RATIO (ui/player), and
// isCompleted is a caller-set persisted flag. Both halves are pinned here
// so neither drifts without a red test.
package com.tavro.data.local

import com.tavro.ui.player.SessionResumeGuard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PlaybackHistoryEntityTest {

    private fun entity(
        currentPositionMs: Long = 0L,
        durationMs: Long = 1_000_000L,
    ) = PlaybackHistoryEntity(
        id = PlaybackHistoryEntity.buildId(provider = null, mediaId = "m1"),
        mediaId = "m1",
        title = "Title",
        episodeTitle = null,
        seasonNumber = null,
        episodeNumber = null,
        posterUrl = null,
        backdropUrl = null,
        currentPositionMs = currentPositionMs,
        durationMs = durationMs,
    )

    @Test
    fun buildIdMovieIdentity() {
        assertEquals(
            "default_user::default::m1",
            PlaybackHistoryEntity.buildId(provider = null, mediaId = "m1"),
        )
        assertEquals(
            "default_user::default::m1",
            PlaybackHistoryEntity.buildId(provider = "  ", mediaId = "m1"), // blank -> default
        )
        assertEquals(
            "default_user::tmdb::m1",
            PlaybackHistoryEntity.buildId(provider = " TMDB ", mediaId = "m1"), // trim + lowercase
        )
        assertEquals(
            "p2::tmdb::m1",
            PlaybackHistoryEntity.buildId(provider = "tmdb", mediaId = "m1", profileId = "p2"),
        )
    }

    @Test
    fun buildIdEpisodeIdentity() {
        assertEquals(
            "default_user::default::m1_s2_e3",
            PlaybackHistoryEntity.buildId(provider = null, mediaId = "m1", seasonNumber = 2, episodeNumber = 3),
        )
        // Season without episode (or vice versa) must NOT invent a suffix:
        // it collapses to the plain media identity.
        assertEquals(
            "default_user::default::m1",
            PlaybackHistoryEntity.buildId(provider = null, mediaId = "m1", seasonNumber = 2),
        )
        assertEquals(
            "default_user::default::m1",
            PlaybackHistoryEntity.buildId(provider = null, mediaId = "m1", episodeNumber = 3),
        )
    }

    @Test
    fun buildIdDistinguishesProfileProviderAndEpisode() {
        val base = PlaybackHistoryEntity.buildId(provider = "tmdb", mediaId = "m1")
        assertNotEquals(base, PlaybackHistoryEntity.buildId(provider = "tmdb", mediaId = "m1", profileId = "p2"))
        assertNotEquals(base, PlaybackHistoryEntity.buildId(provider = "imdb", mediaId = "m1"))
        assertNotEquals(
            base,
            PlaybackHistoryEntity.buildId(provider = "tmdb", mediaId = "m1", seasonNumber = 1, episodeNumber = 1),
        )
    }

    @Test
    fun entityDefaultsAreCallerSet() {
        val e = entity()
        assertFalse(e.isCompleted)
        assertEquals("default_user", e.profileId)
        assertTrue(e.isDirty)
        assertFalse(e.isDeleted)
        assertFalse(e.isDismissedFromContinueWatching)
        assertEquals(0L, e.lastWatchedTimestamp) // caller/clock sets; no wall clock in common
        assertEquals(0L, e.clientUpdatedAtMs)
    }

    @Test
    fun entityDoesNotAutoCompleteAtThreshold() {
        // 95% watched but flag untouched: completion is decided by the
        // guard + caller, never derived inside the entity.
        assertFalse(entity(currentPositionMs = 950_000L).isCompleted)
    }

    @Test
    fun completionThresholdIsNinetyPercent() {
        assertEquals(0.90f, SessionResumeGuard.COMPLETION_RATIO)

        val guard = SessionResumeGuard()
        // Before a session lands, nothing may be marked completed.
        assertFalse(guard.canMarkCompleted(posMs = 1_000_000L, durationMs = 1_000_000L))

        guard.beginSession(savedPositionMs = 0L, savedDurationMs = 1_000_000L, metadataDurationMs = 1_000_000L)
        assertFalse(guard.canMarkCompleted(posMs = 899_999L, durationMs = 1_000_000L)) // just under 0.90
        assertTrue(guard.canMarkCompleted(posMs = 900_000L, durationMs = 1_000_000L)) // exactly 0.90
        assertTrue(guard.canMarkCompleted(posMs = 1_000_000L, durationMs = 1_000_000L))
        assertFalse(guard.canMarkCompleted(posMs = 900_000L, durationMs = 0L)) // unknown duration
    }
}
