// Model staging (LOCAL, sascio, 2026-12-31). Compile UNVERIFIED; CI at pushed head is gate.
// MediaModels remainder extraction: CatalogRow/AudioTrackDescriptor/Stream* held at 97a97a0
// (MediaDetailModels) for their own slice; landed MediaModels.kt/MediaDetailModels.kt must
// not be overwritten whole, so remainder goes in this new file (models13 pattern).
// Fields/defaults exact from v1v2-unify/agentB-models staging (Android :core originals,
// Immutable annotation dropped). Only delta: @Serializable added to StreamContainer
// (used by @Serializable StreamSource/DownloadOption; enum entries unchanged).
package com.tavro.core.model

import kotlinx.serialization.Serializable

@Serializable
data class CatalogRow(
    val title: String,
    val items: List<MediaItem>,
    val subtitle: String? = null,
    val eyebrow: String? = null
)

@Serializable
data class AudioTrackDescriptor(
    val languageName: String, // e.g. "English", "Japanese", "Hindi"
    val isoCode: String,      // e.g. "en", "ja", "hi"
    val channels: Int = 2,    // 2 = Stereo, 6 = 5.1
    val codec: String? = null // "aac", "ac3", etc.
)

@Serializable
enum class StreamContainer {
    AUTO,
    HLS,
    DASH,
    MP4,
    MKV,
    WEBM,
    TS,
    P2P
}

@Serializable
data class DrmConfig(
    val scheme: String = "clearkey",
    val licenseUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val clearKeys: Map<String, String> = emptyMap()
)

@Serializable
data class StreamSource(
    val url: String,
    val serverName: String = "Default",
    val resolutionLabel: String = "Auto",
    val quality: String = resolutionLabel, // Kept for 100% backward compatibility
    val isM3u8: Boolean = false,
    val audioTracks: List<AudioTrackDescriptor> = emptyList(),
    val releaseType: AudioReleaseType = AudioReleaseType.ORIGINAL,
    val headers: Map<String, String> = emptyMap(), // Referer, Origin, User-Agent
    val responseHeaders: Map<String, String> = emptyMap(),
    val infoHash: String? = null,
    val seeders: Int? = null,
    val fileIdx: Int? = null,
    val addonId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val subtitles: List<SubtitleTrack> = emptyList(),
    val matchScore: Double = 0.0,
    val size: String? = null,
    val isCached: Boolean = false,
    val hdrType: String? = null,
    val codec: String? = null,
    val addonName: String? = null,
    val container: StreamContainer = if (isM3u8) StreamContainer.HLS else StreamContainer.AUTO,
    val drm: DrmConfig? = null,
    val trackers: List<String> = emptyList(),
    val manifestContent: String? = null,
    val isLive: Boolean = false,
    val description: String? = null,
    val primaryServer: String? = null,
    val subServer: String? = null,
    val streamType: String? = null,
    val isAdaptive: Boolean? = null,
    val audioFormat: String? = null,
    val sourceType: String? = null,
    val tags: List<String> = emptyList(),
    val language: String? = null,
    val isOfficialProvider: Boolean = false
) {
    val server: String get() = serverName
    val isM3M8: Boolean get() = isM3u8

    // Secondary constructor to ensure positional arguments StreamSource(url, quality, isM3u8, headers) compile identically
    constructor(
        url: String,
        quality: String,
        isM3u8: Boolean,
        headers: Map<String, String> = emptyMap()
    ) : this(
        url = url,
        serverName = "Default",
        resolutionLabel = quality,
        quality = quality,
        isM3u8 = isM3u8,
        audioTracks = emptyList(),
        releaseType = AudioReleaseType.ORIGINAL,
        headers = headers,
        responseHeaders = emptyMap(),
        infoHash = null,
        seeders = null,
        fileIdx = null,
        addonId = null,
        season = null,
        episode = null,
        subtitles = emptyList(),
        matchScore = 0.0,
        size = null,
        isCached = false,
        hdrType = null,
        codec = null,
        addonName = null,
        container = if (isM3u8) StreamContainer.HLS else StreamContainer.AUTO,
        drm = null,
        trackers = emptyList(),
        manifestContent = null
    )

    constructor(
        server: String,
        url: String,
        quality: String = "Auto",
        isM3M8: Boolean = false,
        headers: Map<String, String> = emptyMap(),
        subtitles: List<SubtitleTrack> = emptyList(),
        infoHash: String? = null,
        seeders: Int? = null,
        fileIdx: Int? = null,
        addonId: String? = null,
        season: Int? = null,
        episode: Int? = null,
        audioTracks: List<AudioTrackDescriptor> = emptyList(),
        releaseType: AudioReleaseType = AudioReleaseType.ORIGINAL,
        responseHeaders: Map<String, String> = emptyMap(),
        resolutionLabel: String = quality,
        matchScore: Double = 0.0,
        size: String? = null,
        isCached: Boolean = false,
        hdrType: String? = null,
        codec: String? = null,
        addonName: String? = null
    ) : this(
        url = url,
        serverName = server,
        resolutionLabel = resolutionLabel,
        quality = quality,
        isM3u8 = isM3M8,
        audioTracks = audioTracks,
        releaseType = releaseType,
        headers = headers,
        responseHeaders = responseHeaders,
        infoHash = infoHash,
        seeders = seeders,
        fileIdx = fileIdx,
        addonId = addonId,
        season = season,
        episode = episode,
        subtitles = subtitles,
        matchScore = matchScore,
        size = size,
        isCached = isCached,
        hdrType = hdrType,
        codec = codec,
        addonName = addonName,
        container = if (isM3M8) StreamContainer.HLS else StreamContainer.AUTO,
        drm = null,
        trackers = emptyList(),
        manifestContent = null
    )
}

@Serializable
data class SubtitleTrack(
    val url: String,
    val language: String,
    val headers: Map<String, String> = emptyMap(),
    val name: String = language,
    val mimeType: String? = null
) {
    val lang: String get() = language
}

data class StreamResult(
    val streams: List<StreamSource>,
    val subtitles: List<SubtitleTrack> = emptyList()
)

@Serializable
data class DownloadOption(
    val title: String,
    val quality: String,
    val size: String,
    val url: String,
    val source: String,
    val provider: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val isM3u8: Boolean = false,
    val container: StreamContainer = if (isM3u8) StreamContainer.HLS else StreamContainer.AUTO,
    val trackers: List<String> = emptyList()
)

@Serializable
data class CanonicalStream(
    val mediaId: String = "",
    val title: String = "",
    val uri: String,
    val headers: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val quality: String = "Auto",
    val isM3u8: Boolean = false,
    val repoId: String? = null,
    val pluginId: String? = null
)
