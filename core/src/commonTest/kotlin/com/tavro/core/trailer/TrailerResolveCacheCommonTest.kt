package com.tavro.core.trailer

import com.tavro.core.platform.PlatformLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

/**
 * Cache + dedup contract of [TrailerResolveCache], the common core behind
 * TrailerPlaybackResolver. Ported from the QA cache-logic tests (TTL,
 * keying, failure, invalidate, prefetch cancellation) and the performance
 * in-flight dedup tests (shared extraction, awaiter cancellation), so
 * both contracts are pinned in one place on every platform. No network,
 * no real extractor: extraction and the wall clock are injected.
 */
class TrailerResolveCacheCommonTest {

    private val url = "https://www.youtube.com/watch?v=abcdefghijk"
    private val otherUrl = "https://www.youtube.com/watch?v=zyxwvutsrqp"
    private val source = TrailerPlaybackSource(videoUrl = "https://example.invalid/v720", audioUrl = null)

    /** Fake wall clock, advanced by hand. Starts well past epoch 0. */
    private var nowMs = 1_700_000_000_000L

    private val counterLock = PlatformLock()
    private var extractions = 0

    private fun countExtraction(): Int = counterLock.withLock { ++extractions }
    private fun extractionCount(): Int = counterLock.withLock { extractions }

    private fun cacheWith(
        extract: suspend (String, Int) -> TrailerPlaybackSource?,
    ): TrailerResolveCache = TrailerResolveCache(
        extract = extract,
        clock = { nowMs },
        dispatcher = Dispatchers.Default,
    )

    private fun countingCache(
        result: (String, Int) -> TrailerPlaybackSource? = { _, _ -> source },
    ): TrailerResolveCache = cacheWith { youtubeUrl, maxHeight ->
        countExtraction()
        result(youtubeUrl, maxHeight)
    }

    @Test
    fun blankUrlResolvesToNullAndNeverExtracts() = runBlocking {
        val cache = countingCache()
        assertNull(cache.resolve("", maxHeight = 1080))
        assertNull(cache.resolve("   ", maxHeight = 1080))
        assertNull(cache.resolve("\n\t ", maxHeight = 720))
        cache.prefetch("", maxHeight = 720)
        cache.prefetch("   ", maxHeight = 720)
        assertEquals(0, extractionCount(), "blank input must not reach the extractor")
    }

    @Test
    fun secondResolveWithinTtlIsCacheHitWithNoExtraction() = runBlocking {
        val cache = countingCache()
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        nowMs += TTL_MS - 1
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(1, extractionCount())
    }

    @Test
    fun cacheHitReturnsCachedSourceEvenIfExtractionWouldNowFail() = runBlocking {
        var fail = false
        val cache = cacheWith { _, _ ->
            countExtraction()
            if (fail) throw IllegalStateException("extractor down") else source
        }
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        fail = true
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(1, extractionCount())
    }

    @Test
    fun entryExpiresAtTtlBoundaryAndReExtracts() = runBlocking {
        val fresh = TrailerPlaybackSource(videoUrl = "https://example.invalid/fresh", audioUrl = null)
        val cache = countingCache { _, _ -> if (extractionCount() == 1) source else fresh }
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        nowMs += TTL_MS
        assertEquals(
            fresh,
            cache.resolve(url, maxHeight = 720),
            "at exactly the TTL the entry is stale and must re-extract",
        )
        assertEquals(2, extractionCount())
        // The re-extracted entry gets its own full TTL from the new time.
        nowMs += TTL_MS - 1
        assertEquals(fresh, cache.resolve(url, maxHeight = 720))
        assertEquals(2, extractionCount())
    }

    @Test
    fun differentMaxHeightIsDifferentCacheKey() = runBlocking {
        val cache = countingCache { _, height ->
            TrailerPlaybackSource(videoUrl = "https://example.invalid/$height", audioUrl = null)
        }
        val hero = cache.resolve(url, maxHeight = 720)
        val full = cache.resolve(url, maxHeight = 1080)
        assertEquals("https://example.invalid/720", hero?.videoUrl)
        assertEquals("https://example.invalid/1080", full?.videoUrl)
        assertEquals(2, extractionCount())
        // Both heights are now cached independently.
        assertEquals(hero, cache.resolve(url, maxHeight = 720))
        assertEquals(full, cache.resolve(url, maxHeight = 1080))
        assertEquals(2, extractionCount())
    }

    @Test
    fun extractorReceivesExactUrlAndMaxHeight() = runBlocking {
        val seen = mutableListOf<Pair<String, Int>>()
        val cache = cacheWith { youtubeUrl, maxHeight ->
            counterLock.withLock { seen += youtubeUrl to maxHeight }
            source
        }
        cache.resolve(url, maxHeight = 720)
        cache.resolve(otherUrl, maxHeight = 1080)
        assertEquals(listOf(url to 720, otherUrl to 1080), seen)
    }

    @Test
    fun nullExtractionIsNotCachedAndNextResolveRetries() = runBlocking {
        val cache = countingCache { _, _ -> if (extractionCount() == 1) null else source }
        assertNull(cache.resolve(url, maxHeight = 720))
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(2, extractionCount())
        // The successful retry is cached as usual.
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(2, extractionCount())
    }

    @Test
    fun extractionFailurePropagatesFromResolveAndIsNotCached() = runBlocking {
        val cache = countingCache { _, _ ->
            if (extractionCount() == 1) throw IllegalStateException("extractor down") else source
        }
        val failure = assertFailsWith<IllegalStateException> {
            cache.resolve(url, maxHeight = 720)
        }
        assertEquals("extractor down", failure.message)
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(2, extractionCount())
    }

    @Test
    fun invalidateDropsEveryHeightForUrlAndLeavesOtherUrlsCached() = runBlocking {
        val cache = countingCache { youtubeUrl, height ->
            TrailerPlaybackSource(
                videoUrl = "https://example.invalid/$height/${youtubeUrl.hashCode()}",
                audioUrl = null,
            )
        }
        cache.resolve(url, maxHeight = 720)
        cache.resolve(url, maxHeight = 1080)
        cache.resolve(otherUrl, maxHeight = 720)
        assertEquals(3, extractionCount())

        cache.invalidate(url)

        cache.resolve(url, maxHeight = 720)
        cache.resolve(url, maxHeight = 1080)
        assertEquals(5, extractionCount(), "both heights of the invalidated url re-extract")
        cache.resolve(otherUrl, maxHeight = 720)
        assertEquals(5, extractionCount(), "other url stays cached")
    }

    @Test
    fun invalidateDoesNotDropUrlThatMerelySharesPrefix() = runBlocking {
        val cache = countingCache()
        val prefixed = url + "extra"
        cache.resolve(url, maxHeight = 720)
        cache.resolve(prefixed, maxHeight = 720)
        assertEquals(2, extractionCount())

        cache.invalidate(url)

        cache.resolve(prefixed, maxHeight = 720)
        assertEquals(2, extractionCount(), "prefix-sharing url must stay cached")
        cache.resolve(url, maxHeight = 720)
        assertEquals(3, extractionCount())
    }

    @Test
    fun clearDropsEverything() = runBlocking {
        val cache = countingCache()
        cache.resolve(url, maxHeight = 720)
        cache.resolve(otherUrl, maxHeight = 1080)
        assertEquals(2, extractionCount())

        cache.clear()

        cache.resolve(url, maxHeight = 720)
        cache.resolve(otherUrl, maxHeight = 1080)
        assertEquals(4, extractionCount())
    }

    @Test
    fun prefetchWarmsCacheAtHeroHeight() = runBlocking {
        val cache = countingCache()
        cache.prefetch(url, maxHeight = 720)
        assertEquals(1, extractionCount())
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(1, extractionCount())
        // A full-height resolve is a different key and extracts.
        cache.resolve(url, maxHeight = 1080)
        assertEquals(2, extractionCount())
    }

    @Test
    fun prefetchSwallowsExtractionErrorsAndCachesNothing() = runBlocking {
        val cache = countingCache { _, _ ->
            if (extractionCount() == 1) throw IllegalStateException("extractor down") else source
        }
        // Must return normally: warming the cache never surfaces an error.
        cache.prefetch(url, maxHeight = 720)
        assertEquals(1, extractionCount())
        // Nothing was cached from the failure; the mount resolve retries.
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(2, extractionCount())
    }

    @Test
    fun prefetchDoesNotSwallowCancellation() = runBlocking {
        val cache = cacheWith { _, _ ->
            countExtraction()
            throw CancellationException("caller went away")
        }
        val failure = assertFailsWith<CancellationException> {
            cache.prefetch(url, maxHeight = 720)
        }
        assertEquals("caller went away", failure.message)
        assertEquals(1, extractionCount())
    }

    @Test
    fun concurrentResolveAndPrefetchShareOneExtraction() = runBlocking {
        val cache = cacheWith { _, _ ->
            countExtraction()
            delay(150)
            source
        }
        val prefetch = async { cache.prefetch(url, maxHeight = 720) }
        val resolved = async { cache.resolve(url, maxHeight = 720) }
        prefetch.await()
        assertEquals(source, resolved.await())
        assertEquals(1, extractionCount(), "same trailer must extract once, not once per caller")

        // And the finished extraction is cached for the next mount.
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(1, extractionCount())
    }

    @Test
    fun cancellingOneAwaiterDoesNotCancelSharedExtraction() = runBlocking {
        val cache = cacheWith { _, _ ->
            countExtraction()
            delay(200)
            source
        }
        val leaving = async { cache.resolve(url, maxHeight = 720) }
        val staying = async { cache.resolve(url, maxHeight = 720) }
        delay(50)
        leaving.cancel()

        assertEquals(source, staying.await(), "the remaining awaiter must still get the trailer")
        assertEquals(1, extractionCount())
        assertTrue(leaving.isCancelled)
    }

    @Test
    fun failedExtractionIsNotCachedNextResolveRetries() = runBlocking {
        val cache = countingCache { _, _ -> if (extractionCount() == 1) null else source }
        assertNull(cache.resolve(url, maxHeight = 720))
        assertEquals(source, cache.resolve(url, maxHeight = 720))
        assertEquals(2, extractionCount())
    }

    @Test
    fun differentHeightsExtractSeparately() = runBlocking {
        val cache = countingCache { _, height ->
            TrailerPlaybackSource(videoUrl = "https://example.invalid/$height", audioUrl = null)
        }
        val hero = cache.resolve(url, maxHeight = 720)
        val full = cache.resolve(url, maxHeight = 1080)
        assertEquals("https://example.invalid/720", hero?.videoUrl)
        assertEquals("https://example.invalid/1080", full?.videoUrl)
        assertEquals(2, extractionCount())
    }

    private companion object {
        /** Mirrors TrailerResolveCache.CACHE_TTL_MS; changing the TTL must update this pin. */
        const val TTL_MS = 30 * 60_000L
    }
}
