// Model staging (LOCAL, sascio, 2026-12-31). Compile UNVERIFIED; CI at pushed head is gate.
// Verbatim v1v2-unify/agentB-models DownloadItem (fields/defaults exact; createdAt 0L caller-set,
// Immutable/Room dropped). Only delta: @Serializable on DownloadState (used by @Serializable
// DownloadItem; entries unchanged). StreamContainer dep lands in-batch (CatalogStreamModels).
package com.tavro.download

import kotlinx.serialization.Serializable

@Serializable
enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

@Serializable
data class DownloadItem(
    val id: String,
    val mediaId: String,
    val episodeId: String? = null,
    val title: String,
    val subtitle: String? = null, // e.g. "Season 1 • Episode 1"
    val backdropUrl: String? = null,
    val posterUrl: String? = null,
    val isTvSeries: Boolean = false,
    val qualityLabel: String = "1080p",
    val state: DownloadState = DownloadState.QUEUED,
    val progressPercentage: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val streamUrl: String = "",
    val failureReason: String? = null,
    val createdAt: Long = 0L, // caller/clock sets
    val localFilePath: String? = null,
    val speed: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val provider: String? = null,
    val mediaType: String? = null,
    val scraperId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val isM3u8: Boolean = false,
    val container: com.tavro.core.model.StreamContainer = if (isM3u8) com.tavro.core.model.StreamContainer.HLS else com.tavro.core.model.StreamContainer.AUTO,
    val trackers: List<String> = emptyList()
)

data class StorageStats(
    val appUsedBytes: Long,
    val freeBytes: Long,
    val totalBytes: Long
)

sealed class StoragePreflightResult {
    object Sufficient : StoragePreflightResult()
    data class InsufficientSpace(val requiredBytes: Long, val availableBytes: Long) : StoragePreflightResult()
    data class UnsupportedStream(val reason: String = "Unsupported stream format") : StoragePreflightResult()

    val isSuccessful: Boolean get() = this is Sufficient
}
