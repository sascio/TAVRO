package com.tavro.core.browser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowserResolverCommonTest {

    @Test
    fun requestDefaultsMatchAndroidBehaviour() {
        val request = BrowserResolveRequest(url = "https://example.com/watch")
        assertEquals(emptyMap(), request.headers)
        assertNull(request.userAgent)
        assertEquals(20000L, request.timeoutMs)
        assertNull(request.waitForSelector)
        assertNull(request.urlSniffRegex)
        assertFalse(request.stopOnFirstMediaMatch)
        assertTrue(request.autoClickPlaySelectors)
        assertFalse(request.autoClickServers)
    }

    @Test
    fun resultDefaultsAreEmptyCollections() {
        val result = BrowserResolveResult(
            finalUrl = "https://example.com/final",
            html = "<html></html>",
            cookies = mapOf("session" to "abc"),
            cookieString = "session=abc",
            userAgent = "TAVRO",
        )
        assertEquals(emptyList(), result.sniffedUrls)
        assertNull(result.jsResult)
        assertEquals(emptyList(), result.sniffedMedia)
        assertEquals(emptyList(), result.sniffedSubtitles)
    }

    @Test
    fun sniffedResourcesCarryDefaults() {
        val media = SniffedMediaResource(url = "https://cdn.example.com/v.m3u8")
        assertEquals(emptyMap(), media.headers)
        assertNull(media.mimeType)
        assertFalse(media.isSubtitles)
        val subtitle = SniffedSubtitleResource(url = "https://cdn.example.com/en.vtt")
        assertEquals("Unknown", subtitle.lang)
        assertEquals("Unknown", subtitle.name)
    }
}
