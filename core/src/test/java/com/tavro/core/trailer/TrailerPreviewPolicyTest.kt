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

}
