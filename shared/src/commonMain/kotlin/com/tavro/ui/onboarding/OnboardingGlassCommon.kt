package com.tavro.ui.onboarding

// Slice B extraction (sascio): OnboardingTokens + onboardingGlassSurface verbatim
// from ui-push OnboardingAtmosphere.kt (rest of that file stays out: android-Build/
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.tavro.core.GlassStyle
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroLiquidGlassTokens
import com.tavro.ui.theme.LiquidGlassVariant
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.platformIsLowEndDevice
import com.tavro.ui.theme.platformSupportsLiquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Onboarding Design Tokens & Atmosphere.
 * Delegates canonical colors, glass fills, hairlines, and radii to [ui/theme/].
 */
object OnboardingTokens {
    val DarkBackground: Color get() = TavroColors.Background
    val AmoledBackground: Color get() = TavroColors.AmoledBackground

    val GlassFill: Color = Color.White.copy(alpha = 0.07f)
    val GlassFillPressed: Color get() = TavroColors.SurfaceElevated
    val GlassFallbackFill: Color get() = TavroColors.GlassFallbackDark
    val GlassHairlineBorder: Color get() = TavroColors.HairlineBorder
    val HairlineDivider: Color get() = TavroColors.HairlineDivider

    // Soft Haze Atmosphere Blobs (delegating to canonical TavroColors ambient tones)
    val HazeIndigo: Color get() = TavroColors.AmbientIndigo
    val HazeRose: Color get() = TavroColors.AmbientRose
    val HazeTeal: Color get() = TavroColors.AmbientTeal

    val TextDarkButton: Color get() = TavroColors.TextDark
    val TextMuted55: Color get() = TavroColors.TextWhite54
    val TextMuted50: Color get() = TavroColors.TextWhite54
    val TextMuted45: Color get() = TavroColors.TextWhite45
    val TextMuted70: Color get() = TavroColors.TextWhite72
    val TextWhite90: Color get() = TavroColors.TextWhite88
    val TextWhite18: Color = Color.White.copy(alpha = 0.18f)

    val HairlineWidth: Dp get() = Dimens.HairlineWidth
}

/**
 * Standard frosted glass surface helper for onboarding controls & overlays.
 * Honors [LocalUiBlurEnabled], [LocalAmoledMode], [Context.isLowEndHardware], and API >= 31.
 */
fun Modifier.onboardingGlassSurface(
    shape: Shape,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
    customFill: Color? = null,
    fallbackFill: Color? = null,
    borderAlpha: Float = 0.16f,
): Modifier = composed {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val resolvedAmoled = isAmoled || LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = platformIsLowEndDevice()
    val resolvedFallback = fallbackFill ?: TavroGlassTokens.fallbackFill(resolvedAmoled)
    val explicitTintOverride = customFill?.takeIf {
        it != OnboardingTokens.GlassFill && it != Color(0xCC0D1017)
    }
    val canBlur = uiBlurEnabled && !isLowEnd && platformSupportsLiquidGlass() && hazeState != null

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = TavroGlassTokens.backdropBaseColor(resolvedAmoled)
                    blurRadius = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        TavroGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.crystalHazeTints(
                            isAmoled = resolvedAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        TavroGlassTokens.appleDarkTints(
                            material = TavroGlassTokens.AppleHazeMaterial.THIN,
                            isAmoled = resolvedAmoled,
                            customFill = explicitTintOverride
                        )
                    }
                    noiseFactor = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.CrystalNoiseFactor
                    } else {
                        TavroGlassTokens.AppleFrostNoiseFactor
                    }
                    fallbackTint = HazeTint(resolvedFallback)
                }
            } else {
                Modifier.background(resolvedFallback, shape)
            },
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(
                    shape = shape,
                    isAmoled = resolvedAmoled
                )
            } else {
                Modifier.border(
                    width = Dimens.HairlineWidth,
                    color = Color.White.copy(alpha = borderAlpha),
                    shape = shape,
                )
            }
        )
}
