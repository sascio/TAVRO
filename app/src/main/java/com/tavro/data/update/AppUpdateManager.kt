package com.tavro.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.tavro.core.network.DohDns
import com.tavro.data.preferences.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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

@Immutable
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
    data class ReadyToInstall(val apkFile: File) : ApkDownloadState
    data class Error(val message: String) : ApkDownloadState
}

/**
 * Semantic-version comparison, matching the StreamBridge updater: numeric core
 * first, then prerelease identifiers (beta.2 < beta.11), and a stable release
 * outranks a prerelease of the same core version. Build metadata (+...) is
 * ignored. Unparseable versions are never treated as newer.
 */
internal data class ParsedVersion(
    val core: List<Long>,
    val prerelease: List<String>
) : Comparable<ParsedVersion> {
    override fun compareTo(other: ParsedVersion): Int {
        val maxLen = maxOf(core.size, other.core.size)
        for (i in 0 until maxLen) {
            val cmp = core.getOrElse(i) { 0L }.compareTo(other.core.getOrElse(i) { 0L })
            if (cmp != 0) return cmp
        }
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0
        if (prerelease.isEmpty()) return 1
        if (other.prerelease.isEmpty()) return -1
        val shared = minOf(prerelease.size, other.prerelease.size)
        for (i in 0 until shared) {
            val cmp = comparePrereleaseIdentifier(prerelease[i], other.prerelease[i])
            if (cmp != 0) return cmp
        }
        return prerelease.size.compareTo(other.prerelease.size)
    }

    private fun comparePrereleaseIdentifier(left: String, right: String): Int {
        val leftNumeric = left.all(Char::isDigit)
        val rightNumeric = right.all(Char::isDigit)
        if (leftNumeric && rightNumeric) {
            val l = left.trimStart('0').ifEmpty { "0" }
            val r = right.trimStart('0').ifEmpty { "0" }
            if (l.length != r.length) return l.length.compareTo(r.length)
            return l.compareTo(r)
        }
        if (leftNumeric) return -1
        if (rightNumeric) return 1
        return left.compareTo(right)
    }
}

internal fun parseVersion(raw: String?): ParsedVersion? {
    if (raw.isNullOrBlank()) return null
    val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("+")
    if (clean.isBlank()) return null
    val corePart = clean.substringBefore("-")
    val prereleasePart = clean.substringAfter("-", missingDelimiterValue = "")
    val core = corePart.split(".").map { it.toLongOrNull() ?: return null }
    if (core.isEmpty()) return null
    val prerelease = prereleasePart.split(".").filter { it.isNotBlank() }
    if (prereleasePart.isNotBlank() && prerelease.isEmpty()) return null
    return ParsedVersion(core, prerelease)
}

fun isRemoteVersionNewer(currentVersion: String, remoteTag: String): Boolean {
    val current = parseVersion(currentVersion) ?: return false
    val remote = parseVersion(remoteTag) ?: return false
    return remote > current
}

internal fun isPrereleaseVersion(raw: String?): Boolean =
    parseVersion(raw)?.prerelease?.isNotEmpty() == true

private val prereleaseNamePattern = Regex(
    "(?:^|[\\s._-])(alpha|beta|rc|preview)(?:[\\s._-]|$)",
    RegexOption.IGNORE_CASE
)

/**
 * Pick the highest eligible release for the channel, like StreamBridge:
 * drafts never count; the stable channel also excludes prereleases (GitHub
 * flag, semver prerelease part, or alpha/beta/rc/preview in the title).
 * Selection is by version, not by creation order.
 */
internal fun selectLatestRelease(
    releases: List<ReleaseInfo>,
    includePrereleases: Boolean
): ReleaseInfo? = releases
    .filter { release ->
        val parsed = parseVersion(release.tagName) ?: return@filter false
        includePrereleases || !(release.isPrerelease ||
            parsed.prerelease.isNotEmpty() ||
            prereleaseNamePattern.containsMatchIn(release.releaseTitle))
    }
    .maxWithOrNull(compareBy { parseVersion(it.tagName) })

internal data class ApkAssetCandidate(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

/**
 * Choose the APK asset for this device, like StreamBridge: prefer an asset
 * naming a supported ABI (in device preference order), then a universal/all
 * asset, then the first APK. Only HTTPS download URLs are eligible.
 */
internal fun chooseApkAsset(
    assets: List<ApkAssetCandidate>,
    supportedAbis: List<String>
): ApkAssetCandidate? {
    val apkAssets = assets.filter { asset ->
        asset.name.endsWith(".apk", ignoreCase = true) &&
            asset.downloadUrl.startsWith("https://", ignoreCase = true)
    }
    if (apkAssets.isEmpty()) return null
    if (apkAssets.size == 1) return apkAssets.first()
    for (abi in supportedAbis) {
        apkAssets.firstOrNull { assetNameMatchesAbi(it.name, abi) }?.let { return it }
    }
    return apkAssets.firstOrNull { asset ->
        val name = asset.name.lowercase()
        name.contains("universal") || name.contains("all")
    } ?: apkAssets.first()
}

internal fun assetNameMatchesAbi(name: String, abi: String): Boolean {
    val haystack = name.lowercase()
    val needle = abi.lowercase()
    if (needle == "x86") {
        return haystack.contains("x86") && !haystack.contains("x86_64")
    }
    return haystack.contains(needle)
}

class AppUpdateManager private constructor(private val context: Context) {

    private val preferencesRepository = PreferencesRepository.getInstance(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _downloadState = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    val downloadState: StateFlow<ApkDownloadState> = _downloadState.asStateFlow()

    private val _bannerDismissedForSession = MutableStateFlow(false)
    val bannerDismissedForSession: StateFlow<Boolean> = _bannerDismissedForSession.asStateFlow()

    private val _autoPopupShownForSession = MutableStateFlow(false)
    val autoPopupShownForSession: StateFlow<Boolean> = _autoPopupShownForSession.asStateFlow()

    fun getCurrentVersionName(): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    /** True for debuggable (debug) builds; auto-check is skipped there, like StreamBridge. */
    fun isDebugBuild(): Boolean =
        context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    suspend fun checkForUpdates(forceManual: Boolean = false) {
        _updateState.value = UpdateCheckState.Checking
        val currentVersion = getCurrentVersionName()

        withContext(Dispatchers.IO) {
            try {
                val includePrereleases = preferencesRepository.includePrereleases.first()

                // Stable channel: GitHub's latest-release endpoint first
                // (StreamBridge does the same); prerelease channel, or a
                // missing latest release, falls back to the full list and
                // picks the highest eligible version.
                var release: ReleaseInfo? = null
                if (!includePrereleases) {
                    release = fetchRelease(AppUpdateConfig.GITHUB_LATEST_API_URL)
                        ?: fetchRelease(AppUpdateConfig.GITHUB_LATEST_FALLBACK_API_URL)
                }
                if (release == null) {
                    val releases = fetchReleaseList(AppUpdateConfig.GITHUB_ALL_RELEASES_API_URL)
                        .ifEmpty { fetchReleaseList(AppUpdateConfig.GITHUB_ALL_FALLBACK_API_URL) }
                    release = selectLatestRelease(releases, includePrereleases)
                }

                preferencesRepository.setLastUpdateCheckTimestamp(System.currentTimeMillis())

                if (release == null) {
                    _updateState.value = UpdateCheckState.UpToDate(currentVersion, null)
                    return@withContext
                }

                if (isRemoteVersionNewer(currentVersion, release.tagName)) {
                    _updateState.value = UpdateCheckState.UpdateAvailable(release, currentVersion)
                } else {
                    _updateState.value = UpdateCheckState.UpToDate(currentVersion, release)
                }
            } catch (e: Exception) {
                if (forceManual) {
                    _updateState.value = UpdateCheckState.Error(e.message ?: "Failed to check for updates")
                } else {
                    _updateState.value = UpdateCheckState.UpToDate(currentVersion, null)
                }
            }
        }
    }

    private fun fetchJson(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TAVRO-App")
            .build()
        DohDns.sharedBaseClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()?.takeIf { it.isNotBlank() }
        }
    }

    private fun fetchRelease(url: String): ReleaseInfo? =
        fetchJson(url)?.let { body ->
            val json = JSONObject(body)
            if (json.optBoolean("draft", false)) null else parseReleaseInfo(json)
        }

    private fun fetchReleaseList(url: String): List<ReleaseInfo> {
        val body = fetchJson(url) ?: return emptyList()
        val array = JSONArray(body)
        return (0 until array.length()).mapNotNull { i ->
            val obj = array.getJSONObject(i)
            if (obj.optBoolean("draft", false)) null else parseReleaseInfo(obj)
        }
    }

    private fun parseReleaseInfo(json: JSONObject): ReleaseInfo {
        val tagName = json.optString("tag_name", "").ifBlank { "v1.0.0" }
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val releaseTitle = json.optString("name", "").ifBlank { tagName }
        val changelog = json.optString("body", "").ifBlank { "Bug fixes and performance improvements." }
        val rawPublishedAt = json.optString("published_at", "")
        val publishedAt = formatPublishedDate(rawPublishedAt)
        // Sanitize at parse time so every caller only ever sees an official
        // release page; anything else falls back to the releases list.
        val htmlUrl = ApkUpdateTrustPolicy.sanitizeReleasePageUrl(
            json.optString("html_url", ""),
            AppUpdateConfig.GITHUB_RELEASES_URL
        )
        val isPrerelease = json.optBoolean("prerelease", false)

        val assetCandidates = mutableListOf<ApkAssetCandidate>()
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                assetCandidates += ApkAssetCandidate(
                    name = asset.optString("name", ""),
                    downloadUrl = asset.optString("browser_download_url", ""),
                    sizeBytes = asset.optLong("size", 0L)
                )
            }
        }
        val chosenAsset = chooseApkAsset(
            assetCandidates,
            Build.SUPPORTED_ABIS?.toList().orEmpty()
        )

        return ReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseTitle = releaseTitle,
            changelog = changelog,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            apkDownloadUrl = chosenAsset?.downloadUrl,
            apkSizeBytes = chosenAsset?.sizeBytes ?: 0L,
            isPrerelease = isPrerelease,
            apkAssetName = chosenAsset?.name
        )
    }

    private fun formatPublishedDate(isoStr: String): String {
        if (isoStr.isBlank()) return "Recently"
        return try {
            val instant = Instant.parse(isoStr)
            val zdt = instant.atZone(ZoneId.systemDefault())
            DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.US).format(zdt)
        } catch (_: Exception) {
            isoStr.substringBefore("T")
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            openInBrowser(release.htmlUrl)
            return
        }

        if (!ApkUpdateTrustPolicy.isOfficialAssetUrl(downloadUrl) ||
            (release.apkSizeBytes > 0 && !ApkUpdateTrustPolicy.isAllowedSize(release.apkSizeBytes))) {
            _downloadState.value = ApkDownloadState.Error("Untrusted update source or size")
            return
        }

        scope.launch(Dispatchers.IO) {
            var downloadedFile: File? = null
            var verified = false
            try {
                _downloadState.value = ApkDownloadState.Downloading(0f, 0L, release.apkSizeBytes)
                val updatesDir = File(context.cacheDir, "updates")
                if (!updatesDir.exists()) {
                    updatesDir.mkdirs()
                }

                // Never use a remote release tag as a local filesystem path.
                val apkFile = File.createTempFile("TAVRO-", ".apk", updatesDir)
                downloadedFile = apkFile

                val client = DohDns.sharedBaseClient.newBuilder().followSslRedirects(false).build()
                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "TAVRO-App")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        _downloadState.value = ApkDownloadState.Error("HTTP download error: ${response.code}")
                        return@launch
                    }

                    val body = response.body ?: run {
                        _downloadState.value = ApkDownloadState.Error("Empty response body from GitHub")
                        return@launch
                    }

                    if (!response.request.url.isHttps ||
                        (body.contentLength() > 0 && !ApkUpdateTrustPolicy.isAllowedSize(body.contentLength()))) {
                        throw IOException("Untrusted update transport or size")
                    }
                    val totalBytes = if (body.contentLength() > 0) body.contentLength() else release.apkSizeBytes
                    var downloadedBytes = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(apkFile).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            var bytesRead: Int
                            var lastProgressUpdate = 0L

                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                downloadedBytes += bytesRead
                                if (!ApkUpdateTrustPolicy.isAllowedSize(downloadedBytes)) {
                                    throw IOException("Update exceeds maximum APK size")
                                }
                                output.write(buffer, 0, bytesRead)

                                val now = System.currentTimeMillis()
                                if (now - lastProgressUpdate > 100 || downloadedBytes == totalBytes) {
                                    lastProgressUpdate = now
                                    val fraction = if (totalBytes > 0) {
                                        (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    _downloadState.value = ApkDownloadState.Downloading(fraction, downloadedBytes, totalBytes)
                                }
                            }
                            output.flush()
                        }
                    }
                }

                val trust = checkUpdateApkTrust(apkFile)
                if (trust != UpdateApkTrust.Trusted) {
                    _downloadState.value = ApkDownloadState.Error(trust.errorMessage())
                    return@launch
                }
                verified = true
                _downloadState.value = ApkDownloadState.ReadyToInstall(apkFile)
                withContext(Dispatchers.Main) {
                    triggerInstallApk(apkFile, release.htmlUrl)
                }
            } catch (e: Exception) {
                _downloadState.value = ApkDownloadState.Error(e.message ?: "Download failed")
            } finally {
                if (!verified) downloadedFile?.delete()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.signerDigests(): Set<String> {
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) signingInfo?.apkContentsSigners
            else signatures
        return signers.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }.toSet()
    }

    private enum class UpdateApkTrust {
        Trusted, IdentityMismatch, NotUpgrade;

        fun errorMessage(): String = when (this) {
            Trusted -> ""
            IdentityMismatch -> "Update package or signing certificate did not match TAVRO"
            NotUpgrade -> "Update is not newer than the installed TAVRO version"
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.versionCodeLong(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode
        else versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun checkUpdateApkTrust(apkFile: File): UpdateApkTrust = runCatching {
        if (!ApkUpdateTrustPolicy.isOwnedApkFile(File(context.cacheDir, "updates"), apkFile)) {
            return UpdateApkTrust.IdentityMismatch
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
            else PackageManager.GET_SIGNATURES
        val manager = context.packageManager
        val installed = manager.getPackageInfo(context.packageName, flags)
        val archive = manager.getPackageArchiveInfo(apkFile.canonicalPath, flags)
            ?: return UpdateApkTrust.IdentityMismatch
        if (!ApkUpdateTrustPolicy.matchesInstalledIdentity(context.packageName, archive.packageName,
                installed.signerDigests(), archive.signerDigests())) {
            return UpdateApkTrust.IdentityMismatch
        }
        // Downgrade guard: the archive itself must be strictly newer than
        // what is installed, whatever the release tag claimed.
        if (!ApkUpdateTrustPolicy.isVersionUpgrade(installed.versionCodeLong(), archive.versionCodeLong())) {
            return UpdateApkTrust.NotUpgrade
        }
        UpdateApkTrust.Trusted
    }.getOrDefault(UpdateApkTrust.IdentityMismatch)

    @Suppress("UNUSED_PARAMETER")
    fun triggerInstallApk(apkFile: File, fallbackUrl: String) {
        scope.launch(Dispatchers.IO) {
            try {
                // Recheck the exact file on every retry, including return from unknown-app settings.
                val trust = checkUpdateApkTrust(apkFile)
                if (trust != UpdateApkTrust.Trusted) {
                    _downloadState.value = ApkDownloadState.Error(trust.errorMessage())
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        !context.packageManager.canRequestPackageInstalls()) {
                        val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(settingsIntent)
                    } else {
                        val apkUri = FileProvider.getUriForFile(context,
                            "${context.packageName}.fileprovider", apkFile)
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(apkUri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(installIntent)
                    }
                }
            } catch (_: Exception) {
                // Do not replace a failed verification with an unverified install path.
                _downloadState.value = ApkDownloadState.Error("Unable to open verified TAVRO update")
            }
        }
    }

    fun openInBrowser(url: String) {
        // Second layer behind parse-time sanitizing: this entry point only
        // ever opens the official releases pages, never an arbitrary URL.
        val safeUrl = ApkUpdateTrustPolicy.sanitizeReleasePageUrl(
            url, AppUpdateConfig.GITHUB_RELEASES_URL
        )
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    fun dismissBannerForSession() {
        _bannerDismissedForSession.value = true
    }

    fun markAutoPopupShownForSession() {
        _autoPopupShownForSession.value = true
    }

    fun skipVersion(versionName: String) {
        scope.launch {
            preferencesRepository.setSkippedUpdateVersion(versionName)
        }
    }

    fun resetDownloadState() {
        _downloadState.value = ApkDownloadState.Idle
    }

    companion object {
        @Volatile
        private var instance: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return instance ?: synchronized(this) {
                instance ?: AppUpdateManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
