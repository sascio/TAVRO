package com.tavro.data.update

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class ApkUpdateTrustPolicyTest {
    private val installed = setOf("current-production-cert")
    @Test fun `only TAVRO release asset URLs accepted`() {
        assertTrue(ApkUpdateTrustPolicy.isOfficialAssetUrl("https://github.com/sascio/TAVRO/releases/download/v2/app.apk"))
        for (bad in listOf("http://github.com/sascio/TAVRO/releases/download/v2/app.apk", "https://github.com/other/TAVRO/releases/download/v2/app.apk", "https://github.com.evil.invalid/sascio/TAVRO/releases/download/v2/app.apk", "https://github.com:8080/sascio/TAVRO/releases/download/v2/app.apk", "https://github.com/sascio/TAVRO/releases/download/v2/app.zip"))
            assertFalse(ApkUpdateTrustPolicy.isOfficialAssetUrl(bad))
    }
    @Test fun `only official release page URLs accepted`() {
        for (good in listOf(
            "https://github.com/sascio/TAVRO/releases",
            "https://github.com/sascio/TAVRO/releases/",
            "https://github.com/sascio/TAVRO/releases/tag/v2.0.0",
            "https://github.com:443/sascio/TAVRO/releases/tag/v2.0.0",
            "HTTPS://GitHub.COM/SASCIO/tavro/releases/tag/v2.0.0"
        )) assertTrue(good, ApkUpdateTrustPolicy.isOfficialReleasePageUrl(good))
        for (bad in listOf(
            "http://github.com/sascio/TAVRO/releases/tag/v2.0.0",
            "https://github.com.evil.invalid/sascio/TAVRO/releases/tag/v2.0.0",
            "https://evil.invalid/sascio/TAVRO/releases/tag/v2.0.0",
            "https://github.com/other/TAVRO/releases/tag/v2.0.0",
            "https://github.com/sascio/OTHER/releases/tag/v2.0.0",
            "https://github.com/sascio/TAVRO",
            "https://github.com/sascio/TAVRO/releasesXYZ/tag/v2.0.0",
            "https://github.com/sascio/TAVRO/issues/1",
            "https://user@github.com/sascio/TAVRO/releases/tag/v2.0.0",
            "https://github.com:8080/sascio/TAVRO/releases/tag/v2.0.0",
            "https://github.com/sascio/TAVRO/releases/../../other/repo/releases",
            "https://github.com/sascio/TAVRO/releases/%2e%2e/%2e%2e/other",
            "https://github.com/sascio/TAVRO/releases%2ftag%2fv2.0.0",
            "https://github.com\\sascio\\TAVRO\\releases",
            "javascript:alert(1)",
            "intent://github.com/sascio/TAVRO/releases#Intent;end",
            "", "   ", "null", "not a url"
        )) assertFalse(bad, ApkUpdateTrustPolicy.isOfficialReleasePageUrl(bad))
        assertFalse(ApkUpdateTrustPolicy.isOfficialReleasePageUrl(null))
    }
    @Test fun `release page sanitize falls back instead of breaking the flow`() {
        val fallback = "https://github.com/sascio/TAVRO/releases"
        assertEquals(
            "https://github.com/sascio/TAVRO/releases/tag/v2.0.0",
            ApkUpdateTrustPolicy.sanitizeReleasePageUrl(
                " https://github.com/sascio/TAVRO/releases/tag/v2.0.0 ", fallback))
        for (bad in listOf("https://evil.invalid/x", "http://github.com/sascio/TAVRO/releases", "", "null"))
            assertEquals(fallback, ApkUpdateTrustPolicy.sanitizeReleasePageUrl(bad, fallback))
        assertEquals(fallback, ApkUpdateTrustPolicy.sanitizeReleasePageUrl(null, fallback))
    }
    @Test fun `archive must be a strict version upgrade`() {
        assertTrue(ApkUpdateTrustPolicy.isVersionUpgrade(1, 2))
        assertTrue(ApkUpdateTrustPolicy.isVersionUpgrade(2003004, 2003005))
        assertFalse(ApkUpdateTrustPolicy.isVersionUpgrade(2, 2))
        assertFalse(ApkUpdateTrustPolicy.isVersionUpgrade(3, 2))
        assertFalse(ApkUpdateTrustPolicy.isVersionUpgrade(1, 0))
        assertFalse(ApkUpdateTrustPolicy.isVersionUpgrade(1, -5))
    }
    @Test fun `same package and certificate required`() {
        assertTrue(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", "com.tavro.app", installed, installed))
        assertFalse(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", "other.package", installed, installed))
        assertFalse(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", "com.tavro.app", installed, setOf("wrong-cert")))
        assertFalse(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", "com.tavro.app", installed, installed + "extra-cert"))
        assertFalse(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", "com.tavro.app", emptySet(), emptySet()))
        assertFalse(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", "com.tavro.app", installed, emptySet()))
        assertFalse(ApkUpdateTrustPolicy.matchesInstalledIdentity("com.tavro.app", null, installed, installed))
    }
    @Test fun `oversized and empty files rejected`() {
        assertFalse(ApkUpdateTrustPolicy.isAllowedSize(0))
        assertTrue(ApkUpdateTrustPolicy.isAllowedSize(1))
        assertTrue(ApkUpdateTrustPolicy.isAllowedSize(ApkUpdateTrustPolicy.MAX_APK_BYTES))
        assertFalse(ApkUpdateTrustPolicy.isAllowedSize(ApkUpdateTrustPolicy.MAX_APK_BYTES + 1))
    }
    @Test fun `APK must exist within updates cache and be nonempty`() {
        val root = Files.createTempDirectory("tavro-update-test").toFile()
        try {
            val dir = root.resolve("updates").apply { mkdir() }
            val valid = dir.resolve("ok.apk").apply { writeBytes(byteArrayOf(1)) }
            val outside = root.resolve("other.apk").apply { writeBytes(byteArrayOf(1)) }
            val empty = dir.resolve("empty.apk").apply { createNewFile() }
            assertTrue(ApkUpdateTrustPolicy.isOwnedApkFile(dir, valid))
            assertFalse(ApkUpdateTrustPolicy.isOwnedApkFile(dir, outside))
            assertFalse(ApkUpdateTrustPolicy.isOwnedApkFile(dir, empty))
            assertFalse(ApkUpdateTrustPolicy.isOwnedApkFile(dir, dir.resolve("missing.apk")))
        } finally { root.deleteRecursively() }
    }
}
