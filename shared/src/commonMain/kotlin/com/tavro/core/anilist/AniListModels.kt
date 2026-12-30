// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.core.anilist

import kotlinx.serialization.Serializable

@Serializable
data class AniListRecommendationEntry(
    val anilistId: Int,
    val title: String,
    val year: Int? = null,
    val format: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
)
