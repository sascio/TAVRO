// Room KMP build slice (Expert AQ, sascio). Compile UNVERIFIED in staging;
// exact-head CI is the gate. Room annotations restored verbatim from the
// shipped :app entity (table name, primary keys, indices) so the exported
// v8 schema shape is byte-identical at the SQL level (TavroRoomSchemaPin).
// Table-name literals, not TavroStorageIdentity consts: annotation values
// stay exactly as :app declares them; the identity constants mirror them.
// Fields/defaults otherwise exact from the shared model (0L clock defaults,
// caller sets). Nothing opens or wires a database here; :app AppDatabase
// remains sole owner of tavro_database until the rewire slice.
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
