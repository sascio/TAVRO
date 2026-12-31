// Expert H round2 extraction from PR77 kmp/ui-conversion@68c7dd0 ProfileGlassComponents.kt (811L).
// Verbatim: ProfileGlassChip, ProfileWhitePillButton, ProfileGlassToggle, SettingsHairlineRow,
// DashedCircleButton, GlassConfirmDialog. Rebind: GlassStyle data.preferences -> com.tavro.core (landed precedent).
// HELD: ProfileGlassTokens/ProfileGlassPill (already landed PinComponentsCommon.kt), HairlineDivider
// (landed ui.components), AvatarWithThinRing (needs ProfileAvatarImage: LocalContext/CustomAvatarRepository).
// Unwired. Compile UNVERIFIED.
package com.tavro.ui.profile
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.core.GlassStyle
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.ApplyWindowBlurEffect
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalLiquidLightState
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeDialog
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.tavroGlassCard
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberGpuToggleProgress
import com.tavro.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Neutral glass chip (e.g. "Master", "Standard", "Kids").
 */
@Composable
fun ProfileGlassChip(
    text: String,
    modifier: Modifier = Modifier,
    showLockIcon: Boolean = false
) {
    Box(
        modifier = modifier
            .height(Dimens.spacing24)
            .clip(ShapeS)
            .background(ProfileGlassTokens.GlassFill)
            .border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, ShapeS)
            .padding(horizontal = Dimens.spacing8),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            if (showLockIcon) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "PIN Protected",
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconXS)
                )
            }
            Text(
                text = text,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glass pill button with >=48dp accessible touch wrapper and GPU spring press.
 */

/**
 * Full width solid white pill button for primary actions ("Save changes", "Create profile").
 */
@Composable
fun ProfileWhitePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true
) {
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .adaptiveGlassPressable(
                enabled = enabled && !isLoading,
                liquidSwellScale = 1.03f,
                frostedScaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color.White.copy(alpha = 0.40f)
                    isLiquidGlass -> Color.White.copy(alpha = 0.95f)
                    else -> Color.White
                }
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(Dimens.iconM),
                color = ProfileGlassTokens.TextDarkButton,
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = text,
                style = AppGlassTypography.primaryButton.copy(fontSize = 15.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glass toggle switch (46x28dp visual inside >=48dp touch box) driven strictly by GPU `translationX`.
 */
@Composable
fun ProfileGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val toggleProgress by rememberGpuToggleProgress(checked)
    val startPx = with(density) { 4.dp.toPx() }
    val endPx = with(density) { 20.dp.toPx() }

    val trackColor by animateColorAsState(
        targetValue = if (checked) Color.White else ProfileGlassTokens.GlassFill,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "trackColor"
    )

    val knobColor = if (checked) ProfileGlassTokens.TextDarkButton else TavroColors.TextWhite45

    Box(
        modifier = modifier
            .size(width = 56.dp, height = Dimens.minTouchTarget)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                enabled = enabled,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 28.dp)
                .clip(CircleShape)
                .background(trackColor)
                .then(
                    if (!checked) {
                        Modifier.border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, CircleShape)
                    } else Modifier
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = startPx + (endPx - startPx) * toggleProgress
                    }
                    .size(Dimens.spacing20)
                    .clip(CircleShape)
                    .background(knobColor)
            )
        }
    }
}

/**
 * Hairline-divided settings row with clean icon on the left (no redundant glass tile box around icon).
 */
@Composable
fun SettingsHairlineRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val rowBgColor = if (isPressed && enabled) TavroColors.SurfaceSubtle else Color.Transparent

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.spacing64)
            .pressable(
                enabled = enabled,
                scaleDown = TavroMotionTokens.PressScaleLarge,
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick
            )
            .background(rowBgColor)
            .padding(contentPadding)
            .tvFocusable(shape = ShapeM),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacing40)
                .clip(ShapeM)
                .background(ProfileGlassTokens.GlassFill)
                .border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, ShapeM),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconM)
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(Dimens.spacing2))

            Text(
                text = subtitle,
                style = AppGlassTypography.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = TavroColors.TextWhite42,
            modifier = Modifier.size(Dimens.iconM)
        )
    }
}

/**
 * Circular add / upload button with dashed hairline border and GPU spring press.
 */
@Composable
fun DashedCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.spacing56,
    iconSize: Dp = Dimens.iconM,
    contentDescription: String = "Add",
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pressable(
                enabled = enabled,
                scaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(ProfileGlassTokens.GlassFill)
                .drawBehind {
                    val strokeWidth = ProfileGlassTokens.HairlineWidthDp.toPx()
                    drawCircle(
                        color = Color.White.copy(alpha = 0.30f),
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = ProfileGlassTokens.CachedDashedPathEffect
                        )
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = contentDescription,
                tint = TavroColors.TextWhite72,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**

/**
 * Reusable frosted glass confirmation dialog adhering to [TavroGlassTokens] and GPU dialog physics.
 * Honors [isDestructive], [LocalUiBlurEnabled], [LocalAmoledMode], low-end RAM fallback, and [LocalReduceMotion].
 */
@Composable
fun GlassConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelText: String = "Cancel",
    isDestructive: Boolean = false,
    onCancelAction: (() -> Unit)? = null,
    hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            dialogAnim.animateTo(
                targetValue = 1f,
                animationSpec = TavroMotionTokens.SpringDialogScale
            )
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(action: () -> Unit) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            action()
        }
    }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) TavroGlassTokens.ScrimAlpha else (TavroGlassTokens.ScrimAlpha * animVal).coerceIn(0f, TavroGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else TavroMotionTokens.DialogInitialScale + (1f - TavroMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    Dialog(
        onDismissRequest = { animateDismiss(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.tavro.ui.components.IsolateSeparateWindowOverlayLocals {
            ApplyWindowBlurEffect(dismissing = isClosing)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { animateDismiss(onDismiss) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                        .widthIn(max = Dimens.maxDialogWidth)
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = animVal.coerceIn(0f, 1f)
                            scaleX = cardScale
                            scaleY = cardScale
                            translationY = cardTranslationY
                        }
                        .tavroGlassCard(
                            shape = ShapeDialog,
                            hazeState = null
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(Dimens.spacing24)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = title,
                            style = AppGlassTypography.sheetTitle,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing8))

                        Text(
                            text = message,
                            style = AppGlassTypography.body,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing24))

                        if (isDestructive) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.buttonHeight)
                                    .pressable(
                                        scaleDown = TavroMotionTokens.PressScaleLarge,
                                        role = Role.Button,
                                        onClick = { animateDismiss(onConfirm) }
                                    )
                                    .clip(CircleShape)
                                    .background(TavroColors.DestructiveSurface)
                                    .border(
                                        TavroGlassTokens.HairlineWidth,
                                        TavroColors.Error.copy(alpha = 0.40f),
                                        CircleShape
                                    )
                                    .tvFocusable(shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = confirmText,
                                    style = AppGlassTypography.primaryButton.copy(
                                        fontSize = 15.sp,
                                        color = TavroColors.DestructiveText
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            ProfileWhitePillButton(
                                text = confirmText,
                                onClick = { animateDismiss(onConfirm) }
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing8))

                        ProfileGlassPill(
                            text = cancelText,
                            onClick = { animateDismiss(onCancelAction ?: onDismiss) },
                            visualHeight = Dimens.spacing40,
                            fontSize = 14
                        )
                    }
                }
            }
        }
    }
}
