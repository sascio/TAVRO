package com.tavro.core.model

import kotlinx.serialization.Serializable

/**
 * Extracted verbatim from MediaModels.kt (dedup S0-4 prerequisite):
 * HeroTrailerSelector depends on this type, so it graduates to commonMain
 * ahead of the rest of MediaModels (S0-3). Package, fields and
 * serialization are unchanged, so Android callers and cached snapshots do
 * not change. The only difference is the dropped Compose `@Immutable`:
 * every field is a stable `String`/`String?`, so Compose still infers
 * this data class as stable without the annotation.
 */
@Serializable
data class MediaTrailer(
    val id: String,
    val url: String,
    val title: String,
    val type: String? = null,
    val thumbnailUrl: String? = null,
    val youtubeKey: String? = null
)
