package com.tavro.ui.theme

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.tavro.ui.platform.TavroAndroidPlatform

actual fun platformElapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()

actual fun platformSupportsLiquidGlass(): Boolean = Build.VERSION.SDK_INT >= 33

actual fun platformIsLowEndDevice(): Boolean {
    val context = TavroAndroidPlatform.appContext ?: return false
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
    return am.isLowRamDevice
}

@Composable
actual fun rememberPlatformNightMode(): Boolean = isSystemInDarkTheme()

// Null = Haze-only backdrop path (documented fallback in the expect).
actual fun platformLiquidBackdropEffect(
    preBlurPx: Float,
    saturation: Float,
    refractionStrength: Float,
): RenderEffect? = null

actual fun platformRemovalEffect(blurPx: Float, saturation: Float, luminance: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < 31 || blurPx <= 0f) return null
    // Blur chain; saturation/luminance are folded into the dim fallback tint
    // by the caller on this path (full ColorMatrix chain needs API 31+ too,
    // add createColorFilterEffect here when wiring the call site).
    return AndroidRenderEffect
        .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()
}

@Composable
actual fun rememberPlatformHapticTick(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
}

@Composable
actual fun PlatformSystemBarsEffect(darkIcons: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context.findActivity() ?: TavroAndroidPlatform.activity)?.window
            ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
}

@Composable
actual fun rememberPlatformMotionScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }
}

internal fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return ctx as? Activity
}
