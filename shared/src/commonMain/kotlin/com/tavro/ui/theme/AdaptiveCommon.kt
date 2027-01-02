// TAVRO AdaptiveCommon extraction (sascio, 2026-12-30): verbatim subset of ui/theme/Adaptive.kt
// lines 26-119 (WindowWidthClass/WindowHeightClass/NavigationLayoutState/LocalNavigationLayout/
// LocalWindowDimensions/WindowDimensions). rememberWindowDimensions + padding helpers stay out
// (platform-bound). DUPLICATE-DECL RISK: when original Adaptive.kt lands, exclude these
// decls from it (or delete this file in same push). Compile UNVERIFIED.
package com.tavro.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowWidthClass {
    Compact,   // Phones in portrait (< 600dp)
    Medium,    // Foldables, Small Tablets, Landscape Phones (600dp - 839dp)
    Expanded   // Large Tablets, Desktops, TV (>= 840dp)
}

enum class WindowHeightClass {
    Compact,   // Landscape phones, compact split-screen (< 480dp)
    Medium,    // Tablets landscape, unfolded foldables, portrait phones (480dp - 899dp)
    Expanded   // Tall tablets portrait (>= 900dp)
}

/**
 * Navigation shell clearance context exposed by [com.tavro.ui.navigation.AppNavHost]
 * so nested screens clear the floating/docked navbar or left frosted glass rail cleanly
 * without hardcoding portrait offsets or double-counting left display cutouts.
 */
data class NavigationLayoutState(
    val hasBottomNav: Boolean = true,
    val hasSideRail: Boolean = false,
    val isRailFloating: Boolean = false,
    val isCompactRail: Boolean = false,
    val sideRailStartClearance: Dp = 0.dp,
    val bottomNavClearance: Dp = 94.dp
) {
    val recommendedBottomContentPadding: Dp
        get() = if (hasBottomNav) bottomNavClearance else 28.dp
}

val LocalNavigationLayout = compositionLocalOf { NavigationLayoutState() }

val LocalWindowDimensions = compositionLocalOf {
    WindowDimensions(
        widthClass = WindowWidthClass.Compact,
        widthDp = 412.dp,
        heightDp = 915.dp,
        isLandscape = false,
        isTV = false
    )
}

data class WindowDimensions(
    val widthClass: WindowWidthClass,
    val widthDp: Dp,
    val heightDp: Dp,
    val isLandscape: Boolean,
    val isTV: Boolean,
    val heightClass: WindowHeightClass = when {
        heightDp < 480.dp -> WindowHeightClass.Compact
        heightDp < 900.dp -> WindowHeightClass.Medium
        else -> WindowHeightClass.Expanded
    },
    val smallestWidthDp: Dp = minOf(widthDp, heightDp)
) {
    /** True on actual phone hardware (portrait OR landscape), distinguishing phones from tablets. */
    val isPhone: Boolean get() = smallestWidthDp < 600.dp && !isTV

    /** True on genuine tablets & unfolded foldables (smallest width >= 600dp). */
    val isTablet: Boolean get() = smallestWidthDp >= 600.dp && !isTV

    /** True when viewport height is constrained (landscape phones & compact split-screen < 480dp). */
    val isCompactHeight: Boolean get() = heightClass == WindowHeightClass.Compact

    /** True on any wide viewport >= 600dp (tablets, foldables, or landscape phones). */
    val isWideViewport: Boolean get() = widthClass != WindowWidthClass.Compact || isLandscape

    /** True specifically for phones held horizontally in landscape orientation. */
    val isPhoneLandscape: Boolean get() = isPhone && isLandscape

    /** True when navigation chrome should move from the bottom pill to a left frosted rail. */
    val useSideNavigationRail: Boolean get() = isTV || isTablet || isPhoneLandscape

    val horizontalMargin: Dp get() = when {
        isTV -> Dimens.tvHorizontalMargin(widthDp)
        isTablet && widthClass == WindowWidthClass.Expanded -> Dimens.screenHorizontalMarginExpandedTablet
        isTablet || isPhoneLandscape -> Dimens.screenHorizontalMarginTablet
        else -> Dimens.screenHorizontalMarginPhone
    }

    /** Computes adaptive grid column counts from available container width. */
    fun posterGridColumns(
        minItemWidth: Dp = 150.dp,
        gap: Dp = 12.dp,
        minCols: Int = 2,
        maxCols: Int = 6,
        reservedStartDp: Dp = 0.dp
    ): Int {
        val usable = (widthDp - reservedStartDp - horizontalMargin * 2).coerceAtLeast(minItemWidth)
        return ((usable + gap) / (minItemWidth + gap)).toInt().coerceIn(minCols, maxCols)
    }

    /** Safe height ceiling for dialogs and overlays in compact landscape mode. */
    fun dialogMaxHeight(verticalMargin: Dp = 32.dp): Dp = (heightDp - verticalMargin).coerceAtLeast(220.dp)
}
