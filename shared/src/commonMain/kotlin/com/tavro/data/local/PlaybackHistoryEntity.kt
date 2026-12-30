// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.data.local

import kotlinx.serialization.Serializable

@Serializable
data class PlaybackHistoryEntity(
    val id: String, // "${profileId}::${cleanProvider}::${mediaId}" or with season/episode
    val mediaId: String,
    val title: String,
    val episodeTitle: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val currentPositionMs: Long,
    val durationMs: Long,
    val lastWatchedTimestamp: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */,
    val isCompleted: Boolean = false,
    val provider: String? = null,
    val mediaType: String? = null,
    val episodeData: String? = null,
    val isDismissedFromContinueWatching: Boolean = false,
    val profileId: String = "default_user",
    val isDirty: Boolean = true,
    val isDeleted: Boolean = false,
    val clientUpdatedAtMs: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */
) {
    companion object {
        fun buildId(
            provider: String?,
            mediaId: String,
            seasonNumber: Int? = null,
            episodeNumber: Int? = null,
            profileId: String = "default_user"
        ): String {
            val cleanProv = (provider?.trim()?.ifBlank { null } ?: "default").lowercase()
            return if (seasonNumber != null && episodeNumber != null) {
                "${profileId}::${cleanProv}::${mediaId}_s${seasonNumber}_e${episodeNumber}"
            } else {
                "${profileId}::${cleanProv}::${mediaId}"
            }
        }
    }
}
