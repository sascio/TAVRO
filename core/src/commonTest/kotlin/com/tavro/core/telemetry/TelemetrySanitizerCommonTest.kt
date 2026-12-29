package com.tavro.core.telemetry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TelemetrySanitizerCommonTest {

    @Test
    fun sanitizeRedactsSecretsAndPaths() {
        val cleaned = TelemetrySanitizer.sanitize(
            "user e@example.com Bearer abc.def-123 " +
                "https://x.example/watch?api_key=secret&ok=1 /data/user/0/com.example/files",
        )
        assertFalse(cleaned.contains("e@example.com"))
        assertFalse(cleaned.contains("abc.def-123"))
        assertFalse(cleaned.contains("secret"))
        assertFalse(cleaned.contains("/data/user/0"))
        assertTrue(cleaned.contains("[email-redacted]"))
        assertTrue(cleaned.contains("api_key=[redacted]"))
        assertTrue(cleaned.contains("/app/files"))
    }

    @Test
    fun sanitizeHandlesBlankAndTruncates() {
        assertEquals("", TelemetrySanitizer.sanitize(null))
        assertEquals("", TelemetrySanitizer.sanitize("   "))
        val truncated = TelemetrySanitizer.sanitize("a".repeat(100), maxLength = 10)
        assertEquals(10, truncated.length)
        assertTrue(truncated.endsWith("…"))
    }

    @Test
    fun routeNamesStripDynamicIds() {
        assertEquals("details", TelemetrySanitizer.sanitizeRouteName("details/movie/550?title=X"))
        assertEquals("player", TelemetrySanitizer.sanitizeRouteName("player/123"))
        assertEquals("settings/playback", TelemetrySanitizer.sanitizeRouteName("settings/playback"))
        assertEquals("discover", TelemetrySanitizer.sanitizeRouteName("recommender"))
        assertNull(TelemetrySanitizer.sanitizeRouteName(null))
        assertNull(TelemetrySanitizer.sanitizeRouteName("/?x=1"))
    }

    @Test
    fun breadcrumbRingDeduplicatesCapsAndClears() {
        CrashBreadcrumbTracker.clear()
        try {
            CrashBreadcrumbTracker.recordRoute("home")
            CrashBreadcrumbTracker.recordRoute("home")
            CrashBreadcrumbTracker.recordRoute("details/movie/1")
            assertEquals(listOf("home", "details"), CrashBreadcrumbTracker.snapshot())

            repeat(20) { CrashBreadcrumbTracker.record("screen$it") }
            val snapshot = CrashBreadcrumbTracker.snapshot()
            assertEquals(10, snapshot.size)
            assertEquals("screen19", snapshot.last())
        } finally {
            CrashBreadcrumbTracker.clear()
        }
        assertTrue(CrashBreadcrumbTracker.snapshot().isEmpty())
    }
}
