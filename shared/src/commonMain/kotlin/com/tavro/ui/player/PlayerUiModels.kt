// Expert K round3 (sascio): PlayerScreen/ViewModel slice K1 extraction.
// Verbatim declarations from :app PlayerViewModel.kt:102-184 and :274-286
// (SleepTimerOption, ServerHealthCategory, ServerSourceOption,
// VideoQualityOption, SubtitleOption, AudioTrackOption,
// PlaybackProgressState, MediaFormatInfo). Fields/defaults unchanged.
// Only deltas: StreamSource imported from landed
// com.tavro.core.model.CatalogStreamModels; @Immutable dropped on
// PlaybackProgressState (landed-models precedent, e.g. CatalogStreamModels).
// HELD, do not add here: AspectRatioMode (landed PlayerCommon.kt),
// DialogueBoostLevel (landed com.tavro.player.PlayerModels, gainDb),
// PlayerUiState (blocked: PlayerSidePanelType + core.network.QualityConflict
// absent in shared; VideoDecoderMode/AudioDecoderMode in Expert H staging).
// PR #77 combine: exclude these declarations from the PlayerViewModel copy;
// never overwrite this file whole. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.core.model.StreamSource

enum class SleepTimerOption(val minutes: Int, val label: String) {
    OFF(0, "Off"),
    MIN_15(15, "15 Minutes"),
    MIN_30(30, "30 Minutes"),
    MIN_45(45, "45 Minutes"),
    MIN_60(60, "60 Minutes"),
    END_OF_EPISODE(-1, "End of Episode")
}

enum class ServerHealthCategory(val label: String, val colorHex: Long) {
    EXCELLENT("Excellent", 0xFF4CAF50), // Green (smooth, instant buffer <= 150ms)
    AVERAGE("Average", 0xFFFFC107),     // Amber (smooth streaming 151-350ms)
    POOR("Poor", 0xFFFF9800),           // Orange (potential buffering 351-700ms)
    UNWATCHABLE("Unwatchable", 0xFFF44336) // Red (stalled or unplayable > 700ms)
}

data class ServerSourceOption(
    val id: String,
    val serverName: String,
    val resolutionLabel: String = "Auto",
    val label: String = if (serverName.isNotBlank() && resolutionLabel.isNotBlank()) "$serverName ($resolutionLabel)" else serverName,
    val streamSource: StreamSource,
    val latencyMs: Long? = null,
    val healthCategory: ServerHealthCategory? = null,
    val audioBadge: String? = null,
    val size: String? = null,
    val seeders: Int? = null,
    val isCached: Boolean = false,
    val isTorrent: Boolean = false,
    val hdrType: String? = null,
    val codec: String? = null,
    val addonNames: List<String> = emptyList(),
    val primaryServer: String? = null,
    val subServer: String? = null,
    val streamTypeBadge: String? = null,
    val audioFormat: String? = null,
    val sourceType: String? = null,
    val technicalTags: List<String> = emptyList(),
    val languageBadge: String? = null,
    val description: String? = null
)

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int? = null,
    val bitrate: Int? = null,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isAuto: Boolean = false,
    val latencyMs: Long? = null,
    val healthCategory: ServerHealthCategory? = null,
    val linkedServerId: String? = null,
    val isServerSwitch: Boolean = false
)

data class SubtitleOption(
    val id: String,
    val label: String,
    val language: String? = null,
    val url: String? = null,
    val headers: Map<String, String> = emptyMap()
)

data class AudioTrackOption(
    val id: String = "",
    val label: String = "",
    val language: String? = null,
    val isoCode: String = language ?: "en",
    val displayName: String = label.ifBlank { language ?: "Default" },
    val isSelected: Boolean = false,
    val trackIndex: Int = -1,
    val groupIndex: Int = -1,
    val isAuto: Boolean = false
)

data class PlaybackProgressState(
    val currentPositionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L
)

data class MediaFormatInfo(
    val resolutionBadge: String? = null, // "4K", "1080p", "720p"
    val dynamicRangeBadge: String? = null, // "DOLBY VISION", "HDR10+", "HDR10", "HDR"
    val audioBadge: String? = null, // "DOLBY ATMOS", "DOLBY AUDIO 5.1", "DOLBY AUDIO", "7.1 SURROUND", "5.1 SURROUND"
    val hasDolbyVision: Boolean = false,
    val hasDolbyAudio: Boolean = false,
    val hasAtmos: Boolean = false,
    val hasHdr: Boolean = false
) {
    val hasAnyBadge: Boolean
        get() = !resolutionBadge.isNullOrBlank() || !dynamicRangeBadge.isNullOrBlank() || !audioBadge.isNullOrBlank()
}
