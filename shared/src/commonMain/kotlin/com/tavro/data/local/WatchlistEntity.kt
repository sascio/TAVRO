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
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "watchlist",
    primaryKeys = ["mediaId", "profileId"],
    indices = [
        Index(value = ["profileId", "addedTimestamp"])
    ]
)
data class WatchlistEntity(
    val mediaId: String,
    val profileId: String = "default_user",
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val mediaType: String, // MOVIE, TV_SERIES, ANIME
    val rating: Double?,
    val year: Int?,
    val status: String = "TO_BE_WATCHED", // TO_BE_WATCHED, WATCHING, COMPLETED
    val addedTimestamp: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */,
    val isDirty: Boolean = true,
    val isDeleted: Boolean = false,
    val clientUpdatedAtMs: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */
)
