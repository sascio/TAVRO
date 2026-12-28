package com.tavro.core.trailer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Mirrors the Android TrailerPreviewPolicyTest cases that the first spike
 * test file did not carry over: candidate selection scoring, fallback
 * chains, preview gating, and settings normalization. Selection is the
 * behaviour the iOS hero player will depend on, so it must be pinned in
 * common code, not only on Android.
 */
class TrailerPreviewPolicySharedTest {

    @Test
    fun youtubeIdRejectsLookalikeHostsAndAmbiguousParams() {
        val id = "dQw4w9WgXcQ"
        assertEquals(id, TrailerPreviewPolicy.youtubeId("https://m.youtube.com/shorts/$id"))
        assertEquals(id, TrailerPreviewPolicy.youtubeId("https://www.youtube.com/watch?t=42&v=$id"))
        assertEquals(id, TrailerPreviewPolicy.youtubeId("https://youtu.be/$id?si=share-token"))
        // Scheme and host case do not matter.
        assertEquals(id, TrailerPreviewPolicy.youtubeId("HTTPS://WWW.YOUTUBE.COM/watch?v=$id"))
        listOf(
            null,
            "",
            "   ",
            "https://example.com/watch?v=$id",
            "https://youtube.com.evil.test/watch?v=$id",
            "https://music.youtube.com/watch?v=$id",
            // nocookie host is embed-only, never watch/shorts.
            "https://www.youtube-nocookie.com/watch?v=$id",
            "https://youtube-nocookie.com/embed/$id",
            // Duplicate v params are ambiguous: reject rather than guess.
            "https://youtube.com/watch?v=$id&v=abcdefghijk",
            "https://youtube.com/watch?v=short",
            "https://youtube.com/watch",
            "https://youtu.be/",
            "not a url at all",
        ).forEach { assertNull(TrailerPreviewPolicy.youtubeId(it), "expected null for $it") }
    }

    @Test
    fun directMediaUrlAcceptsManifestsAndSignedUrlsOnly() {
        val signed = "https://media.example.org/trailer.mp4?signature=abc"
        assertEquals(signed, TrailerPreviewPolicy.directMediaUrl(signed))
        listOf(
            "https://media.example.org/preview.m3u8",
            "https://media.example.org/video.webm",
            "https://media.example.org/manifest.mpd",
            "https://media.example.org/TRAILER.MP4",
        ).forEach { assertEquals(it, TrailerPreviewPolicy.directMediaUrl(it)) }
        listOf(
            null,
            "",
            "https://example.org/trailer",
            // Extension only in the query string is not a media path.
            "https://example.org/page?file=trailer.mp4",
            "https://example.org/trailer.mp4/",
            "https://r1.googlevideo.com/video.mp4",
            "https://i.ytimg.com/video.mp4",
            "https://sub.youtube-nocookie.com/video.mp4",
            "https://media.example.local/preview.mp4",
            "https://127.0.0.1/preview.mp4",
            "https://[::1]/preview.mp4",
            "https://user@media.example.org/preview.mp4",
        ).forEach { assertNull(TrailerPreviewPolicy.directMediaUrl(it), "expected null for $it") }
    }

    /**
     * Characterization of the hand-rolled spike URL parser where it diverges
     * from the Android java.net.URI original. These pin current behaviour so
     * the conversion-phase swap to a proper KMP URL type flips them
     * consciously instead of silently. They are not claims that the current
     * answer is the desired one.
     */
    @Test
    fun knownParserDivergencesFromJavaUri() {
        // URI.getHost() is null for underscore/unicode hosts (Android
        // rejects); the spike parser accepts both.
        assertEquals(
            "https://my_host.example.com/trailer.mp4",
            TrailerPreviewPolicy.directMediaUrl("https://my_host.example.com/trailer.mp4"),
        )
        assertEquals(
            "https://münchen.example/trailer.mp4",
            TrailerPreviewPolicy.directMediaUrl("https://münchen.example/trailer.mp4"),
        )
        // URI parses :0443 as port 443 and an empty port as absent (Android
        // accepts); the spike parser only accepts the literal ":443".
        assertNull(TrailerPreviewPolicy.youtubeId("https://www.youtube.com:0443/watch?v=dQw4w9WgXcQ"))
        assertNull(TrailerPreviewPolicy.youtubeId("https://www.youtube.com:/watch?v=dQw4w9WgXcQ"))
        // URI.getPath() percent-decodes, so trailer%2Emp4 looks like .mp4 on
        // Android; the spike parser sees the raw path and rejects.
        assertNull(TrailerPreviewPolicy.directMediaUrl("https://cdn.example.com/trailer%2Emp4"))
        // Backslash in the path is illegal for URI (Android rejects); the
        // spike parser only validates the authority, so this passes.
        assertEquals(
            "https://cdn.example.com/a\\b.mp4",
            TrailerPreviewPolicy.directMediaUrl("https://cdn.example.com/a\\b.mp4"),
        )
    }

    @Test
    fun selectPrefersOfficialYouTubeAndKeepsDirectAsFallback() {
        val official = TrailerPreviewCandidate("dQw4w9WgXcQ", "Official Trailer")
        val url = "https://media.example.org/trailer.mp4"
        assertEquals(
            TrailerPreviewSource.YouTube("dQw4w9WgXcQ", fallbackDirectUrls = listOf(url)),
            TrailerPreviewPolicy.select(listOf(official, TrailerPreviewCandidate(url, "Trailer"))),
        )
        assertEquals(
            TrailerPreviewSource.YouTube("dQw4w9WgXcQ", fallbackDirectUrls = listOf(url)),
            TrailerPreviewPolicy.select(listOf(official, TrailerPreviewCandidate(url, "Teaser"))),
        )
        assertNull(TrailerPreviewPolicy.select(emptyList()))
        assertNull(TrailerPreviewPolicy.select(listOf(TrailerPreviewCandidate("https://example.org"))))
        assertNull(TrailerPreviewPolicy.select(listOf(TrailerPreviewCandidate(null, "Trailer"))))
    }

    @Test
    fun selectPenalizesFanMadeAndUnofficialLabels() {
        val fan = TrailerPreviewCandidate("abcdefghijk", "Trailer", "Fan-made upload")
        val teaser = TrailerPreviewCandidate("dQw4w9WgXcQ", "Teaser")
        // A lone fan upload is still better than nothing.
        assertEquals(
            TrailerPreviewSource.YouTube("abcdefghijk"),
            TrailerPreviewPolicy.select(listOf(fan)),
        )
        // But any official-ish candidate outranks it, even a teaser.
        assertEquals(
            TrailerPreviewSource.YouTube("dQw4w9WgXcQ", fallbackVideoIds = listOf("abcdefghijk")),
            TrailerPreviewPolicy.select(listOf(fan, teaser)),
        )
        val concept = TrailerPreviewCandidate("abcdefghijk", "Concept Trailer")
        val clip = TrailerPreviewCandidate("dQw4w9WgXcQ", "Clip")
        assertEquals(
            TrailerPreviewSource.YouTube("dQw4w9WgXcQ", fallbackVideoIds = listOf("abcdefghijk")),
            TrailerPreviewPolicy.select(listOf(concept, clip)),
        )
    }

    @Test
    fun youtubeFallbackChainEndsAtDirectCandidates() {
        val first = "https://fixtures.example.org/first.mp4"
        val second = "https://fixtures.example.org/second.m3u8"
        val selected = TrailerPreviewPolicy.select(
            listOf(
                TrailerPreviewCandidate(first, "Trailer"),
                TrailerPreviewCandidate("https://youtu.be/dQw4w9WgXcQ", "Official Trailer"),
                TrailerPreviewCandidate(second, "Teaser"),
                TrailerPreviewCandidate("https://www.youtube.com/watch?v=abcdefghijk", "Trailer"),
            ),
        ) as TrailerPreviewSource.YouTube
        assertEquals("dQw4w9WgXcQ", selected.videoId)
        assertEquals(listOf("abcdefghijk"), selected.fallbackVideoIds)
        assertEquals(listOf(first, second), selected.fallbackDirectUrls)
        val direct = requireNotNull(selected.directFallback())
        assertEquals(first, direct.url)
        assertEquals(listOf(second), direct.fallbackUrls)
    }

    @Test
    fun directFallbackRetainsRankedUniqueSupportedCandidates() {
        val first = "https://fixtures.example.org/first.mp4"
        val second = "https://fixtures.example.org/second.m3u8"
        val third = "https://fixtures.example.org/third.webm"
        val selected = TrailerPreviewPolicy.select(
            listOf(
                TrailerPreviewCandidate(third, "Teaser"),
                TrailerPreviewCandidate(first, "Official Trailer"),
                TrailerPreviewCandidate(second, "Trailer"),
                TrailerPreviewCandidate(second, "Trailer"),
                TrailerPreviewCandidate("https://r1.googlevideo.com/video.mp4", "Official Trailer"),
                TrailerPreviewCandidate("https://youtu.be/dQw4w9WgXcQ", "Trailer"),
            ),
        ) as TrailerPreviewSource.Direct
        assertEquals(first, selected.url)
        assertEquals(listOf(second, third), selected.fallbackUrls)
        val afterFirst = requireNotNull(selected.next())
        assertEquals(second, afterFirst.url)
        val afterSecond = requireNotNull(afterFirst.next())
        assertEquals(third, afterSecond.url)
        assertNull(afterSecond.next())
        assertNull(TrailerPreviewSource.YouTube("dQw4w9WgXcQ").directFallback())
    }

    @Test
    fun mayPreviewRequiresOptInForegroundOnlineAndMotionAllowed() {
        assertTrue(TrailerPreviewPolicy.mayPreview(true, true, true, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(false, true, true, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, false, true, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, true, false, false, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, true, true, true, false))
        assertFalse(TrailerPreviewPolicy.mayPreview(true, true, true, false, true))
    }

    @Test
    fun canMountRequiresFocusedFullyVisibleMinimumSize() {
        assertTrue(TrailerPreviewPolicy.canMount(true, true, true, 360, 203))
        assertTrue(TrailerPreviewPolicy.canMount(true, true, true, 200, 200))
        assertFalse(TrailerPreviewPolicy.canMount(false, true, true, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, false, true, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, true, false, 360, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, true, true, 199, 203))
        assertFalse(TrailerPreviewPolicy.canMount(true, true, true, 360, 199))
    }

    @Test
    fun atSettledArtworkTopRespectsGeometryAndTouch() {
        assertTrue(TrailerPreviewPolicy.atSettledArtworkTop(0f, scrolling = false))
        assertTrue(TrailerPreviewPolicy.atSettledArtworkTop(2f, scrolling = false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(3f, scrolling = false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(-1f, scrolling = false))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(0f, scrolling = true))
        assertFalse(TrailerPreviewPolicy.atSettledArtworkTop(0f, scrolling = false, touching = true))
    }

    @Test
    fun settingsDefaultOffAndDelayClamps() {
        val defaults = TrailerPreviewSettings()
        assertFalse(defaults.enabled)
        assertFalse(defaults.startWithSound)
        assertEquals(0, defaults.delaySeconds)
        val active = defaults.copy(enabled = true, startWithSound = true, delaySeconds = 6)
        // Disabling keeps sound/delay for when it is turned back on.
        assertEquals(TrailerPreviewSettings(false, true, 6), active.copy(enabled = false).normalized())
        assertEquals(10, active.copy(delaySeconds = 15).normalized().delaySeconds)
        assertEquals(0, active.copy(delaySeconds = -2).normalized().delaySeconds)
    }
}
