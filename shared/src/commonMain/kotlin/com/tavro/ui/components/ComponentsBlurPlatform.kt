// Extraction (batch D): single expect split out of ComponentsPlatform.kt so
// PrimaryButton can land without the other 4 expects (PlatformBackHandler,
// rememberPlatformShareText, rememberPlatformScreenSize,
// rememberPlatformPowerSaveMode), whose android/iOS actuals pull
// activity-compose/UIKit share+screen hooks and have no JVM actual staged.
// DUPLICATE-DECL WARNING: when ComponentsPlatform.kt is landed, its
// platformDrawBlurredRoundRect expect MUST be excluded (or this file and
// its 3 actuals deleted/renamed in the same push) or compile breaks.
package com.tavro.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Blurred filled round-rect for PrimaryButton glow/contact shadow.
 * Android actual: Paint + BlurMaskFilter on nativeCanvas (original code).
 * iOS/JVM actual: layered translucent expansion approximating the blur.
 */
expect fun DrawScope.platformDrawBlurredRoundRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radiusPx: Float,
    blurPx: Float,
    color: Color,
)
