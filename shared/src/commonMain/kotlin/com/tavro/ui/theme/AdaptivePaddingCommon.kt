// TAVRO AdaptivePaddingCommon extraction (sascio, 2026-12-30): verbatim ui/theme/Adaptive.kt lines
// 164-222 (adaptiveHorizontalSafePadding + rememberAdaptiveHorizontalPadding). Common-safe: CMP
// WindowInsets.displayCutout/navigationBars + LocalLayoutDirection + landed LocalNavigationLayout
// (AdaptiveCommon); no LocalContext/android/java. rememberWindowDimensions (122-162, LocalConfiguration
// + LocalContext + UiModeManager) and rememberCenteredContentPadding (depends on it) HELD, not stubbed.
// DUPLICATE-DECL RISK: exclude these 2 decls from Adaptive.kt at combine (or delete this file same
// push). Compile UNVERIFIED; WindowInsets common expect vals are CI suspect #1 if red.
package com.tavro.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Applies horizontal safe insets for display cutouts (notches/camera holes) and side navigation bars,
 * optionally honoring [LocalNavigationLayout.sideRailStartClearance] without double-counting the start inset.
 */
fun Modifier.adaptiveHorizontalSafePadding(
    baseStart: Dp = 0.dp,
    baseEnd: Dp = 0.dp,
    includeRailClearance: Boolean = true
): Modifier = composed {
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
    val startSysInset = insets.calculateLeftPadding(layoutDirection)
    val endSysInset = insets.calculateRightPadding(layoutDirection)
    val navLayout = LocalNavigationLayout.current
    val railClearance = if (includeRailClearance && navLayout.hasSideRail) {
        navLayout.sideRailStartClearance
    } else {
        0.dp
    }
    val effectiveStart = maxOf(startSysInset, railClearance) + baseStart
    val effectiveEnd = endSysInset + baseEnd
    this.padding(start = effectiveStart, end = effectiveEnd)
}

/**
 * Computes [PaddingValues] combining [baseStart]/[baseEnd]
 * with horizontal display cutout, navigation bar, and left rail clearances (without double-counting).
 */
@Composable
fun rememberAdaptiveHorizontalPadding(
    baseStart: Dp = 0.dp,
    baseEnd: Dp = baseStart,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    includeRailClearance: Boolean = true
): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
    val startSysInset = insets.calculateLeftPadding(layoutDirection)
    val endSysInset = insets.calculateRightPadding(layoutDirection)
    val navLayout = LocalNavigationLayout.current
    val railClearance = if (includeRailClearance && navLayout.hasSideRail) {
        navLayout.sideRailStartClearance
    } else {
        0.dp
    }
    return PaddingValues(
        start = maxOf(startSysInset, railClearance) + baseStart,
        end = endSysInset + baseEnd,
        top = top,
        bottom = bottom
    )
}

/**
 * Computes [PaddingValues] that clears cutouts, system bars,
 * and side navigation rail while symmetrically centering content within [maxContentWidth] on wide
 * viewports (e.g. tablets), keeping lazy scroll containers full-width for touch responsiveness.
 */
