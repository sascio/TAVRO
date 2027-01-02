// TAVRO UI conversion chunk 1 — expect/actual surface for theme platform hooks.
// Android actuals wrap the original Android APIs; iOS actuals use UIKit/CoreMotion.
// UI/UX unchanged per TAVRO rule.
package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.RenderEffect

/** Monotonic clock (Android: SystemClock.elapsedRealtime, iOS: CACurrentMediaTime*1000). */
expect fun platformElapsedRealtimeMs(): Long

/** True when the device can do hardware backdrop blur at full glass quality. */
expect fun platformSupportsLiquidGlass(): Boolean

/** True on low-RAM / low-end devices where glass effects degrade (Android: ActivityManager.isLowRamDevice). */
expect fun platformIsLowEndDevice(): Boolean

/** Current UI mode night flag (Android: UiModeManager/Configuration, iOS: UITraitCollection). */
@Composable
expect fun rememberPlatformNightMode(): Boolean

/** Device tilt in radians for glass specular highlight (Android: accelerometer, iOS: CoreMotion). */
@Composable
expect fun rememberPlatformTilt(): TiltState

data class TiltState(val pitchRad: Float = 0f, val rollRad: Float = 0f)

/**
 * Backdrop render effect for liquid glass (blur + vibrancy + refraction).
 * Android actual: RenderEffect chain + RuntimeShader AGSL (API 33+), blur-only API 31+.
 * iOS actual: Haze backdrop + Skia RuntimeEffect port of LIQUID_REFRACTION_AGSL,
 * or null to fall back to the Haze-only path already spike-proven on iOS.
 */
expect fun platformLiquidBackdropEffect(
    preBlurPx: Float,
    saturation: Float,
    refractionStrength: Float,
): RenderEffect?

/** Removal-motion optical effect (blur+saturation chain). Null = dim fallback. */
expect fun platformRemovalEffect(blurPx: Float, saturation: Float, luminance: Float): RenderEffect?

/** System haptic tick (Android: View.performHapticFeedback, iOS: UIImpactFeedbackGenerator). */
@Composable
expect fun rememberPlatformHapticTick(): () -> Unit

/** Status/navigation bar icon appearance (Android: WindowCompat, iOS: UIStatusBarStyle via shell). */
@Composable
expect fun PlatformSystemBarsEffect(darkIcons: Boolean)

/** Reduced-motion / animator duration scale (Android: Settings.Global, iOS: UIAccessibility). */
@Composable
expect fun rememberPlatformMotionScale(): Float
