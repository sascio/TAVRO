package com.tavro.ui.components

// Expert GL round52 (sascio): HeroCarousel safest visual sub-slice.
// Shipped app HeroCarousel.kt 1621L poora NAHI ported: pager/trailer/
// prefs/lifecycle/haze/entity-bound assembly caller (:app) seam par
// rehta hai. Yahan sirf Pagination + ScrimsOverlay verbatim body
// (private -> public, R.string -> Res.string) + HeroCarouselLogic
// derivations. Destination absent, unwired. Compile UNVERIFIED.

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.Motion
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.hero_slide_of_total

/**
 * Vertical right-edge Hero slide indicator:
 * - Vertically flowing 2dp-wide segments stacked top-to-bottom (4dp gap, 10dp unselected, 22dp active).
 * - Compact sliding window of 7 segments when >8 slides.
 * - Individual crisp dark segment backings for legibility over bright artwork without hazy grey boxes.
 * - Active segment auto-advance fills top-to-bottom.
 */
@Composable
fun HeroPagination(
    itemsCount: Int,
    currentVirtualPage: Int,
    progressProvider: () -> Float,
    reduceMotion: Boolean,
    currentPageOffsetFractionProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    if (itemsCount <= 1) return

    val activeIndex = ((currentVirtualPage % itemsCount) + itemsCount) % itemsCount
    val density = LocalDensity.current
    val widthPx = with(density) { 2.dp.toPx() }
    val gapPx = with(density) { 4.dp.toPx() }
    val selectedHeightPx = with(density) { 22.dp.toPx() }
    val unselectedHeightPx = with(density) { 10.dp.toPx() }
    val inflatePx = with(density) { 0.75.dp.toPx() }
    val backingWidthPx = widthPx + inflatePx * 2f
    val cornerRadius = CornerRadius(widthPx / 2f, widthPx / 2f)
    val backingCornerRadius = CornerRadius(backingWidthPx / 2f, backingWidthPx / 2f)
    val backingColor = Color.Black.copy(alpha = 0.32f)
    val trackColor = Color.White.copy(alpha = 0.32f)
    val slideDescription = stringResource(Res.string.hero_slide_of_total, activeIndex + 1, itemsCount)

    val trackModifier = modifier
        .wrapContentHeight()
        .padding(horizontal = 2.dp, vertical = 4.dp)

    if (itemsCount <= 8) {
        val dotHeights = remember(itemsCount) { FloatArray(itemsCount) }
        val dotAlphas = remember(itemsCount) { FloatArray(itemsCount) }
        val trackHeightDp = ((itemsCount - 1) * 14 + 22).dp

        Box(
            modifier = trackModifier,
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .width(2.dp)
                    .height(trackHeightDp)
                    .semantics {
                        contentDescription = slideDescription
                    }
            ) {
                val offsetFraction = currentPageOffsetFractionProvider().coerceIn(-1f, 1f)
                val continuousPage = ((activeIndex.toFloat() + offsetFraction) % itemsCount + itemsCount) % itemsCount
                var totalHeightPx = (itemsCount - 1) * gapPx

                for (index in 0 until itemsCount) {
                    val rawDiff = kotlin.math.abs(index.toFloat() - continuousPage)
                    val dist = minOf(rawDiff, itemsCount.toFloat() - rawDiff)
                    val sel = (1f - dist).coerceIn(0f, 1f)
                    val segHeightPx = unselectedHeightPx + (selectedHeightPx - unselectedHeightPx) * sel
                    val dotAlpha = 0.32f + (0.95f - 0.32f) * sel
                    dotHeights[index] = segHeightPx
                    dotAlphas[index] = dotAlpha
                    totalHeightPx += segHeightPx
                }

                var startY = (size.height - totalHeightPx) / 2f

                for (index in 0 until itemsCount) {
                    val segHeightPx = dotHeights[index]
                    val dotAlpha = dotAlphas[index]
                    val isActive = index == activeIndex

                    drawRoundRect(
                        color = backingColor,
                        topLeft = Offset(-inflatePx, startY - inflatePx),
                        size = Size(backingWidthPx, segHeightPx + inflatePx * 2f),
                        cornerRadius = backingCornerRadius
                    )

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, startY),
                        size = Size(widthPx, segHeightPx),
                        cornerRadius = cornerRadius
                    )

                    if (isActive) {
                        val fraction = if (!reduceMotion) progressProvider().coerceIn(0f, 1f) else 1f
                        if (fraction > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = dotAlpha),
                                topLeft = Offset(0f, startY),
                                size = Size(widthPx, segHeightPx * fraction),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    startY += segHeightPx + gapPx
                }
            }
        }
    } else {
        val maxVisible = 7
        val windowStart = (activeIndex - maxVisible / 2).coerceIn(0, itemsCount - maxVisible)
        val heightsPx = remember(maxVisible) { FloatArray(maxVisible) }
        val slotAlphas = remember(maxVisible) { FloatArray(maxVisible) }
        val slotActive = remember(maxVisible) { BooleanArray(maxVisible) }
        val slotStates = (0 until maxVisible).map { slot ->
            val slideIndex = windowStart + slot
            val isActive = slideIndex == activeIndex
            val isEdge = (slot == 0 && windowStart > 0) || (slot == maxVisible - 1 && windowStart + maxVisible < itemsCount)
            val targetHeight = when {
                isActive -> 22.dp
                isEdge -> 6.dp
                else -> 10.dp
            }
            val targetAlpha = if (isActive) 0.95f else 0.32f
            val animHeight by animateDpAsState(
                targetValue = targetHeight,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "compactPaginationHeight_$slot"
            )
            val animAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "compactPaginationAlpha_$slot"
            )
            Triple(animHeight, animAlpha, isActive)
        }
        val trackHeightDp = ((maxVisible - 1) * 14 + 22).dp

        Box(
            modifier = trackModifier,
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .width(2.dp)
                    .height(trackHeightDp)
                    .semantics {
                        contentDescription = slideDescription
                    }
            ) {
                var totalHeightPx = (maxVisible - 1) * gapPx
                for (slot in 0 until maxVisible) {
                    val item = slotStates[slot]
                    val hPx = with(density) { item.first.toPx() }
                    heightsPx[slot] = hPx
                    slotAlphas[slot] = item.second
                    slotActive[slot] = item.third
                    totalHeightPx += hPx
                }
                var startY = (size.height - totalHeightPx) / 2f

                for (slot in 0 until maxVisible) {
                    val segHeightPx = heightsPx[slot]
                    val alpha = slotAlphas[slot]
                    val isActive = slotActive[slot]

                    drawRoundRect(
                        color = backingColor,
                        topLeft = Offset(-inflatePx, startY - inflatePx),
                        size = Size(backingWidthPx, segHeightPx + inflatePx * 2f),
                        cornerRadius = backingCornerRadius
                    )

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, startY),
                        size = Size(widthPx, segHeightPx),
                        cornerRadius = cornerRadius
                    )

                    if (isActive) {
                        val fraction = if (!reduceMotion) progressProvider().coerceIn(0f, 1f) else 1f
                        if (fraction > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = alpha),
                                topLeft = Offset(0f, startY),
                                size = Size(widthPx, segHeightPx * fraction),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    startY += segHeightPx + gapPx
                }
            }
        }
    }
}

@Composable
fun BoxScope.HeroScrimsOverlay(
    baseBg: Color,
    animatedHazeColor: Color,
    isAmoled: Boolean,
    carouselHeight: Dp
) {
    // 2. Multi-stop vertical melt scrim (Smootherstep 11 stops)
    // Sized to the full hero rectangle, extending 2dp past bottom edge to prevent fractional rounding seam
    val meltStops = remember(baseBg, animatedHazeColor, isAmoled) {
        calculateHeroMeltColorStops(
            baseBg = baseBg,
            dominantColor = animatedHazeColor,
            isAmoled = isAmoled
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = meltStops,
                        startY = 0f,
                        endY = size.height
                    ),
                    size = Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // 3. HUD Contrast Scrim: Runs from 48dp above top of logo down to hero bottom edge
    // Alpha rises over first 60% with smootherstep from 0 to 0.40, then holds at 0.40
    val hudScrimStops = remember(baseBg) {
        calculateHudScrimColorStops(baseBg)
    }
    val hudScrimHeight = (carouselHeight * 0.55f).coerceIn(210.dp, 320.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(hudScrimHeight)
            .align(Alignment.BottomCenter)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = hudScrimStops,
                        startY = 0f,
                        endY = size.height
                    ),
                    size = Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // 4. Side vignette for start-aligned typography contrast (mirrors cleanly for Arabic RTL)
    val isRtlLayout = LocalLayoutDirection.current ==
        LayoutDirection.Rtl
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colorStops = if (isRtlLayout) {
                        arrayOf(
                            0.20f to baseBg.copy(alpha = 0.00f),
                            0.55f to baseBg.copy(alpha = 0.30f),
                            1.00f to baseBg.copy(alpha = 0.80f),
                        )
                    } else {
                        arrayOf(
                            0.00f to baseBg.copy(alpha = 0.80f),
                            0.45f to baseBg.copy(alpha = 0.30f),
                            0.80f to baseBg.copy(alpha = 0.00f),
                        )
                    }
                )
            )
    )

    // 5. Top status bar and header protection scrim (75% black down to transparent ~120dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.75f),
                    0.55f to Color.Black.copy(alpha = 0.35f),
                    1.0f to Color.Black.copy(alpha = 0.00f),
                )
            )
    )
}

