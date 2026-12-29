package com.tavro.core.trailer

import com.tavro.core.platform.currentTimeMillis

/**
 * Android entry point for trailer playback resolution.
 *
 * The cache + in-flight dedup contract lives in commonMain
 * ([TrailerResolveCache]) so iOS runs the identical logic once its
 * extractor exists; this object only wires the Android extractor
 * ([InAppYouTubeExtractor], still androidMain until its networking seam
 * lands) into that core and keeps the public API every call site already
 * uses. Behaviour is the merged QA + performance contract: 30-minute TTL
 * cache, concurrent resolves share one extraction, prefetch swallows
 * ordinary errors but never cancellation.
 */
object TrailerPlaybackResolver {
    private val extractor by lazy { InAppYouTubeExtractor() }

    /** Test seam: replaces the real extractor. Null in production. */
    internal var extractOverride: (suspend (String, Int) -> TrailerPlaybackSource?)? = null

    /** Test seam: replaces the wall clock for TTL checks. Null in production. */
    internal var clockOverride: (() -> Long)? = null

    private val cache = TrailerResolveCache(
        extract = { youtubeUrl, maxHeight ->
            extractOverride?.invoke(youtubeUrl, maxHeight)
                ?: extractor.extractPlaybackSource(youtubeUrl, maxHeight)
        },
        clock = { clockOverride?.invoke() ?: currentTimeMillis() },
    )

    suspend fun resolveFromYouTubeUrl(
        youtubeUrl: String,
        maxHeight: Int = 1080,
    ): TrailerPlaybackSource? = cache.resolve(youtubeUrl, maxHeight)

    /** Warm the cache so the trailer can mount with no extraction wait. */
    suspend fun prefetch(youtubeUrl: String, maxHeight: Int = 720) {
        cache.prefetch(youtubeUrl, maxHeight)
    }

    suspend fun resolveSingleUrlFromYouTubeUrl(youtubeUrl: String): String? {
        if (youtubeUrl.isBlank()) return null
        return extractor.extractSingleUrl(youtubeUrl)
    }

    fun clearCache() = cache.clear()

    fun invalidateCache(youtubeUrl: String) = cache.invalidate(youtubeUrl)
}
