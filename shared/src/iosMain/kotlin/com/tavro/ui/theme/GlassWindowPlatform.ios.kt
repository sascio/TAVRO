// TAVRO LiquidGlass slice C (sascio, 2026-12-31): iOS actuals = original
// unsupported-device fallbacks. No separate OS window exists for CMP sheets/dialogs
// here, so window blur is a no-op and sheet fills use opaque fallbackFill (same as
// Android API < 31); no AGSL RuntimeShader, so liquidGlassBackdrop is the original
// unsupported early-return and tavroGlassCard takes its Haze branch (gate-checked).
package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

actual fun platformSupportsWindowBlur(): Boolean = false

actual fun platformSupportsAgslLiquidGlass(): Boolean = false

@Composable
internal actual fun rememberIsHostedInSeparateWindow(): Boolean = false

@Composable
internal actual fun PlatformApplyWindowBlurEffect(
    enabled: Boolean,
    blurRadiusPx: Int,
    dismissing: Boolean
) = Unit

@Composable
actual fun Modifier.liquidGlassBackdrop(
    shape: Shape,
    cornerRadius: Dp,
    preset: LiquidGlassPreset,
    lensCenterNormalized: Offset,
    lensVelocity: Float,
    pressProgress: Float,
    backdropControllerOverride: LiquidBackdropController?,
    rippleCenterNormalized: Offset,
    rippleProgress: Float
): Modifier = this

/** Expert BJ round15 (sascio): no AGSL RuntimeShader here; unreachable because
 *  platformSupportsAgslLiquidGlass() is false, LiquidGlassBackdropLayer takes its
 *  original Haze/background fallback. */
internal actual fun liquidGlassAgslBackdropModifier(
    controller: LiquidBackdropController,
    shape: Shape,
    cornerRadiusPx: Float,
    paddingPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    preBlurPx: Float,
    chromaticAberration: Float,
    depthEffect: Float,
    lensCenter: Offset,
    lensVelocity: Float,
    pressEnergy: Float,
    lightState: LiquidLightState,
    surfaceTint: Color,
    highlightAlpha: Float,
    strokeWidthPx: Float,
    strokeBlurPx: Float,
    backgroundFill: Color,
    isHeaderBar: Boolean,
    rippleCenter: Offset,
    rippleProgress: Float,
    prismStrength: Float
): Modifier = Modifier
