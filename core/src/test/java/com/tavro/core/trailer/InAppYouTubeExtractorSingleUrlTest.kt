package com.tavro.core.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InAppYouTubeExtractorSingleUrlTest {

    private val extractor = InAppYouTubeExtractor()

    @Test
    fun `single url mode uses the master playlist, not the best variant`() {
        val manifest = ManifestCandidate(
            client = "ios",
            priority = 2,
            manifestUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/index.m3u8",
            selectedVariantUrl = "https://manifest.googlevideo.com/api/manifest/hls_playlist/itag/137/index.m3u8",
            height = 1080,
            bandwidth = 4_000_000,
        )

        assertEquals(manifest.manifestUrl, extractor.selectSingleUrlManifest(manifest))
    }

    @Test
    fun `single url mode has no manifest when there is none or it is blank`() {
        assertNull(extractor.selectSingleUrlManifest(null))
        val blank = ManifestCandidate(
            client = "ios",
            priority = 2,
            manifestUrl = "  ",
            selectedVariantUrl = "https://example.com/variant.m3u8",
            height = 720,
            bandwidth = 1,
        )
        assertNull(extractor.selectSingleUrlManifest(blank))
    }

    @Test
    fun `blank input resolves to nothing without a network call`() = kotlinx.coroutines.runBlocking {
        assertNull(extractor.extractSingleUrl(""))
        assertNull(extractor.extractSingleUrl("   "))
        assertNull(TrailerPlaybackResolver.resolveSingleUrlFromYouTubeUrl(""))
    }
}

class InAppYouTubeExtractorFallbackTest {

    private val extractor = InAppYouTubeExtractor()

    private fun candidate(client: String, itag: Int, height: Int) = StreamCandidate(
        client = client,
        priority = 0,
        itag = itag,
        url = "https://rr1---sn.example.googlevideo.com/videoplayback?itag=$itag",
        score = height * 1_000_000_000.0,
        hasN = false,
        height = height,
        fps = 30,
        ext = "mp4",
    )

    @org.junit.Test
    fun `unprobed fallback returns token-free adaptive pair capped at hero height`() {
        val source = extractor.unprobedFallback(
            video = listOf(candidate("visionos", 137, 1080), candidate("visionos", 136, 720)),
            audio = listOf(candidate("visionos", 140, 0)),
            progressive = emptyList(),
            maxHeight = 720,
        )
        org.junit.Assert.assertNotNull(source)
        org.junit.Assert.assertTrue(source!!.videoUrl.contains("itag=136"))
        org.junit.Assert.assertTrue(source.audioUrl!!.contains("itag=140"))
    }

    @org.junit.Test
    fun `unprobed fallback uses muxed progressive when no adaptive pair`() {
        val source = extractor.unprobedFallback(
            video = emptyList(),
            audio = emptyList(),
            progressive = listOf(candidate("android_vr", 18, 360)),
        )
        org.junit.Assert.assertNotNull(source)
        org.junit.Assert.assertTrue(source!!.videoUrl.contains("itag=18"))
        org.junit.Assert.assertNull(source.audioUrl)
    }
}

class TrailerPlaybackResolverCacheTest {

    @org.junit.Test
    fun `blank prefetch and invalidate are safe no-ops`() = kotlinx.coroutines.runBlocking {
        TrailerPlaybackResolver.prefetch("")
        TrailerPlaybackResolver.prefetch("   ")
        TrailerPlaybackResolver.invalidateCache("https://www.youtube.com/watch?v=abcdefghijk")
        TrailerPlaybackResolver.clearCache()
        org.junit.Assert.assertNull(
            TrailerPlaybackResolver.resolveFromYouTubeUrl("", maxHeight = 720)
        )
    }
}
