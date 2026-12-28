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
    // Nullable fields carry defaults so older JSON snapshots that predate
    // them still decode instead of failing the whole backup section.
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val mediaType: String, // MOVIE, TV_SERIES, ANIME
    val rating: Double? = null,
    val year: Int? = null,
    val status: String = "TO_BE_WATCHED", // TO_BE_WATCHED, WATCHING, COMPLETED
    val addedTimestamp: Long = System.currentTimeMillis(),
    val isDirty: Boolean = true,
    val isDeleted: Boolean = false,
    val clientUpdatedAtMs: Long = System.currentTimeMillis()
)
