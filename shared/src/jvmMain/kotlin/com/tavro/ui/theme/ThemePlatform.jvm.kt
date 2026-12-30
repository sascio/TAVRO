// TAVRO jvmMain actuals for ThemePlatform expects (sascio).
// JVM is the shared test/desktop target: no glass, no sensors, no system
// bars — every hook fails soft to the same defaults the android/iOS
// actuals use before init, so commonMain callers need no JVM branches.
package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.RenderEffect

/** Monotonic clock, same contract as Android elapsedRealtime / iOS CACurrentMediaTime. */
actual fun platformElapsedRealtimeMs(): Long = System.nanoTime() / 1_000_000L

actual fun platformSupportsLiquidGlass(): Boolean = false

actual fun platformIsLowEndDevice(): Boolean = false

@Composable
actual fun rememberPlatformNightMode(): Boolean = false

@Composable
actual fun rememberPlatformTilt(): TiltState = TiltState()

// Null = Haze-only backdrop / dim fallback (documented in the expects).
actual fun platformLiquidBackdropEffect(
    preBlurPx: Float,
    saturation: Float,
    refractionStrength: Float,
): RenderEffect? = null

actual fun platformRemovalEffect(blurPx: Float, saturation: Float, luminance: Float): RenderEffect? = null

@Composable
actual fun rememberPlatformHapticTick(): () -> Unit = {}

@Composable
actual fun PlatformSystemBarsEffect(darkIcons: Boolean) = Unit

@Composable
actual fun rememberPlatformMotionScale(): Float = 1f
