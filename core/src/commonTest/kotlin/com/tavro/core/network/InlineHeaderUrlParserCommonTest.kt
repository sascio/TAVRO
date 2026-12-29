package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InlineHeaderUrlParserCommonTest {

    @Test
    fun inlineHeadersWinCaseInsensitively() {
        val raw = "https://example.com/master.m3u8|Referer=https://foo.com&user-agent=InlineAgent&origin=https://origin.com"
        val existing = mapOf("User-Agent" to "DefaultAgent", "cookie" to "sid=123")
        val (cleanUrl, headers) = InlineHeaderUrlParser.extractUrlAndInlineHeaders(raw, existing)
        assertEquals("https://example.com/master.m3u8", cleanUrl)
        assertEquals("InlineAgent", headers["User-Agent"])
        assertNull(headers["user-agent"])
        assertEquals("https://foo.com", headers["Referer"])
        assertEquals("https://origin.com", headers["Origin"])
        assertEquals("sid=123", headers["Cookie"])
    }

    @Test
    fun urlDecodingAndMalformedFallback() {
        val (cleanUrl, headers) = InlineHeaderUrlParser.extractUrlAndInlineHeaders(
            "https://example.com/v.mp4|X-Custom=a+b%20c&Bad=%zz&Empty=&NoEquals"
        )
        assertEquals("https://example.com/v.mp4", cleanUrl)
        assertEquals("a b c", headers["X-Custom"])
        assertEquals("%zz", headers["Bad"])
        assertNull(headers["Empty"])
    }

    @Test
    fun noInlinePartKeepsExistingCanonicalised() {
        val (cleanUrl, headers) = InlineHeaderUrlParser.extractUrlAndInlineHeaders(
            "  https://example.com/a b.mkv  ",
            mapOf(" referer " to " https://r.example ", " " to "x", "X-Blank" to " ")
        )
        assertEquals("https://example.com/a%20b.mkv", cleanUrl)
        assertEquals(mapOf("Referer" to "https://r.example"), headers)
    }
}
