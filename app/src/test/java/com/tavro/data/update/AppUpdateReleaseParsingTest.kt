package com.tavro.data.update

import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * Pins the GitHub release-JSON contract behind [AppUpdateManager]'s update
 * check: recorded-shape fixtures (src/test/resources/update) plus the
 * blank/null/malformed edges GitHub actually returns. Robolectric supplies
 * the real org.json implementation; no Context or network is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateReleaseParsingTest {

    private val utc: ZoneId = ZoneId.of("UTC")
    private val arm64 = listOf("arm64-v8a", "armeabi-v7a")

    private fun fixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("update/$name")
        assertNotNull("missing test fixture update/$name", stream)
        return stream!!.bufferedReader().use { it.readText() }
    }

    private fun parseLatest(abis: List<String> = arm64): ReleaseInfo =
        parseGitHubRelease(JSONObject(fixture("github-release-latest.json")), abis, utc)!!

    @Test
    fun `latest release fixture parses every field`() {
        val release = parseLatest()
        assertEquals("v1.2.0", release.tagName)
        assertEquals("1.2.0", release.versionName)
        assertEquals("TAVRO 1.2.0", release.releaseTitle)
        assertEquals(
            "## What's new\n\n- Hero trailer starts faster\n- Bug fixes",
            release.changelog
        )
        assertEquals("Dec 20, 2026", release.publishedAt)
        assertEquals(
            "https://github.com/sascio/TAVRO/releases/tag/v1.2.0",
            release.htmlUrl
        )
        assertFalse(release.isPrerelease)
    }

    @Test
    fun `latest release fixture picks the device abi asset`() {
        val release = parseLatest()
        assertEquals("tavro-arm64-v8a.apk", release.apkAssetName)
        assertEquals(
            "https://github.com/sascio/TAVRO/releases/download/v1.2.0/tavro-arm64-v8a.apk",
            release.apkDownloadUrl
        )
        assertEquals(42_000_003L, release.apkSizeBytes)
    }

    @Test
    fun `asset choice follows the supported abi list`() {
        assertEquals("tavro-x86_64.apk", parseLatest(listOf("x86_64")).apkAssetName)
        // No listed ABI matches an asset, so the universal build wins.
        assertEquals("tavro-universal.apk", parseLatest(listOf("armeabi-v7a")).apkAssetName)
        assertEquals("tavro-universal.apk", parseLatest(emptyList()).apkAssetName)
    }

    @Test
    fun `release list fixture drops drafts and keeps order`() {
        val releases = parseGitHubReleaseList(
            fixture("github-releases-list.json"), arm64, utc
        )
        assertEquals(listOf("v1.3.0-beta.1", "v1.2.0", "v1.1.0"), releases.map { it.tagName })
        assertTrue(releases[0].isPrerelease)
        // The draft v9.9.9 must never win channel selection.
        assertEquals(
            "v1.2.0",
            selectLatestRelease(releases, includePrereleases = false)?.tagName
        )
        assertEquals(
            "v1.3.0-beta.1",
            selectLatestRelease(releases, includePrereleases = true)?.tagName
        )
    }

    @Test
    fun `json null name and body fall back instead of literal null text`() {
        // GitHub returns null name/body for untitled releases without notes.
        val releases = parseGitHubReleaseList(
            fixture("github-releases-list.json"), arm64, utc
        )
        val untitled = releases[1]
        assertEquals("v1.2.0", untitled.releaseTitle)
        assertEquals("Bug fixes and performance improvements.", untitled.changelog)
    }

    @Test
    fun `empty object parses to the documented defaults`() {
        val release = parseGitHubRelease(JSONObject("{}"), arm64, utc)!!
        assertEquals("v1.0.0", release.tagName)
        assertEquals("1.0.0", release.versionName)
        assertEquals("v1.0.0", release.releaseTitle)
        assertEquals("Bug fixes and performance improvements.", release.changelog)
        assertEquals("Recently", release.publishedAt)
        assertEquals(AppUpdateConfig.GITHUB_RELEASES_URL, release.htmlUrl)
        assertNull(release.apkDownloadUrl)
        assertNull(release.apkAssetName)
        assertEquals(0L, release.apkSizeBytes)
        assertFalse(release.isPrerelease)
    }

    @Test
    fun `blank fields fall back and uppercase V tag is stripped`() {
        val json = JSONObject(
            """{"tag_name":"V2.0.0","name":"  ","body":"","published_at":"",
               "html_url":"","assets":[]}"""
        )
        val release = parseGitHubRelease(json, arm64, utc)!!
        assertEquals("V2.0.0", release.tagName)
        assertEquals("2.0.0", release.versionName)
        assertEquals("V2.0.0", release.releaseTitle)
        assertEquals("Bug fixes and performance improvements.", release.changelog)
        assertEquals("Recently", release.publishedAt)
        assertEquals(AppUpdateConfig.GITHUB_RELEASES_URL, release.htmlUrl)
        assertNull(release.apkDownloadUrl)
    }

    @Test
    fun `draft single release parses to null`() {
        val json = JSONObject("""{"tag_name":"v9.9.9","draft":true}""")
        assertNull(parseGitHubRelease(json, arm64, utc))
    }

    @Test
    fun `missing or unusable assets leave the download url null`() {
        val noAssets = parseGitHubRelease(JSONObject("""{"tag_name":"v1.2.0"}"""), arm64, utc)!!
        assertNull(noAssets.apkDownloadUrl)
        assertEquals(0L, noAssets.apkSizeBytes)

        // http-only APK, non-APK asset, and an asset with no fields at all.
        val json = JSONObject(
            """{"tag_name":"v1.2.0","assets":[
                 {"name":"app.apk","size":10,
                  "browser_download_url":"http://github.com/x/app.apk"},
                 {"name":"notes.txt","size":10,
                  "browser_download_url":"https://github.com/x/notes.txt"},
                 {}]}"""
        )
        val release = parseGitHubRelease(json, arm64, utc)!!
        assertNull(release.apkDownloadUrl)
        assertNull(release.apkAssetName)
        assertEquals(0L, release.apkSizeBytes)
    }

    @Test
    fun `uppercase apk extension and string size still parse`() {
        val json = JSONObject(
            """{"tag_name":"v1.2.0","assets":[
                 {"name":"TAVRO.APK","size":"12345",
                  "browser_download_url":"https://github.com/x/TAVRO.APK"}]}"""
        )
        val release = parseGitHubRelease(json, arm64, utc)!!
        assertEquals("TAVRO.APK", release.apkAssetName)
        assertEquals(12_345L, release.apkSizeBytes)
    }

    @Test
    fun `empty release list parses to empty`() {
        assertTrue(parseGitHubReleaseList("[]", arm64, utc).isEmpty())
    }

    @Test
    fun `malformed json throws for the caller to classify`() {
        // checkForUpdates catches this and reports Error (manual) or
        // UpToDate (automatic); parsing itself must not swallow it.
        assertThrows(JSONException::class.java) {
            parseGitHubRelease(JSONObject("not json"), arm64, utc)
        }
        assertThrows(JSONException::class.java) {
            parseGitHubReleaseList("{\"not\":\"an array\"}", arm64, utc)
        }
        assertThrows(JSONException::class.java) {
            parseGitHubReleaseList("[42]", arm64, utc)
        }
    }

    @Test
    fun `published date formats in the given zone`() {
        assertEquals("Dec 20, 2026", formatReleasePublishedDate("2026-12-20T10:15:30Z", utc))
        // Same instant crosses midnight in Asia/Kolkata.
        assertEquals(
            "Dec 21, 2026",
            formatReleasePublishedDate("2026-12-20T20:00:00Z", ZoneId.of("Asia/Kolkata"))
        )
        assertEquals("Dec 20, 2026", formatReleasePublishedDate("2026-12-20T20:00:00Z", utc))
    }

    @Test
    fun `published date falls back for blank and unparseable values`() {
        assertEquals("Recently", formatReleasePublishedDate("", utc))
        assertEquals("Recently", formatReleasePublishedDate("   ", utc))
        assertEquals("not-a-date", formatReleasePublishedDate("not-a-date", utc))
        assertEquals(
            "2026-13-45",
            formatReleasePublishedDate("2026-13-45T10:00:00Z", utc)
        )
    }
}
