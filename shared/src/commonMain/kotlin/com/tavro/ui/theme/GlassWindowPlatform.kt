// TAVRO LiquidGlass slice C (sascio, 2026-12-31): expect surface for the Android-bound
// glass window hooks held since glass-tokens extraction. Android actuals are verbatim
// original bodies (TavroGlassTokens.kt / LiquidGlass.kt, PR #77 copy); iOS/JVM actuals
// are the original unsupported-device fallbacks (no separate OS window / no AGSL), not
// stubs: callers already branch on these gates to opaque fallbackFill / Haze paths.
// DUPLICATE-DECL WARNING: at PR #77 combine exclude isHostedInSeparateWindow/
// rememberIsHostedInSeparateWindow/ApplyWindowBlurEffect/liquidGlassBackdrop from the
// originals (or delete this file + actuals same push). Compile UNVERIFIED; CI is gate.
package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/** OS window background blur available (Android: API >= 31 `FLAG_BLUR_BEHIND` gate,
 *  verbatim `Build.VERSION_CODES.S`; iOS/JVM: sheets/dialogs render in-window, no
 *  separate-window blur, so translucent sheet fills must not be used). */
expect fun platformSupportsWindowBlur(): Boolean

/** Live AGSL refraction available (Android: API >= 33 `TIRAMISU` gate, verbatim;
 *  iOS/JVM: no AGSL RuntimeShader, Haze path is the platform path). Distinct from
 *  platformSupportsLiquidGlass (iOS >= 15 true) — do not merge the two gates. */
expect fun platformSupportsAgslLiquidGlass(): Boolean

/** True when composition lives in a separate OS window (Android: verbatim
 *  DialogWindowProvider/Popup view-tree walk; iOS/JVM: single-window, always false). */
@Composable
internal expect fun rememberIsHostedInSeparateWindow(): Boolean

/** Platform half of [ApplyWindowBlurEffect]; no defaults (wrapper owns them). */
@Composable
internal expect fun PlatformApplyWindowBlurEffect(
    enabled: Boolean,
    blurRadiusPx: Int,
    dismissing: Boolean
)

/**
 * Applies OS-level Android 12+ background blur behind standalone Dialog / ModalBottomSheet windows,
 * clearing window blur immediately on [dismissing] or disposal so there is no post-dismiss lag.
 * (Verbatim doc/signature TavroGlassTokens.kt:283-292; body delegates to expect.)
 */
@Composable
fun ApplyWindowBlurEffect(
    enabled: Boolean = LocalUiBlurEnabled.current,
    blurRadiusPx: Int = 76,
    dismissing: Boolean = false
) {
    PlatformApplyWindowBlurEffect(enabled, blurRadiusPx, dismissing)
}

/**
 * Reusable live AGSL Liquid Glass backdrop modifier for floating pills, snackbars, and cards.
 * Draws the refracted backdrop, meniscus highlights, and specular rim directly behind the composable's content.
 * (Verbatim doc/signature LiquidGlass.kt:1480-1495; Android actual is the verbatim body +
 * AGSL engine, iOS/JVM actual is the original unsupported early-return `return this`.)
 */
@Composable
expect fun Modifier.liquidGlassBackdrop(
    shape: Shape,
    cornerRadius: Dp,
    preset: LiquidGlassPreset = LiquidGlassPreset.COMPACT_PILL,
    lensCenterNormalized: Offset = Offset(0.5f, 0.5f),
    lensVelocity: Float = 0f,
    pressProgress: Float = 0f,
    backdropControllerOverride: LiquidBackdropController? = null,
    rippleCenterNormalized: Offset = Offset(0.5f, 0.5f),
    rippleProgress: Float = 0f
): Modifier
