package com.tavro.core.trailer

import com.tavro.core.platform.PlatformLock
import com.tavro.core.platform.currentTimeMillis
import com.tavro.core.platform.ioDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * Common cache + in-flight dedup core behind [TrailerPlaybackResolver].
 *
 * This is the platform-clean half of the resolver, extracted so the same
 * contract runs on Android today and on iOS once an iOS extractor exists:
 * the extractor itself is injected as a lambda because
 * `InAppYouTubeExtractor` still lives in androidMain (its networking seam
 * is a later wave), and no iOS actual is faked here — a stub extractor
 * returning null would silently break the hero trailer instead of
 * failing loudly at integration time.
 *
 * Contract (pinned by TrailerResolveCacheCommonTest, ported from the QA
 * cache-logic tests and the performance in-flight dedup tests):
 * - Resolved URLs are cached per (url, maxHeight) for [CACHE_TTL_MS];
 *   a hit inside the TTL never re-extracts, an entry at exactly the TTL
 *   is stale and re-extracts.
 * - Null or throwing extractions are never cached; the next resolve
 *   retries. A throwing extraction propagates out of [resolve].
 * - Concurrent resolves of the same key share one extraction. The
 *   shared work runs in its own supervisor scope, never in a caller's
 *   coroutine, so cancelling one awaiter does not cancel the extraction
 *   another awaiter is waiting on; if every awaiter leaves, the
 *   extraction still finishes and lands in the cache (what prefetch
 *   wants).
 * - [prefetch] swallows ordinary extraction errors but never
 *   [CancellationException]: swallowing cancellation would break
 *   structured concurrency for the caller (swipe away, surface
 *   disposed).
 *
 * Threading: both maps are guarded by one [PlatformLock]; no suspending
 * call and no nested lock happens inside it, so the non-reentrant lock
 * seam is safe here.
 */
internal class TrailerResolveCache(
    private val extract: suspend (String, Int) -> TrailerPlaybackSource?,
    private val clock: () -> Long = { currentTimeMillis() },
    dispatcher: CoroutineDispatcher = ioDispatcher,
) {
    private data class CachedSource(val source: TrailerPlaybackSource, val resolvedAtMs: Long)

    private val lock = PlatformLock()
    private val cache = HashMap<String, CachedSource>()
    private val inFlight = HashMap<String, Deferred<TrailerPlaybackSource?>>()
    private val extractionScope = CoroutineScope(SupervisorJob() + dispatcher)

    private fun cacheKey(youtubeUrl: String, maxHeight: Int) = "$youtubeUrl|$maxHeight"

    /** Fresh cached source for [key], dropping the entry if it expired. */
    private fun freshCached(key: String): TrailerPlaybackSource? = lock.withLock {
        val cached = cache[key] ?: return@withLock null
        if (clock() - cached.resolvedAtMs < CACHE_TTL_MS) {
            cached.source
        } else {
            if (cache[key] == cached) cache.remove(key)
            null
        }
    }

    suspend fun resolve(youtubeUrl: String, maxHeight: Int): TrailerPlaybackSource? {
        if (youtubeUrl.isBlank()) return null
        val key = cacheKey(youtubeUrl, maxHeight)
        freshCached(key)?.let { return it }

        // Join a running extraction of the same trailer instead of
        // starting a duplicate one. LAZY so a caller that loses the
        // registration race can be dropped before it does any duplicate
        // network work; only the registered extraction is ever awaited
        // into running.
        val extraction = extractionScope.async(start = CoroutineStart.LAZY) {
            // Re-check the cache inside the shared work: a just-finished
            // extraction may have populated it after our first check.
            freshCached(key)?.let { return@async it }
            val resolved = extract(youtubeUrl, maxHeight)
            if (resolved != null) {
                lock.withLock { cache[key] = CachedSource(resolved, clock()) }
            }
            resolved
        }
        val registered = lock.withLock {
            val existing = inFlight[key]
            if (existing != null) {
                existing
            } else {
                inFlight[key] = extraction
                extraction
            }
        }
        if (registered !== extraction) {
            extraction.cancel()
            return registered.await()
        }
        extraction.invokeOnCompletion {
            lock.withLock {
                if (inFlight[key] === extraction) inFlight.remove(key)
            }
        }
        return extraction.await()
    }

    /** Warm the cache so the trailer can mount with no extraction wait. */
    suspend fun prefetch(youtubeUrl: String, maxHeight: Int) {
        try {
            resolve(youtubeUrl, maxHeight)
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

    fun clear() {
        lock.withLock {
            cache.clear()
            // Forget running extractions too. Cancelling them here could
            // break an awaiter that already holds the Deferred, so they
            // are left to finish (into the now-empty cache) unjoined.
            inFlight.clear()
        }
    }

    fun invalidate(youtubeUrl: String) {
        lock.withLock {
            val prefix = "$youtubeUrl|"
            cache.keys.removeAll { it.startsWith(prefix) }
        }
    }

    internal companion object {
        // Resolved googlevideo URLs stay valid for hours; caching them
        // for a short window makes revisiting a hero (carousel
        // wrap-around, home -> details) start without any extraction
        // round-trips, and lets the home carousel prefetch the next
        // slide's trailer.
        const val CACHE_TTL_MS = 30 * 60_000L
    }
}
