// Core models (sascio, 2026-12-31). Compile UNVERIFIED; CI at pushed head is gate.
// Placeholder migration: V1 *Ref types are DELETED, not aliased or bound — aliasing
// MediaRef->MediaItem etc. would silently accept wrong constructors.
package com.tavro.core.model

import com.tavro.download.DownloadState

/**
 * Key-only replacement for the one legitimate MediaRef(id, type:String) use:
 * identity lookups (saved/progress/logo/localPath). Rendering uses
 * [MediaItem]/[MediaDetail]; rows use WatchlistEntity/PlaybackHistoryEntity.
 * type is the real [MediaType] enum, not a free String.
 */
data class MediaKey(val id: String, val type: MediaType)

/** V1 DownloadStatus.DONE -> real persisted [DownloadState.COMPLETED]. */
fun downloadStateFromLegacyName(name: String): DownloadState? = when (name) {
    "DONE" -> DownloadState.COMPLETED
    else -> DownloadState.entries.firstOrNull { it.name == name }
}

// Mapping (full table in ../../../../REPORT.md):
// MediaRef        -> MediaItem/MediaDetail/EpisodeItem (+ MediaKey key-only)
// PlaylistRef     -> com.tavro.data.repository.Playlist/PlaylistItem
// ProfileRef      -> UserProfile/ProfileType (V2, agent A/C canonical; NOT
//                    re-staged here to avoid a second declaration)
// PluginRef       -> PluginManifest (isEnabled, version/versionName, author,
//                    description, supportedTypes, sha256, isBuiltIn/isAdult)
// AddonRef        -> com.tavro.core.addons.ManagedAddon/AddonManifest/AddonsUiState
// DownloadRef     -> com.tavro.download.DownloadItem (+StorageStats/
//                    StoragePreflightResult); status -> DownloadState
// DownloadRequest -> enqueueFromStream(detail: MediaDetail,
//                    episode: EpisodeItem?, stream: StreamItem) shape;
//                    DownloadOption carries title/quality/size/url/headers
// GiftRef         -> com.tavro.core.gifts.GiftGrantRecord/GiftEntitlement/
//                    CosmeticSlot/GiftStatus/GiftCategory/EntitlementSnapshot
// UpdateRef       -> com.tavro.data.update.ReleaseInfo/UpdateCheckState/
//                    ApkDownloadState (apkFile: String path in common)
// SyncAccount     -> SupabaseSession/SyncStatus/TraktDeviceCodeResponse
// tvCompanionAvailable: Boolean -> com.tavro.data.tv.TvDevice/
//                    TvConnectionState/TvRemoteMode/TvHandoffPayload/
//                    TvRemoteCommand/TvPairUriData/TvCompanionProtocol
// NOTE: DownloadState has NO IDLE/STARTING — those are UI-local
// StreamDownloadState{IDLE,STARTING,ADDED} (ui/details/downloads), not persisted.
