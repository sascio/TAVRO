package com.tavro.core.trailer

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * In-flight dedup for trailer extraction: a prefetch (next slide, or the
 * current slide in Instant mode) and the hero player's own resolve of the
 * same trailer must share one extraction, and cancelling one awaiter must
 * not kill the extraction for the other.
 */
class TrailerPlaybackResolverTest {

    private val url = "https://www.youtube.com/watch?v=abcdefghijk"
    private val source = TrailerPlaybackSource(videoUrl = "https://example.invalid/v", audioUrl = null)

    @Before
    fun setUp() {
        TrailerPlaybackResolver.clearCache()
        TrailerPlaybackResolver.extractOverride = null
    }

    @After
    fun tearDown() {
        TrailerPlaybackResolver.clearCache()
        TrailerPlaybackResolver.extractOverride = null
    }

    @Test
    fun concurrentResolveAndPrefetchShareOneExtraction() = runBlocking {
        val extractions = AtomicInteger(0)
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            delay(150)
            source
        }

        val prefetch = async { TrailerPlaybackResolver.prefetch(url, maxHeight = 720) }
        val resolved = async { TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720) }
        prefetch.await()
        assertEquals(source, resolved.await())
        assertEquals("same trailer must extract once, not once per caller", 1, extractions.get())

        // And the finished extraction is cached for the next mount.
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(1, extractions.get())
    }

    @Test
    fun cancellingOneAwaiterDoesNotCancelSharedExtraction() = runBlocking {
        val extractions = AtomicInteger(0)
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            extractions.incrementAndGet()
            delay(200)
            source
        }

        val leaving = async { TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720) }
        val staying = async { TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720) }
        delay(50)
        leaving.cancel()

        assertEquals(
            "the remaining awaiter must still get the trailer",
            source,
            staying.await(),
        )
        assertEquals(1, extractions.get())
        assertTrue(leaving.isCancelled)
    }

    @Test
    fun failedExtractionIsNotCached_nextResolveRetries() = runBlocking {
        val extractions = AtomicInteger(0)
        TrailerPlaybackResolver.extractOverride = { _, _ ->
            if (extractions.incrementAndGet() == 1) null else source
        }

        assertNull(TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(source, TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720))
        assertEquals(2, extractions.get())
    }

    @Test
    fun differentHeightsExtractSeparately() = runBlocking {
        val extractions = AtomicInteger(0)
        TrailerPlaybackResolver.extractOverride = { _, height ->
            extractions.incrementAndGet()
            TrailerPlaybackSource(videoUrl = "https://example.invalid/$height", audioUrl = null)
        }

        val hero = TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 720)
        val full = TrailerPlaybackResolver.resolveFromYouTubeUrl(url, maxHeight = 1080)
        assertEquals("https://example.invalid/720", hero?.videoUrl)
        assertEquals("https://example.invalid/1080", full?.videoUrl)
        assertEquals(2, extractions.get())
    }
}
