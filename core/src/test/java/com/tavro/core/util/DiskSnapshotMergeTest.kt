package com.tavro.core.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

/**
 * Pins the startup snapshot merge contract: disk entries loaded
 * asynchronously fill gaps only, entries written after startup (before
 * the snapshot landed) are never overwritten by older disk values.
 */
class DiskSnapshotMergeTest {

    @Test
    fun `snapshot fills empty cache`() {
        val target = ConcurrentHashMap<String, String>()
        val added = mergeSnapshotEntries(target, mapOf("a" to "1", "b" to "2"))
        assertEquals(2, added)
        assertEquals(mapOf("a" to "1", "b" to "2"), target.toMap())
    }

    @Test
    fun `fresh entry written before snapshot lands wins`() {
        val target = ConcurrentHashMap(mapOf("a" to "fresh"))
        val added = mergeSnapshotEntries(target, mapOf("a" to "stale-disk", "b" to "2"))
        assertEquals(1, added)
        assertEquals("fresh", target["a"])
        assertEquals("2", target["b"])
    }

    @Test
    fun `empty snapshot adds nothing and keeps fresh entries`() {
        val target = ConcurrentHashMap(mapOf("a" to "fresh"))
        assertEquals(0, mergeSnapshotEntries(target, emptyMap()))
        assertEquals(mapOf("a" to "fresh"), target.toMap())
    }
}
