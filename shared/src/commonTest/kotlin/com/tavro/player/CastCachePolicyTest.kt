// Expert EJ round33 (sascio): pins app cast/cache/chunk decisions.
package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CastCachePolicyTest {

    @Test
    fun ssdpQueryAndHeaders() {
        val q = CastCachePolicy.ssdpSearchQuery(
            "urn:schemas-upnp-org:device:MediaRenderer:1"
        )
        assertTrue(q.startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue(q.contains("ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"))
        val resp = "HTTP/1.1 200 OK\r\nLOCATION: http://192.168.1.9:80/desc.xml\r\n" +
            "SERVER: Linux UPnP/1.0 TV\r\n\r\n"
        assertEquals(
            "http://192.168.1.9:80/desc.xml",
            CastCachePolicy.ssdpLocation(resp, "192.168.1.9")
        )
        assertEquals(
            "Linux UPnP/1.0 TV", CastCachePolicy.ssdpServerName(resp, "192.168.1.9")
        )
        assertEquals(
            "http://10.0.0.2", CastCachePolicy.ssdpLocation("", "10.0.0.2")
        )
        assertEquals(
            "Smart TV (10.0.0.2)", CastCachePolicy.ssdpServerName("", "10.0.0.2")
        )
    }

    @Test
    fun mergeDiscoveredAppRules() {
        val plain = CastCachePolicy.discoveredDevice(
            "10.0.0.2", "http://10.0.0.2", null, "TV", null
        )
        assertEquals("UPnP / Smart TV", plain.deviceType)
        assertEquals("10.0.0.2::http://10.0.0.2", plain.id)
        val withControl = plain.copy(
            deviceType = "DLNA Renderer", controlUrl = "http://10.0.0.2/ctl"
        )
        val one = CastCachePolicy.mergeDiscovered(emptyList(), plain)
        assertEquals(listOf(plain), one)
        // Known ip without control URL: unchanged, same instance.
        assertTrue(CastCachePolicy.mergeDiscovered(one, plain) === one)
        // Known ip gaining a control URL replaces the plain entry.
        assertEquals(
            listOf(withControl), CastCachePolicy.mergeDiscovered(one, withControl)
        )
        // Already has control: a later sighting does not replace it.
        val settled = listOf(withControl)
        assertTrue(CastCachePolicy.mergeDiscovered(settled, withControl) === settled)
        assertTrue(
            CastCachePolicy.ssdpAlreadySeen(one, "10.0.0.2", "http://10.0.0.2")
        )
        assertFalse(CastCachePolicy.ssdpAlreadySeen(one, "10.0.0.2", "http://x"))
    }

    @Test
    fun upnpDescriptionParse() {
        val xml = """
            <root><device><friendlyName> Living &amp; Room TV </friendlyName>
            <serviceList>
            <service><serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
            <controlURL>/rc</controlURL></service>
            <service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
            <controlURL> /avt?x=1&amp;y=2 </controlURL></service>
            </serviceList></device></root>
        """.trimIndent()
        val (name, raw) = CastCachePolicy.parseUpnpDescription(xml)
        assertEquals("Living & Room TV", name)
        // Raw stays escaped; the actual unescapes while resolving.
        assertEquals("/avt?x=1&amp;y=2", raw)
        assertEquals(null to null, CastCachePolicy.parseUpnpDescription("  "))
        assertTrue(CastCachePolicy.isHttpLocation("HTTP://tv/desc"))
        assertFalse(CastCachePolicy.isHttpLocation("ftp://tv/desc"))
    }

    @Test
    fun soapBodiesAndProtocolInfo() {
        assertEquals(
            "http-get:*:application/x-mpegURL:*",
            CastCachePolicy.dlnaProtocolInfo("https://cdn.example.com/a.M3U8?t=1")
        )
        assertEquals(
            "http-get:*:application/dash+xml:*",
            CastCachePolicy.dlnaProtocolInfo("https://cdn.example.com/a.mpd")
        )
        assertEquals(
            "http-get:*:video/mp4:*",
            CastCachePolicy.dlnaProtocolInfo("https://cdn.example.com/a.mkv")
        )
        val body = CastCachePolicy.setAvTransportUriBody(
            "https://cdn.example.com/a.mp4?x=1&y=<2>", ""
        )
        assertTrue(body.contains("<CurrentURI>https://cdn.example.com/a.mp4?x=1&amp;y=&lt;2&gt;</CurrentURI>"))
        // Blank title falls back, and DIDL is escaped as a whole.
        assertTrue(body.contains("&lt;dc:title&gt;Tavro Stream&lt;/dc:title&gt;"))
        assertTrue(CastCachePolicy.playBody().contains("<Speed>1</Speed>"))
        assertTrue(CastCachePolicy.stopBody().contains("<u:Stop "))
        assertEquals(
            "urn:schemas-upnp-org:service:AVTransport:1#Play",
            CastCachePolicy.soapAction("Play")
        )
    }

    @Test
    fun xmlEscapeUnescapeQuirks() {
        assertEquals(
            "&amp;&lt;&gt;&quot;&apos;", CastCachePolicy.xmlEscape("&<>\"'")
        )
        // &amp; unescapes first in the app: double-escaped becomes raw.
        assertEquals("<", CastCachePolicy.xmlUnescape("&amp;lt;"))
        assertEquals("a&b", CastCachePolicy.xmlUnescape("a&amp;b"))
    }

    @Test
    fun localOnlyUrl() {
        assertTrue(CastCachePolicy.isLocalOnlyUrl("http://127.0.0.1:8080/a.m3u8"))
        assertTrue(CastCachePolicy.isLocalOnlyUrl("http://127.5.0.9/a"))
        assertTrue(CastCachePolicy.isLocalOnlyUrl("http://localhost/a"))
        assertTrue(CastCachePolicy.isLocalOnlyUrl("http://[::1]:9000/a"))
        assertTrue(CastCachePolicy.isLocalOnlyUrl("file:///sdcard/a.mp4"))
        assertTrue(CastCachePolicy.isLocalOnlyUrl("/sdcard/a.mp4"))
        assertFalse(CastCachePolicy.isLocalOnlyUrl("https://cdn.example.com/a.mp4"))
        assertFalse(CastCachePolicy.isLocalOnlyUrl(null))
        assertFalse(CastCachePolicy.isLocalOnlyUrl("  "))
        // Underscore host: URI.host is null in the app, so not local.
        assertFalse(CastCachePolicy.isLocalOnlyUrl("http://my_host.local/a"))
        assertFalse(CastCachePolicy.isLocalOnlyUrl("not a url"))
    }

    @Test
    fun cacheSizeCoerce() {
        assertEquals(
            CastCachePolicy.CACHE_MIN_BYTES,
            CastCachePolicy.coerceCacheSizeBytes(1L)
        )
        assertEquals(
            CastCachePolicy.CACHE_MAX_BYTES,
            CastCachePolicy.coerceCacheSizeBytes(Long.MAX_VALUE)
        )
        assertEquals(
            CastCachePolicy.CACHE_DEFAULT_BYTES,
            CastCachePolicy.coerceCacheSizeBytes(CastCachePolicy.CACHE_DEFAULT_BYTES)
        )
        assertEquals("stream_cache", CastCachePolicy.CACHE_DIR_NAME)
    }

    @Test
    fun youtubeChunkPlanAndAdvance() {
        assertTrue(
            CastCachePolicy.isYouTubeStreamHost("rr1---sn.googlevideo.com")
        )
        assertFalse(CastCachePolicy.isYouTubeStreamHost("example.com"))
        val unknown = CastCachePolicy.chunkPlan(0L, -1L)
        assertEquals("0-10485759", unknown.rangeValue)
        assertEquals(-1L, unknown.reportedLength)
        // Known total smaller than a chunk: end clamps to the stream.
        val tail = CastCachePolicy.chunkPlan(100L, 50L)
        assertEquals("100-149", tail.rangeValue)
        assertEquals(50L, tail.reportedLength)
        // Short chunk means the stream ended early.
        assertEquals(
            CastCachePolicy.ChunkAdvance.EndOfInput,
            CastCachePolicy.advanceChunk(0L, 99L, 40L, -1L)
        )
        assertEquals(
            CastCachePolicy.ChunkAdvance.Next(100L, -1L),
            CastCachePolicy.advanceChunk(0L, 99L, 100L, -1L)
        )
        assertEquals(
            CastCachePolicy.ChunkAdvance.Next(100L, 150L),
            CastCachePolicy.advanceChunk(0L, 99L, 100L, 250L)
        )
        // Full final chunk exhausts the known total.
        assertEquals(
            CastCachePolicy.ChunkAdvance.EndOfInput,
            CastCachePolicy.advanceChunk(100L, 149L, 50L, 50L)
        )
    }
}
