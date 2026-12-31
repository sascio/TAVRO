// Expert Z round6 settings/profile UI (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// EXTRACTION from app SettingsOverhaulComponents.kt (1480L) verbatim ranges:
// SettingsTokens (114-166), settingsPressable (228-254), OpenSettingsSectionHeader/
// OpenSettingsRow/OpenSettingsToggleRow/CustomGlassToggle/MonochromeSegmentedPillRow
// (475-880), CustomGlassStepper/SettingsPillButton/SettingsResetPill/SettingsMetadataChip
// (1215-1480). Destination absent at e428e5c (H/V census: settings pages blocked on these
// symbols), unwired, no banned imports, no new expect, held items untouched.
// HELD (merge later, do not overwrite): settingsGlass (168-226, LocalContext/isLowEndHardware
// + Build.VERSION gate), SettingsScaffold (256-473, HeaderGlassActionButton/
// TavroStickyHeaderBar/isLowEndHardware absent), PopoverOption+FrostedGlassDropdown
// (881-1214, rememberWindowSafeGlassOverlayHost/RegisterInWindowGlassOverlay/Dialog/
// BackHandler/ApplyWindowBlurEffect/originPopoverReveal/adaptiveGlassPressable absent).
// Deps landed commonMain, member-checked: TavroColors 21/21, Dimens 13/13, TavroRadii 4/4,
// Motion, TavroMotionTokens 2/2, AppTypography 4/4, AppGlassTypography 2/2, pressable +
// rememberGpuToggleProgress + LocalAmoledMode/LocalReduceMotion (theme/Motion.kt),
// tvFocusable (ui/components/TvFocus.kt, shape param match), ShapeM, tabularNumbers,
// haze HazeState (commonMain deps, A-batch precedent). Unused imports of held parts dropped.
package com.tavro.ui.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.TavroRadii
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberGpuToggleProgress
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/**
 * Global Design Tokens for the Tavro Settings Overhaul.
 * Delegates internally to canonical `ui/theme/` tokens while preserving public tested API fields.
 */
object SettingsTokens {
    val LcdBackground = TavroColors.LcdBackground
    val AmoledBackground = TavroColors.AmoledBackground

    val GlassFillLcd = Color.White.copy(alpha = 0.07f)
    val GlassFillAmoled = TavroColors.SurfaceSubtle
    val GlassFillPressed = TavroColors.SurfaceElevated
    val GlassFillDisabled = TavroColors.SurfaceDisabled

    val HairlineBorder = TavroColors.HairlineBorder
    val HairlineBorderBright = Color.White.copy(alpha = 0.32f)
    val HairlineDivider = Color.White.copy(alpha = 0.14f)
    val HairlineDividerSubtle = TavroColors.SurfacePressed

    val HairlineWidth = Dimens.HairlineWidth

    val LowEndFallback = TavroColors.GlassFallbackDark
    val PopoverFallback = TavroColors.GlassFallbackDark

    val PopoverFillLcd = TavroColors.GlassBaseDark.copy(alpha = 0.72f)
    val PopoverFillAmoled = TavroColors.GlassAmoledBase.copy(alpha = 0.78f)

    val TextWhite96 = TavroColors.TextWhite96
    val TextWhite88 = TavroColors.TextWhite88
    val TextWhite82 = TavroColors.TextWhite82
    val TextWhite72 = TavroColors.TextWhite72
    val TextWhite54 = TavroColors.TextWhite54
    val TextWhite45 = TavroColors.TextWhite45
    val TextWhite42 = TavroColors.TextWhite42
    val TextWhite40 = Color.White.copy(alpha = 0.40f)
    val TextWhite30 = Color.White.copy(alpha = 0.30f)
    val TextDark = TavroColors.TextDark

    // Corner Radii (preserving test-contract field values while aligning shared shapes to TavroRadii)
    val RadiusChip = TavroRadii.s
    val RadiusControl = TavroRadii.m
    val RadiusTile = 13.dp
    val RadiusTileEmblem = 15.dp
    val RadiusPopover = 18.dp
    val RadiusPreviewCard = TavroRadii.l
    val RadiusDialog = TavroRadii.dialog
    val RadiusPill = 999.dp

    // Ambient Haze washes for LCD dark mode (delegated to TavroColors)
    val HazeIndigoBlob = TavroColors.AmbientIndigo
    val HazeVioletBlob = TavroColors.AmbientViolet
    val HazeTealBlob = TavroColors.AmbientTeal
}

/**
 * Universal frosted glass modifier with Haze blur, AMOLED true black, and low-end fallback.
 * Reserves Haze blur exclusively for elevated overlays/bars/popovers and avoids double-painting
 * opaque backgrounds on top of [hazeEffect].
 */

/**
 * Tactile physics press scale modifier for interactive rows, buttons, and settings surfaces.
 * Delegates to canonical [Modifier.pressable] in `ui/theme/Motion.kt`.
 */
fun Modifier.settingsPressable(
    enabled: Boolean = true,
    scaleDown: Float = TavroMotionTokens.PressScaleLarge,
    pressedAlpha: Float = 0.90f,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier = pressable(
    enabled = enabled,
    scaleDown = scaleDown,
    pressedAlpha = pressedAlpha,
    role = role,
    onClickLabel = onClickLabel,
    onClick = onClick
)

/**
 * Architectural Settings Page Scaffold with:
 * - Dynamic AMOLED True Black (#000000) vs LCD Dark (#09090D) Canvas transition
 * - Subtle ambient radial washes behind scrolling content in LCD mode (disabled in AMOLED)
 * - Pinned frosted glass top bar with crossfading title on scroll
 * - 40x40dp glass back button inside a 48x48dp touch target
 * - Large 32sp Medium headline with tight tracking
 */

/**
 * Clean sentence-case section header with a 0.5dp hairline divider below.
 */
@Composable
fun OpenSettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing24)
    ) {
        Text(
            text = title,
            style = AppGlassTypography.sectionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(bottom = Dimens.spacing8)
                .semantics { heading() }
        )

        HorizontalDivider(
            thickness = SettingsTokens.HairlineWidth,
            color = SettingsTokens.HairlineDivider
        )
    }
}

/**
 * Open Settings Row:
 * - Minimum height 56dp, vertical padding 16dp
 * - Bottom border 0.5dp hairline divider
 * - Left column (weight 1f, 16dp gap before right accessory)
 */
@Composable
fun OpenSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val isClickable = onClick != null && enabled

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.spacing56)
                .then(
                    if (isClickable) {
                        Modifier
                            .tvFocusable(shape = ShapeM)
                            .settingsPressable(
                                enabled = enabled,
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    onClick?.invoke()
                                }
                            )
                    } else Modifier
                )
                .padding(vertical = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Content Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Dimens.spacing16)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = if (enabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite40
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (titleBadge != null) {
                        titleBadge()
                    }
                }

                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = subtitle,
                        style = AppGlassTypography.caption.copy(
                            color = if (enabled) SettingsTokens.TextWhite54 else SettingsTokens.TextWhite30
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Accessory Column
            if (trailingContent != null) {
                Box(
                    modifier = Modifier.wrapContentSize(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    trailingContent()
                }
            }
        }

        HorizontalDivider(
            thickness = SettingsTokens.HairlineWidth,
            color = SettingsTokens.HairlineDivider
        )
    }
}

/**
 * Open Settings Toggle Row:
 * - Minimum height 56dp, vertical padding 16dp
 * - Bottom border 0.5dp hairline divider
 * - Merged semantics with Role.Switch for screen readers
 */
@Composable
fun OpenSettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    hazeState: HazeState? = null
) {
    val haptic = LocalHapticFeedback.current
    val toggleAction = {
        if (enabled) {
            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
            onCheckedChange(!checked)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.spacing56)
                .semantics(mergeDescendants = true) {
                    this.role = Role.Switch
                }
                .tvFocusable(shape = ShapeM)
                .settingsPressable(
                    enabled = enabled,
                    role = Role.Switch,
                    onClick = toggleAction
                )
                .padding(vertical = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Content Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Dimens.spacing16)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = if (enabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite40
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (titleBadge != null) {
                        titleBadge()
                    }
                }

                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = subtitle,
                        style = AppGlassTypography.caption.copy(
                            color = if (enabled) SettingsTokens.TextWhite54 else SettingsTokens.TextWhite30
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Toggle Column
            CustomGlassToggle(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                hazeState = hazeState
            )
        }

        HorizontalDivider(
            thickness = SettingsTokens.HairlineWidth,
            color = SettingsTokens.HairlineDivider
        )
    }
}

/**
 * Custom Frosted Glass Toggle (Switch) driven purely by GPU `graphicsLayer { translationX }`.
 * - Dimensions: 48dp wide by 28dp tall, full pill radius, 4dp internal padding, 20dp knob
 * - Touch target: 54x48dp
 */
@Composable
fun CustomGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val thumbProgress by rememberGpuToggleProgress(checked)
    val thumbTravelPx = with(density) { Dimens.spacing20.toPx() }

    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)

    val trackBorderColor by animateColorAsState(
        targetValue = if (checked) Color.White.copy(alpha = 0.35f) else SettingsTokens.HairlineBorder,
        animationSpec = colorSpec,
        label = "trackBorder"
    )

    val trackBgColor by animateColorAsState(
        targetValue = when {
            checked -> Color.White.copy(alpha = 0.72f)
            isAmoled -> SettingsTokens.GlassFillAmoled
            else -> SettingsTokens.GlassFillLcd
        },
        animationSpec = colorSpec,
        label = "trackBg"
    )

    val thumbColor by animateColorAsState(
        targetValue = if (checked) SettingsTokens.TextDark else Color.White.copy(alpha = 0.48f),
        animationSpec = colorSpec,
        label = "thumbColor"
    )

    Box(
        modifier = modifier
            .size(width = 54.dp, height = Dimens.minTouchTarget)
            .settingsPressable(
                enabled = enabled,
                scaleDown = 1f,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = Dimens.spacing48, height = 28.dp)
                .clip(CircleShape)
                .background(trackBgColor, CircleShape)
                .border(SettingsTokens.HairlineWidth, trackBorderColor, CircleShape)
                .padding(Dimens.spacing4),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val sign = if (isRtl) -1f else 1f
                        translationX = sign * thumbProgress * thumbTravelPx
                    }
                    .size(Dimens.spacing20)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

/**
 * Monochrome Segmented Pill Row (48dp touch target wrappers, 36dp visual pills, 12dp radius).
 */
@Composable
fun <T> MonochromeSegmentedPillRow(
    options: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    labelProvider: (T) -> String = { it.toString() },
    isAllowed: (T) -> Boolean = { true }
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing12),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        options.forEach { option ->
            val isCurrentSelected = option == selected
            val enabled = isAllowed(option)

            val bgColor by animateColorAsState(
                targetValue = when {
                    !enabled -> Color.White.copy(alpha = 0.03f)
                    isCurrentSelected -> Color.White
                    isAmoled -> SettingsTokens.GlassFillAmoled
                    else -> SettingsTokens.GlassFillLcd
                },
                animationSpec = colorSpec,
                label = "segBg"
            )

            val borderColor by animateColorAsState(
                targetValue = when {
                    !enabled -> Color.White.copy(alpha = 0.05f)
                    isCurrentSelected -> Color.White
                    else -> SettingsTokens.HairlineBorder
                },
                animationSpec = colorSpec,
                label = "segBorder"
            )

            val textColor by animateColorAsState(
                targetValue = when {
                    !enabled -> SettingsTokens.TextWhite30
                    isCurrentSelected -> SettingsTokens.TextDark
                    else -> SettingsTokens.TextWhite72
                },
                animationSpec = colorSpec,
                label = "segText"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .settingsPressable(
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = {
                            if (enabled && !isCurrentSelected) {
                                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                onSelected(option)
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dimens.chipHeight)
                        .clip(ShapeM)
                        .background(bgColor, ShapeM)
                        .border(SettingsTokens.HairlineWidth, borderColor, ShapeM)
                        .padding(horizontal = Dimens.spacing8),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelProvider(option),
                        style = AppTypography.labelMedium.copy(color = textColor),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Option item model for the Frosted Glass Floating Popover Menu.
 */


/**
 * Custom Frosted Glass Stepper (`− 10s +` and `− 18sp +`) with 48dp touch targets and tabular numerals.
 */
@Composable
fun CustomGlassStepper(
    value: Int,
    unit: String,
    onValueChange: (Int) -> Unit,
    min: Int,
    max: Int,
    step: Int = 1,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    enabled: Boolean = true
) {
    val isAmoled = LocalAmoledMode.current
    val canDecrease = enabled && value > min
    val canIncrease = enabled && value < max

    Box(
        modifier = modifier.defaultMinSize(minHeight = Dimens.minTouchTarget),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.chipHeight)
                .clip(ShapeM)
                .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, ShapeM)
                .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, ShapeM)
                .padding(horizontal = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = Dimens.spacing40, height = Dimens.minTouchTarget)
                        .clip(RoundedCornerShape(TavroRadii.s))
                        .settingsPressable(
                            enabled = canDecrease,
                            scaleDown = TavroMotionTokens.PressScaleCompact,
                            onClickLabel = "Decrease",
                            onClick = {
                                if (canDecrease) {
                                    onValueChange(maxOf(min, value - step))
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = "Decrease",
                        tint = if (canDecrease) Color.White.copy(alpha = 0.85f) else SettingsTokens.TextWhite30,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }

                Box(
                    modifier = Modifier.widthIn(min = Dimens.spacing48),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$value$unit",
                        style = AppTypography.timeLabel.copy(
                            color = if (enabled) Color.White else SettingsTokens.TextWhite40
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .size(width = Dimens.spacing40, height = Dimens.minTouchTarget)
                        .clip(RoundedCornerShape(TavroRadii.s))
                        .settingsPressable(
                            enabled = canIncrease,
                            scaleDown = TavroMotionTokens.PressScaleCompact,
                            onClickLabel = "Increase",
                            onClick = {
                                if (canIncrease) {
                                    onValueChange(minOf(max, value + step))
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Increase",
                        tint = if (canIncrease) Color.White.copy(alpha = 0.85f) else SettingsTokens.TextWhite30,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
            }
        }
    }
}

/**
 * Standard Settings Pill Button (36dp visual pill inside 48dp minimum touch target).
 */
@Composable
fun SettingsPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSolidWhite: Boolean = false,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    fillMaxWidth: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current

    Box(
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .settingsPressable(
                enabled = enabled && !isLoading,
                onClick = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
                .height(Dimens.chipHeight)
                .clip(CircleShape)
                .then(
                    if (isSolidWhite) {
                        Modifier.background(if (enabled) Color.White else Color.White.copy(alpha = 0.5f), CircleShape)
                    } else {
                        Modifier
                            .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, CircleShape)
                            .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, CircleShape)
                    }
                )
                .padding(horizontal = Dimens.spacing16),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconS),
                    color = if (isSolidWhite) SettingsTokens.TextDark else Color.White,
                    strokeWidth = 1.7.dp
                )
            } else {
                Text(
                    text = text,
                    style = AppTypography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            !enabled -> SettingsTokens.TextWhite40
                            isSolidWhite -> SettingsTokens.TextDark
                            else -> SettingsTokens.TextWhite96
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Bottom "Reset Defaults" Glass Pill (40dp visual pill inside 48dp touch target).
 */
@Composable
fun SettingsResetPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing24, bottom = Dimens.spacing24),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .settingsPressable(
                    onClick = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                        onClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(Dimens.spacing40)
                    .clip(CircleShape)
                    .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, CircleShape)
                    .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, CircleShape)
                    .padding(horizontal = Dimens.spacing20),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(Dimens.iconS)
                    )

                    Text(
                        text = text,
                        style = AppTypography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SettingsTokens.TextWhite88
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact Glass Metadata Chip (e.g., "Media3", "Compose", "Multi-device", "2.0x").
 */
@Composable
fun SettingsMetadataChip(
    text: String,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    val chipShape = RoundedCornerShape(SettingsTokens.RadiusChip)
    Box(
        modifier = modifier
            .clip(chipShape)
            .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, chipShape)
            .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, chipShape)
            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = AppTypography.labelSmall.tabularNumbers().copy(color = SettingsTokens.TextWhite82),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

