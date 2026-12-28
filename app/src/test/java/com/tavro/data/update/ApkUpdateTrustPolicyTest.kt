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
