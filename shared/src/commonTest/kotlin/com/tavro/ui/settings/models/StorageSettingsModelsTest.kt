// TAVRO storage settings slice (sascio, round24 CT). Compile UNVERIFIED.
package com.tavro.ui.settings.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StorageSettingsModelsTest {

    @Test
    fun breakdownTotalsAndBytesFor() {
        val breakdown = StorageCacheBreakdown(
            imagesBytes = 10L,
            videoBuffersBytes = 20L,
            p2pBytes = 30L,
            metadataAndTempBytes = 40L,
        )
        assertEquals(100L, breakdown.totalBytes)
        assertEquals(10L, breakdown.bytesFor(StorageCacheCategory.IMAGES))
        assertEquals(20L, breakdown.bytesFor(StorageCacheCategory.VIDEO_BUFFERS))
        assertEquals(30L, breakdown.bytesFor(StorageCacheCategory.P2P_TORRENT))
        assertEquals(40L, breakdown.bytesFor(StorageCacheCategory.METADATA_AND_TEMP))
        assertEquals(0L, StorageCacheBreakdown().totalBytes)
    }

    @Test
    fun categoryEntriesCoverEveryCategoryInPageOrder() {
        assertEquals(
            StorageCacheCategory.entries,
            storageCacheCategoryEntries.map { it.first },
        )
        assertTrue(storageCacheCategoryEntries.all { it.second.isNotBlank() && it.third.isNotBlank() })
    }

    @Test
    fun clampsMirrorAppViewModel() {
        assertEquals(250, clampStorageMaxCacheLimitMb(0))
        assertEquals(500, clampStorageMaxCacheLimitMb(500))
        assertEquals(2048, clampStorageMaxCacheLimitMb(9999))
        assertEquals(1, clampStorageCacheRetentionDays(0))
        assertEquals(7, clampStorageCacheRetentionDays(7))
        assertEquals(90, clampStorageCacheRetentionDays(365))
    }

    @Test
    fun bytesSplitThresholdsAndPrecision() {
        assertEquals("0.00" to "MB", formatStorageBytesSplit(0L))
        assertEquals("0.00" to "MB", formatStorageBytesSplit(-5L))
        assertEquals("512" to "B", formatStorageBytesSplit(512L))
        assertEquals("1.0" to "KB", formatStorageBytesSplit(1024L))
        assertEquals("1.5" to "KB", formatStorageBytesSplit(1536L))
        assertEquals("1.00" to "MB", formatStorageBytesSplit(1024L * 1024L))
        assertEquals("2.50" to "MB", formatStorageBytesSplit(1024L * 1024L * 5L / 2L))
        assertEquals("1.00" to "GB", formatStorageBytesSplit(1024L * 1024L * 1024L))
        assertEquals("1.50 GB", formatStorageBytes(1024L * 1024L * 1024L * 3L / 2L))
    }

    @Test
    fun decimalFormattingRoundsHalfUpAndPads() {
        assertEquals("0.00", formatStorageDecimal(0f, 2))
        assertEquals("1.13", formatStorageDecimal(1.125f, 2))
        assertEquals("2.50", formatStorageDecimal(2.5f, 2))
        assertEquals("10.0", formatStorageDecimal(9.96f, 1))
        assertEquals("0.00", formatStorageDecimal(Float.NaN, 2))
        assertEquals("0.00", formatStorageDecimal(-1f, 2))
    }

    @Test
    fun backupStateCarriesCountsOnly() {
        val summary = StorageBackupSummary(
            exportedAtLabel = "Dec 31, 2026",
            preferencesCount = 3,
            profilesCount = 2,
        )
        val ready = StorageBackupUiState.ReadyToRestore(summary)
        assertEquals(3, ready.summary?.preferencesCount)
        assertEquals(2, ready.summary?.profilesCount)
        assertEquals(0, ready.summary?.addonsCount)
        assertTrue(StorageBackupUiState.Idle is StorageBackupUiState)
    }

    @Test
    fun volumeDefaults() {
        val volume = StorageDownloadVolume(label = "Internal", path = "/data/dl", availableBytes = 7L)
        assertEquals(false, volume.isDefault)
        assertEquals(false, volume.isRemovable)
        assertEquals("7 B", formatStorageBytes(volume.availableBytes))
    }
}
