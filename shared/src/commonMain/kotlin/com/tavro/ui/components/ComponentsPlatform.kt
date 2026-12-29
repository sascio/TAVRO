// TAVRO UI conversion chunk 2 — expect/actual surface for components platform hooks.
// Android actuals wrap the original Android APIs; iOS actuals use UIKit.
// UI/UX unchanged per TAVRO rule.
package com.tavro.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/** System back handling (Android: BackHandler, iOS: no-op / swipe-back owned by shell). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Share sheet (Android: ACTION_SEND chooser, iOS: UIActivityViewController). */
@Composable
expect fun rememberPlatformShareText(): (subject: String, text: String) -> Unit

/**
 * Blurred filled round-rect for PrimaryButton glow/contact shadow.
 * Android actual: Paint + BlurMaskFilter on nativeCanvas (original code).
 * iOS actual: Skia Paint + MaskFilter.makeBlur via drawIntoCanvas/nativeCanvas.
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

/** Screen size in dp + landscape flag (Android: LocalConfiguration, iOS: UIScreen/window). */
data class PlatformScreenSize(val widthDp: Int, val heightDp: Int, val isLandscape: Boolean)

@Composable
expect fun rememberPlatformScreenSize(): PlatformScreenSize

/** Power-save mode flow for trailer gating (Android: PowerManager broadcast, iOS: NSProcessInfo). */
@Composable
expect fun rememberPlatformPowerSaveMode(): Boolean
