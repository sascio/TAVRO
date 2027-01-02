package com.tavro.ui.components

// Expert GL round52 (sascio). Compile UNVERIFIED. Pure derivations only;
// Pagination/Scrims composable wiring harness/device maangta hai.

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HeroCarouselLogicTest {

    @Test
    fun virtualPagingDefaults() {
        assertEquals(0, heroInitialPage(1))
        assertEquals(1, heroPageCount(1))
        assertEquals(1, heroPageCount(0))
        assertEquals(2500, heroInitialPage(5))
        assertEquals(5000, heroPageCount(5))
    }

    @Test
    fun actualIndexWrapsBothWays() {
        assertEquals(0, heroActualIndex(2500, 5))
        assertEquals(4, heroActualIndex(2499, 5))
        assertEquals(4, heroActualIndex(-1, 5))
        assertEquals(0, heroActualIndex(3, 0))
    }

    @Test
    fun visibleLayersCurrentPlusNeighbours() {
        val settled = visibleHeroLayers(2500, 0f, 5000, 5)
        assertEquals(listOf(2500), settled.map { it.page })
        assertEquals(1f, settled.single().visibility)
        val swiping = visibleHeroLayers(2500, 0.4f, 5000, 5)
        assertEquals(listOf(2500, 2501), swiping.map { it.page })
        assertEquals(1, swiping.last().itemIndex)
        // pageCount edge: page -1 / pageCount bahar girta hai
        assertEquals(listOf(0), visibleHeroLayers(0, 0f, 5000, 5).map { it.page })
    }

    @Test
    fun carouselHeightBranchesClamp() {
        assertEquals(600f, heroCarouselHeightDp(1200, isTV = true, isCompactHeight = false, isTablet = false))
        assertEquals(320f, heroCarouselHeightDp(800, isTV = false, isCompactHeight = true, isTablet = false))
        assertEquals(500f, heroCarouselHeightDp(1200, isTV = false, isCompactHeight = false, isTablet = true))
        assertEquals(445f, heroCarouselHeightDp(600, isTV = false, isCompactHeight = false, isTablet = false))
    }

    @Test
    fun artworkPickAndUpgrade() {
        val poster = "https://img/t/p/w500/p.jpg"
        val backdrop = "https://img/t/p/w500/b.jpg"
        assertEquals("https://img/t/p/w1280/b.jpg", heroArtworkUrl(poster, backdrop, true))
        assertEquals("https://img/t/p/w780/p.jpg", heroArtworkUrl(poster, backdrop, false))
        assertEquals("https://img/t/p/w780/b.jpg", heroArtworkUrl(null, backdrop, false))
        assertEquals(null, heroArtworkUrl(null, null, true))
    }

    @Test
    fun paginationWindowClamps() {
        assertEquals(0, heroPaginationWindowStart(0, 12))
        assertEquals(3, heroPaginationWindowStart(6, 12))
        assertEquals(5, heroPaginationWindowStart(11, 12))
    }

    @Test
    fun targetPageThresholdsAndClamp() {
        // chhota drag, kam velocity: wahi page
        assertEquals(10, resolveHeroTargetPage(10, 5000, -20f, 0f, 400f))
        // threshold paar left-swipe: agla page; right-swipe: pichla
        assertEquals(11, resolveHeroTargetPage(10, 5000, -100f, 0f, 400f))
        assertEquals(9, resolveHeroTargetPage(10, 5000, 100f, 0f, 400f))
        // kinare par clamp
        assertEquals(0, resolveHeroTargetPage(0, 5000, 100f, 900f, 400f))
    }

    @Test
    fun meltAndHudStopsShape() {
        val melt = calculateHeroMeltColorStops(Color.Black, Color.Blue, isAmoled = true)
        assertEquals(13, melt.size)
        assertEquals(0f, melt.first().first)
        assertEquals(0f, melt.first().second.alpha)
        assertEquals(1f, melt.last().first)
        assertEquals(1f, melt.last().second.alpha)
        assertTrue(melt.toList().zipWithNext().all { (a, b) -> a.first < b.first })
        val hud = calculateHudScrimColorStops(Color.Black)
        assertEquals(7, hud.size)
        assertEquals(0.40f, hud.last().second.alpha, 0.001f)
    }
}
