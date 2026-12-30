// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.data.repository

import kotlinx.serialization.Serializable

@Serializable
data class PlaylistItem(
    val mediaId: String,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val isTvSeries: Boolean = false,
    val year: Int? = null,
    val durationMinutes: Int? = null,
    val provider: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val episodeData: String? = null
) {
    val uniqueKey: String
        get() = when {
            episodeData != null -> "${mediaId}_${episodeData}"
            seasonNumber != null && episodeNumber != null -> "${mediaId}_s${seasonNumber}e${episodeNumber}"
            else -> mediaId
        }
}

@Serializable
data class Playlist(
    val id: String,
    val title: String,
    val items: List<PlaylistItem> = emptyList(),
    val createdAt: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */,
    val lastPlayedAt: Long = 0L,
    val isSystem: Boolean = false,
    val isDeleted: Boolean = false,
    val clientUpdatedAtMs: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */
)
