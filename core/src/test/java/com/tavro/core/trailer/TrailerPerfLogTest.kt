package com.tavro.core.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerPerfLogTest {

    @Test
    fun `format carries event and duration`() {
        assertEquals(
            "event=resolve durationMs=123 cache=miss",
            TrailerPerfLog.format("resolve", 123L, "cache=miss"),
        )
    }

    @Test
    fun `format without detail has no trailing fields`() {
        assertEquals(
            "event=first_frame durationMs=0",
            TrailerPerfLog.format("first_frame", 0L),
        )
    }

    @Test
    fun `negative durations are clamped`() {
        assertEquals(
            "event=resolve durationMs=0",
            TrailerPerfLog.format("resolve", -5L),
        )
    }

    @Test
    fun `monotonic clock does not go backwards`() {
        val first = TrailerPerfLog.nowMs()
        val second = TrailerPerfLog.nowMs()
        assertTrue(second >= first)
    }
}
