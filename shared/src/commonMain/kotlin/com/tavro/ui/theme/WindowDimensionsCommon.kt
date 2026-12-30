// TAVRO LiquidGlass slice C (sascio, 2026-12-31): rememberWindowDimensions expect
// (Adaptive.kt:122-162; Android actual verbatim LocalConfiguration/UiModeManager/isTV,
// iOS/JVM actuals read the real CMP window size, isTV = iOS TV idiom / false on JVM)
// + rememberCenteredContentPadding/AdaptiveTypography/WindowDimensions.typography
// verbatim Adaptive.kt:224-286. WindowDimensions/WindowWidthClass/LocalWindowDimensions
// already landed (AdaptiveCommon). DUPLICATE-DECL WARNING: exclude these decls from
// Adaptive.kt at PR #77 combine. Compile UNVERIFIED; CI at exact head is the gate.
package com.tavro.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
expect fun rememberWindowDimensions(): WindowDimensions

@Composable
fun rememberCenteredContentPadding(
    maxContentWidth: Dp,
    baseStart: Dp = 0.dp,
    baseEnd: Dp = baseStart,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    includeRailClearance: Boolean = true
): androidx.compose.foundation.layout.PaddingValues {
    val windowDimensions = rememberWindowDimensions()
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
    val startBase = maxOf(startSysInset, railClearance) + baseStart
    val endBase = endSysInset + baseEnd
    val availableWidth = (windowDimensions.widthDp - startBase - endBase).coerceAtLeast(0.dp)
    val extraEachSide = if (availableWidth > maxContentWidth) {
        (availableWidth - maxContentWidth) / 2f
    } else {
        0.dp
    }
    return androidx.compose.foundation.layout.PaddingValues(
        start = startBase + extraEachSide,
        end = endBase + extraEachSide,
        top = top,
        bottom = bottom
    )
}

/**
 * Adaptive typography scale ensuring body text is minimum 16sp on Android TV.
 */
object AdaptiveTypography {
    fun getTypography(isTV: Boolean): androidx.compose.material3.Typography {
        if (!isTV) return Typography
        return androidx.compose.material3.Typography(
            displayLarge = AppTypography.displayHero.copy(fontSize = androidx.compose.ui.unit.TextUnit(40f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(46f, androidx.compose.ui.unit.TextUnitType.Sp)),
            displayMedium = AppTypography.displayHero.copy(fontSize = androidx.compose.ui.unit.TextUnit(36f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(42f, androidx.compose.ui.unit.TextUnitType.Sp)),
            displaySmall = AppTypography.titleLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp)),
            headlineLarge = AppTypography.titleLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp)),
            headlineMedium = AppTypography.titleMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp)),
            headlineSmall = AppTypography.titleSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)),
            titleLarge = AppTypography.titleLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(30f, androidx.compose.ui.unit.TextUnitType.Sp)),
            titleMedium = AppTypography.titleMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp)),
            titleSmall = AppTypography.titleSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)),
            bodyLarge = AppTypography.bodyLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp)),
            bodyMedium = AppTypography.bodyMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)),
            bodySmall = AppTypography.bodySmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)),
            labelLarge = AppTypography.labelLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)),
            labelMedium = AppTypography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)),
            labelSmall = AppTypography.labelSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp))
        )
    }
}

val WindowDimensions.typography: androidx.compose.material3.Typography get() = AdaptiveTypography.getTypography(isTV)

