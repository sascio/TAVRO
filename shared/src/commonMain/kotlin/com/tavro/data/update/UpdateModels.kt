// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.data.update

object AppUpdateConfig {
    const val GITHUB_OWNER = "sascio"
    const val GITHUB_REPO = "TAVRO"
    const val GITHUB_REPO_FALLBACK = "TAVRO"
    const val GITHUB_REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
    const val GITHUB_RELEASES_URL = "$GITHUB_REPO_URL/releases"
    const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val GITHUB_ALL_RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=100"
    const val GITHUB_LATEST_FALLBACK_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/releases/latest"
    const val GITHUB_ALL_FALLBACK_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO_FALLBACK/releases?per_page=100"
}

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long = 0L,
    val isPrerelease: Boolean = false,
    val apkAssetName: String? = null
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckState
    data class UpToDate(val currentVersion: String, val latestRelease: ReleaseInfo? = null) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(val progressFraction: Float, val downloadedBytes: Long, val totalBytes: Long) : ApkDownloadState
    data class ReadyToInstall(val apkFile: String) : ApkDownloadState // was java.io.File; common path string
    data class Error(val message: String) : ApkDownloadState
}
