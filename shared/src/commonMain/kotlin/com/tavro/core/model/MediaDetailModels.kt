// Model staging (LOCAL, sascio, 2026-12-31). Compile UNVERIFIED; CI at pushed head is gate.
// EpisodeItem/MediaDetail + their only missing deps (CastMember, AudioReleaseType), split into a
// new file because landed MediaModels.kt (3219B @07988d6) is the spike subset
// (MediaType/ReleaseStatus/MediaItem/MediaTrailer) and must not be overwritten whole.
// Fields/defaults/@Serializable exact from the Android :core originals; Compose Immutable annotation dropped
// (models13 landed pattern). AniListRecommendationEntry: landed core/anilist/AniListModels.kt.
// CatalogRow/AudioTrackDescriptor/Stream* deliberately held for their own slices.
package com.tavro.core.model

import com.tavro.core.anilist.AniListRecommendationEntry
import kotlinx.serialization.Serializable

@Serializable
data class CastMember(
    val id: String,
    val name: String,
    val character: String? = null,
    val profileUrl: String? = null
)

@Serializable
enum class AudioReleaseType {
    SUB,
    DUB,
    DUAL_AUDIO,
    ORIGINAL
}

@Serializable
data class MediaDetail(
    val id: String,
    val title: String,
    val url: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val type: MediaType,
    val year: Int?,
    val synopsis: String?,
    val genres: List<String> = emptyList(),
    val duration: String? = null,
    val episodes: List<EpisodeItem> = emptyList(),
    val rating: String? = null,
    val contentRating: String? = null,
    val provider: String? = null,
    val cast: List<CastMember> = emptyList(),
    val logoUrl: String? = null,
    val imdbId: String? = null,
    val availableAudioTypes: Set<AudioReleaseType> = setOf(AudioReleaseType.SUB),
    val rottenTomatoesRating: String? = null,
    val recommendations: List<MediaItem> = emptyList(),
    val trailerUrl: String? = null,
    val trailers: List<MediaTrailer> = emptyList(),
    val seasonPosters: Map<Int, String> = emptyMap(),
    val directors: List<String> = emptyList(),
    /** AniList average score (0-100) — shown on the details rating chip. */
    val anilistScore: Double? = null,
    /** AniList banner — backdrop fallback when TMDB has no backdrop. */
    val anilistBanner: String? = null,
    /** AniList description — synopsis fallback when TMDB has none. */
    val anilistDescription: String? = null,
    /**
     * AniList relations + recommendations for the details rec-rail. Entries
     * carry their own AniList id; getDetails resolves `anilist:`/`mal:` ids
     * through AniZip→TMDB (never a fabricated id).
     */
    val anilistRecommendations: List<AniListRecommendationEntry> = emptyList()
)

@Serializable
data class EpisodeItem(
    val id: String,
    val title: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val data: String, // Payload/URL needed to extract the stream
    val thumbnail: String? = null,
    val description: String? = null,
    val duration: String? = null,
    val audioType: AudioReleaseType = AudioReleaseType.SUB,
    val availableLanguages: List<String> = emptyList(),
    val rating: String? = null
)
