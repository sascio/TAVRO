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

    private fun cacheKey(youtubeUrl: String, maxHeight: Int) = "$youtubeUrl|$maxHeight"

    suspend fun resolveFromYouTubeUrl(
        youtubeUrl: String,
        maxHeight: Int = 1080,
    ): TrailerPlaybackSource? {
        if (youtubeUrl.isBlank()) return null
        val startedMs = TrailerPerfLog.nowMs()
        val key = cacheKey(youtubeUrl, maxHeight)
        cache[key]?.let { cached ->
            if (System.currentTimeMillis() - cached.resolvedAtMs < CACHE_TTL_MS) {
                TrailerPerfLog.log(
                    TrailerPerfContract.Event.RESOLVE, TrailerPerfLog.nowMs() - startedMs,
                    "cache=hit maxHeight=$maxHeight outcome=ok",
                )
                return cached.source
            }
            cache.remove(key, cached)
        }
        val resolved = extractor.extractPlaybackSource(youtubeUrl, maxHeight)
        if (resolved != null) {
            cache[key] = CachedSource(resolved, System.currentTimeMillis())
        }
        TrailerPerfLog.log(
            TrailerPerfContract.Event.RESOLVE, TrailerPerfLog.nowMs() - startedMs,
            "cache=miss maxHeight=$maxHeight outcome=${if (resolved != null) "ok" else "null"}",
        )
        return resolved
    }

    /** Warm the cache so the trailer can mount with no extraction wait. */
    suspend fun prefetch(youtubeUrl: String, maxHeight: Int = 720) {
        try {
            resolveFromYouTubeUrl(youtubeUrl, maxHeight)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Prefetch is best-effort; the player's own resolve retries.
        }
    }

    /**
     * Warm the extraction watch-config while home metadata is still
     * loading, so metadata and extraction preparation overlap instead
     * of running serially. Best-effort; see
     * [InAppYouTubeExtractor.warmWatchConfig].
     */
    suspend fun warmExtraction() {
        extractor.warmWatchConfig()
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
