// Expert BJ round15 UI (sascio): LiquidGlassBackdropLayer verbatim from PR77
// LiquidGlass.kt:1329-1481 (doc+body), the decl blocking TavroStickyHeaderBar /
// SettingsScaffold. Deltas only (landed conventions, TavroGlassCardCommon precedent):
// context/isLowEndHardware -> platformIsLowEndDevice(), Build>=TIRAMISU ->
// platformSupportsAgslLiquidGlass(), Build>=S -> platformSupportsWindowBlur(), and the
// AGSL engine call LiquidGlassApi33.createBackdropModifier (already landed private in
// platform GlassWindowPlatform file) behind internal expect below; Android
// actual delegates verbatim, iOS/JVM actual is Modifier (unreachable: AGSL gate false,
// original Haze/background fallback above is the platform path). No new public API.
// PR77 combine: exclude LiquidGlassBackdropLayer from LiquidGlass.kt (duplicate decl).
// Compile UNVERIFIED; lead push + CI gate.
package com.tavro.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Platform AGSL refraction modifier (Android: LiquidGlassApi33 engine; iOS/JVM: none). */
internal expect fun liquidGlassAgslBackdropModifier(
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
): Modifier

/**
 * Floating Optical Liquid Glass surface for navigation capsules, rails, and non-nested headers.
 */
@Composable
fun LiquidGlassBackdropLayer(
    shape: Shape,
    cornerRadius: Dp,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    lensCenterNormalized: Offset = Offset(0.5f, 0.5f),
    lensVelocity: Float = 0f,
    pressProgress: Float = 0f,
    preset: LiquidGlassPreset = LiquidGlassPreset.FLOATING_CHROME,
    opticalBlurRadius: Dp = TavroLiquidGlassTokens.specFor(preset).opticalBlurRadius,
    backdropControllerOverride: LiquidBackdropController? = null,
    rippleCenterNormalized: Offset = Offset(0.5f, 0.5f),
    rippleProgress: Float = 0f
) {
    val density = LocalDensity.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val backdropController = backdropControllerOverride ?: LocalLiquidBackdropController.current
    val lightState = LocalLiquidLightState.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val spec = remember(preset) { TavroLiquidGlassTokens.specFor(preset) }
    val isHeaderBar = preset == LiquidGlassPreset.HEADER_BAR

    val canUseAgslLiquid = uiBlurEnabled &&
        !isLowEnd &&
        platformSupportsAgslLiquidGlass() &&
        backdropController != null

    val fallbackColor = GlassDefaults.navbarFallback(isAmoled)

    if (canUseAgslLiquid) {
        val activePress = if (reduceMotion) 0f else pressProgress.coerceIn(0f, 1f)
        val activeVel = if (reduceMotion) 0f else lensVelocity.coerceIn(-1f, 1f)
        val activeRipple = if (reduceMotion) 0f else rippleProgress.coerceIn(0f, 1f)
        val refractionHeightPx = with(density) { spec.refractionHeight.toPx() }
        val refractionAmountPx = with(density) { (spec.refractionAmount + spec.pressRefractionBoost * activePress).toPx() }
        val preBlurPx = with(density) { spec.hardwarePreBlurRadius.toPx() }
        val interiorBlurPx = with(density) { opticalBlurRadius.toPx() }
        val paddingPx = maxOf(interiorBlurPx, refractionHeightPx, refractionAmountPx) + preBlurPx + with(density) { 6.dp.toPx() }
        val cornerPx = with(density) { cornerRadius.toPx() }
        val dispersion = if (reduceMotion) 0f else spec.dispersion
        val prismStrength = when (preset) {
            LiquidGlassPreset.HEADER_BAR -> 0f
            LiquidGlassPreset.COMPACT_PILL -> TavroLiquidGlassTokens.PrismaticCausticPill
            else -> TavroLiquidGlassTokens.PrismaticCausticChrome
        }
        val surfaceTint = if (isHeaderBar) {
            TavroHeaderLiquidTokens.glazeFill(isAmoled)
        } else {
            TavroLiquidGlassTokens.glazeFill(isAmoled)
        }
        val highlightAlpha = if (isHeaderBar) {
            TavroHeaderLiquidTokens.rimAlpha(isAmoled)
        } else {
            TavroLiquidGlassTokens.highlightAlpha(isAmoled, activePress)
        }
        val strokeWidthPx = with(density) { spec.strokeWidth.toPx() }
        val strokeBlurPx = with(density) { spec.strokeBlurRadius.toPx() }
        val backgroundFill = if (isHeaderBar) {
            TavroHeaderLiquidTokens.backdropBaseFill(isAmoled)
        } else {
            TavroLiquidGlassTokens.backdropBaseFill(isAmoled)
        }

        Box(
            modifier = modifier
                .clip(shape)
                .then(
                    liquidGlassAgslBackdropModifier(
                        controller = backdropController!!,
                        shape = shape,
                        cornerRadiusPx = cornerPx,
                        paddingPx = paddingPx,
                        refractionHeightPx = refractionHeightPx,
                        refractionAmountPx = refractionAmountPx,
                        preBlurPx = preBlurPx,
                        chromaticAberration = dispersion,
                        depthEffect = spec.depthEffect,
                        lensCenter = lensCenterNormalized,
                        lensVelocity = activeVel,
                        pressEnergy = activePress,
                        lightState = lightState,
                        surfaceTint = surfaceTint,
                        highlightAlpha = highlightAlpha,
                        strokeWidthPx = strokeWidthPx,
                        strokeBlurPx = strokeBlurPx,
                        backgroundFill = backgroundFill,
                        isHeaderBar = isHeaderBar,
                        rippleCenter = rippleCenterNormalized,
                        rippleProgress = activeRipple,
                        prismStrength = prismStrength
                    )
                )
        )
    } else {
        val canHaze = uiBlurEnabled && !isLowEnd && platformSupportsWindowBlur() && hazeState != null
        Box(
            modifier = modifier
                .clip(shape)
                .then(
                    if (canHaze) {
                        Modifier.hazeEffect(state = hazeState!!) {
                            backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                            blurRadius = if (isHeaderBar) {
                                TavroLiquidGlassTokens.CrystalBlurRadius
                            } else {
                                TavroLiquidGlassTokens.OverlayCrystalBlurRadius
                            }
                            tints = if (isHeaderBar) {
                                listOf(HazeTint(TavroHeaderLiquidTokens.glazeFill(isAmoled)))
                            } else {
                                TavroLiquidGlassTokens.crystalHazeTints(
                                    isAmoled = isAmoled,
                                    variant = LiquidGlassVariant.DARK_CRYSTAL
                                )
                            }
                            noiseFactor = TavroLiquidGlassTokens.CrystalNoiseFactor
                            fallbackTint = HazeTint(fallbackColor)
                        }
                    } else {
                        Modifier.background(fallbackColor, shape)
                    }
                )
                .then(
                    if (isHeaderBar) {
                        Modifier.headerBottomEdgeIllumination(
                            glowColor = TavroHeaderHazeTokens.BottomGlowColor,
                            glowAlpha = TavroHeaderHazeTokens.BottomGlowAlpha,
                            glowHeight = TavroHeaderHazeTokens.BottomGlowHeight,
                            rimBrush = TavroHeaderHazeTokens.bottomRimBrush(isAmoled),
                            rimWidth = TavroHeaderHazeTokens.BottomRimWidth
                        )
                    } else {
                        Modifier.liquidGlassButtonEdgeOverlay(
                            shape = shape,
                            isAmoled = isAmoled,
                            lightState = lightState
                        )
                    }
                )
        )
    }
}
