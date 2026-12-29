package com.tavro.ui.player

import tavro.generated.resources.Res
import tavro.generated.resources.ic_quality_2k
import tavro.generated.resources.ic_quality_4k
import tavro.generated.resources.ic_quality_all
import tavro.generated.resources.ic_quality_fhd
import tavro.generated.resources.ic_quality_hd
import tavro.generated.resources.ic_quality_sd

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.R
import com.tavro.data.preferences.GlassStyle
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppHeadingFontFamily
import com.tavro.ui.theme.AppSmallFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.TavroRadii
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.HudExitEasing
import com.tavro.ui.theme.LiquidGlassVariant
import com.tavro.ui.theme.LiquidPressState
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.OverlayScrim
import com.tavro.ui.theme.PlayerBottomScrim
import com.tavro.ui.theme.PlayerTopScrim
import com.tavro.ui.theme.ShapeCard
import com.tavro.ui.theme.ShapeDialog
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.adaptiveGlassSurface
import com.tavro.ui.theme.appleFrostedEdgeIllumination
import com.tavro.ui.theme.isLowEndHardware
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.liquidGlassPressable
import com.tavro.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState

/**
 * Active [HazeState] capturing live video playback (`TextureView`) and startup artwork in [PlayerScreen].
 * Null outside [PlayerScreen] or inside separate modal windows.
 */
val LocalPlayerHazeState = staticCompositionLocalOf<HazeState?> { null }

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

private fun isInSeparateComposeWindow(context: Context, view: View): Boolean {
    val activityDecor = context.findActivityOrNull()?.window?.decorView ?: return false
    return view.rootView !== activityDecor
}

/**
 * Standard Design Tokens and Glass Recipes for the Tavro Video Player.
 * Defined once, referenced everywhere across player controls, overlays, panels and dialogs.
 */
object PlayerTokens {

    // =========================================================================
    // 1. COLOR & GLASS TOKENS (Delegated to ui/theme/)
    // =========================================================================

    /** Near-black label color for text/icons on solid white elements */
    val LabelDark = TavroColors.TextDark

    /** Video-Overlay Glass: 36% black fill, 0.5dp white 16% hairline, NO blur */
    val VideoOverlayGlassBase = Color.Black.copy(alpha = 0.36f)
    // Combined single composite color for fast rendering without multi-pass over video
    val VideoOverlayGlassFill = Color(0x6A121216)
    val VideoOverlayGlassBorder = TavroColors.HairlineBorder

    /** Standard Glass (sheets, panels, pills over non-video surfaces) */
    val StandardGlassFill = Color.White.copy(alpha = 0.07f)
    val StandardGlassBorder = TavroColors.HairlineBorder

    /** Sheet & Side Panel Glass (sitting over scrim, not direct video) */
    val SheetGlassFill = TavroGlassTokens.cardFill(isAmoled = false)
    val SheetGlassAmoledFill = TavroGlassTokens.cardFill(isAmoled = true)
    val LowEndFallbackFill = TavroGlassTokens.fallbackFill(isAmoled = true)
    val SheetGlassBorder = TavroColors.HairlineBorder

    /** Track and Scrubber Colors */
    val TrackUnplayed = Color.White.copy(alpha = 0.18f)
    val TrackBuffered = Color.White.copy(alpha = 0.32f)
    val TrackPlayed = Color.White.copy(alpha = 0.90f)

    /** Scrim Gradients (Delegated to ui/theme/Scrims.kt) */
    val TopScrim: Brush = PlayerTopScrim
    val BottomScrim: Brush = PlayerBottomScrim

    /** Panel backdrop scrim: 30% black */
    val SidePanelScrim = Color.Black.copy(alpha = 0.30f)

    /** Portrait bottom sheet backdrop scrim: 60% black */
    val SheetScrim = OverlayScrim

    // =========================================================================
    // 2. CORNER RADII (Delegated to ui/theme/Shape.kt)
    // =========================================================================
    val RadiusCircle = ShapeFull
    val RadiusPill = ShapeFull
    val RadiusSmall = ShapeM
    val RadiusMedium = ShapeCard
    val RadiusSheet = ShapeDialog
    val RadiusSidePanel = RoundedCornerShape(topStart = TavroRadii.sheet, bottomStart = TavroRadii.sheet)
    val RadiusBottomSheet = RoundedCornerShape(topStart = TavroRadii.sheet, topEnd = TavroRadii.sheet)

    // =========================================================================
    // 3. ICON SIZES & TOUCH TARGETS (4dp/8dp grid, >=48dp touch targets)
    // =========================================================================
    val TouchTargetMin: Dp = Dimens.minTouchTarget
    val IconDock: Dp = 22.dp
    val IconHeader: Dp = Dimens.iconM
    val IconBackArrow: Dp = 22.dp
    val IconSeekButton: Dp = 24.dp
    val IconEpisodeNav: Dp = 18.dp
    val IconPlayPause: Dp = Dimens.iconXL
    val IconPill: Dp = Dimens.iconS
    val IconRow: Dp = Dimens.iconM
    val IconCheck: Dp = Dimens.iconS

    val SizeHeaderButton: Dp = 44.dp
    val SizeSeekButtonLandscape: Dp = Dimens.spacing56
    val SizeSeekButtonPortrait: Dp = Dimens.spacing48
    val SizeEpisodeNavLandscape: Dp = 40.dp
    val SizeEpisodeNavPortrait: Dp = 36.dp
    val SizePlayPauseLandscape: Dp = 76.dp
    val SizePlayPausePortrait: Dp = 68.dp
    val SizeExpanderCircle: Dp = Dimens.spacing32
    val SizeActiveDot: Dp = Dimens.spacing4
    val SizeCheckCircle: Dp = Dimens.iconM
    val SizeLockCircle: Dp = Dimens.minTouchTarget
    val PillMarginTop: Dp = Dimens.spacing16

    // =========================================================================
    // 4. MOTION & TIMING CONSTANTS (<=300ms controls, delegated to Motion.kt)
    // =========================================================================
    const val ControlsAutoHideMs: Long = 3500L
    const val ControlsShowDuration: Int = Motion.DurationEnter
    const val ControlsHideDuration: Int = Motion.DurationExit
    val ControlsSlideOffset: Dp = Dimens.spacing8

    const val PressFeedbackInMs: Int = Motion.DurationSnap
    const val PressFeedbackOutMs: Int = Motion.DurationExit
    const val PressScaleFactor: Float = TavroMotionTokens.PressScaleCard

    const val PlayPauseCrossfadeMs: Int = 160
    const val SeekRotateDurationMs: Int = 200
    const val SeekRotateDegrees: Float = 20f

    const val BufferingDelayMs: Long = 300L
    const val BufferingFadeMs: Int = Motion.DurationExit
    const val BufferingCycleMs: Int = 1100

    const val DockChevronRotateMs: Int = 200
    const val DockExpandDurationMs: Int = Motion.DurationEnter
    const val DockCollapseDurationMs: Int = Motion.DurationExit

    const val HudEnterMs: Int = Motion.DurationMicro
    const val HudExitMs: Int = 180
    const val HudIdleTimeoutMs: Long = 600L

    const val ScrubBadgeEnterMs: Int = Motion.DurationMicro
    const val ScrubBadgeExitMs: Int = Motion.DurationExit

    const val DoubleTapRippleMs: Int = 280
    const val DoubleTapRippleFadeMs: Int = 180

    const val Pill2XEnterMs: Int = 160
    const val Pill2XExitMs: Int = 120

    const val AspectPillHoldMs: Long = 800L
    const val AspectPillCrossfadeMs: Int = 120

    const val FailoverEnterMs: Int = Motion.DurationEnter
    const val FailoverExitMs: Int = Motion.DurationExit
    const val FailoverCountdownMs: Int = 2500

    const val SidePanelEnterMs: Int = Motion.DurationSheetEnter
    const val SidePanelExitMs: Int = Motion.DurationSheetExit
    const val SidePanelScrimFadeMs: Int = Motion.DurationSheetExit
    const val SidePanelTabCrossfadeMs: Int = Motion.DurationPopoverEnter

    const val SheetExitMs: Int = Motion.DurationSheetExit

    const val SourcesFooterWaveCycleMs: Long = 960L
    const val SourcesFooterWaveStaggerMs: Long = 160L
    const val SourcesFooterFadeMs: Int = Motion.DurationExit
    const val SourcesFooterCollapseMs: Int = Motion.DurationEnter

    const val SourceRowArrivalPacingMs: Long = 400L
    const val SourceRowHeightExpandMs: Int = 260
    const val SourceRowFadeRiseMs: Int = Motion.DurationEnter

    const val ReduceMotionFadeInMs: Int = Motion.DurationMicro
    const val ReduceMotionFadeOutMs: Int = Motion.DurationSnap

    // Easings (Delegated to ui/theme/Motion.kt)
    val EaseOut: Easing = Motion.EaseOutQuint
    val EaseIn: Easing = HudExitEasing
    val StandardEasing: Easing = Motion.StandardEasing

    // =========================================================================
    // 5. TYPOGRAPHY (Regular & Medium only, tabular numerals on dynamic values)
    // =========================================================================
    val VideoTextShadow = Shadow(
        color = Color.Black.copy(alpha = 0.35f),
        offset = Offset(0f, 1f),
        blurRadius = 3f
    )

    val HeaderTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = Color.White,
            shadow = VideoTextShadow
        )

    val HeaderSubtitle: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = TavroColors.TextWhite72,
            shadow = VideoTextShadow
        )

    val Timecode: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = TavroColors.TextWhite82,
            shadow = VideoTextShadow
        )

    val ScrubBadgeTime: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            fontFeatureSettings = "tnum",
            color = Color.White
        )

    val ScrubBadgeOffset: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = TavroColors.TextWhite72
        )

    val PillText: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = Color.White
        )

    val AspectPillText: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = Color.White
        )

    val SheetHeadline: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.3).sp,
            color = Color.White
        )

    val SheetSubtitle: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = TavroColors.TextWhite72
        )

    val SectionLabel: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = TavroColors.TextWhite72
        )

    val RowTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = Color.White
        )

    val RowMeta: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            color = TavroColors.TextWhite72
        )

    val TabLabel: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            color = Color.White
        )

    val TooltipLabel: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontFeatureSettings = "tnum",
            color = Color.White
        )
}

/**
 * Checks if device is low-ram/low-end to provide solid fallback.
 */
fun Context.isLowEndDevice(): Boolean = isLowEndHardware()

/**
 * Video-Overlay Glass Modifier:
 * Applies calibrated dark translucent fill + 0.5dp hairline border, honoring AMOLED/low-end fallbacks.
 */
fun Modifier.videoOverlayGlass(
    shape: Shape = PlayerTokens.RadiusCircle,
    hazeStateOverride: HazeState? = null,
    pressState: LiquidPressState? = null,
    pressProgress: Float = 0f
): Modifier = composed {
    val context = LocalContext.current
    val view = LocalView.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val glassStyle = LocalGlassStyle.current
    val isLowEnd = remember(context) { platformIsLowEndDevice() }
    val inSeparateWindow = remember(context, view) { isInSeparateComposeWindow(context, view) }
    val canBlur = uiBlurEnabled && !isLowEnd && platformSupportsLiquidGlass()
    val activeHaze = if (inSeparateWindow) null else (hazeStateOverride ?: LocalPlayerHazeState.current)

    if (canBlur && activeHaze != null) {
        return@composed this.adaptiveGlassSurface(
            shape = shape,
            cornerRadius = 18.dp,
            hazeState = activeHaze,
            appleHazeMaterial = TavroGlassTokens.AppleHazeMaterial.THIN,
            pressProgress = pressProgress,
            isAmoled = isAmoled,
            variant = LiquidGlassVariant.DARK_CRYSTAL,
            touchPointNormalized = pressState?.touchNormalized ?: Offset(0.5f, 0.5f),
            pressState = pressState
        )
    }

    val fillColor = when {
        inSeparateWindow && canBlur -> PlayerTokens.StandardGlassFill
        !uiBlurEnabled || isLowEnd -> TavroGlassTokens.fallbackFill(isAmoled).copy(alpha = 0.88f)
        isAmoled -> PlayerTokens.VideoOverlayGlassFill
        else -> TavroGlassTokens.chromeFill(isAmoled = false)
    }
    this
        .clip(shape)
        .background(fillColor, shape)
        .then(
            when {
                glassStyle == GlassStyle.LIQUID && !isLowEnd && uiBlurEnabled -> {
                    Modifier.liquidGlassButtonEdgeOverlay(
                        shape = shape,
                        isAmoled = isAmoled,
                        pressProgress = pressProgress,
                        touchNormalized = pressState?.touchNormalized ?: Offset(0.5f, 0.5f),
                        pressState = pressState
                    )
                }
                canBlur -> {
                    Modifier.appleFrostedEdgeIllumination(
                        shape = shape,
                        isAmoled = isAmoled,
                        borderWidth = HairlineWidth,
                        borderColorOverride = PlayerTokens.VideoOverlayGlassBorder,
                        showBodySheen = false,
                        showInnerTopGlow = true,
                        pressProgress = pressProgress,
                        touchNormalized = pressState?.touchNormalized ?: Offset(0.5f, 0.5f)
                    )
                }
                else -> Modifier.border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, shape)
            }
        )
}

/**
 * Sheet / Panel Glass Modifier:
 * Live-video adaptive Haze / Liquid Glass in main window; translucent blur-aware fallback in separate windows.
 */
fun Modifier.sheetGlass(
    shape: Shape = PlayerTokens.RadiusSheet,
    border: Boolean = true,
    hazeStateOverride: HazeState? = null
): Modifier = composed {
    val context = LocalContext.current
    val view = LocalView.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val glassStyle = LocalGlassStyle.current
    val isLowEnd = remember(context) { platformIsLowEndDevice() }
    val inSeparateWindow = remember(context, view) { isInSeparateComposeWindow(context, view) }
    val canBlur = uiBlurEnabled && !isLowEnd && platformSupportsLiquidGlass()
    val activeHaze = if (inSeparateWindow) null else (hazeStateOverride ?: LocalPlayerHazeState.current)

    if (canBlur && activeHaze != null) {
        return@composed this.adaptiveGlassSurface(
            shape = shape,
            cornerRadius = 24.dp,
            hazeState = activeHaze,
            appleHazeMaterial = TavroGlassTokens.AppleHazeMaterial.REGULAR,
            isAmoled = isAmoled,
            variant = LiquidGlassVariant.DARK_CRYSTAL
        )
    }

    val bgColor = when {
        !uiBlurEnabled || isLowEnd || inSeparateWindow -> TavroGlassTokens.fallbackFill(isAmoled)
        isAmoled -> PlayerTokens.SheetGlassAmoledFill
        else -> PlayerTokens.SheetGlassFill
    }

    this
        .clip(shape)
        .background(bgColor, shape)
        .then(
            if (!border) {
                Modifier
            } else if (glassStyle == GlassStyle.LIQUID && !isLowEnd && uiBlurEnabled) {
                Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
            } else if (canBlur) {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = HairlineWidth,
                    borderColorOverride = PlayerTokens.SheetGlassBorder,
                    showBodySheen = false,
                    showInnerTopGlow = true
                )
            } else {
                Modifier.border(HairlineWidth, PlayerTokens.SheetGlassBorder, shape)
            }
        )
}

/**
 * Quiet 0.5dp hairline drawn only along the left edge of a docked side panel facing video.
 */
fun Modifier.sheetLeftHairline(
    color: Color = PlayerTokens.SheetGlassBorder
): Modifier = drawBehind {
    val strokePx = HairlineWidth.toPx()
    drawLine(
        color = color,
        start = Offset(strokePx / 2f, 0f),
        end = Offset(strokePx / 2f, size.height),
        strokeWidth = strokePx
    )
}

/**
 * Standardized Player Press Feedback Modifier:
 * - In [GlassStyle.LIQUID] (non-white controls): full viscoelastic directional droplet stretch,
 *   3D lens tilt, and coupled 2D elastic recoil matching the rest of the app.
 * - In [GlassStyle.FROSTED] or solid white primary controls: crisp matte press-in (`0.97f` / `0.96f`).
 * Respects `LocalReduceMotion` via instant `snap()` scale and opacity-only fade.
 */
fun Modifier.playerPressable(
    enabled: Boolean = true,
    isWhiteElement: Boolean = false,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    interactionSource: MutableInteractionSource? = null,
    debounceIntervalMs: Long = 0L,
    pressState: LiquidPressState? = null,
    liquidSwellScale: Float = TavroMotionTokens.LiquidButtonSwellScalePill,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    if (isLiquidGlass && !isWhiteElement) {
        val activePressState = pressState ?: rememberLiquidPressState()
        return@composed this.liquidGlassPressable(
            pressState = activePressState,
            enabled = enabled,
            swellScale = liquidSwellScale,
            role = role,
            onClickLabel = onClickLabel,
            interactionSource = interactionSource,
            debounceIntervalMs = debounceIntervalMs,
            onLongClick = onLongClick,
            onClick = onClick
        )
    }

    val reduceMotion = LocalReduceMotion.current
    val actualSource = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by actualSource.collectIsPressedAsState()

    val targetScale = when {
        !isPressed || !enabled || reduceMotion -> 1f
        isWhiteElement -> TavroMotionTokens.PressScaleLarge
        else -> PlayerTokens.PressScaleFactor
    }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = when {
            reduceMotion -> snap()
            isPressed -> tween(PlayerTokens.PressFeedbackInMs, easing = PlayerTokens.EaseOut)
            else -> TavroMotionTokens.SpringPress
        },
        label = "playerPressScale"
    )

    val washAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) (if (isWhiteElement) 0.88f else 0.12f) else (if (isWhiteElement) 1f else 0f),
        animationSpec = if (isPressed) {
            tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.PressFeedbackInMs)
        } else {
            tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.PressFeedbackOutMs)
        },
        label = "playerPressWash"
    )

    val lastClickTime = remember { longArrayOf(-100000L) }
    val guardedOnClick = remember(onClick, debounceIntervalMs) {
        {
            if (debounceIntervalMs <= 0L) {
                onClick()
            } else {
                val now = platformElapsedRealtimeMs()
                if (now - lastClickTime[0] >= debounceIntervalMs) {
                    lastClickTime[0] = now
                    onClick()
                }
            }
        }
    }

    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = actualSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onLongClick = onLongClick,
            onClick = guardedOnClick
        )
    } else {
        Modifier.clickable(
            interactionSource = actualSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = guardedOnClick
        )
    }

    this
        .graphicsLayer {
            clip = false
            scaleX = scale
            scaleY = scale
            if (isWhiteElement) {
                alpha = washAlpha
            }
        }
        .then(
            if (!isWhiteElement) {
                Modifier.drawBehind {
                    if (washAlpha > 0.001f) {
                        drawRect(Color.White.copy(alpha = washAlpha))
                    }
                }
            } else {
                Modifier
            }
        )
        .then(clickModifier)
}

private val TOKEN_4K_REGEX = Regex("""\b(?:4k|2160p?|uhd)\b""")
private val TOKEN_2K_REGEX = Regex("""\b(?:2k|1440p?|qhd)\b""")
private val TOKEN_1080_REGEX = Regex("""\b(?:1080p?|fhd)\b""")
private val TOKEN_720_REGEX = Regex("""\b(?:720p?|hd)\b""")
private val TOKEN_SD_REGEX = Regex("""\b(?:480p?|360p?|sd)\b""")
private val TOKEN_NOISE_REGEX = Regex("""(?i)\b(?:4khdhub|ds4k|hdr10\+?|hdr|hdrip|hdts|hdtv|hdtc|hdcam)\b""")

private fun cleanQualityLabelForTokenMatch(label: String): String =
    label.replace('_', ' ')
        .replace(TOKEN_NOISE_REGEX, " ")
        .lowercase(java.util.Locale.US)

/**
 * Resolves the quality icon drawable and concise badge label (e.g. 4K, 1080p, Auto).
 */
fun resolveQualityIconAndLabel(quality: VideoQualityOption?): Pair<Int, String> {
    if (quality == null || ((quality.isAuto || quality.id == "auto") && (quality.height == null || quality.height <= 0))) {
        return Res.drawable.ic_quality_all to "Auto"
    }
    val h = quality.height
    val lbl = cleanQualityLabelForTokenMatch(quality.label)
    return when {
        h != null && h >= 2160 || (h == null && TOKEN_4K_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_4k to "4K"
        }
        h != null && h >= 1440 || (h == null && TOKEN_2K_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_2k to "1440p"
        }
        h != null && h >= 1080 || (h == null && TOKEN_1080_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_fhd to "1080p"
        }
        h != null && h >= 720 || (h == null && TOKEN_720_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_hd to "720p"
        }
        h != null && h <= 480 || (h == null && TOKEN_SD_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_sd to "480p"
        }
        else -> {
            val display = if (quality.height != null) "${quality.height}p" else quality.label.take(8)
            Res.drawable.ic_quality_fhd to display
        }
    }
}

/**
 * Resolves the quality icon drawable and rich human-readable title (e.g. "4K Ultra HD", "1080p Full HD").
 */
fun resolveQualityFullTitle(quality: VideoQualityOption?): Pair<Int, String> {
    if (quality == null || ((quality.isAuto || quality.id == "auto") && (quality.height == null || quality.height <= 0))) {
        return Res.drawable.ic_quality_all to "Auto (Adaptive)"
    }
    val h = quality.height
    val lbl = cleanQualityLabelForTokenMatch(quality.label)
    return when {
        h != null && h >= 2160 || (h == null && TOKEN_4K_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_4k to "4K Ultra HD"
        }
        h != null && h >= 1440 || (h == null && TOKEN_2K_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_2k to "1440p Quad HD"
        }
        h != null && h >= 1080 || (h == null && TOKEN_1080_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_fhd to "1080p Full HD"
        }
        h != null && h >= 720 || (h == null && TOKEN_720_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_hd to "720p HD"
        }
        h != null && h <= 480 || (h == null && TOKEN_SD_REGEX.containsMatchIn(lbl)) -> {
            Res.drawable.ic_quality_sd to "480p SD"
        }
        else -> {
            val display = if (quality.height != null) "${quality.height}p" else quality.label
            Res.drawable.ic_quality_fhd to display
        }
    }
}


/**
 * Resolves the active playback resolution label for HUD / player state indicators.
 * Strictly prioritizes actual decoded ExoPlayer dimensions before unverified server strings.
 */
fun resolvePlaybackResolutionLabel(
    mediaFormatInfo: MediaFormatInfo?,
    selectedQuality: VideoQualityOption?,
    selectedServer: ServerSourceOption?
): String {
    val isExplicitManualQuality = selectedQuality != null &&
        !selectedQuality.isAuto &&
        selectedQuality.id != "auto" &&
        (selectedQuality.height ?: 0) > 0

    val base = when {
        isExplicitManualQuality -> resolveQualityFullTitle(selectedQuality).second
        !mediaFormatInfo?.resolutionBadge.isNullOrBlank() -> {
            val badgeClean = cleanQualityLabelForTokenMatch(mediaFormatInfo.resolutionBadge)
            when {
                TOKEN_4K_REGEX.containsMatchIn(badgeClean) -> "4K Ultra HD"
                TOKEN_2K_REGEX.containsMatchIn(badgeClean) -> "1440p Quad HD"
                TOKEN_1080_REGEX.containsMatchIn(badgeClean) -> "1080p Full HD"
                TOKEN_720_REGEX.containsMatchIn(badgeClean) -> "720p HD"
                TOKEN_SD_REGEX.containsMatchIn(badgeClean) -> "480p SD"
                else -> mediaFormatInfo.resolutionBadge
            }
        }
        selectedQuality != null && (selectedQuality.height ?: 0) > 0 -> {
            resolveQualityFullTitle(selectedQuality).second
        }
        !selectedServer?.resolutionLabel.isNullOrBlank() -> {
            val serverClean = cleanQualityLabelForTokenMatch(selectedServer.resolutionLabel)
            when {
                TOKEN_4K_REGEX.containsMatchIn(serverClean) -> "4K Ultra HD"
                TOKEN_2K_REGEX.containsMatchIn(serverClean) -> "1440p Quad HD"
                TOKEN_1080_REGEX.containsMatchIn(serverClean) -> "1080p Full HD"
                TOKEN_720_REGEX.containsMatchIn(serverClean) -> "720p HD"
                TOKEN_SD_REGEX.containsMatchIn(serverClean) -> "480p SD"
                else -> selectedServer.resolutionLabel
            }
        }
        selectedQuality?.isAuto == true -> "Auto (Adaptive)"
        else -> "1080p Full HD"
    }

    val hdrTag = when {
        mediaFormatInfo?.hasDolbyVision == true -> "Vision"
        mediaFormatInfo?.dynamicRangeBadge?.contains("HDR10+", ignoreCase = true) == true -> "HDR10+"
        mediaFormatInfo?.hasHdr == true -> "HDR"
        selectedServer?.resolutionLabel?.contains("HDR", ignoreCase = true) == true -> "HDR"
        else -> null
    }

    return if (hdrTag != null && !base.contains("HDR", ignoreCase = true) && !base.contains("Vision", ignoreCase = true)) {
        "$base $hdrTag"
    } else {
        base
    }
}
