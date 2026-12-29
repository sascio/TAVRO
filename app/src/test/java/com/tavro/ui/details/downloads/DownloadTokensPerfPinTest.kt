package com.tavro.ui.details.downloads

import com.tavro.core.streams.StreamItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Behaviour pins for the compile-once regex slice in [DownloadTokens]:
 * the patterns moved to shared constants byte-identically, so every
 * result below must match the pre-slice inline-regex behaviour exactly.
 */
class DownloadTokensPerfPinTest {

    @Test
    fun extractResolution_numericBranches() {
        assertEquals("4K 2160p", DownloadTokens.extractResolution("2160p"))
        assertEquals("1440p", DownloadTokens.extractResolution("1440"))
        assertEquals("1080p", DownloadTokens.extractResolution("1080p"))
        assertEquals("720p", DownloadTokens.extractResolution("720p"))
        assertEquals("480p", DownloadTokens.extractResolution("480p"))
        assertEquals("360p", DownloadTokens.extractResolution("360p"))
        // Highest branch wins regardless of position in the string.
        assertEquals("4K 2160p", DownloadTokens.extractResolution("720p 2160p"))
    }

    @Test
    fun extractResolution_wordBranchesAndNoiseStrip() {
        assertEquals("4K 2160p", DownloadTokens.extractResolution("UHD"))
        assertEquals("4K 2160p", DownloadTokens.extractResolution("4KHDR"))
        assertEquals("1440p", DownloadTokens.extractResolution("2K"))
        assertEquals("1080p", DownloadTokens.extractResolution("FHD"))
        assertEquals("720p", DownloadTokens.extractResolution("HD"))
        assertEquals("480p", DownloadTokens.extractResolution("SD"))
        // Noise words are stripped before the word checks, so HDRIP alone
        // must not be read as HD.
        assertNull(DownloadTokens.extractResolution("HDRIP"))
        assertNull(DownloadTokens.extractResolution("CAM"))
        assertNull(DownloadTokens.extractResolution(null))
        assertNull(DownloadTokens.extractResolution("  "))
    }

    @Test
    fun extractResolution_fallbackAndSuffixOnly() {
        assertEquals("1080p", DownloadTokens.extractResolution(null, "source 1080p"))
        assertEquals("720p", DownloadTokens.extractResolution("unknown", "720p"))
        // No listed branch matches 540p, so the trimmed quality itself is
        // returned via the suffix pattern.
        assertEquals("540p", DownloadTokens.extractResolution(" 540p "))
    }

    @Test
    fun parseRuntimeMinutes_pins() {
        assertEquals(135, DownloadTokens.parseRuntimeMinutes("2h 15m"))
        assertEquals(45, DownloadTokens.parseRuntimeMinutes("45m"))
        assertEquals(120, DownloadTokens.parseRuntimeMinutes("120 min"))
        assertEquals(120, DownloadTokens.parseRuntimeMinutes(null))
        assertEquals(120, DownloadTokens.parseRuntimeMinutes("unknown"))
    }

    @Test
    fun parseStreamSize_pins() {
        val mb = DownloadTokens.parseStreamSize("1,234.5 MB")
        assertEquals(1234.5, mb.numericValue, 0.0)
        assertEquals("1234.50", mb.formattedNumeral)
        assertEquals("MB", mb.unit)

        val gb = DownloadTokens.parseStreamSize("~2 gb")
        assertEquals("2.00", gb.formattedNumeral)
        assertEquals("GB", gb.unit)

        val fallback = DownloadTokens.parseStreamSize(null, "3.50 GB")
        assertEquals("3.50", fallback.formattedNumeral)

        val unparseable = DownloadTokens.parseStreamSize("unknown")
        assertEquals(0.0, unparseable.numericValue, 0.0)
        assertEquals("0.00", unparseable.formattedNumeral)
        assertEquals("GB", unparseable.unit)
    }

    @Test
    fun getStableStreamKey_sanitizesAndDisambiguates() {
        val stream = StreamItem(
            name = "a b/c",
            title = "d:e",
            quality = "1080p",
            size = "1 GB",
            addonName = "Addon",
            addonId = ""
        )
        assertEquals(
            "unknown_a_b_c_d_e_1080p_1_GB",
            DownloadTokens.getStableStreamKey(stream)
        )
        assertEquals(
            "unknown_a_b_c_d_e_1080p_1_GB_2",
            DownloadTokens.getStableStreamKey(stream, disambiguationIndex = 2)
        )
    }

    @Test
    fun getStreamAccessibilityDescription_pins() {
        val direct = StreamItem(
            quality = "1080p",
            sourceName = "Source",
            addonName = "Addon",
            addonId = "addon"
        )
        assertEquals(
            "1080p, 2.00 gigabytes, direct via Source. Download",
            DownloadTokens.getStreamAccessibilityDescription(direct, "2.00 GB")
        )
    }
}
