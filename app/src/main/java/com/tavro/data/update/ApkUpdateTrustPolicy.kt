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
