// TAVRO expert AD round7 (sascio): HomeCatalogLocalizer pure-mapping guard tests.
package com.tavro.ui.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeCatalogLocalizerTest {

    @Test
    fun exactTitleMapsToResource() {
        assertTrue(HomeCatalogLocalizer.titleText("Trending Today") is LocalizedCatalogText.Resource)
        assertTrue(HomeCatalogLocalizer.titleText("  popular movies ") is LocalizedCatalogText.Resource)
    }

    @Test
    fun regionalTitleMapsToTemplate() {
        // Place form ("Trending in %1$s") and adjective form ("Popular %1$s Movies").
        assertTrue(HomeCatalogLocalizer.titleText("Trending in India") is LocalizedCatalogText.Template)
        assertTrue(HomeCatalogLocalizer.titleText("Popular Korean Movies") is LocalizedCatalogText.Template)
    }

    @Test
    fun unknownRegionFallsThroughToRaw() {
        assertEquals(
            LocalizedCatalogText.Raw("Trending in Atlantis"),
            HomeCatalogLocalizer.titleText("Trending in Atlantis")
        )
    }

    @Test
    fun unknownAndEmptyTitleStayRaw() {
        assertEquals(
            LocalizedCatalogText.Raw("Some Addon Rail"),
            HomeCatalogLocalizer.titleText("Some Addon Rail")
        )
        assertEquals(LocalizedCatalogText.Raw(""), HomeCatalogLocalizer.titleText(""))
    }

    @Test
    fun subtitleExactStaticOverrideAndNull() {
        assertTrue(
            HomeCatalogLocalizer.subtitleText("Top trending titles today")
                is LocalizedCatalogText.Resource
        )
        assertTrue(
            HomeCatalogLocalizer.subtitleText("Tollywood blockbusters & releases")
                is LocalizedCatalogText.Template
        )
        assertNull(HomeCatalogLocalizer.subtitleText(null))
        assertEquals(
            LocalizedCatalogText.Raw("Custom subtitle"),
            HomeCatalogLocalizer.subtitleText("Custom subtitle")
        )
    }

    @Test
    fun eyebrowExactAndRaw() {
        assertTrue(HomeCatalogLocalizer.eyebrowText("Trending") is LocalizedCatalogText.Resource)
        assertEquals(
            LocalizedCatalogText.Raw("Custom"),
            HomeCatalogLocalizer.eyebrowText("Custom")
        )
        assertNull(HomeCatalogLocalizer.eyebrowText(null))
    }
}
