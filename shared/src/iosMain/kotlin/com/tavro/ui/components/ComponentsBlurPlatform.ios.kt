package com.tavro.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

actual fun DrawScope.platformDrawBlurredRoundRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radiusPx: Float,
    blurPx: Float,
    color: Color,
) {
    // Layered translucent expansion approximates the Android BlurMaskFilter
    // glow/shadow without nativeCanvas Skia interop.
    val layers = if (blurPx <= 0f) 1 else 6
    for (i in layers downTo 1) {
        val grow = blurPx * i / layers
        drawRoundRect(
            color = color.copy(alpha = color.alpha / layers),
            topLeft = Offset(left - grow, top - grow),
            size = Size((right - left) + grow * 2, (bottom - top) + grow * 2),
            cornerRadius = CornerRadius(radiusPx + grow, radiusPx + grow),
        )
    }
}
