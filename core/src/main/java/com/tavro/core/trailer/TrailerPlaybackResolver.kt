package com.tavro.core.trailer

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

object TrailerPlaybackResolver {
    private val extractor by lazy { InAppYouTubeExtractor() }

    // Resolved googlevideo URLs stay valid for hours; caching them for a
    // short window makes revisiting a hero (carousel wrap-around, home ->
    // details) start without any extraction round-trips, and lets the
    // home carousel prefetch the next slide's trailer.
    private const val CACHE_TTL_MS = 30 * 60_000L

    private data class CachedSource(val source: TrailerPlaybackSource, val resolvedAtMs: Long)

    private val cache = ConcurrentHashMap<String, CachedSource>()

    /** Test seam: replaces the real extractor. Null in production. */
    internal var extractOverride: (suspend (String, Int) -> TrailerPlaybackSource?)? = null

    /** Test seam: replaces the wall clock for TTL checks. Null in production. */
    internal var clockOverride: (() -> Long)? = null

    private fun nowMs(): Long = clockOverride?.invoke() ?: System.currentTimeMillis()

    private fun cacheKey(youtubeUrl: String, maxHeight: Int) = "$youtubeUrl|$maxHeight"

    suspend fun resolveFromYouTubeUrl(
        youtubeUrl: String,
        maxHeight: Int = 1080,
    ): TrailerPlaybackSource? {
        if (youtubeUrl.isBlank()) return null
        val key = cacheKey(youtubeUrl, maxHeight)
        cache[key]?.let { cached ->
            if (nowMs() - cached.resolvedAtMs < CACHE_TTL_MS) {
                return cached.source
            }
            cache.remove(key, cached)
        }
        val resolved = extractOverride?.invoke(youtubeUrl, maxHeight)
            ?: extractor.extractPlaybackSource(youtubeUrl, maxHeight)
        if (resolved != null) {
            cache[key] = CachedSource(resolved, nowMs())
        }
        return resolved
    }

    /** Warm the cache so the trailer can mount with no extraction wait. */
    suspend fun prefetch(youtubeUrl: String, maxHeight: Int = 720) {
        try {
            resolveFromYouTubeUrl(youtubeUrl, maxHeight)
        } catch (e: CancellationException) {
            // Prefetch failure is silent, but cancellation is not a
            // failure: swallowing it would break structured concurrency
            // for the caller (swipe away, surface disposed).
            throw e
        } catch (e: Exception) {
            // Warming the cache must never surface an error; the real
            // resolve on mount retries and reports through its result.
        }
    }

    suspend fun resolveSingleUrlFromYouTubeUrl(youtubeUrl: String): String? {
        if (youtubeUrl.isBlank()) return null
        return extractor.extractSingleUrl(youtubeUrl)
    }

    fun clearCache() = cache.clear()

    fun invalidateCache(youtubeUrl: String) {
        cache.keys.removeAll { it.startsWith("$youtubeUrl|") }
    }
}
