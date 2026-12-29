package com.tavro.core.js

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginMemoryMeasureTest {

    @Test
    fun peakIsTheMaximumAcrossBoundarySamples() {
        val measure = PluginMemoryMeasure("official-one", isOfficial = true)
        measure.record(1_000L, 900L, 10L, 0L)
        measure.record(5_000L, 4_000L, 300L, 0L)
        measure.record(2_000L, 1_500L, 100L, 0L)

        assertEquals(3, measure.sampleCount)
        assertEquals(5_000L, measure.peakMallocBytes)
        assertEquals(4_000L, measure.peakUsedBytes)
        assertEquals(300L, measure.peakBinaryBytes)
        assertEquals(0L, measure.mallocLimitBytes)
    }

    @Test
    fun negativeReadingsAreClampedToZero() {
        val measure = PluginMemoryMeasure("p", isOfficial = false)
        measure.record(-1L, -2L, -3L, -4L)

        assertEquals(0L, measure.peakMallocBytes)
        assertEquals(0L, measure.peakUsedBytes)
        assertEquals(0L, measure.peakBinaryBytes)
        assertEquals(0L, measure.mallocLimitBytes)
    }

    @Test
    fun pluginIdIsSanitizedForLogSafety() {
        assertEquals("abc-1.2_x:y", PluginMemoryMeasure.sanitizePluginId("abc-1.2_x:y"))
        // Newlines, spaces and URL punctuation can never reach the log line.
        assertEquals(
            "evilhttps:x.exampleab",
            PluginMemoryMeasure.sanitizePluginId("evil\nhttps://x.example/a b"),
        )
        assertEquals("plugin", PluginMemoryMeasure.sanitizePluginId(""))
        assertEquals("plugin", PluginMemoryMeasure.sanitizePluginId("///"))
        assertEquals(64, PluginMemoryMeasure.sanitizePluginId("a".repeat(200)).length)
    }

    @Test
    fun summaryLineCarriesOnlyIdFlagAndNumbers() {
        val measure = PluginMemoryMeasure("third-party", isOfficial = false)
        measure.record(123L, 100L, 7L, 0L)
        val line = measure.summaryLine()

        assertTrue(line.startsWith("plugin=third-party official=false samples=1 "))
        assertTrue(line.contains("peakMallocBytes=123"))
        assertTrue(line.contains("peakUsedBytes=100"))
        assertTrue(line.contains("peakBinaryBytes=7"))
        assertTrue(line.contains("mallocLimitBytes=0"))
        assertTrue(line.contains("boundaryPeak=lower-bound"))
        assertFalse(line.contains("\n"))
    }
}
