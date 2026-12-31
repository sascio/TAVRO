// Expert EV round36 home-hero lane (sascio, 2026-12-31). Head 41855d1.
// Pure-helper tests only: no CatalogRow/MediaItem/history item is
// constructed and no identity field is read.
package com.tavro.ui.home

import kotlin.test.Test
import kotlin.test.assertEquals

class HomeHeroAssemblyTest {

    @Test
    fun sectionsRenderInOrderOnlyWhenSupplied() {
        assertEquals(
            listOf(
                HomeHeroSection.HERO,
                HomeHeroSection.CONTINUE_WATCHING,
                HomeHeroSection.TOP_10,
            ),
            homeHeroSections(hasHero = true, continueCount = 3, top10Count = 10),
        )
        assertEquals(
            listOf(HomeHeroSection.CONTINUE_WATCHING),
            homeHeroSections(hasHero = false, continueCount = 1, top10Count = 0),
        )
        assertEquals(
            emptyList(),
            homeHeroSections(hasHero = false, continueCount = 0, top10Count = 0),
        )
    }

    @Test
    fun top10CapKeepsFirstTenInCallerOrder() {
        assertEquals((1..10).toList(), homeTop10Capped((1..14).toList()))
        assertEquals(listOf("a", "b"), homeTop10Capped(listOf("a", "b")))
        assertEquals(emptyList(), homeTop10Capped(emptyList<Int>()))
    }
}
