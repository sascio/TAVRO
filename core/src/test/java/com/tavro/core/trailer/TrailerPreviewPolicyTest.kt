package com.tavro.core.trailer

import org.junit.Assert.*
import org.junit.Test

class TrailerPreviewPolicyTest {
    @Test fun exactOfficialVideoIdsOnly() {
        val id = "dQw4w9WgXcQ"
        listOf(id, "https://www.youtube.com/watch?v=$id", "https://youtu.be/$id",
            "https://m.youtube.com/shorts/$id", "https://www.youtube-nocookie.com/embed/$id")
            .forEach { assertEquals(it, id, TrailerPreviewPolicy.youtubeId(it)) }
        listOf(null, "", "https://example.com/watch?v=$id", "https://youtube.com.evil.test/watch?v=$id",
            "http://youtube.com/watch?v=$id", "https://youtube.com:8080/watch?v=$id",
            "https://a@youtube.com/watch?v=$id", "https://youtube.com/watch?v=$id&v=abcdefghijk",
            "https://youtube.com/watch?v=short").forEach { assertNull(it, TrailerPreviewPolicy.youtubeId(it)) }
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
            .forEach { assertNull(it, TrailerPreviewPolicy.directMediaUrl(it)) }
    }

    @Test fun explicitNativeTrailerPreferredButTeaserDoesNotReplaceOfficialTrailer() {
        val official = TrailerPreviewCandidate("dQw4w9WgXcQ", "Official Trailer")
        val url = "https://media.example.org/trailer.mp4"
        assertEquals(TrailerPreviewSource.Direct(url), TrailerPreviewPolicy.select(listOf(
            official, TrailerPreviewCandidate(url, "Trailer"))))
        assertEquals(TrailerPreviewSource.YouTube("dQw4w9WgXcQ"), TrailerPreviewPolicy.select(listOf(
            official, TrailerPreviewCandidate(url, "Teaser"))))
        assertNull(TrailerPreviewPolicy.select(listOf(TrailerPreviewCandidate("https://example.org"))))
    }
    @Test fun previewRespectsArtworkGeometryAndUserInteractions() {
        val home = TrailerPreviewPolicy.officialArtworkGeometry(360f, 100f, 94f, 220f)
        assertEquals(202.5f, home.artwork, 0f)
        assertEquals(94f, home.artworkTop, 0f)
        assertEquals(296.5f, home.artworkBottom, 0f)
        assertEquals(home.artworkBottom + 220f, home.totalHeight, 0f)
        val details = TrailerPreviewPolicy.officialArtworkGeometry(360f, 100f, 60f, 0f)
        assertEquals(202.5f, details.artwork, 0f)
        assertEquals(60f, details.artworkTop, 0f)
        assertEquals(details.artworkBottom, details.totalHeight, 0f)
        assertEquals(200f, TrailerPreviewPolicy.officialArtworkHeight(320f, 200f), 0f)
        assertEquals(0f, TrailerPreviewPolicy.officialArtworkHeight(0f, 200f), 0f)
        assertTrue(TrailerPreviewPolicy.atSettledArtworkTop(2f, false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(3f, false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(0f, true))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(0f, false, true))
    }
}
