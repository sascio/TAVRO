// TAVRO storage settings slice (sascio, round24 CT): pure caller-resolved
// seam models for StorageSettingsPage. Mirrors the app shapes at head
// 24f593e (CacheCategory/CacheBreakdown, DownloadStorageVolume,
// BackupSummary/BackupUiState) minus every platform/identity/secret bind:
// volumes carry a path string (no File), backup carries counts + a
// caller-formatted date label only (no inspection payload, profile, PIN or
// token ever crosses this seam; the caller owns export/inspect/restore).
// Compile UNVERIFIED (lead push + CI gate).
package com.tavro.ui.settings.models

import kotlin.math.floor

/** Cache buckets shown in the breakdown section (app CacheCategory mirror). */
enum class StorageCacheCategory {
    IMAGES,
    VIDEO_BUFFERS,
    P2P_TORRENT,
    METADATA_AND_TEMP,
}

/** Per-category cache bytes (app CacheBreakdown mirror). */
data class StorageCacheBreakdown(
    val imagesBytes: Long = 0L,
    val videoBuffersBytes: Long = 0L,
    val p2pBytes: Long = 0L,
    val metadataAndTempBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = imagesBytes + videoBuffersBytes + p2pBytes + metadataAndTempBytes

    fun bytesFor(category: StorageCacheCategory): Long = when (category) {
        StorageCacheCategory.IMAGES -> imagesBytes
        StorageCacheCategory.VIDEO_BUFFERS -> videoBuffersBytes
        StorageCacheCategory.P2P_TORRENT -> p2pBytes
        StorageCacheCategory.METADATA_AND_TEMP -> metadataAndTempBytes
    }
}

/**
 * One selectable download volume. [path] is the caller-resolved directory
 * path string; selecting the default volume clears the custom dir (page
 * semantics), so [isDefault] must be set on exactly the default entry.
 */
data class StorageDownloadVolume(
    val label: String,
    val path: String,
    val availableBytes: Long,
    val isRemovable: Boolean = false,
    val isDefault: Boolean = false,
)

/**
 * Counts-only backup snapshot summary for the restore preview card.
 * [exportedAtLabel] is caller-formatted (no platform date format here);
 * null/blank renders as "Unknown date". [deviceModel] is display text the
 * caller may omit. No profile/secret content is representable here.
 */
data class StorageBackupSummary(
    val exportedAtLabel: String? = null,
    val preferencesCount: Int = 0,
    val profilesCount: Int = 0,
    val repositoriesCount: Int = 0,
    val addonsCount: Int = 0,
    val playlistsCount: Int = 0,
    val savedContentCount: Int = 0,
    val historyCount: Int = 0,
    val deviceModel: String? = null,
    val appVersion: String? = null,
)

/**
 * Backup flow state (app BackupUiState mirror). ReadyToRestore carries only
 * the counts summary: the caller keeps the inspected payload and applies it
 * when the page fires its confirm-restore callback.
 */
sealed class StorageBackupUiState {
    object Idle : StorageBackupUiState()
    object Exporting : StorageBackupUiState()
    data class ExportSuccess(val message: String) : StorageBackupUiState()
    data class ExportError(val message: String) : StorageBackupUiState()
    object Inspecting : StorageBackupUiState()
    data class ReadyToRestore(val summary: StorageBackupSummary?) : StorageBackupUiState()
    object Restoring : StorageBackupUiState()
    data class RestoreSuccess(val summary: StorageBackupSummary?) : StorageBackupUiState()
    data class RestoreError(val message: String) : StorageBackupUiState()
}

/** Breakdown rows in page order: category, label, description. */
val storageCacheCategoryEntries: List<Triple<StorageCacheCategory, String, String>> = listOf(
    Triple(StorageCacheCategory.IMAGES, "Images & artwork", "Cached posters, backdrops & logos"),
    Triple(StorageCacheCategory.VIDEO_BUFFERS, "Video & stream buffers", "Temporary playback & seek segments"),
    Triple(StorageCacheCategory.P2P_TORRENT, "P2P torrent cache", "Cached BitTorrent piece data"),
    Triple(
        StorageCacheCategory.METADATA_AND_TEMP,
        "Metadata, updates & temp",
        "TMDB API cache & old APK installers",
    ),
)

/** Max-cache-limit clamp mirrored from the app view model (250..2048 MB). */
fun clampStorageMaxCacheLimitMb(limitMb: Int): Int = limitMb.coerceIn(250, 2048)

/** Cache-retention clamp mirrored from the app view model (1..90 days). */
fun clampStorageCacheRetentionDays(days: Int): Int = days.coerceIn(1, 90)

/**
 * Fixed-decimal formatting without java.util.Locale/String.format, matching
 * the original "%.1f"/"%.2f" (Locale.US) output for non-negative values:
 * half-up rounding, '.' separator, zero-padded fraction.
 */
fun formatStorageDecimal(value: Float, decimals: Int): String {
    val safe = if (value.isNaN() || value < 0f) 0f else value
    var scale = 1L
    repeat(decimals) { scale *= 10L }
    val scaled = floor(safe.toDouble() * scale.toDouble() + 0.5).toLong()
    val whole = scaled / scale
    if (decimals == 0) return whole.toString()
    val fraction = (scaled % scale).toString().padStart(decimals, '0')
    return "$whole.$fraction"
}

/**
 * Splits bytes into numeral + unit for the roll-down animation, verbatim
 * thresholds/precision of the original page helper.
 */
fun formatStorageBytesSplit(bytes: Long): Pair<String, String> {
    return when {
        bytes <= 0L -> "0.00" to "MB"
        bytes < 1024L -> bytes.toString() to "B"
        bytes < 1024L * 1024L -> formatStorageDecimal(bytes / 1024f, 1) to "KB"
        bytes < 1024L * 1024L * 1024L ->
            formatStorageDecimal(bytes / (1024f * 1024f), 2) to "MB"
        else -> formatStorageDecimal(bytes / (1024f * 1024f * 1024f), 2) to "GB"
    }
}

/** Single-string byte size (volume free-space label). */
fun formatStorageBytes(bytes: Long): String {
    val (numeral, unit) = formatStorageBytesSplit(bytes)
    return "$numeral $unit"
}
