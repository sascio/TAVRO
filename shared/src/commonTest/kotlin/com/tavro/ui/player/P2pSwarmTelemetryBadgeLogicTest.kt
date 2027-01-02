// Expert BI round15 (sascio): pins formatP2pSpeedLabel to :core
// formatP2pSpeed semantics (P2pModels.kt L170-185), quirks included.
// kotlin-test only. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class P2pSwarmTelemetryBadgeLogicTest {

    @Test
    fun belowOneKibStaysRawBytesPerSecond() {
        assertEquals("0 B/s", formatP2pSpeedLabel(0L))
        assertEquals("512 B/s", formatP2pSpeedLabel(512L))
        assertEquals("1023 B/s", formatP2pSpeedLabel(1_023L))
        // App fall-through: negatives are not coerced.
        assertEquals("-5 B/s", formatP2pSpeedLabel(-5L))
    }

    @Test
    fun kibRangeRoundsToWholeKib() {
        assertEquals("1 KB/s", formatP2pSpeedLabel(1_024L))
        assertEquals("1 KB/s", formatP2pSpeedLabel(1_500L))
        assertEquals("2 KB/s", formatP2pSpeedLabel(1_536L))
        assertEquals("512 KB/s", formatP2pSpeedLabel(524_288L))
        // App quirk: just under 1 MiB still reads as KB/s.
        assertEquals("1024 KB/s", formatP2pSpeedLabel(1_048_575L))
    }

    @Test
    fun mibRangeKeepsOneDecimal() {
        assertEquals("1.0 MB/s", formatP2pSpeedLabel(1_048_576L))
        assertEquals("1.1 MB/s", formatP2pSpeedLabel(1_153_433L))
        assertEquals("1.5 MB/s", formatP2pSpeedLabel(1_572_864L))
        assertEquals("2.0 MB/s", formatP2pSpeedLabel(2_097_152L))
        assertEquals("10.0 MB/s", formatP2pSpeedLabel(10_485_760L))
        assertEquals("100.0 MB/s", formatP2pSpeedLabel(104_857_600L))
    }
}
