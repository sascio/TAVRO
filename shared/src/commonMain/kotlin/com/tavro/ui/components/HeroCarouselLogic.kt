package com.tavro.ui.components

// Expert GL round52 (sascio): HeroCarousel pure derivations, shipped
// HeroCarousel.kt se verbatim/adapted. PagerState seam caller ke paas:
// currentPage/offsetFraction/pageCount plain values me aate hain, isliye
// koi pager/Android/entity/prefs import NAHI. Compile UNVERIFIED.

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val HERO_SWIPE_THRESHOLD_FRACTION = 0.16f
internal const val HERO_SWIPE_VELOCITY_THRESHOLD = 300f
internal const val HERO_AUTO_ADVANCE_DURATION_MS = 10000L

/** Shipped pagerState default: virtual middle page, 1000x pageCount. */
internal fun heroInitialPage(itemCount: Int): Int =
    if (itemCount > 1) (1000 / 2) * itemCount else 0

internal fun heroPageCount(itemCount: Int): Int =
    if (itemCount > 1) itemCount * 1000 else itemCount.coerceAtLeast(1)

/** Virtual page -> actual item index (negative-safe, shipped formula). */
internal fun heroActualIndex(virtualPage: Int, itemCount: Int): Int =
    if (itemCount > 0) ((virtualPage % itemCount) + itemCount) % itemCount else 0

/** Shipped heroPageOffset, PagerState ki jagah plain seam values. */
internal fun heroPageOffset(currentPage: Int, currentPageOffsetFraction: Float, page: Int): Float =
    (currentPage - page) + currentPageOffsetFraction

/**
 * Shipped multi-plane visible layers: current +/-1, visibility>0 only,
 * page order. Caller layer.itemIndex se apna item uthata hai; yahan
 * koi MediaItem/entity field NAHI padha jaata.
 */
internal fun visibleHeroLayers(
    currentPage: Int,
    currentPageOffsetFraction: Float,
    pageCount: Int,
    itemCount: Int,
): List<HeroPageLayer> = listOf(currentPage, currentPage - 1, currentPage + 1)
    .distinct()
    .mapNotNull { page ->
        if (page !in 0 until pageCount) return@mapNotNull null
        val pageOffset = heroPageOffset(currentPage, currentPageOffsetFraction, page)
        val visibility = (1f - abs(pageOffset)).coerceIn(0f, 1f)
        if (visibility <= 0f) null
        else HeroPageLayer(page, heroActualIndex(page, itemCount), visibility, pageOffset)
    }
    .sortedBy(HeroPageLayer::page)

/** Shipped carouselHeight branches; screenHeightDp caller seam se. */
internal fun heroCarouselHeightDp(
    screenHeightDp: Int,
    isTV: Boolean,
    isCompactHeight: Boolean,
    isTablet: Boolean,
): Float = when {
    isTV -> (screenHeightDp * 0.60f + 40f).coerceIn(480f, 600f)
    isCompactHeight -> (screenHeightDp * 0.72f).coerceIn(240f, 320f)
    isTablet -> (screenHeightDp * 0.52f).coerceIn(390f, 500f)
    else -> (screenHeightDp * 0.56f + 16f).coerceIn(445f, 525f)
}

/** Shipped backdrop artwork pick + TMDB size upgrade (w500 -> w1280/w780). */
internal fun heroArtworkUrl(
    posterUrl: String?,
    backdropUrl: String?,
    isLandscapeOrLarge: Boolean,
): String? {
    val raw = if (isLandscapeOrLarge) backdropUrl ?: posterUrl else posterUrl ?: backdropUrl
    return raw?.replace("/t/p/w500/", if (isLandscapeOrLarge) "/t/p/w1280/" else "/t/p/w780/")
}

/** Shipped >8-slide pagination: 7-slot window start. */
internal fun heroPaginationWindowStart(activeIndex: Int, itemsCount: Int, maxVisible: Int = 7): Int =
    (activeIndex - maxVisible / 2).coerceIn(0, itemsCount - maxVisible)

data class HeroPageLayer(
    val page: Int,
    val itemIndex: Int,
    val visibility: Float,
    val offset: Float,
)

private fun heroPageOffset(

internal fun resolveHeroTargetPage(
    startPage: Int,
    pageCount: Int,
    totalDx: Float,
    velocityX: Float,
    widthPx: Float,
): Int {
    // Kowalski momentum projection: project where finger momentum naturally settles
    val projectedDx = totalDx + (velocityX * 0.18f)
    val pageDelta = -(projectedDx / widthPx).roundToInt()
    val rawTarget = if (pageDelta != 0) {
        startPage + pageDelta
    } else if (abs(totalDx) > widthPx * HERO_SWIPE_THRESHOLD_FRACTION || abs(velocityX) > HERO_SWIPE_VELOCITY_THRESHOLD) {
        if (totalDx > 0f || velocityX > 0f) startPage - 1 else startPage + 1
    } else {
        startPage
    }
    return rawTarget.coerceIn(0, pageCount - 1)
}

/**
 * Calculates 11-stop smootherstep vertical melt scrim color stops:
 * - Curve: a(t) = 6t^5 - 15t^4 + 10t^3 starting at 30% of hero height, reaching 1.000 at 95%
 * - Zero RGB gray-fringe: uses exact baseBg RGB at 0 alpha instead of Color.Transparent
 * - LCD mode: drifts toward dominant muted color in middle (k(t) = 0.25 * 4t(1-t)) and returns to pure baseBg
 * - AMOLED mode: pure #000000 with 0 tint for 100% 0-nit OLED shutoff
 */
internal fun calculateHeroMeltColorStops(
    baseBg: Color,
    dominantColor: Color,
    isAmoled: Boolean
): Array<Pair<Float, Color>> {
    val tValues = floatArrayOf(0.0f, 0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f)
    val fractions = floatArrayOf(0.300f, 0.365f, 0.430f, 0.495f, 0.560f, 0.625f, 0.690f, 0.755f, 0.820f, 0.885f, 0.950f)
    val alphas = floatArrayOf(0.000f, 0.009f, 0.058f, 0.163f, 0.317f, 0.500f, 0.683f, 0.837f, 0.942f, 0.991f, 1.000f)

    val stops = mutableListOf<Pair<Float, Color>>()
    val zeroAlphaBg = baseBg.copy(alpha = 0f)
    stops.add(0.0f to zeroAlphaBg)

    for (i in tValues.indices) {
        val t = tValues[i]
        val fraction = fractions[i]
        val alpha = alphas[i]

        val rgbColor = if (isAmoled) {
            baseBg
        } else {
            val k = (0.25f * 4f * t * (1f - t)).coerceIn(0f, 0.25f)
            lerp(baseBg, dominantColor, k)
        }
        stops.add(fraction to rgbColor.copy(alpha = alpha))
    }

    stops.add(1.0f to baseBg.copy(alpha = 1.0f))
    return stops.toTypedArray()
}

/**
 * Calculates HUD contrast scrim stops:
 * - Runs from 48dp above top of logo down to hero bottom edge
 * - Alpha rises over the first 60% of its height with smootherstep from 0 to 0.40, then holds at 0.40
 */
internal fun calculateHudScrimColorStops(
    baseBg: Color
): Array<Pair<Float, Color>> {
    val zeroAlphaBg = baseBg.copy(alpha = 0f)
    val maxHudAlpha = 0.40f

    return arrayOf(
        0.00f to zeroAlphaBg,
        0.12f to baseBg.copy(alpha = maxHudAlpha * 0.058f),
        0.24f to baseBg.copy(alpha = maxHudAlpha * 0.317f),
        0.36f to baseBg.copy(alpha = maxHudAlpha * 0.683f),
        0.48f to baseBg.copy(alpha = maxHudAlpha * 0.942f),
        0.60f to baseBg.copy(alpha = maxHudAlpha),
        1.00f to baseBg.copy(alpha = maxHudAlpha)
    )
}
