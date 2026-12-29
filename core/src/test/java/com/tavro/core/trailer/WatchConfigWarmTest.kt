package com.tavro.core.trailer

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the metadata/extraction overlap slice: watch-config warm-up
 * started next to the home metadata fetch is cached, shared, joined
 * by extraction, and falls back to the watch-page fetch when the warm
 * page carries no key. No network: the page fetch is overridden.
 */
class WatchConfigWarmTest {

    private fun page(body: String) = TrailerRequestResponse(
        ok = true, status = 200, statusText = "OK", url = "", body = body,
    )

    private val configHtml =
        """{"INNERTUBE_API_KEY":"test-key","VISITOR_DATA":"test-visitor"}"""

    @Test
    fun `warm caches config so extraction needs no page fetch`() = runBlocking {
        val extractor = InAppYouTubeExtractor()
        val fetched = CopyOnWriteArrayList<String>()
        extractor.pageFetchOverride = { url -> fetched += url; page(configHtml) }

        extractor.warmWatchConfig()
        extractor.warmWatchConfig()
        val config = extractor.watchConfig("dQw4w9WgXcQ")

        assertEquals("test-key", config.apiKey)
        assertEquals(listOf("https://www.youtube.com/?hl=en"), fetched)
    }

    @Test
    fun `warm page without key falls back to watch page fetch`() = runBlocking {
        val extractor = InAppYouTubeExtractor()
        val fetched = CopyOnWriteArrayList<String>()
        extractor.pageFetchOverride = { url ->
            fetched += url
            if (url.contains("watch?v=")) page(configHtml) else page("<html></html>")
        }

        extractor.warmWatchConfig()
        val config = extractor.watchConfig("dQw4w9WgXcQ")

        assertEquals("test-key", config.apiKey)
        assertEquals(2, fetched.size)
        assertTrue(fetched[1].contains("watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `concurrent warm calls share one fetch`() = runBlocking {
        val extractor = InAppYouTubeExtractor()
        val fetched = CopyOnWriteArrayList<String>()
        extractor.pageFetchOverride = { url ->
            fetched += url
            delay(100)
            page(configHtml)
        }

        val warms = List(3) { async { extractor.warmWatchConfig() } }
        warms.forEach { it.await() }

        assertEquals(1, fetched.size)
    }

    @Test
    fun `extraction joins an in-flight warm instead of fetching again`() = runBlocking {
        val extractor = InAppYouTubeExtractor()
        val fetched = CopyOnWriteArrayList<String>()
        extractor.pageFetchOverride = { url ->
            fetched += url
            delay(100)
            page(configHtml)
        }

        val warm = async { extractor.warmWatchConfig() }
        delay(20)
        val config = extractor.watchConfig("dQw4w9WgXcQ")
        warm.await()

        assertEquals("test-key", config.apiKey)
        assertEquals(listOf("https://www.youtube.com/?hl=en"), fetched)
    }

    @Test
    fun `warm failure is swallowed and extraction still fetches`() = runBlocking {
        val extractor = InAppYouTubeExtractor()
        var calls = 0
        extractor.pageFetchOverride = {
            calls++
            if (calls == 1) throw IllegalStateException("offline")
            page(configHtml)
        }

        extractor.warmWatchConfig()
        val config = extractor.watchConfig("dQw4w9WgXcQ")

        assertEquals("test-key", config.apiKey)
        assertEquals(2, calls)
    }
}
