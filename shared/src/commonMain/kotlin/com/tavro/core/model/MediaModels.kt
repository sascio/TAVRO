package com.tavro.core.model

import kotlinx.serialization.Serializable

/**
 * Shared (KMP) subset of the Android `:core` media models, copied for the
 * iOS spike. The Android originals carry a Compose `@Immutable` annotation;
 * that annotation is the only thing dropped here. Everything else — field
 * names, defaults, serialization — is identical so cached snapshots and
 * addon payloads stay compatible.
 *
 * Spike note: this is a copy, not yet the single source of truth. The
 * conversion phase should delete the `:core` originals and have Android
 * consume this module instead.
 */

@Serializable
enum class MediaType { MOVIE, TV_SERIES, ANIME, LIVE_TV }

@Serializable
enum class ReleaseStatus {
    IN_CINEMAS,
    UPCOMING,
    RELEASED
}

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val url: String,
    val posterUrl: String?,
    val backdropUrl: String? = null,
    val type: MediaType,
    val year: Int? = null,
    val rating: String? = null,
    val quality: String? = null,
    val provider: String? = null,
    val logoUrl: String? = null,
    val contentRating: String? = null,
    val rottenTomatoesRating: String? = null,
    val genres: List<String> = emptyList(),
    val releaseDate: String? = null,
    val releaseStatus: ReleaseStatus? = null,
       /**
        * Known alternate/original titles for this item (TMDB original_title /
        * original_name, AniList synonyms when attached). Used by search ranking
        * and token matching so romaji/native/synonym queries find the right
        * entry. Additive with a default — cached snapshots stay decodable.
        */
       val altTitles: List<String> = emptyList(),
       val episodeCount: Int? = null
) {
    fun withEnrichment(
        logoUrl: String? = this.logoUrl,
        backdropUrl: String? = this.backdropUrl,
        posterUrl: String? = this.posterUrl,
        rating: String? = this.rating,
        year: Int? = this.year,
        contentRating: String? = this.contentRating,
        rottenTomatoesRating: String? = this.rottenTomatoesRating,
        genres: List<String> = this.genres,
        releaseDate: String? = this.releaseDate,
        releaseStatus: ReleaseStatus? = this.releaseStatus,
        episodeCount: Int? = this.episodeCount
    ): MediaItem {
        return this.copy(
            logoUrl = logoUrl ?: this.logoUrl,
            backdropUrl = backdropUrl ?: this.backdropUrl,
            posterUrl = posterUrl ?: this.posterUrl,
            rating = rating ?: this.rating,
            year = year ?: this.year,
            contentRating = contentRating ?: this.contentRating,
            rottenTomatoesRating = rottenTomatoesRating ?: this.rottenTomatoesRating,
            genres = if (genres.isNotEmpty()) genres else this.genres,
            releaseDate = releaseDate ?: this.releaseDate,
            releaseStatus = releaseStatus ?: this.releaseStatus,
            episodeCount = episodeCount ?: this.episodeCount
        )
    }
}

@Serializable
data class MediaTrailer(
    val id: String,
    val url: String,
    val title: String,
    val type: String? = null,
    val thumbnailUrl: String? = null,
    val youtubeKey: String? = null
)
