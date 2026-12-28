package com.tavro.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateSelectionTest {

    @Test
    fun `semantic version comparison matches StreamBridge updater`() {
        assertTrue(isRemoteVersionNewer("1.0.0", "v1.0.1"))
        assertTrue(isRemoteVersionNewer("1.0.0", "1.1.0"))
        assertFalse(isRemoteVersionNewer("1.1.0", "v1.0.9"))
        assertFalse(isRemoteVersionNewer("1.0.0", "v1.0.0"))
        // Prerelease identifiers compare numerically, stable beats prerelease.
        assertTrue(isRemoteVersionNewer("1.1.0-beta.2", "v1.1.0-beta.11"))
        assertFalse(isRemoteVersionNewer("1.1.0-beta.11", "v1.1.0-beta.2"))
        assertTrue(isRemoteVersionNewer("1.1.0-beta.11", "v1.1.0"))
        assertFalse(isRemoteVersionNewer("1.1.0", "v1.1.0-beta.11"))
        assertTrue(isRemoteVersionNewer("1.1.0-alpha", "v1.1.0-beta"))
        // Build metadata does not make a version newer; garbage never is.
        assertFalse(isRemoteVersionNewer("1.0.0", "v1.0.0+build.5"))
        assertFalse(isRemoteVersionNewer("1.0.0", "not-a-version"))
        assertFalse(isRemoteVersionNewer("garbage", "v9.9.9"))
    }

    private fun release(
        tag: String,
        title: String = "TAVRO $tag",
        prerelease: Boolean = false
    ) = ReleaseInfo(
        tagName = tag,
        versionName = tag.removePrefix("v"),
        releaseTitle = title,
        changelog = "",
        publishedAt = "",
        htmlUrl = "https://github.com/sascio/TAVRO/releases/tag/$tag",
        apkDownloadUrl = "https://github.com/sascio/TAVRO/releases/download/$tag/app.apk",
        isPrerelease = prerelease
    )

    @Test
    fun `stable channel picks highest stable version not newest created`() {
        val releases = listOf(
            release("v1.0.1"),
            release("v1.2.0-beta.1", prerelease = true),
            release("v1.1.0"),
            release("v1.3.0", title = "TAVRO 1.3.0 beta"),
            release("v1.0.9")
        )
        assertEquals("v1.1.0", selectLatestRelease(releases, includePrereleases = false)?.tagName)
        assertEquals("v1.3.0", selectLatestRelease(releases, includePrereleases = true)?.tagName)
    }

    @Test
    fun `prerelease channel includes stable and orders beta builds`() {
        val releases = listOf(
            release("v1.1.0-beta.2", prerelease = true),
            release("v1.0.0"),
            release("v1.1.0-beta.11", prerelease = true)
        )
        assertEquals("v1.1.0-beta.11", selectLatestRelease(releases, includePrereleases = true)?.tagName)
        assertEquals("v1.0.0", selectLatestRelease(releases, includePrereleases = false)?.tagName)
        assertNull(selectLatestRelease(emptyList(), includePrereleases = true))
    }

    private fun asset(name: String) = ApkAssetCandidate(
        name = name,
        downloadUrl = "https://github.com/sascio/TAVRO/releases/download/v1.1.0/$name",
        sizeBytes = 1024L
    )

    @Test
    fun `apk asset prefers supported abi then universal`() {
        val assets = listOf(
            asset("tavro-x86_64.apk"),
            asset("tavro-universal.apk"),
            asset("tavro-arm64-v8a.apk")
        )
        assertEquals(
            "tavro-arm64-v8a.apk",
            chooseApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))?.name
        )
        assertEquals(
            "tavro-universal.apk",
            chooseApkAsset(assets, listOf("riscv64"))?.name
        )
        // x86 must not match the x86_64 asset.
        assertEquals(
            "tavro-universal.apk",
            chooseApkAsset(assets, listOf("x86"))?.name
        )
        assertEquals(
            "tavro-x86_64.apk",
            chooseApkAsset(assets, listOf("x86_64"))?.name
        )
    }

    @Test
    fun `apk asset ignores non-apk and non-https assets`() {
        val assets = listOf(
            ApkAssetCandidate("notes.txt", "https://github.com/x/notes.txt", 1L),
            ApkAssetCandidate("app.apk", "http://github.com/x/app.apk", 1L)
        )
        assertNull(chooseApkAsset(assets, listOf("arm64-v8a")))
        assertEquals(
            "app.apk",
            chooseApkAsset(listOf(asset("app.apk")), emptyList())?.name
        )
    }
}
