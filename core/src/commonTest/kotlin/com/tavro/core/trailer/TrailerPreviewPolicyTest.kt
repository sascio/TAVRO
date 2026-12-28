// Moved to commonTest with dedup S0-2: same cases, JUnit -> kotlin.test.
// These pin the behaviour both platforms share; the iOS-only hardened
// host cases live in iosTest (Android keeps java.net.URI verbatim).
package com.tavro.core.trailer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrailerPreviewPolicyTest {
    @Test fun exactOfficialVideoIdsOnly() {
        val id = "dQw4w9WgXcQ"
        listOf(id, "https://www.youtube.com/watch?v=$id", "https://youtu.be/$id",
            "https://m.youtube.com/shorts/$id", "https://www.youtube-nocookie.com/embed/$id")
            .forEach { assertEquals(id, TrailerPreviewPolicy.youtubeId(it), it) }
        listOf(null, "", "https://example.com/watch?v=$id", "https://youtube.com.evil.test/watch?v=$id",
            "http://youtube.com/watch?v=$id", "https://youtube.com:8080/watch?v=$id",
            "https://a@youtube.com/watch?v=$id", "https://youtube.com/watch?v=$id&v=abcdefghijk",
            "https://youtube.com/watch?v=short").forEach { assertNull(TrailerPreviewPolicy.youtubeId(it), it) }
    }

    @Test fun requiresOptInForegroundOnlineAndMotionAllowed() {
        assertTrue(TrailerPreviewPolicy.mayPreview(true, true, true, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(false, true, true, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, false, true, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, true, false, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, true, true, true, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, true, true, false, true))
    }

    @Test fun playerRequiresFocusedFullyVisibleMinimumSize() {
        assertTrue(TrailerPreviewPolicy.canMount(true, true, true, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(false, true, true, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, false, true, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, true, false, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, true, true, 199, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, true, true, 360, 199))
    }

    @Test fun optionsDefaultOffAndPreserveSoundAndDelayWhenDisabled() {
        val defaults = TrailerPreviewSettings()
        assertFalse(defaults.enabled)
        assertFalse(defaults.startWithSound)
        assertEquals(0, defaults.delaySeconds)
        val active = defaults.copy(enabled = true, startWithSound = true, delaySeconds = 6)
        assertEquals(TrailerPreviewSettings(false, true, 6), active.copy(enabled = false).normalized())
        assertEquals(10, active.copy(delaySeconds = 15).normalized().delaySeconds)
        assertEquals(0, active.copy(delaySeconds = -2).normalized().delaySeconds)
    }

    @Test fun onlyExplicitSupportedMediaUrlsAreEligibleForNativePlayback() {
        val url = "https://media.example.org/trailer.mp4?signature=abc"
        assertEquals(url, TrailerPreviewPolicy.directMediaUrl(url))
        listOf("https://media.example.org/preview.m3u8", "https://media.example.org/video.webm",
            "https://media.example.org/manifest.mpd").forEach {
            assertEquals(it, TrailerPreviewPolicy.directMediaUrl(it))
        }
        listOf(null, "https://example.org/trailer", "https://youtube.com/watch?v=dQw4w9WgXcQ",
            "https://r1.googlevideo.com/video.mp4", "https://youtube.com/video.mp4",
            "http://media.example.org/trailer.mp4", "https://localhost/preview.mp4",
            "https://127.0.0.1/preview.mp4", "https://user@media.example.org/preview.mp4")
            .forEach { assertNull(TrailerPreviewPolicy.directMediaUrl(it), it) }
    }

    @Test fun officialYouTubeTrailerPreferredDirectRetainedAsFallback() {
        val official = TrailerPreviewCandidate("dQw4w9WgXcQ", "Official Trailer")
        val url = "https://media.example.org/trailer.mp4"
        // StreamBridge-style: YouTube extraction backend is primary even when
        // a direct catalog URL exists; the direct URL is kept as fallback for
        // when every YouTube candidate fails.
        assertEquals(
            TrailerPreviewSource.YouTube("dQw4w9WgXcQ", fallbackDirectUrls = listOf(url)),
            TrailerPreviewPolicy.select(listOf(official, TrailerPreviewCandidate(url, "Trailer")))
        )
        assertEquals(
            TrailerPreviewSource.YouTube("dQw4w9WgXcQ", fallbackDirectUrls = listOf(url)),
            TrailerPreviewPolicy.select(listOf(official, TrailerPreviewCandidate(url, "Teaser")))
        )
        assertNull(TrailerPreviewPolicy.select(listOf(TrailerPreviewCandidate("https://example.org"))))
    }

    @Test fun youtubeFallbackChainEndsAtDirectCandidates() {
        val first = "https://fixtures.example.org/first.mp4"
        val second = "https://fixtures.example.org/second.m3u8"
        val selected = TrailerPreviewPolicy.select(listOf(
            TrailerPreviewCandidate(first, "Trailer"),
            TrailerPreviewCandidate("https://youtu.be/dQw4w9WgXcQ", "Official Trailer"),
            TrailerPreviewCandidate(second, "Teaser"),
            TrailerPreviewCandidate("https://www.youtube.com/watch?v=abcdefghijk", "Trailer")
        )) as TrailerPreviewSource.YouTube
        assertEquals("dQw4w9WgXcQ", selected.videoId)
        assertEquals(listOf("abcdefghijk"), selected.fallbackVideoIds)
        assertEquals(listOf(first, second), selected.fallbackDirectUrls)
        val direct = requireNotNull(selected.directFallback())
        assertEquals(first, direct.url)
        assertEquals(listOf(second), direct.fallbackUrls)
    }
    @Test fun directFallbackRetainsRankedUniqueSupportedCandidates() {
        val first = "https://fixtures.example.org/first.mp4"
        val second = "https://fixtures.example.org/second.m3u8"
        val third = "https://fixtures.example.org/third.webm"
        val selected = TrailerPreviewPolicy.select(listOf(
            TrailerPreviewCandidate(third, "Teaser"),
            TrailerPreviewCandidate(first, "Official Trailer"),
            TrailerPreviewCandidate(second, "Trailer"),
            TrailerPreviewCandidate(second, "Trailer"),
            TrailerPreviewCandidate("https://r1.googlevideo.com/video.mp4", "Official Trailer"),
            TrailerPreviewCandidate("https://youtu.be/dQw4w9WgXcQ", "Trailer")
        )) as TrailerPreviewSource.Direct
        assertEquals(first, selected.url)
        assertEquals(listOf(second, third), selected.fallbackUrls)
        val afterFirst = requireNotNull(selected.next())
        assertEquals(second, afterFirst.url)
        val afterSecond = requireNotNull(afterFirst.next())
        assertEquals(third, afterSecond.url)
        assertNull(afterSecond.next())
    }

    @Test fun previewRespectsArtworkGeometryAndUserInteractions() {
        val official = TrailerPreviewCandidate("dQw4w9WgXcQ", "Official Trailer")
        val mirror = TrailerPreviewCandidate("abcdefghijk", "Trailer", "Fan upload")
        val direct = TrailerPreviewCandidate("https://example.org/preview.mp4", "Trailer")
        assertEquals(TrailerPreviewSource.YouTube("abcdefghijk"), TrailerPreviewPolicy.select(listOf(mirror)))
        assertTrue(TrailerPreviewPolicy.atSettledArtworkTop(2f, false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(3f, false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(0f, true))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(0f, false, true))
    }
}
