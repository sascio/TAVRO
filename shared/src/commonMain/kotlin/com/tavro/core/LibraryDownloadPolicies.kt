// TAVRO library/download binding policies (sascio). Compile UNVERIFIED
// in staging; CI at the pushed head is the gate.
//
// Pure decision logic extracted verbatim from the shipped :app
// repositories so the KMP Library/Playlist/Download impls bind to one
// tested copy instead of re-deriving it per platform. Nothing here
// reads or writes storage; file existence and clocks stay injected.
package com.tavro.core

import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.repository.Playlist
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState

/**
 * Playback completion + continue-watching eligibility.
 *
 * COMPLETION_RATIO = 0.90 is the shipped threshold in two places today:
 * :app LibraryRepository.updatePlaybackProgressInternal
 * (allowComplete && duration > 0 && position/duration >= 0.90f) and
 * shared SessionResumeGuard.COMPLETION_RATIO (player-side, with extra
 * LANDED/clip-class guards — that guard is not replaced by this).
 * The entity itself has no threshold; isCompleted is caller-set.
 * This object is the binding-side copy; pointing the other two at it
 * is an existing-file edit for the lead, not this batch. Until then a
 * threshold change must move all three.
 */
object PlaybackCompletionPolicy {
    const val COMPLETION_RATIO: Float = 0.90f

    /** Exact LibraryRepository rule, including allowComplete = false
     *  never completing (e.g. trailer/preview progress writes). */
    fun isCompleted(
        positionMs: Long,
        durationMs: Long,
        allowComplete: Boolean = true,
    ): Boolean = allowComplete && durationMs > 0L &&
        positionMs.toFloat() / durationMs.toFloat() >= COMPLETION_RATIO

    /** Row-level half of the observeContinueWatching query
     *  (playback_history): not completed, position > 1000ms, not
     *  dismissed, not deleted. Profile/provider filtering and the
     *  latest-row-per-mediaId dedupe stay in the store query
     *  (PlaybackHistoryStore contract), not here. */
    fun isContinueWatchingEligible(row: PlaybackHistoryEntity): Boolean =
        !row.isDeleted && !row.isCompleted &&
            row.currentPositionMs > 1_000L &&
            !row.isDismissedFromContinueWatching
}

/** user_playlists.json load/visibility rules from :app
 *  PlaylistRepository (awaitLoaded + updatePlaylistsState). */
object PlaylistLoadPolicy {
    /** Merge disk rows into in-memory state at load: empty memory
     *  takes disk as-is; otherwise in-memory rows win by id and only
     *  disk rows missing from memory are appended. This is what stops
     *  a playlist created before disk load finished from being
     *  clobbered by the load. */
    fun mergeLoaded(current: List<Playlist>, parsed: List<Playlist>): List<Playlist> {
        if (current.isEmpty()) return parsed
        val currentIds = current.map { it.id }.toSet()
        return current + parsed.filterNot { it.id in currentIds }
    }

    /** Visible user playlists: tombstones (isDeleted) stay in the raw
     *  list/file for sync but never surface. System playlists
     *  (system_watchlist etc.) are composed by the impl from
     *  watchlist/history/favorites, not stored in the file. */
    fun visible(raw: List<Playlist>): List<Playlist> = raw.filterNot { it.isDeleted }
}

/** download_metadata.json recovery rules from :app
 *  DownloadRepository.loadPersistedMetadata. The engine/service
 *  dispatch that acts on these decisions is platform work, held. */
object DownloadRecoveryPolicy {
    const val WAITING_FOR_NETWORK: String = "Waiting for network"
    const val WAITING_FOR_WIFI: String = "Waiting for Wi-Fi"
    const val FILE_REMOVED_REASON: String = "File removed from storage"

    /** Completed rows whose local file is gone become FAILED with
     *  [FILE_REMOVED_REASON]. Shipped quirk preserved: a COMPLETED row
     *  with a null localFilePath is left COMPLETED (nothing to check),
     *  and non-completed rows are never file-checked here. */
    fun verifyCompletedFiles(
        items: List<DownloadItem>,
        fileExists: (String) -> Boolean,
    ): List<DownloadItem> = items.map { item ->
        val path = item.localFilePath
        if (item.state == DownloadState.COMPLETED && path != null && !fileExists(path)) {
            item.copy(state = DownloadState.FAILED, failureReason = FILE_REMOVED_REASON)
        } else {
            item
        }
    }

    /** Zombie/interrupted rows auto-resumed after process death:
     *  DOWNLOADING or QUEUED, plus PAUSED only when it was waiting on
     *  network/Wi-Fi. A user-paused row (any other/no reason) must
     *  stay paused. Run after [verifyCompletedFiles], as shipped. */
    fun autoResumeCandidates(items: List<DownloadItem>): List<DownloadItem> =
        items.filter { item ->
            item.state == DownloadState.DOWNLOADING ||
                item.state == DownloadState.QUEUED ||
                (item.state == DownloadState.PAUSED &&
                    (item.failureReason == WAITING_FOR_NETWORK ||
                        item.failureReason == WAITING_FOR_WIFI))
        }
}
