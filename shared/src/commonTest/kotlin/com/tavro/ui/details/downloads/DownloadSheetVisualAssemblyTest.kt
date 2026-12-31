// TAVRO expert-GB round47 (sascio): pure derivation tests, compile UNVERIFIED.
package com.tavro.ui.details.downloads

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DownloadSheetVisualAssemblyTest {

    @Test
    fun heroPillLabelsVerbatim() {
        assertEquals("Download", downloadHeroPillLabel(StreamDownloadState.IDLE))
        assertEquals("Starting…", downloadHeroPillLabel(StreamDownloadState.STARTING))
        assertEquals("Added", downloadHeroPillLabel(StreamDownloadState.ADDED))
    }

    @Test
    fun rowTorrentMetaLabel() {
        assertEquals("seeds · Torrentio", downloadRowTorrentMetaLabel("Torrentio"))
        assertEquals("seeds", downloadRowTorrentMetaLabel(""))
        assertEquals("seeds", downloadRowTorrentMetaLabel("  "))
    }

    @Test
    fun pressDisabledWhenAddedOrDisabled() {
        assertTrue(downloadPressEnabled(enabled = true, StreamDownloadState.IDLE))
        assertTrue(downloadPressEnabled(enabled = true, StreamDownloadState.STARTING))
        assertFalse(downloadPressEnabled(enabled = true, StreamDownloadState.ADDED))
        assertFalse(downloadPressEnabled(enabled = false, StreamDownloadState.IDLE))
    }

    @Test
    fun hierarchyVisibility() {
        assertTrue(downloadHierarchyVisible("Server · 1080p", "Torrentio"))
        assertFalse(downloadHierarchyVisible("", "Torrentio"))
        assertFalse(downloadHierarchyVisible("torrentio", "Torrentio"))
    }

    @Test
    fun pillEmphasisOnlyFirstWithResolution() {
        assertTrue(downloadPillEmphasized(0, showResolution = true))
        assertFalse(downloadPillEmphasized(1, showResolution = true))
        assertFalse(downloadPillEmphasized(0, showResolution = false))
    }

    @Test
    fun entranceDelayCapsAtLandedMaxStagger() {
        assertEquals(0L, downloadRowEntranceDelayMs(0))
        assertEquals(
            DownloadTokens.ENTRANCE_ROW_STAGGER_MS.toLong(),
            downloadRowEntranceDelayMs(1),
        )
        val capped = DownloadTokens.ENTRANCE_ROW_MAX_STAGGER_INDEX *
            DownloadTokens.ENTRANCE_ROW_STAGGER_MS.toLong()
        assertEquals(capped, downloadRowEntranceDelayMs(100))
        assertEquals(0L, downloadRowEntranceDelayMs(-3))
    }

    @Test
    fun heroNumeralScaleThreshold() {
        assertEquals(58f, downloadHeroSizeNumeralSp(1.0f))
        assertEquals(58f, downloadHeroSizeNumeralSp(1.15f))
        assertEquals(42f, downloadHeroSizeNumeralSp(1.3f))
        assertEquals(28f, downloadHeroSeedsNumeralSp(1.0f))
        assertEquals(22f, downloadHeroSeedsNumeralSp(1.3f))
    }

    @Test
    fun twoDecimalsFormatting() {
        assertEquals("2.00", formatDownloadTwoDecimals(2.0f))
        assertEquals("0.50", formatDownloadTwoDecimals(0.5f))
        assertEquals("12.34", formatDownloadTwoDecimals(12.34f))
        assertEquals("0.00", formatDownloadTwoDecimals(0f))
    }

    @Test
    fun countUpSizeAndSeeds() {
        assertEquals("1.00", downloadCountUpSize(2.0f, 0.5f, "2.00", reduceMotion = false))
        assertEquals("2.00", downloadCountUpSize(2.0f, 0.99f, "2.00", reduceMotion = false))
        assertEquals("2.00", downloadCountUpSize(2.0f, 0.5f, "2.00", reduceMotion = true))
        assertEquals("2.00", downloadCountUpSize(null, 0.5f, "2.00", reduceMotion = false))
        assertEquals(50, downloadCountUpSeeds(100, 0.5f, reduceMotion = false))
        assertEquals(100, downloadCountUpSeeds(100, 1f, reduceMotion = false))
        assertEquals(0, downloadCountUpSeeds(null, 0.5f, reduceMotion = false))
    }

    @Test
    fun heroHeaderLabelCallerResolvedAsIs() {
        // Quality label jaisa caller ne diya waisa; koi cap/filter NAHI.
        val direct = DownloadSourceVisualState(
            sizeNumeral = "1.40", sizeUnit = "GB",
            isTorrent = false, sourceLabel = "DirectSrc", qualityLabel = "4K 2160p",
        )
        assertEquals("4K 2160p", downloadHeroHeaderLabel(direct))
        assertEquals(
            "720p",
            downloadHeroHeaderLabel(direct.copy(qualityLabel = "720p")),
        )
        assertNull(downloadHeroHeaderLabel(direct.copy(qualityLabel = null)))
        assertNull(downloadHeroHeaderLabel(direct.copy(qualityLabel = " ")))
        val torrent = direct.copy(isTorrent = true, seeders = 42)
        assertEquals("DirectSrc", downloadHeroHeaderLabel(torrent))
    }

    @Test
    fun heroAccessibilityPrefix() {
        assertEquals("Best match: 2.00 GB", downloadHeroAccessibilityLabel("2.00 GB"))
    }
}
