package com.tavro.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.GlassStyle
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalLiquidLightState
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberLiquidPressState
import com.tavro.ui.theme.tabularNumbers

/**
 * Shared design tokens for Profile & Settings delegating to canonical [TavroColors],
 * [TavroGlassTokens], and [Dimens]. Public property names preserved for cross-module callers.
 */
object ProfileGlassTokens {
    val BaseDarkBackground = TavroColors.Background
    val AmoledBackground = TavroColors.AmoledBackground

    val GlassFill = TavroColors.SurfaceSubtle
    val GlassFillPressed = TavroColors.SurfacePressed
    val GlassFallbackFill = TavroColors.GlassFallbackDark
    val GlassFallbackFillOpaque = TavroColors.SurfaceSelected

    val HairlineBorder = TavroGlassTokens.HairlineBorder
    val HairlineBorderActive = TavroColors.HairlineBorderActive
    val HairlineDivider = TavroGlassTokens.HairlineDivider

    val SheetGlassFill = TavroColors.GlassBaseDark.copy(alpha = 0.60f)
    val SheetGlassAmoledFill = TavroColors.GlassAmoledBase.copy(alpha = 0.66f)
    val SheetGlassFallback = TavroColors.GlassFallbackDark
    val SheetHairlineBorder = TavroGlassTokens.HairlineBorder

    val TextPrimary = TavroColors.TextWhite96
    val TextMuted50 = TavroColors.TextWhite54
    val TextLabel45 = TavroColors.TextWhite54
    val TextDarkButton = TavroColors.TextDark

    val HazeIndigoBlob = TavroColors.AmbientIndigo

    val HairlineWidthDp = TavroGlassTokens.HairlineWidth
    val DragHandleWidth = Dimens.dragHandleWidth
    val DragHandleHeight = Dimens.dragHandleHeight
    val MinTouchTarget = Dimens.minTouchTarget

    val CachedDashedPathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
}

/**
 * Reusable 4-dot PIN indicator with GPU-only `graphicsLayer` horizontal shake (`10.dp`)
 * and per-dot spring pop on digit entry. Honors [LocalReduceMotion].
 */
@Composable
fun PinDots(
    pinLength: Int,
    maxDigits: Int = 4,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val shakeAmplitudePx = with(density) { 10.dp.toPx() }
    val shakeOffset = remember { Animatable(0f) }
    val errorAlphaPulse = remember { Animatable(1f) }

    LaunchedEffect(isError, reduceMotion) {
        if (isError) {
            if (reduceMotion) {
                errorAlphaPulse.animateTo(0.35f, tween(80))
                errorAlphaPulse.animateTo(1f, tween(80))
            } else {
                shakeOffset.snapTo(0f)
                shakeOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 240
                        0f at 0
                        -shakeAmplitudePx at 40
                        shakeAmplitudePx at 80
                        (-shakeAmplitudePx * 0.7f) at 120
                        (shakeAmplitudePx * 0.5f) at 160
                        (-shakeAmplitudePx * 0.25f) at 200
                        0f at 240
                    }
                )
            }
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer {
                translationX = shakeOffset.value
                alpha = errorAlphaPulse.value
            }
    ) {
        repeat(maxDigits) { index ->
            val isFilled = index < pinLength
            val dotScale by animateFloatAsState(
                targetValue = if (isFilled) 1.05f else 1f,
                animationSpec = if (reduceMotion) snap() else TavroMotionTokens.SpringMicro,
                label = "pinDotScale_$index"
            )
            val dotColor = if (isFilled) Color.White else Color.Transparent
            val borderColor = when {
                isError -> TavroColors.DestructiveText
                isFilled -> Color.White
                else -> Color.White.copy(alpha = 0.35f)
            }

            Box(
                modifier = Modifier
                    .size(Dimens.spacing16)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(TavroGlassTokens.HairlineWidth, borderColor, CircleShape)
            )
        }
    }
}

/**
 * Glass numeric keypad with tabular 22sp regular numerals and GPU spring press physics.
 */
@Composable
fun PinKeypad(
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = Dimens.spacing64
) {
    val haptic = LocalHapticFeedback.current
    val resolvedButtonSize = buttonSize.coerceAtLeast(Dimens.minTouchTarget)
    val keypadRows = remember {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL")
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(if (resolvedButtonSize < 60.dp) Dimens.spacing8 else Dimens.spacing12),
        modifier = modifier.fillMaxWidth()
    ) {
        keypadRows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { digit ->
                    when (digit) {
                        "" -> {
                            Box(modifier = Modifier.size(resolvedButtonSize))
                        }
                        "DEL" -> {
                            KeypadButton(
                                buttonSize = resolvedButtonSize,
                                onClickLabel = "Backspace",
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    onBackspaceClick()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                    contentDescription = "Backspace",
                                    tint = TavroColors.TextWhite72,
                                    modifier = Modifier.size(if (resolvedButtonSize < 60.dp) Dimens.iconM else Dimens.iconL)
                                )
                            }
                        }
                        else -> {
                            KeypadButton(
                                buttonSize = resolvedButtonSize,
                                onClickLabel = "Digit $digit",
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    onDigitClick(digit)
                                }
                            ) {
                                Text(
                                    text = digit,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = if (resolvedButtonSize < 60.dp) 19.sp else 22.sp,
                                        color = Color.White
                                    ).tabularNumbers()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    onClick: () -> Unit,
    onClickLabel: String? = null,
    buttonSize: Dp = Dimens.spacing64,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val currentFill = if (isPressed) ProfileGlassTokens.GlassFillPressed else ProfileGlassTokens.GlassFill

    Box(
        modifier = Modifier
            .size(buttonSize)
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleCompact,
                interactionSource = interactionSource,
                role = Role.Button,
                onClickLabel = onClickLabel,
                debounceIntervalMs = 0L,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(currentFill)
            .border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, CircleShape)
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * Glass pill button with >=48dp accessible touch wrapper and GPU spring press.
 */
@Composable
fun ProfileGlassPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    visualHeight: Dp = 36.dp,
    horizontalPadding: Dp = Dimens.spacing16,
    enabled: Boolean = true,
    fontSize: Int = 13
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val lightState = LocalLiquidLightState.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = enabled && isLiquidGlass
    )
    val currentFill = if (isLiquidGlass) {
        Color.White.copy(alpha = 0.10f)
    } else if (isPressed) {
        ProfileGlassTokens.GlassFillPressed
    } else {
        ProfileGlassTokens.GlassFill
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = enabled,
                liquidSwellScale = 1.04f,
                frostedScaleDown = TavroMotionTokens.PressScaleLarge,
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(visualHeight)
                .clip(CircleShape)
                .background(currentFill)
                .then(
                    if (isLiquidGlass) {
                        Modifier.liquidGlassButtonEdgeOverlay(
                            shape = CircleShape,
                            isAmoled = isAmoled,
                            pressProgress = pressProgress,
                            touchNormalized = pressState.touchNormalized,
                            lightState = lightState
                        )
                    } else {
                        Modifier.border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, CircleShape)
                    }
                )
                .padding(horizontal = horizontalPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
                Text(
                    text = text,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize + 4).sp,
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
