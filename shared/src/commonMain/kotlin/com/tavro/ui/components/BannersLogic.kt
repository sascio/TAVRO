// TAVRO expert GA banners slice (sascio, 2026-12-31): pure derivations
// extracted verbatim-in-behaviour from shipped OfflineBanner.kt (255L) +
// HomeUpdateBanner.kt (307L) so commonTest can drive them without a
// Compose harness. No platform/secret/held refs. Compile UNVERIFIED.
package com.tavro.ui.components

import com.tavro.data.update.ApkDownloadState
import com.tavro.data.update.ReleaseInfo

/** Which offline pill (if any) is on screen. Shipped: `!isConnected || showBackOnline`. */
enum class OfflineBannerKind { OFFLINE, BACK_ONLINE, HIDDEN }

fun offlineBannerKind(isConnected: Boolean, showBackOnline: Boolean): OfflineBannerKind = when {
    !isConnected -> OfflineBannerKind.OFFLINE
    showBackOnline -> OfflineBannerKind.BACK_ONLINE
    else -> OfflineBannerKind.HIDDEN
}

/**
 * Shipped gate: `uiBlurEnabled && !isLowEnd && SDK >= S && hazeState != null`.
 * Caller/platform seams resolve the last three inputs (landed expects
 * platformIsLowEndDevice/platformSupportsWindowBlur, TavroGlassCardCommon
 * precedent); this stays pure.
 */
fun canBlurBanner(
    uiBlurEnabled: Boolean,
    isLowEnd: Boolean,
    supportsWindowBlur: Boolean,
    hasHazeState: Boolean,
): Boolean = uiBlurEnabled && !isLowEnd && supportsWindowBlur && hasHazeState

/** Everything HomeUpdateBanner renders, derived from caller-resolved state. */
data class HomeUpdateBannerDerivation(
    val isVisible: Boolean,
    val isDownloading: Boolean,
    val isReadyToInstall: Boolean,
    val downloadError: String?,
    val targetProgress: Float,
    val subtitle: String,
    /** Null while downloading (shipped hides the primary button then). */
    val primaryLabel: String?,
    val primaryClickLabel: String?,
)

fun deriveHomeUpdateBanner(
    availableRelease: ReleaseInfo?,
    skippedVersion: String,
    bannerDismissedForSession: Boolean,
    downloadState: ApkDownloadState,
): HomeUpdateBannerDerivation {
    val isDownloading = downloadState is ApkDownloadState.Downloading
    val isReadyToInstall = downloadState is ApkDownloadState.ReadyToInstall
    val downloadError = (downloadState as? ApkDownloadState.Error)?.message
    return HomeUpdateBannerDerivation(
        isVisible = availableRelease != null &&
            availableRelease.versionName != skippedVersion &&
            (!bannerDismissedForSession || isDownloading || isReadyToInstall),
        isDownloading = isDownloading,
        isReadyToInstall = isReadyToInstall,
        downloadError = downloadError,
        targetProgress = when (downloadState) {
            is ApkDownloadState.Downloading -> downloadState.progressFraction
            is ApkDownloadState.ReadyToInstall -> 1f
            else -> 0f
        }.coerceIn(0f, 1f),
        subtitle = when (downloadState) {
            is ApkDownloadState.Downloading ->
                "Downloading update: ${(downloadState.progressFraction * 100).toInt().coerceIn(0, 100)}%"
            is ApkDownloadState.ReadyToInstall -> "Update ready to install"
            is ApkDownloadState.Error -> downloadState.message
            ApkDownloadState.Idle -> "Update available"
        },
        primaryLabel = when {
            isDownloading -> null
            isReadyToInstall -> "Install"
            downloadError != null -> "Retry"
            else -> "Update"
        },
        primaryClickLabel = when {
            isDownloading -> null
            isReadyToInstall -> "Install update"
            downloadError != null -> "Retry update download"
            else -> "Download and install update"
        },
    )
}

/** Shipped title: `TAVRO v<version>` plus ` • <size>` when size is known. */
fun updateBannerTitle(versionName: String, apkSizeBytes: Long): String = buildString {
    append("TAVRO v$versionName")
    if (apkSizeBytes > 0L) {
        append(" \u2022 ")
        append(formatUpdateFileSize(apkSizeBytes))
    }
}

/** Verbatim from shipped HomeUpdateBanner.kt private helper (was private). */
internal fun formatUpdateFileSize(sizeBytes: Long): String {
    if (sizeBytes <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var value = sizeBytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    // Pure one-decimal form: Double.toString() trailing ".0" is not
    // guaranteed identical on Kotlin/Native, and the test pin is "1.0 GB".
    val rounded = if (value >= 10 || unitIndex == 0) {
        value.toInt().toString()
    } else {
        val tenths = (value * 10).toInt()
        "${tenths / 10}.${tenths % 10}"
    }
    return "$rounded ${units[unitIndex]}"
}
