package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pins the app data-source decisions extracted into
 * [EngineDataSourcePolicy] (sascio, expert DM round29): every case
 * mirrors a branch of ResponseHeaderOverridingDataSource /
 * DisguisedHlsDataSource / SanitizingDashManifestParser as shipped
 * in :app, including the quirks (ambiguous .m4s strips Content-Type,
 * stored token query is never downgraded, query-key compare is
 * case-sensitive).
 */
class EngineDataSourcePolicyTest {

    private fun decision(url: String, path: String, raw: String) =
        EngineDataSourcePolicy.responseHeaderContentType(url, path, raw)

    @Test
    fun subtitleUrlsAlwaysKeep() {
        assertEquals(
            ContentTypeDecision.Keep,
            decision("https://cdn.example/subs/en.vtt", "/subs/en.vtt", "text/html"),
        )
        assertEquals(
            ContentTypeDecision.Keep,
            decision("https://cdn.example/subtitles/42", "/subtitles/42", "image/png"),
        )
    }

    @Test
    fun legitMediaMimeKeeps() {
        assertEquals(
            ContentTypeDecision.Keep,
            decision("https://cdn.example/movie.mp4", "/movie.mp4", "video/mp4"),
        )
        assertEquals(
            ContentTypeDecision.Keep,
            decision("https://cdn.example/live.m3u8", "/live.m3u8", "application/vnd.apple.mpegurl"),
        )
    }

    @Test
    fun disguisedHlsAndDashManifestsAreReplaced() {
        assertEquals(
            ContentTypeDecision.Replace("application/vnd.apple.mpegurl"),
            decision("https://cdn.example/live.m3u8", "/live.m3u8", "text/html"),
        )
        assertEquals(
            ContentTypeDecision.Replace("application/dash+xml"),
            decision("https://cdn.example/manifest.mpd?token=x", "/manifest.mpd", "application/octet-stream"),
        )
        // .m4s is a segment, never a manifest, even with .mpd in the query.
        assertEquals(
            ContentTypeDecision.Remove,
            decision("https://cdn.example/seg.m4s?from=.mpd", "/seg.m4s", "application/octet-stream"),
        )
    }

    @Test
    fun tsAndMp4SegmentsAreReplaced() {
        assertEquals(
            ContentTypeDecision.Replace("video/mp2t"),
            decision("https://cdn.example/a", "/a", "image/jpeg"),
        )
        assertEquals(
            ContentTypeDecision.Replace("video/mp2t"),
            decision("https://cdn.example/segment-12", "/segment-12", "text/plain"),
        )
        // Bare /b is an fMP4 segment in shipped Case C, but with no
        // audio/video marker it falls into the ambiguous bucket:
        // Content-Type is stripped so the extractor sniffs moov/moof,
        // exactly like an ambiguous .m4s. It is NOT forced to video/mp4.
        assertEquals(
            ContentTypeDecision.Remove,
            decision("https://cdn.example/b", "/b", "image/jpeg"),
        )
        assertEquals(
            ContentTypeDecision.Replace("audio/mp4"),
            decision("https://cdn.example/audio/init-stream1.m4s", "/audio/init-stream1.m4s", "application/octet-stream"),
        )
        assertEquals(
            ContentTypeDecision.Replace("video/mp4"),
            decision("https://cdn.example/chunk-stream.m4s", "/chunk-stream.m4s", "application/octet-stream"),
        )
    }

    @Test
    fun ambiguousAndDisguisedSegmentsStripForSniffing() {
        assertEquals(
            ContentTypeDecision.Remove,
            decision("https://cdn.example/seg-0001.m4s", "/seg-0001.m4s", "application/octet-stream"),
        )
        assertEquals(
            ContentTypeDecision.Remove,
            decision("https://cdn.example/chunk.jpg", "/chunk.jpg", "image/jpeg"),
        )
        assertEquals(
            ContentTypeDecision.Remove,
            decision("https://cdn.example/chunk.js?x=1", "/chunk.js", "application/javascript"),
        )
    }

    @Test
    fun disguisedHlsHeaderOnlyForSegments() {
        assertEquals(
            ContentTypeDecision.Replace("video/mp2t"),
            EngineDataSourcePolicy.disguisedHlsContentType(
                "https://cdn.example/seg.png", "/seg.png", "image/png",
            ),
        )
        assertEquals(
            ContentTypeDecision.Keep,
            EngineDataSourcePolicy.disguisedHlsContentType(
                "https://cdn.example/live.m3u8", "/live.m3u8", "image/png",
            ),
        )
        assertEquals(
            ContentTypeDecision.Keep,
            EngineDataSourcePolicy.disguisedHlsContentType(
                "https://cdn.example/seg.m4s", "/seg.m4s", "image/png",
            ),
        )
        assertEquals(
            ContentTypeDecision.Keep,
            EngineDataSourcePolicy.disguisedHlsContentType(
                "https://cdn.example/seg.ts", "/seg.ts", "video/mp2t",
            ),
        )
    }

    @Test
    fun dashSanitizeEscapesAmpersandsAndNormalisesHev1() {
        val xml = """<MPD><BaseURL>https://cdn.example/v?a=1&Signature=x&amp;ok=1</BaseURL>""" +
            """<Representation codecs="hev1.1.6.L120"/></MPD>"""
        val sanitized = EngineDataSourcePolicy.sanitizeDashManifest(xml)
        assertTrue(sanitized.contains("a=1&amp;Signature=x&amp;ok=1"))
        assertTrue(sanitized.contains("""codecs="hvc1.1.6.L120""""))
        // Idempotent: a second pass changes nothing.
        assertEquals(sanitized, EngineDataSourcePolicy.sanitizeDashManifest(sanitized))
        assertTrue(EngineDataSourcePolicy.looksLikeDashManifest(xml))
        assertFalse(EngineDataSourcePolicy.looksLikeDashManifest("#EXTM3U"))
    }

    @Test
    fun tokenQueryAdoptionNeverDowngrades() {
        assertTrue(EngineDataSourcePolicy.isTokenQuery("token=abc&x=1"))
        assertTrue(EngineDataSourcePolicy.isTokenQuery("hdnts=exp=1~acl=/*"))
        assertFalse(EngineDataSourcePolicy.isTokenQuery("quality=high"))
        assertFalse(EngineDataSourcePolicy.isTokenQuery(null))

        assertTrue(EngineDataSourcePolicy.shouldAdoptMasterQuery(null, "token=abc"))
        assertTrue(EngineDataSourcePolicy.shouldAdoptMasterQuery("quality=high", "token=abc"))
        assertFalse(EngineDataSourcePolicy.shouldAdoptMasterQuery("token=abc", "quality=high"))
        assertFalse(EngineDataSourcePolicy.shouldAdoptMasterQuery("token=abc", null))
    }

    @Test
    fun appendQueryParametersSkipsExistingKeys() {
        assertEquals(
            "seg=1&token=abc",
            EngineDataSourcePolicy.appendQueryParameters("seg=1", "token=abc&seg=2"),
        )
        assertEquals(
            "token=abc",
            EngineDataSourcePolicy.appendQueryParameters(null, "token=abc"),
        )
        assertNull(EngineDataSourcePolicy.appendQueryParameters("token=old", "token=new"))
        // App quirk pinned: key comparison is case-sensitive.
        assertEquals(
            "Token=old&token=new",
            EngineDataSourcePolicy.appendQueryParameters("Token=old", "token=new"),
        )
    }

    @Test
    fun tsSyncOffsetFindsDecoyPrefix() {
        val probe = ByteArray(2048)
        // PNG-ish decoy prefix, then TS sync bytes 188 apart.
        probe[0] = 0x89.toByte(); probe[1] = 'P'.code.toByte()
        probe[16] = 0x47.toByte(); probe[16 + 188] = 0x47.toByte()
        assertEquals(16, EngineDataSourcePolicy.tsSyncOffset(probe, 2048, isExplicitFmp4 = false))
        // Explicit fMP4 is never probed.
        assertEquals(0, EngineDataSourcePolicy.tsSyncOffset(probe, 2048, isExplicitFmp4 = true))

        val ts = ByteArray(2048) { 0x47.toByte() }
        assertEquals(0, EngineDataSourcePolicy.tsSyncOffset(ts, 2048, isExplicitFmp4 = false))

        val playlist = "#EXTM3U\n#EXT-X-VERSION:3\n".encodeToByteArray()
        assertEquals(
            0,
            EngineDataSourcePolicy.tsSyncOffset(playlist, playlist.size, isExplicitFmp4 = false),
        )
        assertEquals(0, EngineDataSourcePolicy.tsSyncOffset(ByteArray(0), 0, isExplicitFmp4 = false))
    }

    @Test
    fun headerMergeIsCaseInsensitiveKeepingFirstKeyCasing() {
        val merged = EngineDataSourcePolicy.mergeHeadersCaseInsensitive(
            base = mapOf("Referer" to "https://a.example/", "X-Token" to "old"),
            overrides = mapOf("referer" to "https://b.example/"),
        )
        assertEquals("https://b.example/", merged["Referer"])
        assertEquals("old", merged["X-Token"])
        assertEquals(2, merged.size)
    }

    @Test
    fun mpvHeaderFieldsEscapeCommas() {
        assertEquals("", EngineDataSourcePolicy.mpvHttpHeaderFields(emptyMap()))
        assertEquals(
            "Referer: https://a.example/",
            EngineDataSourcePolicy.mpvHttpHeaderFields(mapOf("Referer" to "https://a.example/")),
        )
        val entry = "Accept: text/html,application/xhtml+xml"
        assertEquals(
            "\\%${entry.length}%$entry",
            EngineDataSourcePolicy.mpvHttpHeaderFields(
                mapOf("Accept" to "text/html,application/xhtml+xml"),
            ),
        )
    }

    @Test
    fun urlClassification() {
        assertTrue(EngineDataSourcePolicy.isHlsPlaylist("https://x.example/live.m3u8?t=1", "/live.m3u8"))
        assertTrue(EngineDataSourcePolicy.isHlsPlaylist("https://x.example/play?format=m3u8", "/play"))
        assertFalse(EngineDataSourcePolicy.isHlsPlaylist("https://x.example/seg.ts", "/seg.ts"))
        assertTrue(EngineDataSourcePolicy.isDashManifestRequest("https://x.example/m.mpd", "/m.mpd"))
        assertFalse(EngineDataSourcePolicy.isDashManifestRequest("https://x.example/s.m4s", "/s.m4s"))
    }
}
