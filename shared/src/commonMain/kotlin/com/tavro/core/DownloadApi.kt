// TAVRO canonical API — LOCAL STAGING (sascio, 2026-12-30), compile UNVERIFIED.
// Agent A v1v2-unify: V2 is canonical, V1 deleted (no aliases). See ../../../../REPORT.md
// HOLD: DownloadRef/DownloadRequest placeholders — agentB models replace;
// if B stages DownloadState in core.model, coordinator picks ONE of
// DownloadStatus/DownloadState, never both. Impl draft_* HOLD.
package com.tavro.core

import kotlinx.coroutines.flow.StateFlow

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED } // DONE->COMPLETED canonical (real core); DownloadImpl 2 sites + draft persisted value must rename

data class DownloadRef( // placeholder for core download model
    val id: String,
    val media: MediaRef,
    val status: DownloadStatus,
    val progressFraction: Float = 0f,
    val localPath: String? = null,
)

data class DownloadRequest(
    val media: MediaRef,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val qualityLabel: String? = null,
)

/** Replaces DownloadRepository/DownloadEngine getInstance — 9 calls / 6 files
 *  + settings storage page. iOS actual gated on download-policy decision. */
interface DownloadApi {
    suspend fun load() // canonical addition: DownloadImpl.load() exists, was impl-only
    val downloads: StateFlow<List<DownloadRef>>
    val storageUsedBytes: StateFlow<Long>
    suspend fun enqueue(request: DownloadRequest): String // download id
    suspend fun pause(id: String)
    suspend fun resume(id: String)
    suspend fun cancel(id: String)
    suspend fun delete(id: String)
    suspend fun localPathFor(media: MediaRef): String?
    suspend fun clearCache(): Long // bytes freed (AppCacheManager)
}
