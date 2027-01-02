// Hero rebind round5 (sascio, 2026-12-31). Compile/device UNVERIFIED.
// SharedPartsCommon: the subset of app ui/longpress/SharedParts.kt
// (585L) that TrailerCardSheet needs, verbatim bodies, gate swaps only
// (TavroGlassCardCommon precedent): LocalContext.isLowEndHardware +
// Build >= S -> platformIsLowEndDevice() + platformSupportsWindowBlur()
// (landed expects), GlassStyle -> com.tavro.core, LocalActiveHazeState
// is the landed GlassOverlayHost local. Haze is already a commonMain
// dependency (haze-shared 1.7.1, adaptiveGlassSurface precedent).
// NOT carried (GlassMenuSheet slice later, do not grow silently):
// frostedGlassSurface, PrimaryPill, CircleAction, getOnAccentColor,
// SheetDragHandle (landed as TavroSheetDragHandle), ImageTopScrim
// (landed round4). :app SharedParts stays until both sheets land;
// PR #77: exclude these decls from its SharedParts copy at combine.
package com.tavro.ui.longpress

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.GlassStyle
import com.tavro.core.model.MediaType
import com.tavro.ui.components.LocalActiveHazeState
import com.tavro.ui.theme.Accent
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalLiquidLightState
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeSheet
import com.tavro.ui.theme.ShapeXS
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroLiquidGlassTokens
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextWhite72
import com.tavro.ui.theme.appleFrostedEdgeIllumination
import com.tavro.ui.theme.liquidGlassDialogEdgeOverlay
import com.tavro.ui.theme.liquidGlassSheetTopRim
import com.tavro.ui.theme.platformIsLowEndDevice
import com.tavro.ui.theme.platformSupportsWindowBlur
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * CompositionLocal holding the active HazeState covering the screen content behind the sheet.
 */
val LocalLongPressHazeState = compositionLocalOf<HazeState?> { null }

// Shared Design Tokens (unified with ui/theme/)
val LongPressSheetBackground = TavroColors.SurfaceLow
val LongPressPrimaryText = TextPrimary
val LongPressSecondaryText = TextWhite72
val LongPressDivider = TavroGlassTokens.HairlineDivider
val LongPressSoftButtonFill = TavroColors.SurfacePressed
val LongPressDestructive = TavroColors.DestructiveText
val LongPressPlaceholder = TavroColors.SurfaceHigh
val LongPressSheetShape = ShapeSheet

val LongPressSheetBorder = Modifier.border(
    width = Dimens.HairlineWidth,
    color = TavroGlassTokens.HairlineBorder,
    shape = LongPressSheetShape
)

/**
 * Calibrated optical glass container for long-press menus and preview sheets.
 * Respects the user's [GlassStyle] cleanly:
 * - [GlassStyle.LIQUID]: Clear crystal blur (16dp, zero grain) + tilt-reactive caustic rim / top meniscus.
 * - [GlassStyle.FROSTED]: Deeper frosted blur (24dp, subtle grain) + Apple Spotlight hairline edge lighting.
 */
@Composable
fun Modifier.longPressOpticalGlassSurface(
    shape: Shape,
    hazeState: HazeState?,
    isAmoled: Boolean = LocalAmoledMode.current,
    isBottomSheet: Boolean = false
): Modifier {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val lightState = LocalLiquidLightState.current
    val resolvedHaze = hazeState ?: LocalActiveHazeState.current
    val canBlur = uiBlurEnabled &&
        !platformIsLowEndDevice() &&
        platformSupportsWindowBlur() &&
        resolvedHaze != null

    val fallbackColor = if (isAmoled) {
        TavroColors.GlassFallbackAmoled
    } else {
        TavroColors.GlassFallbackDark
    }

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = resolvedHaze!!) {
                    backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.DialogCrystalBlurRadius
                    } else {
                        TavroGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.dialogHazeTints(isAmoled)
                    } else {
                        TavroGlassTokens.appleDarkTints(
                            material = TavroGlassTokens.AppleHazeMaterial.REGULAR,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) {
                        TavroLiquidGlassTokens.DialogCrystalNoiseFactor
                    } else {
                        TavroGlassTokens.AppleFrostNoiseFactor
                    }
                    fallbackTint = HazeTint(fallbackColor)
                }
            } else {
                Modifier.background(fallbackColor, shape)
            }
        )
        .then(
            when {
                isLiquidGlass && isBottomSheet -> Modifier.liquidGlassSheetTopRim(
                    isAmoled = isAmoled,
                    lightState = lightState
                )
                isLiquidGlass -> Modifier.liquidGlassDialogEdgeOverlay(
                    shape = shape,
                    isAmoled = isAmoled,
                    lightState = lightState
                )
                else -> Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = 0.85.dp,
                    showBodySheen = false,
                    showInnerTopGlow = canBlur
                )
            }
        )
}

/**
 * Metadata line: Year, Type, Certificate chip (1dp outline white @ 40%), HD chip.
 */
@Composable
fun MetaRow(
    item: SheetItem,
    modifier: Modifier = Modifier,
    extraMeta: String? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val parts = mutableListOf<String>()
        if (item.year != null && item.year > 0) parts.add(item.year.toString())
        parts.add(if (item.type == MediaType.TV_SERIES) "Series" else "Movie")
        if (!extraMeta.isNullOrBlank()) parts.add(extraMeta)

        Text(
            text = parts.joinToString(" · "),
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 12.sp,
                color = LongPressSecondaryText
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        val cert = item.certificate
        if (!cert.isNullOrBlank()) {
            MetaChip(text = cert)
        }

        if (item.isHd) {
            MetaChip(text = "HD")
        }
    }
}

/**
 * Hairline outline meta chip: 4 dp corners, 10 sp tabular text.
 */
@Composable
fun MetaChip(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .border(
                width = Dimens.HairlineWidth,
                color = Color.White.copy(alpha = 0.40f),
                shape = ShapeXS
            )
            .padding(horizontal = Dimens.spacing8, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f)
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Thin progress bar: 3 dp tall, white @ 20% track, Accent fill.
 */
@Composable
fun ThinProgress(
    progressPercent: Int,
    modifier: Modifier = Modifier
) {
    val fraction = (progressPercent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(ShapeFull)
            .background(Color.White.copy(alpha = 0.20f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(3.dp)
                .clip(ShapeFull)
                .background(Accent)
        )
    }
}

/**
 * Animated Watchlist icon: crisp upright Plus <-> Check crossfade + scale morph.
 */
@Composable
fun WatchlistIcon(
    inWatchlist: Boolean,
    tint: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    AnimatedContent(
        targetState = inWatchlist,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (fadeIn(animationSpec = tween(Motion.DurationFast)) +
                    scaleIn(initialScale = 0.72f, animationSpec = tween(Motion.DurationFast, easing = Motion.EaseOutQuint)))
                    .togetherWith(
                        fadeOut(animationSpec = tween(Motion.DurationExit)) +
                            scaleOut(targetScale = 0.72f, animationSpec = tween(Motion.DurationExit))
                    )
            }
        },
        label = "WatchlistIconCrossfade",
        modifier = modifier
    ) { active ->
        Icon(
            imageVector = if (active) Icons.Outlined.Check else Icons.Outlined.Add,
            contentDescription = if (active) "Remove from watchlist" else "Add to watchlist",
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Shared full-screen background scrim (Rule 1.1):
 * - Draws full-screen Haze surface over the home screen container when enabled & supported.
 * - Falls back to dark solid scrim on older Android, low-end devices, or when blur is off.
 * - Tapping the scrim dismisses the sheet.
 */
@Composable
fun SharedScrim(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.76f,
    progress: Float = 1f,
    hazeState: HazeState? = LocalLongPressHazeState.current
) {
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val resolvedHazeState = hazeState ?: LocalActiveHazeState.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    val isBlurSupported = uiBlurEnabled &&
        !platformIsLowEndDevice() &&
        platformSupportsWindowBlur() &&
        resolvedHazeState != null
    val fallbackAlpha = if (isAmoled) 0.90f else 0.85f
    val blurDimAlpha = if (isLiquidGlass) {
        (scrimAlpha * 0.48f).coerceIn(0.28f, 0.44f)
    } else {
        (scrimAlpha * 0.66f).coerceIn(0.42f, 0.60f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = clampedProgress
            }
            .then(
                if (isBlurSupported) {
                    Modifier.hazeEffect(state = resolvedHazeState!!) {
                        backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                        blurRadius = if (isLiquidGlass) {
                            TavroLiquidGlassTokens.OverlayCrystalBlurRadius
                        } else {
                            TavroGlassTokens.AppleFrostBlurRadius
                        }
                        tints = listOf(HazeTint(Color.Black.copy(alpha = blurDimAlpha)))
                        noiseFactor = if (isLiquidGlass) 0f else TavroGlassTokens.AppleFrostNoiseFactor
                        fallbackTint = HazeTint(Color.Black.copy(alpha = fallbackAlpha))
                    }
                } else {
                    Modifier.background(Color.Black.copy(alpha = fallbackAlpha))
                }
            )
            .pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            }
    )
}
