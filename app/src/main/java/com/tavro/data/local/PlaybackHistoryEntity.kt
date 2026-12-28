package com.tavro.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "playback_history",
    indices = [
        Index(value = ["profileId", "mediaId", "provider"]),
        Index(value = ["profileId", "lastWatchedTimestamp"])
    ]
)
data class PlaybackHistoryEntity(
    @PrimaryKey val id: String, // "${profileId}::${cleanProvider}::${mediaId}" or with season/episode
    val mediaId: String,
    val title: String,
    // Nullable fields carry defaults so older JSON snapshots that predate
    // them still decode instead of failing the whole backup section.
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val currentPositionMs: Long,
    val durationMs: Long,
    val lastWatchedTimestamp: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false,
    val provider: String? = null,
    val mediaType: String? = null,
    val episodeData: String? = null,
    val isDismissedFromContinueWatching: Boolean = false,
    val profileId: String = "default_user",
    val isDirty: Boolean = true,
    val isDeleted: Boolean = false,
    val clientUpdatedAtMs: Long = System.currentTimeMillis()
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
