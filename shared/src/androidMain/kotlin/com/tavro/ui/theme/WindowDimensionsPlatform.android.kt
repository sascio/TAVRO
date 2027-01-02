// TAVRO LiquidGlass slice C (sascio, 2026-12-31): verbatim Adaptive.kt:122-162
// (LocalConfiguration + UiModeManager/leanback isTV), actual keyword only.
package com.tavro.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
actual fun rememberWindowDimensions(): WindowDimensions {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val widthDp = configuration.screenWidthDp.dp
    val heightDp = configuration.screenHeightDp.dp
    val smallestWidthDp = if (configuration.smallestScreenWidthDp > 0) {
        configuration.smallestScreenWidthDp.dp
    } else {
        minOf(widthDp, heightDp)
    }
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val isTV = remember(context) {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isLeanback = context.packageManager.hasSystemFeature("android.software.leanback")
        val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        isLeanback || isTvMode
    }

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
        isLandscape = isLandscape,
        isTV = isTV,
        heightClass = heightClass,
        smallestWidthDp = smallestWidthDp
    )
}
