// TAVRO download list mutations (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate.
//
// Round-5 binding slice above Expert M's codecs/policies, still below
// the placeholder DownloadApi (DownloadRef/DownloadStatus are deleted,
// not bound — PlaceholderMigration.kt; real shapes are DownloadItem/
// DownloadState), so DI S6a / entry install stay held. Secret
// migration stays disabled: headers move only inside DownloadItem /
// download_auth_context exactly as shipped, never logged, never into
// SecretStore. No draft_* identity is introduced.
//
// Pure list transforms extracted verbatim from shipped :app
// DownloadRepository's _downloads.update { } bodies. Engine/service
// dispatch, persistMetadata() and file checks stay in the impl —
// file validity is injected ([downloadedItem]'s fileValid), same
// convention as DownloadRecoveryPolicy.verifyCompletedFiles.
package com.tavro.core

import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState

object DownloadListMutations {

    /** updateDownloadUrl: stream refresh / restored auth headers.
     *  State and progress untouched. */
    fun updateUrl(
        list: List<DownloadItem>,
        id: String,
        newUrl: String,
        newHeaders: Map<String, String>,
    ): List<DownloadItem> = list.map {
        if (it.id == id) it.copy(streamUrl = newUrl, headers = newHeaders) else it
    }

    /** User pause (pauseDownload/pauseAllDownloads): PAUSED with the
     *  reason cleared — a null reason is what keeps the row out of
     *  DownloadRecoveryPolicy.autoResumeCandidates. COMPLETED rows
     *  never pause. */
    fun pauseUser(list: List<DownloadItem>, id: String): List<DownloadItem> = list.map {
        if (it.id == id && it.state != DownloadState.COMPLETED) {
            it.copy(state = DownloadState.PAUSED, failureReason = null, speed = null)
        } else it
    }

    /** Network pause (pauseActiveDownloadsForNetwork / wifi-only
     *  resume gate / pauseAllDownloadsForTimeout): only active
     *  DOWNLOADING/QUEUED rows pause, with [reason] stamped —
     *  "Waiting for network"/"Waiting for Wi-Fi" (DownloadRecovery-
     *  Policy constants) is what makes them auto-resume later.
     *  The timeout variant passes WAITING_FOR_NETWORK for the same
     *  active set. With [id] set this is the wifi-only resume gate
     *  instead: that single row pauses unless COMPLETED (even from
     *  PAUSED/FAILED), exactly as shipped. */
    fun pauseForNetwork(
        list: List<DownloadItem>,
        reason: String,
        id: String? = null,
    ): List<DownloadItem> = list.map {
        val applies = if (id == null) {
            it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED
        } else {
            it.id == id && it.state != DownloadState.COMPLETED
        }
        if (applies) {
            it.copy(state = DownloadState.PAUSED, failureReason = reason, speed = null)
        } else it
    }

    /** resumeDownload's state write: DOWNLOADING, reason cleared.
     *  Guards (already downloading, completed-with-file, wifi gate)
     *  stay in the impl before it applies this. */
    fun markDownloading(list: List<DownloadItem>, id: String): List<DownloadItem> = list.map {
        if (it.id == id) it.copy(state = DownloadState.DOWNLOADING, failureReason = null) else it
    }

    /** handleDownloadCompleted: 100%, byte counts pinned to the final
     *  total, local path set, reason/speed cleared. */
    fun markCompleted(
        list: List<DownloadItem>,
        id: String,
        finalFilePath: String,
        totalBytes: Long,
    ): List<DownloadItem> = list.map {
        if (it.id == id) {
            it.copy(
                state = DownloadState.COMPLETED,
                progressPercentage = 100f,
                bytesDownloaded = totalBytes,
                totalBytes = totalBytes,
                localFilePath = finalFilePath,
                failureReason = null,
                speed = null,
            )
        } else it
    }

    /** handleDownloadError classification: network-wait and transient
     *  connection errors pause (auto-resumable) instead of failing;
     *  a network-wait keeps its original message as the reason, other
     *  recoverable errors are normalised to "Waiting for network".
     *  Returns the new list plus whether the error was recoverable
     *  (impl cancels the job only when it was not). */
    fun markError(
        list: List<DownloadItem>,
        id: String,
        errorMessage: String,
    ): Pair<List<DownloadItem>, Boolean> {
        val isNetworkWait = errorMessage.contains(DownloadRecoveryPolicy.WAITING_FOR_NETWORK, ignoreCase = true) ||
            errorMessage.contains(DownloadRecoveryPolicy.WAITING_FOR_WIFI, ignoreCase = true)
        val isRecoverable = isNetworkWait ||
            errorMessage.contains("connection lost", ignoreCase = true) ||
            errorMessage.contains("connection interrupted", ignoreCase = true) ||
            errorMessage.contains("timeout", ignoreCase = true) ||
            errorMessage.contains("end of stream", ignoreCase = true) ||
            errorMessage.contains("abort", ignoreCase = true)
        val next = list.map {
            if (it.id == id) {
                if (isRecoverable) {
                    it.copy(
                        state = DownloadState.PAUSED,
                        failureReason = if (isNetworkWait) errorMessage else DownloadRecoveryPolicy.WAITING_FOR_NETWORK,
                        speed = null,
                    )
                } else {
                    it.copy(state = DownloadState.FAILED, failureReason = errorMessage, speed = null)
                }
            } else it
        }
        return next to isRecoverable
    }

    /** removeDownload's list write (file/engine cleanup stays impl). */
    fun remove(list: List<DownloadItem>, id: String): List<DownloadItem> =
        list.filterNot { it.id == id }

    fun anyActive(list: List<DownloadItem>): Boolean =
        list.any { it.state == DownloadState.DOWNLOADING }

    /** matchesItem, verbatim: media match is exact mediaId or id
     *  prefix (case-insensitive); a null episodeId matches only
     *  non-TV rows; otherwise episodeId / id equality, substring
     *  containment either way, then season/episode tokens parsed
     *  from "mediaId:1:2" colon form or s1e2-style form. Loose on
     *  purpose — persisted ids came from several producers. */
    fun matchesItem(item: DownloadItem, mediaId: String, episodeId: String? = null): Boolean {
        val matchesMedia = item.mediaId.equals(mediaId, ignoreCase = true) ||
            item.id.startsWith(mediaId, ignoreCase = true)
        if (!matchesMedia) return false

        if (episodeId == null) {
            return !item.isTvSeries
        }

        if (item.episodeId.equals(episodeId, ignoreCase = true) || item.id.equals(episodeId, ignoreCase = true)) {
            return true
        }

        if (item.id.contains(episodeId, ignoreCase = true) || episodeId.contains(item.id, ignoreCase = true)) {
            return true
        }

        val colonTokens = episodeId.split(':')
        if (colonTokens.size >= 2) {
            val epNum = colonTokens.last().toIntOrNull()
            val seasonNum = colonTokens[colonTokens.size - 2].toIntOrNull()
            if (seasonNum != null && epNum != null) {
                if (item.seasonNumber == seasonNum && item.episodeNumber == epNum) {
                    return true
                }
                val tag = "_s${seasonNum}e${epNum}"
                if (item.id.contains(tag, ignoreCase = true)) {
                    return true
                }
            }
        }

        val seRegex = Regex("""(?:s|season)?\s*(\d+)\s*(?:e|ep|x|\.)\s*(\d+)""", RegexOption.IGNORE_CASE)
        val match = seRegex.find(episodeId)
        if (match != null) {
            val seasonNum = match.groupValues[1].toIntOrNull()
            val epNum = match.groupValues[2].toIntOrNull()
            if (seasonNum != null && epNum != null) {
                if (item.seasonNumber == seasonNum && item.episodeNumber == epNum) {
                    return true
                }
                val tag = "_s${seasonNum}e${epNum}"
                if (item.id.contains(tag, ignoreCase = true)) {
                    return true
                }
            }
        }

        return false
    }

    /** getDownloadedItem/isMediaDownloaded: first COMPLETED match
     *  whose local file is still valid. [fileValid] is the impl's
     *  isDownloadFileValid (exists + non-empty, or index.m3u8 inside
     *  a directory) — injected so common code opens no file. */
    fun downloadedItem(
        list: List<DownloadItem>,
        mediaId: String,
        episodeId: String? = null,
        fileValid: (DownloadItem) -> Boolean,
    ): DownloadItem? = list.firstOrNull { item ->
        matchesItem(item, mediaId, episodeId) &&
            item.state == DownloadState.COMPLETED &&
            fileValid(item)
    }
}
