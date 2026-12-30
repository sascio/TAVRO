// TAVRO glass slice (sascio): LocalGlassStyle extracted verbatim from
// ui-push LiquidGlass.kt:67 (that file stays out: LocalContext/android).
// When LiquidGlass.kt is converted/landed, its LocalGlassStyle decl MUST
// be excluded (or this file deleted in the same push) — landing both is a
// duplicate-declaration compile break. Same rule as AdaptiveCommon.
package com.tavro.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.tavro.core.GlassStyle

/**
 * Active user-selected glass material style (Frosted Glass vs Apple Liquid Glass).
 */
val LocalGlassStyle = staticCompositionLocalOf { GlassStyle.LIQUID }
