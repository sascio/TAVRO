package com.tavro.ui.components

import com.tavro.data.update.ApkDownloadState
import com.tavro.data.update.ReleaseInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// TAVRO expert GA banners slice (sascio, 2026-12-31). Compile UNVERIFIED.
// Pure derivations only — composable wiring needs a Compose harness /
// device, not covered here. Expected values are shipped behaviour.

class BannersLogicTest {

    private fun release(versionName: String = "1.2.0", apkSizeBytes: Long = 0L) = ReleaseInfo(
        tagName = "v$versionName",
        versionName = versionName,
        releaseTitle = "TAVRO $versionName",
        changelog = "",
        publishedAt = "",
        htmlUrl = "https://example.com/releases/v$versionName",
        apkDownloadUrl = null,
        apkSizeBytes = apkSizeBytes,
    )

    @Test
    fun offlineKindMatrix() {
        assertEquals(OfflineBannerKind.OFFLINE, offlineBannerKind(isConnected = false, showBackOnline = false))
        // Offline wins even if a stale back-online flag is set (shipped if/else order).
        assertEquals(OfflineBannerKind.OFFLINE, offlineBannerKind(isConnected = false, showBackOnline = true))
        assertEquals(OfflineBannerKind.BACK_ONLINE, offlineBannerKind(isConnected = true, showBackOnline = true))
        assertEquals(OfflineBannerKind.HIDDEN, offlineBannerKind(isConnected = true, showBackOnline = false))
    }

    @Test
    fun canBlurNeedsAllFour() {
        assertTrue(canBlurBanner(uiBlurEnabled = true, isLowEnd = false, supportsWindowBlur = true, hasHazeState = true))
        assertFalse(canBlurBanner(uiBlurEnabled = false, isLowEnd = false, supportsWindowBlur = true, hasHazeState = true))
        assertFalse(canBlurBanner(uiBlurEnabled = true, isLowEnd = true, supportsWindowBlur = true, hasHazeState = true))
        assertFalse(canBlurBanner(uiBlurEnabled = true, isLowEnd = false, supportsWindowBlur = false, hasHazeState = true))
        assertFalse(canBlurBanner(uiBlurEnabled = true, isLowEnd = false, supportsWindowBlur = true, hasHazeState = false))
    }

    @Test
    fun hiddenWithoutReleaseOrWhenSkippedOrDismissed() {
        assertFalse(deriveHomeUpdateBanner(null, "", false, ApkDownloadState.Idle).isVisible)
        assertFalse(deriveHomeUpdateBanner(release("1.2.0"), "1.2.0", false, ApkDownloadState.Idle).isVisible)
        assertFalse(deriveHomeUpdateBanner(release(), "", true, ApkDownloadState.Idle).isVisible)
        assertTrue(deriveHomeUpdateBanner(release(), "1.1.0", false, ApkDownloadState.Idle).isVisible)
    }

    @Test
    fun dismissedStillShowsWhileDownloadingOrReady() {
        val downloading = ApkDownloadState.Downloading(progressFraction = 0.5f, downloadedBytes = 5L, totalBytes = 10L)
        assertTrue(deriveHomeUpdateBanner(release(), "", true, downloading).isVisible)
        assertTrue(deriveHomeUpdateBanner(release(), "", true, ApkDownloadState.ReadyToInstall("/tmp/a.apk")).isVisible)
        // Error does NOT override dismissal (shipped condition).
        assertFalse(deriveHomeUpdateBanner(release(), "", true, ApkDownloadState.Error("boom")).isVisible)
    }

    @Test
    fun idleDerivation() {
        val d = deriveHomeUpdateBanner(release(), "", false, ApkDownloadState.Idle)
        assertEquals("Update available", d.subtitle)
        assertEquals("Update", d.primaryLabel)
        assertEquals("Download and install update", d.primaryClickLabel)
        assertEquals(0f, d.targetProgress)
        assertNull(d.downloadError)
        assertFalse(d.isDownloading)
        assertFalse(d.isReadyToInstall)
    }

    @Test
    fun downloadingDerivationClampsProgressAndHidesPrimary() {
        val d = deriveHomeUpdateBanner(
            release(), "", false,
            ApkDownloadState.Downloading(progressFraction = 0.426f, downloadedBytes = 1L, totalBytes = 2L),
        )
        assertEquals("Downloading update: 42%", d.subtitle)
        assertEquals(0.426f, d.targetProgress)
        assertNull(d.primaryLabel)
        assertNull(d.primaryClickLabel)
        assertTrue(d.isDownloading)

        val over = deriveHomeUpdateBanner(
            release(), "", false,
            ApkDownloadState.Downloading(progressFraction = 1.4f, downloadedBytes = 3L, totalBytes = 2L),
        )
        assertEquals("Downloading update: 100%", over.subtitle)
        assertEquals(1f, over.targetProgress)

        val under = deriveHomeUpdateBanner(
            release(), "", false,
            ApkDownloadState.Downloading(progressFraction = -0.2f, downloadedBytes = 0L, totalBytes = 2L),
        )
        assertEquals("Downloading update: 0%", under.subtitle)
        assertEquals(0f, under.targetProgress)
    }

    @Test
    fun readyAndErrorDerivations() {
        val ready = deriveHomeUpdateBanner(release(), "", false, ApkDownloadState.ReadyToInstall("/tmp/a.apk"))
        assertEquals("Update ready to install", ready.subtitle)
        assertEquals("Install", ready.primaryLabel)
        assertEquals("Install update", ready.primaryClickLabel)
        assertEquals(1f, ready.targetProgress)
        assertTrue(ready.isReadyToInstall)

        val error = deriveHomeUpdateBanner(release(), "", false, ApkDownloadState.Error("Network lost"))
        assertEquals("Network lost", error.subtitle)
        assertEquals("Network lost", error.downloadError)
        assertEquals("Retry", error.primaryLabel)
        assertEquals("Retry update download", error.primaryClickLabel)
        assertEquals(0f, error.targetProgress)
    }

    @Test
    fun titleAndFileSize() {
        assertEquals("TAVRO v1.2.0", updateBannerTitle("1.2.0", 0L))
        assertEquals("TAVRO v1.2.0 \u2022 25 MB", updateBannerTitle("1.2.0", 25L * 1024 * 1024))
        assertEquals("0 B", formatUpdateFileSize(0L))
        assertEquals("0 B", formatUpdateFileSize(-5L))
        assertEquals("512 B", formatUpdateFileSize(512L))
        assertEquals("1.5 KB", formatUpdateFileSize(1536L))
        assertEquals("10 KB", formatUpdateFileSize(10L * 1024))
        assertEquals("1.0 GB", formatUpdateFileSize(1024L * 1024 * 1024))
        // Shipped quirk kept: >=1024 GB stays GB (units list ends).
        assertEquals("2048 GB", formatUpdateFileSize(2L * 1024 * 1024 * 1024 * 1024))
    }
}
