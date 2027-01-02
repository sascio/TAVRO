// TAVRO expert AL round9 (sascio): mediaDetailsGlassSurface extraction,
// base 4f37eff, verbatim from PR77 MediaDetailsScreen.kt:2419-2497
// (decl absent at 4f37eff; MediaDetailsLayoutPresets same batch needs
// it, MediaDetailsScreen landing will reuse it). Deltas: unused
// LocalContext val dropped (zero uses in body), GlassStyle rebind
// data.preferences -> com.tavro.core (landed PreferencesApi).
// All other deps landed at 4f37eff (MetadataBadges precedent):
// LocalGlassStyle/LocalUiBlurEnabled/LocalAmoledMode, platform gates,
// TavroGlassTokens/TavroLiquidGlassTokens, edge overlays, hazeEffect.
// Unwired beyond presets, no new expect. Compile UNVERIFIED; lead
// push + CI gate. PR77: exclude this decl from MediaDetailsScreen
// at combine (duplicate-declaration break otherwise).
package com.tavro.ui.details

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.tavro.core.GlassStyle
import com.tavro.ui.theme.LiquidGlassVariant
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroLiquidGlassTokens
import com.tavro.ui.theme.appleFrostedEdgeIllumination
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.platformIsLowEndDevice
import com.tavro.ui.theme.platformSupportsLiquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Glass surface modifier matching Fix 3:
 * - Small controls: translucent fill (white ~7%), backdrop blur ~18px, 0.5px hairline border (white ~16%).
 * - Over hero artwork: backdrop blur 16-20px, black ~36% luminance anchor + white ~6%, 1dp hairline with vertical gradient (white 32% top, 10% 1/3, 6% 2/3, 16% bottom).
 * - On plain black page: very subtle faint surface (white ~7%) with 0.5px hairline.
 */
@Composable
fun Modifier.mediaDetailsGlassSurface(
    shape: Shape = ShapeM,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false,
    alphaFill: Float = 0.07f
): Modifier {
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val canBlur = uiBlurEnabled &&
        !platformIsLowEndDevice() &&
        platformSupportsLiquidGlass() &&
        isOverArtwork &&
        hazeState != null

    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        TavroGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        TavroGlassTokens.appleDarkTints(
                            material = TavroGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else TavroGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(TavroGlassTokens.fallbackFill(isAmoled))
                }
            } else {
                Modifier.background(
                    when {
                        isOverArtwork && isAmoled -> TavroColors.GlassFallbackAmoled
                        isOverArtwork -> Color(0xFF0B0D13).copy(alpha = 0.56f)
                        isLiquidGlass && isAmoled -> TavroLiquidGlassTokens.GlazeAmoled.copy(alpha = 0.44f)
                        isLiquidGlass -> TavroLiquidGlassTokens.GlazeDark.copy(alpha = 0.38f)
                        isAmoled -> TavroColors.SurfaceLow.copy(alpha = (alphaFill + 0.04f).coerceAtMost(0.9f))
                        else -> Color.White.copy(alpha = alphaFill)
                    },
                    shape
                )
            }
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = if (isOverArtwork) 0.85.dp else TavroGlassTokens.HairlineWidth,
                    borderColorOverride = if (isOverArtwork) null else TavroGlassTokens.HairlineBorder,
                    showBodySheen = canBlur,
                    showInnerTopGlow = canBlur && isOverArtwork
                )
            }
        )
}
