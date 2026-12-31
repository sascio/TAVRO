// Addon/plugin metadata policy (sascio, 2026-12-31, expert BW round18). Compile UNVERIFIED; exact-head CI is gate.
// Verbatim move from :core commonMain @8946019, unwired: :app/:core stay sole owners until rewire deletes originals. No secret handling.
package com.tavro.core.addons

import kotlin.test.Test
import kotlin.test.assertEquals

class AddonTransportUrlsTest {

    @Test
    fun baseUrlStripsManifestAndQuery() {
        assertEquals(
            "https://addon.example.com",
            addonTransportBaseUrl("https://addon.example.com/manifest.json?token=abc"),
        )
        assertEquals(
            "https://addon.example.com/path",
            addonTransportBaseUrl("https://addon.example.com/path/manifest.json"),
        )
    }

    @Test
    fun resourceUrlKeepsQueryAndEncodesId() {
        assertEquals(
            "https://addon.example.com/stream/movie/tt123:1:2.json?token=abc",
            buildAddonResourceUrl(
                manifestUrl = "https://addon.example.com/manifest.json?token=abc",
                resource = "stream",
                type = "movie",
                id = "tt123:1:2",
            ),
        )
    }

    @Test
    fun resourceUrlWithExtraSegment() {
        assertEquals(
            "https://addon.example.com/catalog/movie/top/skip=100.json",
            buildAddonResourceUrl(
                manifestUrl = "https://addon.example.com/manifest.json",
                resource = "catalog",
                type = "movie",
                id = "top",
                extraPathSegment = "skip=100",
            ),
        )
    }

    @Test
    fun encodeKeepsUnreservedAndColonButEncodesSpace() {
        assertEquals("a-b_c.d~e:f", "a-b_c.d~e:f".encodeAddonPathSegment())
        assertEquals("hello%20world", "hello world".encodeAddonPathSegment())
        assertEquals("tt123%3A1", "tt123%3A1".encodeAddonPathSegment())
    }
}
