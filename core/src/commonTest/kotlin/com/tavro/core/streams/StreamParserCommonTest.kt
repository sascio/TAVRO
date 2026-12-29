package com.tavro.core.streams

import com.tavro.core.model.StreamContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StreamParserCommonTest {

    @Test
    fun parsesDirectStreamWithProxyHeaders() {
        val payload = """
            {"streams":[{
              "name":"Addon 1080p","title":"Movie.2024.1080p.WEB-DL.mkv 👤 12 💾 2.5 GB",
              "url":"https://cdn.example/movie.mkv",
              "behaviorHints":{"proxyHeaders":{"request":{"Referer":"https://ref.example"}}}
            }]}
        """.trimIndent()
        val items = StreamParser.parse(payload, "TestAddon", "test.addon")
        assertEquals(1, items.size)
        val item = items[0]
        assertEquals("https://cdn.example/movie.mkv", item.url)
        assertEquals("1080p FHD", item.quality)
        assertEquals(StreamContainer.MKV, item.container)
        assertEquals(12, item.seeders)
        assertEquals("2.5 GB", item.size)
        assertEquals("https://ref.example", item.headers["Referer"])
    }

    @Test
    fun magnetTrackersAreUrlEncoded() {
        val payload = """
            {"streams":[{
              "name":"Torrent 2160p","infoHash":"abc123",
              "sources":["tracker:udp://tracker.example:1337/announce"]
            }]}
        """.trimIndent()
        val item = StreamParser.parse(payload, "Torrentio", "com.stremio.torrentio.addon").single()
        assertEquals(StreamContainer.P2P, item.container)
        assertTrue(item.magnetUrl!!.startsWith("magnet:?xt=urn:btih:abc123&tr="))
        // URLEncoder semantics via the common urlEncodeUtf8 seam.
        assertTrue(item.magnetUrl.contains("udp%3A%2F%2Ftracker.example%3A1337%2Fannounce"))
    }

    @Test
    fun malformedAndEmptyPayloads() {
        assertEquals(emptyList(), StreamParser.parse("not json", "A", "a"))
        assertEquals(emptyList(), StreamParser.parse("""{"streams":[]}""", "A", "a"))
        assertEquals(emptyList(), StreamParser.parse("""{"streams":[{"name":"no url"}]}""", "A", "a"))
    }

    @Test
    fun detectContainerMatrix() {
        assertEquals("m3u8" to StreamContainer.HLS, StreamParser.detectContainer("https://x.example/live.m3u8?tok=1", null))
        assertEquals("mpd" to StreamContainer.DASH, StreamParser.detectContainer(null, "movie.mpd"))
        assertEquals("mp4" to StreamContainer.MP4, StreamParser.detectContainer("https://x.example/v.mp4", null))
        assertEquals("auto" to StreamContainer.AUTO, StreamParser.detectContainer("https://x.example/watch", null))
    }
}
