// Expert T round5 (sascio): K3 guard tests — pure PlayerViewModel helpers
// pinned to :app behaviour at e428e5c (see PlayerVmHelpers.kt header for
// source ranges/deltas). kotlin-test only. Compile UNVERIFIED.
package com.tavro.ui.player

import com.tavro.core.model.EpisodeItem
import com.tavro.core.model.StreamContainer
import com.tavro.core.model.StreamSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerVmHelpersTest {

    @Test
    fun labelAndSizeHelpers() {
        assertEquals("4K (2160p)", labelForHeight(2160))
        assertEquals("1080p (Full HD)", labelForHeight(1080))
        assertEquals("720p (HD)", labelForHeight(720))
        assertEquals("200p", labelForHeight(200))
        assertEquals(1.5, parseSizeToGb("1.5 GB")!!, 0.0001)
        assertEquals(0.5, parseSizeToGb("512 MB")!!, 0.0001)
        assertEquals(2048.0, parseSizeToGb("2 TB")!!, 0.0001)
        assertNull(parseSizeToGb(""))
        assertNull(parseSizeToGb("unknown"))
    }

    @Test
    fun episodeNavigationCrossesSeasons() {
        val eps = listOf(
            EpisodeItem("a", "E1", 1, 1, ""),
            EpisodeItem("b", "E2", 1, 2, ""),
            EpisodeItem("c", "E1", 2, 1, "")
        )
        assertEquals("b", findNextEpisode(eps, 1, 1)?.id)
        assertEquals("c", findNextEpisode(eps, 1, 2)?.id)
        assertNull(findNextEpisode(eps, 2, 1))
        assertEquals("b", findPrevEpisode(eps, 2, 1)?.id)
        assertEquals("a", findPrevEpisode(eps, 1, 2)?.id)
        assertNull(findPrevEpisode(eps, 1, 1))
    }

    @Test
    fun cleanAnimeTitleStripsTags() {
        assertEquals("Frieren", cleanAnimeTitle("Frieren [1080p] (2023)"))
        assertEquals("Show", cleanAnimeTitle("Show Season 2 1080p WEB-DL"))
    }

    @Test
    fun transportUrlHelpers() {
        assertEquals(3, extractFileIndex("magnet:?xt=urn:btih:abc&fileIdx=3"))
        assertEquals(0, extractFileIndex("https://x.test/a.mkv"))
        assertEquals(
            "https://x.com/a?a=1&b=2",
            normalizePlaybackUrl("HTTPS://X.com/A/?token=abc&b=2&a=1")
        )
        assertEquals("https://x.com/a", normalizePlaybackUrl("https://x.com/a/?token=abc"))
    }

    @Test
    fun serverHierarchyParsing() {
        assertEquals("A" to "B", parseServerHierarchy("ignored", "A", "B"))
        assertEquals("A" to "B", parseServerHierarchy("A › B", null, null))
        assertEquals("A" to "BB", parseServerHierarchy("A (BB)", null, null))
        // Shipped parenthetical rule needs a 2..32 char inner name, so
        // a single-char inner is not a sub-server (pinned as shipped).
        assertEquals("A (B)" to null, parseServerHierarchy("A (B)", null, null))
        // Transport-only parenthetical is not a sub-server.
        assertEquals("A (P2P)" to null, parseServerHierarchy("A (P2P)", null, null))
        assertEquals("A" to "B", parseServerHierarchy("A • B", null, null))
    }

    @Test
    fun streamTypeAndLanguageBadges() {
        assertEquals(
            "Adaptive HLS",
            resolveStreamTypeBadge(
                StreamSource(url = "x", container = StreamContainer.HLS, isAdaptive = true)
            )
        )
        assertEquals("P2P", resolveStreamTypeBadge(StreamSource(url = "x"), isTorrent = true))
        assertEquals("Direct MP4", resolveStreamTypeBadge(StreamSource(url = "x", streamType = "mp4")))
        assertNull(resolveStreamTypeBadge(StreamSource(url = "x")))
        assertEquals("[ENG/HIN]", formatCompactLanguageBadge(listOf("en", "hi"), null))
        assertEquals("[MULTI]", formatCompactLanguageBadge(listOf("multi"), null))
        assertEquals("[MULTI]", formatCompactLanguageBadge(listOf("en", "hi", "ja"), null))
        assertEquals("ENG", formatCompactLanguageBadge(emptyList(), "ENG"))
        assertNull(formatCompactLanguageBadge(listOf("und"), null))
    }

    @Test
    fun metadataExtractors() {
        assertEquals("REMUX", extractSourceType("Movie REMUX 2160p"))
        assertEquals("WEB-DL", extractSourceType("Movie WEB-DL"))
        assertEquals(listOf("10bit", "IMAX"), extractExtraTechnicalTags("10bit IMAX"))
        assertEquals("DV", extractHdrType("Dolby Vision HDR"))
        assertEquals("HDR10+", extractHdrType("HDR10+"))
        assertEquals("HEVC", extractCodec("x265"))
        assertEquals("AV1", extractCodec("AV1"))
        assertEquals("Atmos 7.1", extractAudioFormat("Atmos 7.1"))
        assertEquals("DDP 5.1", extractAudioFormat("DDP5.1"))
        assertEquals("AAC", extractAudioFormat("AAC"))
        assertTrue(extractIsCached("[RD+] Torrentio"))
        assertFalse(extractIsCached("plain source"))
        assertEquals("1.4 GB", extractSizeFromText("size 1.4 GiB"))
        assertEquals("Torrentio", extractAddonName("Torrentio • 1080p"))
        assertNull(extractAddonName("Unknown • 1080p"))
    }

    @Test
    fun resolutionMetaHelpers() {
        assertEquals(2160, parseResolutionHeightFromMeta("Movie 2160p"))
        assertEquals(1080, parseResolutionHeightFromMeta("Movie 1080p WEB"))
        // Brand noise stripped: 4KHDHub must not read as 4K.
        assertEquals(720, parseResolutionHeightFromMeta("4KHDHub 720p"))
        // Size units must not read as heights.
        assertEquals(0, parseResolutionHeightFromMeta("1440MB file"))
        assertEquals(900, parseResolutionHeightFromMeta("900p"))
        assertEquals(0, parseResolutionHeightFromMeta(""))
        assertEquals("720p", resolveAccurateResolutionBadge(1280, 720))
        // CinemaScope width threshold: 1920 wide reads 1080p despite 800 height.
        assertEquals("1080p", resolveAccurateResolutionBadge(1920, 800))
        assertEquals("4K", resolveAccurateResolutionBadge(3840, 1600))
        assertEquals("1080p", resolveAccurateResolutionBadge(0, 0, selectedQualityHeight = 1080))
        assertEquals("720p", resolveAccurateResolutionBadge(0, 0, fallbackMeta = "Movie 720p"))
        assertNull(resolveAccurateResolutionBadge(0, 0))
    }
}
