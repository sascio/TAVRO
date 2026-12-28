package com.tavro.core.trailer

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

object TrailerPlaybackResolver {
    private val extractor by lazy { InAppYouTubeExtractor() }

    // Resolved googlevideo URLs stay valid for hours; caching them for a
    // short window makes revisiting a hero (carousel wrap-around, home ->
    // details) start without any extraction round-trips, and lets the
    // home carousel prefetch the next slide's trailer.
    private const val CACHE_TTL_MS = 30 * 60_000L

    private data class CachedSource(val source: TrailerPlaybackSource, val resolvedAtMs: Long)

    private val cache = ConcurrentHashMap<String, CachedSource>()

    /**
     * Extractions currently running, keyed like the cache. Without this,
     * a next-slide prefetch and the player mounting on swipe (or a
     * current-slide prefetch and the hero player) each ran their own
     * full extraction of the same trailer at the same time.
     *
     * The shared extraction runs in its own supervisor scope, never in a
     * caller's coroutine: cancelling one awaiter (swipe away, surface
     * disposed) must not cancel the extraction another awaiter is
     * waiting on. If every awaiter leaves, the extraction still finishes
     * and lands in the cache — that is exactly what prefetch wants.
     */
    private val inFlight = ConcurrentHashMap<String, Deferred<TrailerPlaybackSource?>>()
    private val extractionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Test seam: replaces the real extractor. Null in production. */
    internal var extractOverride: (suspend (String, Int) -> TrailerPlaybackSource?)? = null

    private fun cacheKey(youtubeUrl: String, maxHeight: Int) = "$youtubeUrl|$maxHeight"

    suspend fun resolveFromYouTubeUrl(
        youtubeUrl: String,
        maxHeight: Int = 1080,
    ): TrailerPlaybackSource? {
        if (youtubeUrl.isBlank()) return null
        val key = cacheKey(youtubeUrl, maxHeight)
        cache[key]?.let { cached ->
            if (System.currentTimeMillis() - cached.resolvedAtMs < CACHE_TTL_MS) {
                return cached.source
            }
            cache.remove(key, cached)
        }
        // Join a running extraction of the same trailer instead of
        // starting a duplicate one.
        inFlight[key]?.let { return it.await() }

        // LAZY so a caller that loses the registration race below can be
        // dropped before it does any duplicate network work.
        val extraction = extractionScope.async(start = CoroutineStart.LAZY) {
            // Re-check the cache inside the shared work: a just-finished
            // extraction may have populated it after our first check.
            cache[key]?.let { cached ->
                if (System.currentTimeMillis() - cached.resolvedAtMs < CACHE_TTL_MS) {
                    return@async cached.source
                }
                cache.remove(key, cached)
            }
            val resolved = extractOverride?.invoke(youtubeUrl, maxHeight)
                ?: extractor.extractPlaybackSource(youtubeUrl, maxHeight)
            if (resolved != null) {
                cache[key] = CachedSource(resolved, System.currentTimeMillis())
            }
            resolved
        }
        val existing = inFlight.putIfAbsent(key, extraction)
        if (existing != null) {
            extraction.cancel()
            return existing.await()
        }
        extraction.invokeOnCompletion { inFlight.remove(key, extraction) }
        return extraction.await()
    }

    /** Warm the cache so the trailer can mount with no extraction wait. */
    suspend fun prefetch(youtubeUrl: String, maxHeight: Int = 720) {
        runCatching { resolveFromYouTubeUrl(youtubeUrl, maxHeight) }
    }

    suspend fun resolveSingleUrlFromYouTubeUrl(youtubeUrl: String): String? {
        if (youtubeUrl.isBlank()) return null
        return extractor.extractSingleUrl(youtubeUrl)
    }

    fun clearCache() {
        cache.clear()
        // Forget running extractions too. Cancelling them here could
        // break an awaiter that already holds the Deferred, so they are
        // left to finish (into the now-empty cache) unjoined.
        inFlight.clear()
    }

    fun invalidateCache(youtubeUrl: String) {
        cache.keys.removeAll { it.startsWith("$youtubeUrl|") }
    }
}
