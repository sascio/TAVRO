package com.tavro.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlatformSeamsCommonTest {

    @Test
    fun wallClockIsSaneEpochMillis() {
        // After 2020-01-01 and monotonically non-decreasing across calls.
        val first = currentTimeMillis()
        val second = currentTimeMillis()
        assertTrue(first > 1_577_836_800_000L)
        assertTrue(second >= first)
    }

    @Test
    fun lockReturnsValueAndReleasesAfterException() {
        val lock = PlatformLock()
        assertEquals(42, lock.withLock { 42 })
        assertFailsWith<IllegalStateException> {
            lock.withLock { error("boom") }
        }
        // The lock must be usable again after the throwing block.
        assertEquals("ok", lock.withLock { "ok" })
    }
}
