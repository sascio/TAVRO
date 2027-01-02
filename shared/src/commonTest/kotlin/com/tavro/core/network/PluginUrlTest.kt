// Addon/plugin metadata policy (sascio, 2026-12-31, expert BW round18). Compile UNVERIFIED; exact-head CI is gate.
// Verbatim move from :core commonMain @8946019, unwired: :app/:core stay sole owners until rewire deletes originals. No secret handling.
package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Pins the plugin URL-parts shape UrlBridge served from OkHttp
 * HttpUrl before Wave 6 (protocol colon, default-port elision,
 * pathname/search/hash), on the pure commonMain parser.
 */
class PluginUrlTest {

    @Test
    fun fullUrlParts() {
        val parts = parsePluginUrl("https://cdn.example.com:8443/a/b?x=1&y=2#frag")!!
        assertEquals("https:", parts.protocol)
        assertEquals("cdn.example.com:8443", parts.host)
        assertEquals("cdn.example.com", parts.hostname)
        assertEquals("8443", parts.port)
        assertEquals("/a/b", parts.pathname)
        assertEquals("?x=1&y=2", parts.search)
        assertEquals("#frag", parts.hash)
    }

    @Test
    fun defaultPortElidedAndBareHostPath() {
        val https = parsePluginUrl("https://example.com:443")!!
        assertEquals("example.com", https.host)
        assertEquals("", https.port)
        assertEquals("/", https.pathname)
        assertEquals("", https.search)
        assertEquals("", https.hash)
        val http = parsePluginUrl("http://example.com:80/a")!!
        assertEquals("", http.port)
        assertEquals("/a", http.pathname)
    }

    @Test
    fun caseUserinfoAndDotSegments() {
        val parts = parsePluginUrl("HTTPS://user:pass@CDN.Example.COM/a/../b/./c")!!
        assertEquals("https:", parts.protocol)
        assertEquals("cdn.example.com", parts.hostname)
        assertEquals("/b/c", parts.pathname)
    }

    @Test
    fun ipv6Host() {
        val parts = parsePluginUrl("http://[::1]:8080/x")!!
        assertEquals("::1", parts.hostname)
        assertEquals("8080", parts.port)
        assertEquals("/x", parts.pathname)
    }

    @Test
    fun spacesEncodedNotFailed() {
        val parts = parsePluginUrl("https://example.com/a b?q=hello world")!!
        assertEquals("/a%20b", parts.pathname)
        assertEquals("?q=hello%20world", parts.search)
    }

    @Test
    fun nonHttpAndGarbageReturnNull() {
        assertNull(parsePluginUrl("ftp://example.com/a"))
        assertNull(parsePluginUrl("example.com/a"))
        assertNull(parsePluginUrl(""))
        assertNull(parsePluginUrl("https://"))
        assertNull(parsePluginUrl("https://example.com:notaport/a"))
        assertNull(parsePluginUrl("https://example.com:99999/a"))
    }
}
