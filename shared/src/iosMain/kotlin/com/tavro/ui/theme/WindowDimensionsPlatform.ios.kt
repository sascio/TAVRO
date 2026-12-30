// TAVRO LiquidGlass slice C (sascio, 2026-12-31): iOS actual reads the real CMP
// window size (LocalWindowInfo containerSize, recomposes on resize/rotation) and
// derives classes with the verbatim Android thresholds (Adaptive.kt:145-155).
// isTV: UIDevice TV idiom (false on iPhone/iPad targets).
package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiom

@Composable
actual fun rememberWindowDimensions(): WindowDimensions {
    val containerSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current.density
    val widthDp = (containerSize.width / density).dp
    val heightDp = (containerSize.height / density).dp
    val widthClass = when {
        widthDp < 600.dp -> WindowWidthClass.Compact
        widthDp < 840.dp -> WindowWidthClass.Medium
        else -> WindowWidthClass.Expanded
    }
    val heightClass = when {
        heightDp < 480.dp -> WindowHeightClass.Compact
        heightDp < 900.dp -> WindowHeightClass.Medium
        else -> WindowHeightClass.Expanded
    }
    return WindowDimensions(
        widthClass = widthClass,
        widthDp = widthDp,
        heightDp = heightDp,
        isLandscape = widthDp > heightDp,
        isTV = UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiom.UIUserInterfaceIdiomTV,
        heightClass = heightClass,
        smallestWidthDp = minOf(widthDp, heightDp)
    )
}
