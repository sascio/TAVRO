package com.tavro.ui.theme.tokens

import kotlin.math.max

/**
 * Dimension, spacing, radius and adaptive-breakpoint tokens transcribed
 * from the Android theme (`ui/theme/Dimens.kt`, `ui/theme/Shape.kt`, and the
 * breakpoint logic of `ui/theme/Adaptive.kt`).
 *
 * All values are plain dp floats: the Android side wraps them with `.dp`,
 * a Compose Multiplatform side does the same. No platform type is needed to
 * carry the numbers, so they live in commonMain as-is.
 */
object ThemeDimensTokens {

    // Spacing scale (strict 4dp/8dp grid)
    const val Spacing2: Float = 2f
    const val Spacing4: Float = 4f
    const val Spacing8: Float = 8f
    const val Spacing12: Float = 12f
    const val Spacing16: Float = 16f
    const val Spacing20: Float = 20f
    const val Spacing24: Float = 24f
    const val Spacing32: Float = 32f
    const val Spacing40: Float = 40f
    const val Spacing48: Float = 48f
    const val Spacing56: Float = 56f
    const val Spacing64: Float = 64f
    const val Spacing72: Float = 72f
    const val Spacing96: Float = 96f

    // Screen horizontal margins
    const val ScreenHorizontalMarginPhone: Float = 16f
    const val ScreenHorizontalMarginTablet: Float = 24f
    const val ScreenHorizontalMarginExpandedTablet: Float = 32f
    const val ScreenHorizontalMarginTv: Float = 48f

    fun tvHorizontalMarginDp(screenWidthDp: Float): Float =
        max(48f, screenWidthDp * 0.05f)

    // Adaptive horizontal / tablet layout bounds
    const val MaxSheetWidth: Float = 560f
    const val MaxDialogWidth: Float = 420f
    const val MaxContentWidth: Float = 760f
    const val MaxWideContentWidth: Float = 820f
    const val MaxSplitLayoutWidth: Float = 1280f

    // Poster and grid geometry
    const val PosterGap: Float = 8f
    const val PosterWidthCompact: Float = 128f
    const val PosterAspectRatio: Float = 2f / 3f
    const val BackdropAspectRatio: Float = 16f / 9f

    // Min touch target and component heights
    const val MinTouchTarget: Float = 48f
    const val ButtonHeight: Float = 48f
    const val ChipHeight: Float = 36f
    const val ToggleWidth: Float = 44f
    const val ToggleHeight: Float = 24f
    const val ToggleKnobSize: Float = 18f
    const val DragHandleWidth: Float = 36f
    const val DragHandleHeight: Float = 4f
    const val NavBarHeight: Float = 62f
    const val BottomClearanceFloating: Float = 88f
    const val BottomClearanceDocked: Float = 74f
    const val NavRailWidth: Float = 72f
    const val NavRailWidthCompact: Float = 64f
    const val NavRailWidthTablet: Float = 84f
    const val NavRailTabletFloatingWidth: Float = 76f
    const val NavRailOuterMargin: Float = 12f

    // Hairline and stroke constants
    const val HairlineWidth: Float = 0.5f
    const val StrokeWidth: Float = 1f
    const val StrokeWidthEmphasized: Float = 1.5f

    // Icon size scale (4dp grid)
    const val IconXs: Float = 12f
    const val IconS: Float = 16f
    const val IconM: Float = 20f
    const val IconL: Float = 24f
    const val IconXl: Float = 32f
}

/**
 * Corner-radius tokens (concentric 4dp-grid system). Shape objects
 * themselves stay in the UI layer; the radii they are built from are here.
 * Material shape roles on Android: small = [S], medium = [M], large = [L];
 * sheet shape rounds only the top corners at [Sheet]; the full/pill shape
 * is a circle.
 */
object ThemeRadiiTokens {
    const val Xs: Float = 4f
    const val S: Float = 8f
    const val M: Float = 12f
    const val Card: Float = 16f
    const val L: Float = 20f
    const val Pill: Float = 24f
    const val Dialog: Float = 28f
    const val Sheet: Float = 28f

    /** Curved-edge shapes round one side at this radius. */
    const val CurvedEdge: Float = 110f

    /** Optical nested radius: inner = max([Xs], outer - inset). */
    fun concentricDp(outerRadiusDp: Float, insetDp: Float): Float =
        max(outerRadiusDp - insetDp, Xs)
}

enum class WindowWidthClassToken {
    /** Phones in portrait (< 600dp). */
    COMPACT,

    /** Foldables, small tablets, landscape phones (600dp - 839dp). */
    MEDIUM,

    /** Large tablets, desktops, TV (>= 840dp). */
    EXPANDED,
}

enum class WindowHeightClassToken {
    /** Landscape phones, compact split-screen (< 480dp). */
    COMPACT,

    /** Tablets landscape, unfolded foldables, portrait phones (480dp - 899dp). */
    MEDIUM,

    /** Tall tablets portrait (>= 900dp). */
    EXPANDED,
}

/**
 * Window-size classification as pure functions of dp extents. The Android
 * side feeds these from its configuration; any other platform feeds them
 * from its window size. TV detection itself is platform input ([isTv]),
 * never derived here.
 */
object AdaptiveTokens {
    const val WidthMediumMinDp: Float = 600f
    const val WidthExpandedMinDp: Float = 840f
    const val HeightMediumMinDp: Float = 480f
    const val HeightExpandedMinDp: Float = 900f

    /** Default window the theme assumes before real dimensions arrive. */
    const val DefaultWidthDp: Float = 412f
    const val DefaultHeightDp: Float = 915f

    /** Bottom clearance screens reserve for the floating navbar. */
    const val DefaultBottomNavClearanceDp: Float = 94f

    /** Bottom padding when there is no bottom navigation. */
    const val NoBottomNavPaddingDp: Float = 28f

    fun widthClass(widthDp: Float): WindowWidthClassToken = when {
        widthDp < WidthMediumMinDp -> WindowWidthClassToken.COMPACT
        widthDp < WidthExpandedMinDp -> WindowWidthClassToken.MEDIUM
        else -> WindowWidthClassToken.EXPANDED
    }

    fun heightClass(heightDp: Float): WindowHeightClassToken = when {
        heightDp < HeightMediumMinDp -> WindowHeightClassToken.COMPACT
        heightDp < HeightExpandedMinDp -> WindowHeightClassToken.MEDIUM
        else -> WindowHeightClassToken.EXPANDED
    }

    fun smallestWidthDp(widthDp: Float, heightDp: Float): Float =
        minOf(widthDp, heightDp)

    /** True on phone hardware (either orientation), false on tablets and TV. */
    fun isPhone(widthDp: Float, heightDp: Float, isTv: Boolean): Boolean =
        smallestWidthDp(widthDp, heightDp) < WidthMediumMinDp && !isTv

    fun bottomContentPaddingDp(hasBottomNav: Boolean, bottomNavClearanceDp: Float): Float =
        if (hasBottomNav) bottomNavClearanceDp else NoBottomNavPaddingDp
}
