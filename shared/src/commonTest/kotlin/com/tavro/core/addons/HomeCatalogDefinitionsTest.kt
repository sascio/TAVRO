// Addon/plugin metadata policy (sascio, 2026-12-31, expert BW round18). Compile UNVERIFIED; exact-head CI is gate.
// Verbatim move from :core commonMain @8946019, unwired: :app/:core stay sole owners until rewire deletes originals. No secret handling.
package com.tavro.core.addons

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Expert L (sascio, 2026-12-31): pins HomeCatalogDefinitions behaviour as it
// graduates from core/src/main/java (androidMain) to :core commonMain.
// Expectations hand-derived from the original implementation; CI is the gate.
class HomeCatalogDefinitionsTest {

    private fun definition() = HomeCatalogDefinition(
        key = "catalog:movie:top",
        defaultTitle = "Top (Movies)",
        catalogName = "Top",
        addonName = "Catalog",
        manifestUrl = "https://catalog.nuvio.tv/manifest.json",
        type = "movie",
        catalogId = "top",
        supportsPagination = true,
    )

    @Test
    fun catalogUrlWithoutExtras() {
        assertEquals(
            "https://catalog.nuvio.tv/catalog/movie/top.json",
            definition().buildCatalogUrl(),
        )
        // skip=0 and blank search/genre are omitted, not encoded.
        assertEquals(
            "https://catalog.nuvio.tv/catalog/movie/top.json",
            definition().buildCatalogUrl(skip = 0, genre = " ", search = ""),
        )
    }

    @Test
    fun catalogUrlEncodesExtrasInSearchGenreSkipOrder() {
        assertEquals(
            "https://catalog.nuvio.tv/catalog/movie/top/" +
                "search=a%20b%26c&genre=Action&skip=100.json",
            definition().buildCatalogUrl(skip = 100, genre = "Action", search = "a b&c"),
        )
    }

    @Test
    fun titleAppendsTypeLabelOnlyWhenMissing() {
        assertEquals("Top (Movies)", formatHomeCatalogTitle("Top", "movie"))
        assertEquals("Top Movies", formatHomeCatalogTitle("Top Movies", "movie"))
        assertEquals("Popular (Series)", formatHomeCatalogTitle("Popular", "series"))
        assertEquals("Anime Hub", formatHomeCatalogTitle("Anime Hub", "anime"))
    }

    @Test
    fun paginationSupportComesFromSkipExtra() {
        assertTrue(
            AddonCatalog(
                type = "movie", id = "top", name = "Top",
                extra = listOf(AddonExtraProperty(name = "skip")),
            ).supportsPagination(),
        )
        assertFalse(
            AddonCatalog(
                type = "movie", id = "top", name = "Top",
                extra = listOf(AddonExtraProperty(name = "search")),
            ).supportsPagination(),
        )
    }

    private fun addon(enabled: Boolean = true) = ManagedAddon(
        manifestUrl = "https://catalog.nuvio.tv/manifest.json",
        enabled = enabled,
        manifest = AddonManifest(
            id = "catalog",
            name = "Catalog",
            catalogs = listOf(
                AddonCatalog(
                    type = "movie", id = "top", name = "Top",
                    extra = listOf(
                        AddonExtraProperty(name = "skip"),
                        AddonExtraProperty(name = "search"),
                    ),
                ),
                AddonCatalog(
                    type = "series", id = "gated", name = "Gated",
                    extra = listOf(AddonExtraProperty(name = "genre", isRequired = true)),
                ),
            ),
        ),
    )

    @Test
    fun homeDefinitionsSkipDisabledAddonsAndRequiredExtraCatalogs() {
        val definitions = buildHomeCatalogDefinitions(listOf(addon(), addon(enabled = false)))
        assertEquals(1, definitions.size)
        assertEquals("catalog:movie:top", definitions.single().key)
        assertTrue(definitions.single().supportsPagination)
        assertTrue(definitions.single().cacheKey.startsWith("catalog:movie:top|"))
    }

    @Test
    fun searchDefinitionsKeepOnlySearchableCatalogs() {
        val definitions = buildSearchCatalogDefinitions(listOf(addon()))
        assertEquals(listOf("catalog:movie:top"), definitions.map { it.key })
    }
}
