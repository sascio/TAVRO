package com.tavro.core.trailer

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Cache logic of [TrailerPlaybackResolver]: the 30-minute TTL cache is what
 * lets a hero revisit (carousel wrap-around, home -> details) start without
 * an extraction round-trip, so its hit/expiry/keying rules are pinned here
 * through the extractor + clock test seams. No network, no real extractor.
 *
 * In-flight dedup of concurrent extractions is covered separately on the
 * performance branch (TrailerPlaybackResolverTest); this file pins the
 * sequential cache contract both branches share.
 */
class TrailerPlaybackResolverCacheLogicTest {

    private val url = "https://www.youtube.com/watch?v=abcdefghijk"
    private val otherUrl = "https://www.youtube.com/watch?v=zyxwvutsrqp"
    private val source = TrailerPlaybackSource(videoUrl = "https://example.invalid/v720", audioUrl = null)

    /** Fake wall clock, advanced by hand. Starts well past epoch 0. */
    private var nowMs = 1_700_000_000_000L

    private val extractions = AtomicInteger(0)

    @Before
    fun setUp() {
        TrailerPlaybackResolver.clearCache()
        TrailerPlaybackResolver.extractOverride = null
        TrailerPlaybackResolver.clockOverride = { nowMs }
        extractions.set(0)
    }

    @After
    fun tearDown() {
        TrailerPlaybackResolver.clearCache()
        TrailerPlaybackResolver.extractOverride = null
        TrailerPlaybackResolver.clockOverride = null
    }

    private fun countingExtractor(
        result: (String, Int) -> TrailerPlaybackSource? = { _, _ -> source },
    ) {
        TrailerPlaybackResolver.extractOverride = { youtubeUrl, maxHeight ->
            extractions.incrementAndGet()
            result(youtubeUrl, maxHeight)
        }
    }

    @Test
    fun `blank url resolves to null and never extracts`() = runBlocking {
        countingExtractor()
        assertNull(TrailerPlaybackResolver.resolveFromYouTubeUrl(""))
        assertNull(TrailerPlaybackResolver.resolveFromYouTubeUrl("   "))
        assertNull(TrailerPlaybackResolver.resolveFromYouTubeUrl("\n\t ", maxHeight = 720))
        TrailerPlaybackResolver.prefetch("")
        TrailerPlaybackResolver.prefetch("   ")
        assertEquals("blank input must not reach the extractor", 0, extractions.get())
    }

    @Test
    fun `second resolve within ttl is a cache hit with no extraction`() = runBlocking {
        countingExtractor()
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        nowMs += TTL_MS - 1
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(1, extractions.get())
    }

    @Test
    fun `cache hit returns the cached source even if extraction would now fail`() = runBlocking {
        countingExtractor()
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            throw IllegalStateException("extractor down")
        }
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(1, extractions.get())
    }

    @Test
    fun `entry expires at the ttl boundary and re-extracts`() = runBlocking {
        val fresh = TrailerPlaybackSource(videoUrl = "https://example.invalid/fresh", audioUrl = null)
        var call = 0
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            if (++call == 1) source else fresh
        }
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        nowMs += TTL_MS
        assertEquals(
            "at exactly the TTL the entry is stale and must re-extract",
            fresh,
            TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720),
        )
        assertEquals(2, extractions.get())
        // The re-extracted entry gets its own full TTL from the new time.
        nowMs += TTL_MS - 1
        assertEquals(fresh, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(2, extractions.get())
    }

    @Test
    fun `different maxHeight is a different cache key`() = runBlocking {
        countingExtractor { _, height ->
            TrailerPlaybackSource(videoUrl = "https://example.invalid/$height", audioUrl = null)
        }
        val hero = TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        val full = TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 1080)
        assertEquals("https://example.invalid/720", hero?.videoUrl)
        assertEquals("https://example.invalid/1080", full?.videoUrl)
        assertEquals(2, extractions.get())
        // Both heights are now cached independently.
        assertEquals(hero, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(full, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 1080))
        assertEquals(2, extractions.get())
    }

    @Test
    fun `extractor receives the exact url and maxHeight`() = runBlocking {
        val seen = mutableListOf<Pair<String, Int>>()
        TrailerPlaybackResolver.extractOverride = { youtubeUrl, maxHeight ->
            seen += youtubeUrl to maxHeight
            source
        }
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(otherUrl) // default height
        assertEquals(listOf(url to 720, otherUrl to 1080), seen)
    }

    @Test
    fun `null extraction is not cached and the next resolve retries`() = runBlocking {
        var call = 0
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            if (++call == 1) null else source
        }
        assertNull(TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(2, extractions.get())
        // The successful retry is cached as usual.
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(2, extractions.get())
    }

    @Test
    fun `extraction failure propagates from resolve and is not cached`() = runBlocking {
        var call = 0
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            if (++call == 1) throw IllegalStateException("extractor down") else source
        }
        try {
            TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
            fail("resolve must surface the extraction failure")
        } catch (expected: IllegalStateException) {
            assertEquals("extractor down", expected.message)
        }
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(2, extractions.get())
    }

    @Test
    fun `invalidate drops every height for the url and leaves other urls cached`() = runBlocking {
        countingExtractor { youtubeUrl, height ->
            TrailerPlaybackSource(videoUrl = "https://example.invalid/$height/${youtubeUrl.hashCode()}", audioUrl = null)
        }
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 1080)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(otherUrl, maxHeight = 720)
        assertEquals(3, extractions.get())

        TrailerPlaybackResolver.invalidateCache(url)

        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 1080)
        assertEquals("both heights of the invalidated url re-extract", 5, extractions.get())
        TrailerPlaybackResolver.resolveFromYouTubeUrl(otherUrl, maxHeight = 720)
        assertEquals("other url stays cached", 5, extractions.get())
    }

    @Test
    fun `invalidate does not drop a url that merely shares a prefix`() = runBlocking {
        countingExtractor()
        val prefixed = url + "extra"
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(prefixed, maxHeight = 720)
        assertEquals(2, extractions.get())

        TrailerPlaybackResolver.invalidateCache(url)

        TrailerPlaybackResolver.resolveFromYouTubeUrl(prefixed, maxHeight = 720)
        assertEquals("prefix-sharing url must stay cached", 2, extractions.get())
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        assertEquals(3, extractions.get())
    }

    @Test
    fun `clearCache drops everything`() = runBlocking {
        countingExtractor()
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(otherUrl, maxHeight = 1080)
        assertEquals(2, extractions.get())

        TrailerPlaybackResolver.clearCache()

        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        TrailerPlaybackResolver.resolveFromYouTubeUrl(otherUrl, maxHeight = 1080)
        assertEquals(4, extractions.get())
    }

    @Test
    fun `prefetch warms the cache at the default hero height`() = runBlocking {
        countingExtractor()
        TrailerPlaybackResolver.prefetch(url)
        assertEquals(1, extractions.get())
        // Default prefetch height is 720, so the hero resolve hits...
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(1, extractions.get())
        // ...but a full-height resolve is a different key and extracts.
        TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 1080)
        assertEquals(2, extractions.get())
    }

    @Test
    fun `prefetch swallows extraction errors and caches nothing`() = runBlocking {
        var call = 0
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            if (++call == 1) throw IllegalStateException("extractor down") else source
        }
        // Must return normally: warming the cache never surfaces an error.
        TrailerPlaybackResolver.prefetch(url, maxHeight = 720)
        assertEquals(1, extractions.get())
        // Nothing was cached from the failure; the mount resolve retries.
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(2, extractions.get())
    }

    @Test
    fun `prefetch does not swallow cancellation`() = runBlocking {
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            throw CancellationException("caller went away")
        }
        try {
            TrailerPlaybackResolver.prefetch(url, maxHeight = 720)
            fail("cancellation must propagate out of prefetch")
        } catch (expected: CancellationException) {
            assertEquals("caller went away", expected.message)
        }
        assertEquals(1, extractions.get())
    }

    private companion object {
        /** Mirrors TrailerPlaybackResolver's CACHE_TTL_MS; changing the TTL must update this pin. */
        const val TTL_MS = 30 * 60_000L
    }
}
