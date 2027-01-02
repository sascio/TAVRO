// TAVRO LiquidGlass slice C (sascio, 2026-12-31): verbatim bodies, gate swaps only.
// Modifier.tavroGlassCard TavroGlassTokens.kt:380-512; Modifier.adaptiveGlassSurface
// LiquidGlass.kt:1561-1650. Deltas (both): LocalContext/isLowEndHardware ->
// platformIsLowEndDevice (landed expect, supersedes Context.isLowEndHardware),
// Build>=S -> platformSupportsWindowBlur, Build>=TIRAMISU -> platformSupportsAgslLiquidGlass
// (tavroGlassCard live-AGSL branch therefore Android-only, exactly as original;
// iOS/JVM take the Haze/fallback branch), GlassStyle -> com.tavro.core.
// Deps: LocalActiveHazeState/LocalHazeMaxSourceZIndex (in-batch GlassOverlayHost),
// edge overlays (landed LiquidGlassEffectsCommon), haze-shared 1.7.1.
// DUPLICATE-DECL WARNING: exclude tavroGlassCard from TavroGlassTokens.kt and
// adaptiveGlassSurface from LiquidGlass.kt at PR #77 combine.
// Compile UNVERIFIED; CI at exact head is the gate.
package com.tavro.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.core.GlassStyle
import com.tavro.ui.components.LocalActiveHazeState
import com.tavro.ui.components.LocalHazeMaxSourceZIndex
import dev.chrisbanes.haze.HazeArea
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

fun Modifier.tavroGlassCard(
    shape: Shape = RoundedCornerShape(TavroGlassTokens.RadiusDialog),
    hazeState: HazeState? = null,
    isAmoled: Boolean? = null,
    borderWidth: Dp = TavroGlassTokens.HairlineWidth,
    borderColor: Color = TavroGlassTokens.HairlineBorder,
    blurRadius: Dp = TavroGlassTokens.AppleFrostBlurRadius,
    useSpecularBrush: Boolean = false,
    cornerRadius: Dp = TavroGlassTokens.RadiusDialog,
    useLiveRefraction: Boolean = false,
    pressProgress: Float = 0f,
    surfaceRole: GlassSurfaceRole = GlassSurfaceRole.MODAL_DIALOG,
    useLocalActiveHaze: Boolean = true
): Modifier = composed {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val resolvedAmoled = isAmoled ?: LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == com.tavro.core.GlassStyle.LIQUID
    val isDialogRole = surfaceRole == GlassSurfaceRole.MODAL_DIALOG
    val inSeparateWindow = rememberIsHostedInSeparateWindow()
    // Never sample Activity-window HazeState across separate OS Dialog/Popup windows (would block
    // ApplyWindowBlurEffect with opaque backdropBaseColor or draw stale/missing window pixels).
    val resolvedHazeState = when {
        inSeparateWindow -> null
        hazeState != null -> hazeState
        useLocalActiveHaze -> LocalActiveHazeState.current
        else -> null
    }
    val maxSourceZIndex = if (inSeparateWindow) null else LocalHazeMaxSourceZIndex.current
    val canDrawAreaFilter = remember(maxSourceZIndex) {
        maxSourceZIndex?.let { limit ->
            { area: HazeArea -> area.zIndex < limit }
        }
    }
    val isLowEnd = platformIsLowEndDevice()
    val canUseLiveAgsl = isLiquidGlass &&
        useLiveRefraction &&
        !inSeparateWindow &&
        uiBlurEnabled &&
        !isLowEnd &&
        platformSupportsAgslLiquidGlass() &&
        LocalLiquidBackdropController.current != null

    if (canUseLiveAgsl) {
        return@composed this.liquidGlassBackdrop(
            shape = shape,
            cornerRadius = cornerRadius,
            preset = if (isDialogRole) LiquidGlassPreset.FLOATING_CHROME else LiquidGlassPreset.COMPACT_PILL,
            pressProgress = pressProgress
        )
    }

    val fallback = if (inSeparateWindow && uiBlurEnabled && !isLowEnd && platformSupportsWindowBlur()) {
        if (isLiquidGlass && isDialogRole) {
            TavroLiquidGlassTokens.dialogWindowFill(isAmoled = resolvedAmoled, blurEnabled = true)
        } else {
            TavroGlassTokens.sheetWindowFill(isAmoled = resolvedAmoled, blurEnabled = true)
        }
    } else {
        TavroGlassTokens.fallbackFill(resolvedAmoled)
    }
    val canBlur = uiBlurEnabled && !isLowEnd && platformSupportsWindowBlur() && resolvedHazeState != null
    val resolvedBorderWidth = if (useSpecularBrush && borderWidth <= TavroGlassTokens.HairlineWidth) {
        0.85.dp
    } else {
        borderWidth
    }

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = resolvedHazeState!!) {
                    if (canDrawAreaFilter != null) {
                        canDrawArea = canDrawAreaFilter
                    }
                    backgroundColor = TavroGlassTokens.backdropBaseColor(resolvedAmoled)
                    this.blurRadius = when {
                        isLiquidGlass && isDialogRole -> TavroLiquidGlassTokens.DialogCrystalBlurRadius
                        isLiquidGlass -> TavroLiquidGlassTokens.OverlayCrystalBlurRadius
                        else -> blurRadius
                    }
                    tints = when {
                        isLiquidGlass && isDialogRole -> TavroLiquidGlassTokens.dialogHazeTints(resolvedAmoled)
                        isLiquidGlass -> TavroLiquidGlassTokens.crystalHazeTints(
                            isAmoled = resolvedAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL,
                            pressProgress = pressProgress
                        )
                        else -> TavroGlassTokens.appleDarkTints(
                            material = TavroGlassTokens.AppleHazeMaterial.REGULAR,
                            isAmoled = resolvedAmoled
                        )
                    }
                    noiseFactor = when {
                        isLiquidGlass && isDialogRole -> TavroLiquidGlassTokens.DialogCrystalNoiseFactor
                        isLiquidGlass -> TavroLiquidGlassTokens.CrystalNoiseFactor
                        else -> TavroGlassTokens.AppleFrostNoiseFactor
                    }
                    fallbackTint = HazeTint(fallback)
                }
            } else {
                Modifier.background(fallback, shape)
            }
        )
        .then(
            if (isLiquidGlass) {
                if (isDialogRole) {
                    Modifier.liquidGlassDialogEdgeOverlay(
                        shape = shape,
                        isAmoled = resolvedAmoled,
                        lightState = LocalLiquidLightState.current,
                        isSeparateWindow = inSeparateWindow
                    )
                } else {
                    Modifier.liquidGlassButtonEdgeOverlay(
                        shape = shape,
                        isAmoled = resolvedAmoled,
                        pressProgress = pressProgress,
                        lightState = LocalLiquidLightState.current
                    )
                }
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = resolvedAmoled,
                    borderWidth = resolvedBorderWidth,
                    borderColorOverride = if (useSpecularBrush) null else borderColor,
                    showBodySheen = false,
                    showInnerTopGlow = canBlur || inSeparateWindow
                )
            }
        )
}

@Composable
fun Modifier.adaptiveGlassSurface(
    shape: Shape,
    cornerRadius: Dp,
    hazeState: HazeState?,
    appleHazeMaterial: TavroGlassTokens.AppleHazeMaterial = TavroGlassTokens.AppleHazeMaterial.THIN,
    pressProgress: Float = 0f,
    isAmoled: Boolean = LocalAmoledMode.current,
    variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
    touchPointNormalized: Offset = Offset(0.5f, 0.5f),
    pressState: LiquidPressState? = null,
    customFillColor: Color? = null
): Modifier {
    val glassStyle = LocalGlassStyle.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val canBlur = uiBlurEnabled && !isLowEnd && platformSupportsWindowBlur() && hazeState != null
    val activePress = pressProgress.coerceIn(0f, 1f)

    val fallbackColor = when (variant) {
        LiquidGlassVariant.PROMINENT_LIGHT -> Color.White.copy(alpha = 0.88f + 0.10f * activePress)
        LiquidGlassVariant.DARK_CRYSTAL -> GlassDefaults.navbarFallback(isAmoled)
    }

    if (glassStyle == GlassStyle.LIQUID) {
        return this
            .clip(shape)
            .then(
                if (canBlur) {
                    Modifier.hazeEffect(state = hazeState!!) {
                        backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                        blurRadius = TavroLiquidGlassTokens.CrystalBlurRadius
                        tints = TavroLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = variant,
                            pressProgress = activePress
                        )
                        noiseFactor = TavroLiquidGlassTokens.CrystalNoiseFactor
                        fallbackTint = HazeTint(fallbackColor)
                    }
                } else {
                    Modifier.background(fallbackColor, shape)
                }
            )
            .liquidGlassButtonEdgeOverlay(
                shape = shape,
                isAmoled = isAmoled,
                variant = variant,
                pressProgress = activePress,
                touchNormalized = touchPointNormalized,
                lightState = LocalLiquidLightState.current,
                pressState = pressState
            )
    }

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = TavroGlassTokens.AppleFrostBlurRadius
                    tints = when (variant) {
                        LiquidGlassVariant.PROMINENT_LIGHT -> listOf(
                            HazeTint(Color.White.copy(alpha = 0.88f + 0.10f * activePress))
                        )
                        LiquidGlassVariant.DARK_CRYSTAL -> TavroGlassTokens.appleDarkTints(
                            material = appleHazeMaterial,
                            isAmoled = isAmoled,
                            customFill = customFillColor
                        )
                    }
                    noiseFactor = TavroGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(fallbackColor)
                }
            } else {
                Modifier.background(fallbackColor, shape)
            }
        )
        .appleFrostedEdgeIllumination(
            shape = shape,
            isAmoled = isAmoled,
            borderWidth = 0.85.dp,
            showBodySheen = false,
            showInnerTopGlow = canBlur,
            pressProgress = activePress,
            touchNormalized = touchPointNormalized
        )
}
