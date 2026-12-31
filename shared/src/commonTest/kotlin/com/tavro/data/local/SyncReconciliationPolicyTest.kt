// TAVRO sync reconciliation policy tests (Expert BK, round 15, sascio).
// Compile UNVERIFIED in staging; exact-head CI is the gate.
// Pins the shipped :app rules restated in SyncReconciliationPolicy:
// cloud pull apply/skip, dirty ack/reject reconcile, tracker
// tombstone guards, backfill no-echo. Pure values only, no database.
package com.tavro.data.local

import com.tavro.data.local.SyncReconciliationPolicy.PushAckAction
import com.tavro.data.local.SyncReconciliationPolicy.RejectedRowAction
import com.tavro.data.local.SyncReconciliationPolicy.WatchlistTrackerPullAction
import com.tavro.data.local.SyncReconciliationPolicy.PlaybackTrackerPullAction
import com.tavro.data.local.SyncReconciliationPolicy.BackfillAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncReconciliationPolicyTest {

    private fun watchlist(
        mediaId: String = "m1",
        posterUrl: String? = "p",
        backdropUrl: String? = "b",
        rating: Double? = 8.0,
        year: Int? = 2020,
        isDirty: Boolean = false,
        isDeleted: Boolean = false,
        clientUpdatedAtMs: Long = 1_000L,
    ) = WatchlistEntity(
        mediaId = mediaId,
        title = "T",
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        mediaType = "MOVIE",
        rating = rating,
        year = year,
        isDirty = isDirty,
        isDeleted = isDeleted,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    private fun playback(
        id: String = "default_user::default::m1",
        posterUrl: String? = "p",
        backdropUrl: String? = "b",
        positionMs: Long = 0L,
        lastWatched: Long = 1_000L,
        isCompleted: Boolean = false,
        season: Int? = null,
        episode: Int? = null,
        isDismissed: Boolean = false,
        isDirty: Boolean = false,
        isDeleted: Boolean = false,
        clientUpdatedAtMs: Long = 1_000L,
    ) = PlaybackHistoryEntity(
        id = id,
        mediaId = "m1",
        title = "T",
        episodeTitle = null,
        seasonNumber = season,
        episodeNumber = episode,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        currentPositionMs = positionMs,
        durationMs = 3_600_000L,
        lastWatchedTimestamp = lastWatched,
        isCompleted = isCompleted,
        isDismissedFromContinueWatching = isDismissed,
        isDirty = isDirty,
        isDeleted = isDeleted,
        clientUpdatedAtMs = clientUpdatedAtMs,
    )

    @Test
    fun watchlistCleanRowAlwaysYieldsDirtyRowNeedsNewerOrTieDelete() {
        val p = SyncReconciliationPolicy
        // Clean: even an older remote tombstone applies.
        assertTrue(p.shouldApplyRemoteWatchlist(false, false, 2_000, true, 1_000))
        // Dirty live vs older/equal live remote: keep local, push wins.
        assertFalse(p.shouldApplyRemoteWatchlist(true, false, 2_000, false, 1_000))
        assertFalse(p.shouldApplyRemoteWatchlist(true, false, 2_000, false, 2_000))
        // Dirty live vs same-stamp remote tombstone: delete wins tie.
        assertTrue(p.shouldApplyRemoteWatchlist(true, false, 2_000, true, 2_000))
        // Dirty tombstone vs older/equal live remote: never resurrect.
        assertFalse(p.shouldApplyRemoteWatchlist(true, true, 2_000, false, 1_000))
        assertFalse(p.shouldApplyRemoteWatchlist(true, true, 2_000, false, 2_000))
        // Strictly newer remote always applies, tombstone or not.
        assertTrue(p.shouldApplyRemoteWatchlist(true, true, 2_000, false, 2_001))
        assertTrue(p.shouldApplyRemoteWatchlist(true, false, 2_000, true, 2_001))
    }

    @Test
    fun playbackCleanRowRules() {
        val p = SyncReconciliationPolicy
        fun apply(
            deleted: Boolean = false, dismissed: Boolean = false,
            localTs: Long = 2_000, localPos: Long = 500,
            remoteDeleted: Boolean = false, remoteDismissed: Boolean = false,
            remoteTs: Long = 1_000, remotePos: Long = 900,
        ) = p.shouldApplyRemotePlayback(
            false, deleted, dismissed, localTs, localPos,
            remoteDeleted, remoteDismissed, remoteTs, remotePos,
        )
        assertTrue(apply(remoteTs = 2_001))                 // newer wins
        assertFalse(apply(deleted = true))                  // tombstone holds
        assertFalse(apply(dismissed = true))                // dismissal holds
        assertTrue(apply(remoteDeleted = true))             // remote delete lands
        assertTrue(apply(remoteDismissed = true))
        assertTrue(apply(remoteTs = 2_000, remotePos = 500)) // tie: >= position
        assertFalse(apply(remoteTs = 2_000, remotePos = 499))
        assertFalse(apply())                                // older live remote
    }

    @Test
    fun playbackDirtyRowRulesIncludingNearTie() {
        val p = SyncReconciliationPolicy
        fun apply(
            deleted: Boolean = false, dismissed: Boolean = false,
            localTs: Long = 100_000, localPos: Long = 500,
            remoteDeleted: Boolean = false, remoteDismissed: Boolean = false,
            remoteTs: Long = 90_000, remotePos: Long = 900,
        ) = p.shouldApplyRemotePlayback(
            true, deleted, dismissed, localTs, localPos,
            remoteDeleted, remoteDismissed, remoteTs, remotePos,
        )
        assertTrue(apply(remoteTs = 100_001))               // newer wins
        assertFalse(apply(deleted = true, remoteTs = 100_000))
        assertFalse(apply(dismissed = true, remoteTs = 100_000))
        // Remote tombstone needs stamp >= local when dirty.
        assertTrue(apply(remoteDeleted = true, remoteTs = 100_000))
        assertFalse(apply(remoteDeleted = true, remoteTs = 99_999))
        assertTrue(apply(remoteDismissed = true, remoteTs = 100_000))
        // Tie by position.
        assertTrue(apply(remoteTs = 100_000, remotePos = 500))
        assertFalse(apply(remoteTs = 100_000, remotePos = 499))
        // Near-tie: <60s older + strictly further position yields;
        // exactly 60s older or not-further does not.
        assertTrue(apply(remoteTs = 40_001, remotePos = 501))
        assertFalse(apply(remoteTs = 40_000, remotePos = 501))
        assertFalse(apply(remoteTs = 90_000, remotePos = 500))
    }

    @Test
    fun mergedFieldRulesNeverGoBackwards() {
        val p = SyncReconciliationPolicy
        assertEquals(2_000L, p.effectiveLocalTimestampMs(1_000, 2_000))
        assertEquals(2_000L, p.effectiveLocalTimestampMs(2_000, 1_000))
        // Remote tombstone/dismissal preserves local watch clock.
        assertEquals(5_000L, p.preservedWatchTimestampForRemote(5_000, 9_000, false, true))
        assertEquals(5_000L, p.preservedWatchTimestampForRemote(5_000, 9_000, true, false))
        assertEquals(9_000L, p.preservedWatchTimestampForRemote(5_000, 9_000, false, false))
        assertEquals(9_000L, p.preservedWatchTimestampForRemote(null, 9_000, false, true))
        assertEquals(9_000L, p.preservedWatchTimestampForRemote(0L, 9_000, false, true))
        assertEquals(9_000L, p.mergedPlaybackClientUpdatedAtMs(9_000, 5_000))
        assertEquals(9_000L, p.mergedPlaybackClientUpdatedAtMs(5_000, 9_000))
        // Completion sticky live, remote flag stands on tombstone.
        assertTrue(p.mergedPlaybackIsCompleted(false, false, true))
        assertTrue(p.mergedPlaybackIsCompleted(false, true, false))
        assertFalse(p.mergedPlaybackIsCompleted(true, false, true))
        assertEquals("r", p.preferRemote("r", "l"))
        assertEquals("l", p.preferRemote(null, "l"))
        assertEquals(7L, p.preserveClientTimestamp(7L, 3L))
        assertEquals(7L, p.preserveClientTimestamp(3L, 7L))
    }

    @Test
    fun dirtyPushOrderAndAckGuards() {
        val p = SyncReconciliationPolicy
        val w = p.sortDirtyWatchlistForPush(
            listOf(
                watchlist("a", clientUpdatedAtMs = 100),
                watchlist("b", clientUpdatedAtMs = 300),
                watchlist("c", clientUpdatedAtMs = 200),
            ),
        )
        assertEquals(listOf("b", "c", "a"), w.map { it.mediaId })
        // Playback: 0 edit stamp falls back to last-watched.
        val h = p.sortDirtyPlaybackForPush(
            listOf(
                playback("a", clientUpdatedAtMs = 0, lastWatched = 500),
                playback("b", clientUpdatedAtMs = 900, lastWatched = 100),
                playback("c", clientUpdatedAtMs = 700, lastWatched = 9_999),
            ),
        )
        assertEquals(listOf("b", "c", "a"), h.map { it.id })
        assertEquals(50, p.PLAYBACK_PUSH_CHUNK_SIZE)
        assertEquals(100, p.WATCHLIST_PUSH_CHUNK_SIZE)
        // Ack guards: edited-in-flight row is never acked clean.
        assertTrue(p.exactAckApplies(1_000, 1_000))
        assertFalse(p.exactAckApplies(1_001, 1_000))
        assertTrue(p.batchAckApplies(1_000, 1_000))
        assertTrue(p.batchAckApplies(999, 1_000))
        assertFalse(p.batchAckApplies(1_001, 1_000))
    }

    @Test
    fun rejectedRowsReconcileThrottledAndAckOnlyIfRemoteHasRow() {
        val p = SyncReconciliationPolicy
        assertEquals(
            p.PushAckAction.MARK_CLEAN_EXACT, p.decidePushAck(true),
        )
        assertEquals(
            p.PushAckAction.KEEP_DIRTY_RECONCILE, p.decidePushAck(false),
        )
        assertFalse(p.shouldReconcileRejected(false, 10_000_000, 0))
        assertTrue(p.shouldReconcileRejected(true, 300_000, 0))
        assertFalse(p.shouldReconcileRejected(true, 299_999, 0))
        assertFalse(p.shouldReconcileRejected(true, 600_000, 300_001))
        assertTrue(p.shouldReconcileRejected(true, 600_001, 300_001))
        assertEquals(
            p.RejectedRowAction.MARK_CLEAN_EXACT,
            p.decideRejectedAfterReconcile(true),
        )
        assertEquals(
            p.RejectedRowAction.KEEP_DIRTY,
            p.decideRejectedAfterReconcile(false),
        )
    }

    @Test
    fun trackerWatchlistTombstoneNeedsRemoteBeyondSkewGuard() {
        val p = SyncReconciliationPolicy
        assertEquals(
            p.WatchlistTrackerPullAction.INSERT_LOCAL,
            p.decideWatchlistTrackerPull(null, null),
        )
        assertEquals(
            p.WatchlistTrackerPullAction.KEEP_LOCAL,
            p.decideWatchlistTrackerPull(watchlist(), 9_999_999),
        )
        val tomb = watchlist(isDeleted = true, clientUpdatedAtMs = 10_000)
        // At guard boundary (stamp + 5000) tombstone still wins.
        assertEquals(
            p.WatchlistTrackerPullAction
                .SKIP_LOCAL_TOMBSTONE_AND_REMOVE_REMOTE,
            p.decideWatchlistTrackerPull(tomb, 15_000),
        )
        assertEquals(
            p.WatchlistTrackerPullAction.RESURRECT_REMOTE_NEWER,
            p.decideWatchlistTrackerPull(tomb, 15_001),
        )
        assertEquals(
            p.WatchlistTrackerPullAction
                .SKIP_LOCAL_TOMBSTONE_AND_REMOVE_REMOTE,
            p.decideWatchlistTrackerPull(tomb, null),
        )
    }

    @Test
    fun trackerPlaybackGuards() {
        val p = SyncReconciliationPolicy
        fun decide(
            rows: List<PlaybackHistoryEntity>,
            remoteTs: Long? = 20_000,
            remoteCompleted: Boolean = false,
            synthetic: Boolean = false,
        ) = p.decidePlaybackTrackerPull(
            rows, remoteTs, remoteCompleted, synthetic,
        )
        val skipDeleted = p.PlaybackTrackerPullAction
            .SKIP_LOCAL_DELETED_OR_DISMISSED
        val skipNewer = p.PlaybackTrackerPullAction
            .SKIP_LOCAL_NEWER_OR_COMPLETED
        assertEquals(p.PlaybackTrackerPullAction.APPLY_REMOTE, decide(emptyList()))
        assertEquals(skipDeleted, decide(listOf(playback()), synthetic = true))
        assertEquals(
            p.PlaybackTrackerPullAction.APPLY_REMOTE,
            decide(emptyList(), synthetic = true),
        )
        // Tombstone within skew guard blocks; clearly older does not.
        assertEquals(
            skipDeleted,
            decide(listOf(playback(isDeleted = true, clientUpdatedAtMs = 16_000, lastWatched = 16_000))),
        )
        assertEquals(
            p.PlaybackTrackerPullAction.APPLY_REMOTE,
            decide(listOf(playback(isDeleted = true, clientUpdatedAtMs = 14_999, lastWatched = 14_999))),
        )
        assertEquals(
            skipDeleted,
            decide(listOf(playback(isDeleted = true)), remoteTs = null),
        )
        // Incomplete remote never un-completes / un-dismisses.
        assertEquals(skipNewer, decide(listOf(playback(isCompleted = true))))
        assertEquals(
            skipDeleted,
            decide(listOf(playback(isDismissed = true, clientUpdatedAtMs = 16_000, lastWatched = 16_000))),
        )
        // Completed remote may override dismissal/completion guards.
        assertEquals(
            p.PlaybackTrackerPullAction.APPLY_REMOTE,
            decide(listOf(playback(isDismissed = true, lastWatched = 1_000)), remoteCompleted = true),
        )
        // Real local progress at/after remote event wins; <=1s does not.
        assertEquals(
            skipNewer,
            decide(listOf(playback(positionMs = 5_000, lastWatched = 20_000))),
        )
        assertEquals(
            p.PlaybackTrackerPullAction.APPLY_REMOTE,
            decide(listOf(playback(positionMs = 1_000, lastWatched = 20_000))),
        )
    }

    @Test
    fun laterEpisodeAndMediaTypeHelpers() {
        val p = SyncReconciliationPolicy
        val rows = listOf(
            playback(season = 2, episode = 1, lastWatched = 20_000),
            playback(season = 3, episode = 9, lastWatched = 20_000, isDeleted = true),
        )
        assertTrue(p.hasNewerOrLaterEpisodeLocally(rows, 1, 9, 20_000))
        assertFalse(p.hasNewerOrLaterEpisodeLocally(rows, 2, 1, 20_000))
        assertFalse(p.hasNewerOrLaterEpisodeLocally(rows, 1, 9, 20_001))
        assertTrue(p.isTvMediaType("TV_SERIES"))
        assertTrue(p.isTvMediaType("anime"))
        assertFalse(p.isTvMediaType("MOVIE"))
        assertFalse(p.isTvMediaType(null))
    }

    @Test
    fun backfillDecisionsAndNoEcho() {
        val p = SyncReconciliationPolicy
        assertTrue(p.needsArtworkBackfill(null, "b"))
        assertTrue(p.needsArtworkBackfill("p", " "))
        assertFalse(p.needsArtworkBackfill("p", "b"))
        // Tombstone never repaired, even with source artwork.
        assertEquals(
            p.BackfillAction.SKIP_TOMBSTONE,
            p.decideWatchlistBackfill(
                watchlist(posterUrl = null, isDeleted = true),
                "np", "nb", 9.0, 2021,
            ),
        )
        assertEquals(
            p.BackfillAction.SKIP_TOMBSTONE,
            p.decidePlaybackBackfill(
                playback(posterUrl = null, isDeleted = true), "np", "nb",
            ),
        )
        // Complete row: nothing to fill.
        assertEquals(
            p.BackfillAction.SKIP_NOTHING_MISSING,
            p.decideWatchlistBackfill(watchlist(), "np", "nb", 9.0, 2021),
        )
        // Missing poster, source has only rating: no fillable gap.
        assertEquals(
            p.BackfillAction.SKIP_NO_SOURCE_VALUE,
            p.decideWatchlistBackfill(
                watchlist(posterUrl = null), null, null, 9.0, null,
            ),
        )
        // Missing rating only, source rating fills it.
        assertEquals(
            p.BackfillAction.BACKFILL,
            p.decideWatchlistBackfill(
                watchlist(rating = null), null, null, 9.0, null,
            ),
        )
        assertEquals(
            p.BackfillAction.BACKFILL,
            p.decidePlaybackBackfill(
                playback(backdropUrl = ""), null, "nb",
            ),
        )
        // No-echo: clean stays clean, dirty stamp undisturbed.
        assertFalse(p.dirtyAfterBackfill(false))
        assertTrue(p.dirtyAfterBackfill(true))
        assertEquals(1_234L, p.stampAfterBackfill(1_234L))
    }
}
