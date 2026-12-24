// Ported from StreamBridge (sascio/MyBridge, GPL-3.0) trailer playback system.
// Adapted to TAVRO package/architecture; see TRAILER_PORT.md.
package com.tavro.core.trailer

import com.tavro.core.model.MediaTrailer

/**
 * Picks the hero/ambient trailer from a title's trailer list, following
 * StreamBridge's priority: a true YouTube "Trailer" first, then teasers,
 * then other YouTube entries. Ties keep source order (callers already rank
 * TMDB candidates; addon lists keep provider order).
 * Returns null when nothing is a playable YouTube trailer.
 */
fun selectHeroTrailer(trailers: List<MediaTrailer>): MediaTrailer? =
    orderedHeroTrailers(trailers).firstOrNull()

/**
 * Every playable YouTube trailer in hero priority order. The hero player
 * walks this list: when the first candidate is private, age-gated,
 * region-blocked or otherwise unplayable, the next one is tried instead of
 * giving up on the title (StreamBridge only ever tried its single pick).
 * Only candidates whose YouTube id actually parses are kept — a non-blank
 * but malformed youtubeKey used to win selection and then resolve to
 * nothing, silently blocking every other trailer for the title.
 */
fun orderedHeroTrailers(trailers: List<MediaTrailer>): List<MediaTrailer> =
    trailers
        .withIndex()
        .filter { it.value.youtubeVideoId() != null }
        .distinctBy { it.value.youtubeVideoId() }
        .sortedWith(
            compareByDescending<IndexedValue<MediaTrailer>> { it.value.heroTrailerPriority() }
                .thenBy { it.index }
        )
        .map { it.value }

/** Ordered, de-duplicated YouTube ids for hero playback, fallback URL last. */
fun orderedHeroTrailerIds(trailers: List<MediaTrailer>, fallbackUrl: String? = null): List<String> {
    val ids = orderedHeroTrailers(trailers).mapNotNull { it.youtubeVideoId() }.toMutableList()
    TrailerPreviewPolicy.youtubeId(fallbackUrl)?.let { if (it !in ids) ids += it }
    return ids
}

fun MediaTrailer.youtubeVideoId(): String? =
    TrailerPreviewPolicy.youtubeId(youtubeKey) ?: TrailerPreviewPolicy.youtubeId(url)

private fun MediaTrailer.heroTrailerPriority(): Int = when {
    type.equals("Trailer", ignoreCase = true) -> 30
    type.equals("Teaser", ignoreCase = true) -> 20
    type.isNullOrBlank() -> 10
    else -> 0
}
