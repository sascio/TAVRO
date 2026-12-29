package com.tavro.data.update

import java.io.File
import java.net.URI

/** Fail closed before handing a downloaded APK to Android's package installer. */
internal object ApkUpdateTrustPolicy {
    const val MAX_APK_BYTES = 256L * 1024 * 1024

    fun isOfficialAssetUrl(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("github.com", ignoreCase = true) && uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            uri.path.startsWith("/sascio/TAVRO/releases/download/", ignoreCase = true) &&
            uri.path.endsWith(".apk", ignoreCase = true)
    }.getOrDefault(false)

    /**
     * Release page URLs come from the release JSON and end up in an
     * ACTION_VIEW intent, so only the official repo's releases pages may
     * pass: HTTPS, exact github.com host, no user-info, default port, and
     * a /sascio/TAVRO/releases path with no traversal (raw or encoded).
     */
    fun isOfficialReleasePageUrl(raw: String?): Boolean = runCatching {
        if (raw.isNullOrBlank()) return false
        val uri = URI(raw.trim())
        val rawPath = uri.rawPath ?: return false
        val lowerRawPath = rawPath.lowercase()
        if (lowerRawPath.contains("%2e") || lowerRawPath.contains("%2f") ||
            lowerRawPath.contains("%5c") || rawPath.contains('\\')) return false
        if (rawPath.split('/').any { it == ".." || it == "." }) return false
        uri.scheme?.equals("https", ignoreCase = true) == true &&
            uri.host?.equals("github.com", ignoreCase = true) == true && uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            (rawPath.equals("/sascio/TAVRO/releases", ignoreCase = true) ||
                rawPath.startsWith("/sascio/TAVRO/releases/", ignoreCase = true))
    }.getOrDefault(false)

    /** Official release page as-is; anything else becomes the fallback page. */
    fun sanitizeReleasePageUrl(raw: String?, fallback: String): String =
        raw?.trim()?.takeIf { isOfficialReleasePageUrl(it) } ?: fallback

    /**
     * A downloaded archive must be a strict upgrade. Equal versionCode is
     * rejected too: reinstalling the same build has no legitimate reason in
     * the update flow, and a republished old release must not roll users back.
     */
    fun isVersionUpgrade(installedVersionCode: Long, archiveVersionCode: Long): Boolean =
        archiveVersionCode > installedVersionCode

    fun matchesInstalledIdentity(expectedPackage: String, archivePackage: String?,
                                 installedSigners: Set<String>, archiveSigners: Set<String>): Boolean =
        archivePackage == expectedPackage && installedSigners.isNotEmpty() &&
            archiveSigners.isNotEmpty() && installedSigners == archiveSigners

    fun isAllowedSize(bytes: Long): Boolean = bytes in 1..MAX_APK_BYTES

    fun isOwnedApkFile(updatesDir: File, file: File): Boolean = runCatching {
        val canonical = file.canonicalFile
        canonical.parentFile == updatesDir.canonicalFile && canonical.isFile &&
            canonical.name.endsWith(".apk", ignoreCase = true) && isAllowedSize(canonical.length())
    }.getOrDefault(false)
}
