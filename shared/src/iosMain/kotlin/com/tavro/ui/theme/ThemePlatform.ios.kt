package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RenderEffect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSProcessInfo
import platform.QuartzCore.CACurrentMediaTime
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UITraitCollection
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.currentTraitCollection

actual fun platformElapsedRealtimeMs(): Long = (CACurrentMediaTime() * 1000.0).toLong()

@OptIn(ExperimentalForeignApi::class)
actual fun platformSupportsLiquidGlass(): Boolean =
    NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion >= 15 }

actual fun platformIsLowEndDevice(): Boolean =
    NSProcessInfo.processInfo.physicalMemory < 3uL * 1024uL * 1024uL * 1024uL

@Composable
actual fun rememberPlatformNightMode(): Boolean =
    UITraitCollection.currentTraitCollection.userInterfaceStyle ==
        UIUserInterfaceStyle.UIUserInterfaceStyleDark

// Null = Haze-only backdrop / dim fallback (documented in the expects).
actual fun platformLiquidBackdropEffect(
    preBlurPx: Float,
    saturation: Float,
    refractionStrength: Float,
): RenderEffect? = null

actual fun platformRemovalEffect(blurPx: Float, saturation: Float, luminance: Float): RenderEffect? = null

@Composable
actual fun rememberPlatformHapticTick(): () -> Unit = remember {
    val generator = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
    generator.prepare()
    ({ generator.impactOccurred() })
}

// Status-bar style is owned by the iOS shell (Info.plist / root VC); no-op here.
@Composable
actual fun PlatformSystemBarsEffect(darkIcons: Boolean) = Unit

@Composable
actual fun rememberPlatformMotionScale(): Float =
    if (UIAccessibilityIsReduceMotionEnabled()) 0f else 1f
