// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.data.local

import kotlinx.serialization.Serializable

@Serializable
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
