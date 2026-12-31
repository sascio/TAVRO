// Addon/plugin metadata policy (sascio, 2026-12-31, expert BW round18). Compile UNVERIFIED; exact-head CI is gate.
// Verbatim move from :core commonMain @8946019, unwired: :app/:core stay sole owners until rewire deletes originals. No secret handling.
package com.tavro.core.addons

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Port of the androidMain AddonRepositoryUrlNormalizationTest cases (same
 * inputs/expectations) onto the commonMain extraction, plus default-URL pins.
 * The androidMain test stays and keeps covering the delegating companion.
 */
class AddonManifestUrlsTest {

    @Test
    fun defaultManifestUrlsPinned() {
        assertEquals("https://catalog.nuvio.tv/manifest.json", AddonManifestUrls.DEFAULT_CATALOG_MANIFEST_URL)
        assertEquals("https://opensubtitles-v3.strem.io/manifest.json", AddonManifestUrls.DEFAULT_OPENSUBTITLES_MANIFEST_URL)
    }

    @Test
    fun trailingSlashDoesNotDuplicateManifestJson() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("https://torrentio.strem.fun/manifest.json/"),
        )
    }

    @Test
    fun trailingSlashOnBaseUrlAppendsManifestJsonOnce() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("https://torrentio.strem.fun/"),
        )
    }

    @Test
    fun stremioSchemeConvertedToHttps() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("stremio://torrentio.strem.fun/manifest.json/"),
        )
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("STREMIO://torrentio.strem.fun/manifest.json"),
        )
    }

    @Test
    fun queryParametersPreservedWithManifestJson() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json?providers=yts&sort=quality",
            AddonManifestUrls.normalizeAddonUrl("https://torrentio.strem.fun/manifest.json?providers=yts&sort=quality"),
        )
        assertEquals(
            "https://torrentio.strem.fun/manifest.json?providers=yts",
            AddonManifestUrls.normalizeAddonUrl("https://torrentio.strem.fun/?providers=yts"),
        )
    }

    @Test
    fun multipleTrailingSlashes() {
        assertEquals(
            "https://addon.example.com/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("https://addon.example.com/manifest.json///"),
        )
    }

    @Test
    fun schemelessUrlGetsHttpsScheme() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("torrentio.strem.fun/manifest.json"),
        )
    }

    @Test
    fun baseUrlWithoutTrailingSlashAppendsManifestJson() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            AddonManifestUrls.normalizeAddonUrl("https://torrentio.strem.fun"),
        )
    }
}
