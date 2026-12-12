package com.tavro.core.anilist

import kotlinx.serialization.Serializable

/**
 * One related/recommended title as shown in the details rec-rail: AniList's
 * own id (resolved to TMDB at click time — never a fabricated id), display
 * title, year, format and artwork.
 */
@Serializable
data class AniListRecommendationEntry(
    val anilistId: Int,
    val title: String,
    val year: Int? = null,
    val format: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
)

/**
 * Parsed AniList GraphQL media node.
 *
 * Every field is optional except the stable AniList `id` — AniList returns
 * null for many fields (e.g. `episodes` while airing, `description` before
 * scanlations, `averageScore` before votes) and unknown fields must never
 * break decoding. Unknown JSON keys are ignored by the client's Json config.
 *
 * The original AniList ID is always preserved verbatim in [id]; the MAL ID
 * (when AniList provides it) is preserved in [idMal]. No TMDB/IMDb mapping
 * is ever fabricated here — cross-source association happens only through
 * confidence-scored title matching in [AniListEnricher].
 */
@Serializable
data class AniListMedia(
    val id: Int,
    val idMal: Int? = null,
    val format: String? = null,
    val status: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String? = null,
    val averageScore: Double? = null,
    val meanScore: Double? = null,
    val popularity: Double? = null,
    val countryOfOrigin: String? = null,
    val source: String? = null,
    val bannerImage: String? = null,
    val coverImage: AniListImage? = null,
    val title: AniListTitle? = null,
    val synonyms: List<String> = emptyList(),
    val startDate: AniListDate? = null,
    val endDate: AniListDate? = null,
    val recommendations: AniListConnections? = null,
    val relations: AniListConnections? = null,
) {
    /** English → romaji → native → first synonym, skipping blanks. */
    fun primaryTitle(): String? =
        firstNotBlank(title?.english, title?.romaji, title?.native) ?: synonyms.firstOrNull { it.isNotBlank() }

    /** All known titles: english, romaji, native, synonyms — deduplicated, order preserved. */
    fun allTitles(): List<String> {
        val out = LinkedHashSet<String>()
        listOfNotNull(title?.english, title?.romaji, title?.native)
            .forEach { if (it.isNotBlank()) out.add(it) }
        synonyms.forEach { if (it.isNotBlank()) out.add(it) }
        return out.toList()
    }

    /** Best-effort release year: startDate.year first, seasonYear second. */
    val year: Int?
        get() = startDate?.year ?: seasonYear

    /** Cover artwork preferring extraLarge → large (density-aware callers downscale). */
    val coverUrl: String?
        get() = firstNotBlank(coverImage?.extraLarge, coverImage?.large)

    /** AniList average score is 0–100; null when unrated. */
    val scorePercent: Double?
        get() = averageScore ?: meanScore

    /**
     * Relations (sequel/prequel/…) first, then recommendations, flattened to
     * display entries. Blank titles skipped; deduplicated by AniList id.
     */
    fun relatedAndRecommendedEntries(): List<AniListRecommendationEntry> {
        val rel = relations?.mediaNodes().orEmpty()
        val rec = recommendations?.mediaNodes().orEmpty()
        return (rel + rec).mapNotNull { node ->
            val title = node.primaryTitle() ?: return@mapNotNull null
            AniListRecommendationEntry(
                anilistId = node.id,
                title = title,
                year = node.year,
                format = node.format,
                posterUrl = node.coverUrl,
                bannerUrl = node.bannerImage,
            )
        }.distinctBy { it.anilistId }
    }

    private fun firstNotBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }

    companion object {
        fun blankTitle(): AniListTitle = AniListTitle()
    }
}

@Serializable
data class AniListImage(
    val large: String? = null,
    val extraLarge: String? = null,
    val color: String? = null,
)

@Serializable
data class AniListTitle(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
)

@Serializable
data class AniListDate(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
)

/**
 * Shared shape for both `recommendations { nodes { media { … } } }` and
 * `relations { edges { node { … } } }` — the node is a lean media projection.
 */
@Serializable
data class AniListConnections(
    val nodes: List<AniListRecommendationNode> = emptyList(),
    val edges: List<AniListRelationEdge> = emptyList(),
) {
    /** Flattened related/recommended media nodes from either connection shape. */
    fun mediaNodes(): List<AniListMedia> =
        nodes.mapNotNull { it.media } + edges.mapNotNull { it.node }
}

@Serializable
data class AniListRecommendationNode(
    val media: AniListMedia? = null,
)

@Serializable
data class AniListRelationEdge(
    /** AniList relationType (SEQUEL, PREQUEL, SOURCE, …) when requested. */
    val relationType: String? = null,
    val node: AniListMedia? = null,
)
