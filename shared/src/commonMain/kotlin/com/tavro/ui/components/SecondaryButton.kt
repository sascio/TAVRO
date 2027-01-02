// TAVRO SecondaryButton (sascio, 2026-12-31): verbatim ui-push copy; mechanical deltas only -
// GlassStyle import com.tavro.data.preferences -> com.tavro.core (landed), dead
// isLowEndHardware import dropped (body uses platformIsLowEndDevice expect). Deps:
// LiquidGlassEffectsCommon (this slice) + landed theme/TvFocus/haze. Compile UNVERIFIED.
package com.tavro.ui.components

import com.tavro.ui.theme.platformSupportsLiquidGlass

import com.tavro.ui.theme.platformIsLowEndDevice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.GlassStyle
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroLiquidGlassTokens
import com.tavro.ui.theme.GlassDefaults
import com.tavro.ui.theme.LiquidGlassVariant
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.SurfaceMid
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.LocalLiquidLightState
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.appleFrostedEdgeIllumination
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Secondary Action Button (e.g. "Details", "Add to Watchlist", "Download").
 * Calm SurfaceMid background with hairline outline and 48dp height, or frosted glass when hazeState is provided.
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    iconSize: Dp = Dimens.iconM,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    hazeState: HazeState? = null,
) {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = remember { platformIsLowEndDevice() }
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = enabled && isLiquidGlass
    )
    val lightState = LocalLiquidLightState.current
    val canBlur = hazeState != null && uiBlurEnabled && !isLowEnd && platformSupportsLiquidGlass()
    val backgroundModifier = if (hazeState != null) {
        (if (canBlur) {
            Modifier.hazeEffect(state = hazeState) {
                backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                blurRadius = if (isLiquidGlass) {
                    TavroLiquidGlassTokens.CrystalBlurRadius
                } else {
                    TavroGlassTokens.AppleFrostBlurRadius
                }
                tints = if (isLiquidGlass) {
                    TavroLiquidGlassTokens.crystalHazeTints(
                        isAmoled = isAmoled,
                        variant = LiquidGlassVariant.DARK_CRYSTAL,
                        pressProgress = pressProgress
                    )
                } else {
                    GlassDefaults.appleChromeTints(
                        material = TavroGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                        isAmoled = isAmoled
                    )
                }
                fallbackTint = HazeTint(TavroGlassTokens.fallbackFill(isAmoled))
                noiseFactor = if (isLiquidGlass) 0f else TavroGlassTokens.AppleFrostNoiseFactor
            }
        } else {
            Modifier.background(TavroGlassTokens.fallbackFill(isAmoled), ShapeFull)
        })
            .then(
                if (isLiquidGlass) {
                    Modifier.liquidGlassButtonEdgeOverlay(
                        shape = ShapeFull,
                        isAmoled = isAmoled,
                        pressProgress = pressProgress,
                        touchNormalized = pressState.touchNormalized,
                        lightState = lightState
                    )
                } else {
                    Modifier.appleFrostedEdgeIllumination(
                        shape = ShapeFull,
                        isAmoled = isAmoled,
                        borderWidth = 0.85.dp,
                        showBodySheen = canBlur,
                        showInnerTopGlow = canBlur
                    )
                }
            )
    } else if (isLiquidGlass) {
        Modifier
            .background(SurfaceMid)
            .liquidGlassButtonEdgeOverlay(
                shape = ShapeFull,
                isAmoled = isAmoled,
                pressProgress = pressProgress,
                touchNormalized = pressState.touchNormalized,
                lightState = lightState
            )
    } else {
        Modifier
            .background(SurfaceMid)
            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeFull)
    }

    Row(
        modifier = modifier
            .height(Dimens.buttonHeight)
            .defaultMinSize(minWidth = 80.dp)
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = enabled,
                liquidSwellScale = 1.04f,
                frostedScaleDown = TavroMotionTokens.PressScaleLarge,
                onClickLabel = text,
                onClick = onClick
            )
            .clip(ShapeFull)
            .then(backgroundModifier)
            .tvFocusable(shape = ShapeFull)
            .padding(horizontal = Dimens.spacing16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null, // decorative - button label provided by Text
                tint = TextPrimary,
                modifier = Modifier
                    .padding(end = Dimens.spacing8)
                    .size(iconSize)
            )
        }
        Text(
            text = text,
            style = AppTypography.labelLarge.copy(fontSize = fontSize),
            fontWeight = fontWeight,
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
