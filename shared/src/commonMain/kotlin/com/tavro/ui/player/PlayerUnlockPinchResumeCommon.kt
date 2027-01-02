// Expert BE round14 (sascio): player unlock/pinch/resume slice —
// PlayerUnlockCircle (app PlayerControls.kt L2287-2345),
// PinchAspectBadge (L2346-2605) and ResumeNoticeSnackbar
// (L2607-2680), extracted to commonMain. Base head f6e08b6
// (Big12: BA bottom controls landed). BA held exactly these three
// as the next child batch; seams verified landed at head:
//  - R.string.* -> Res.string.* (7 keys in composeResources values,
//    verified: player_unlock_desc, player_unlock_short,
//    player_aspect_{fit,fill,16_9,stretch}_badge, player_start_over).
//  - R.drawable.* -> Res.drawable.* (9 drawables in composeResources
//    drawable/, verified: ic_player_aspect{,_styled},
//    ic_quality_{4k,2k,fhd,hd,sd,all}); painterResource(id =) ->
//    painterResource() positional (CMP precedent, CastMemberDialog).
//  - LucideIcons.{Lock,Unlock}, tvFocusable (ui.components),
//    playerPressable/videoOverlayGlass + PlayerTokens (all 14 used
//    fields verified in PlayerTokensCommon), PlayerMotionMath
//    BADGE_DEBOUNCE_HOLD_MS + calculateBadgeCenterHorizontalShift,
//    Dimens, TavroMotionTokens.LiquidButtonSwellScaleCircle,
//    LocalReduceMotion/liquid-press/tabularNumbers — common.
//  - LocalHapticFeedback/HapticFeedbackType, WindowInsets
//    displayCutout/statusBars, Animatable/spring/tween — common
//    Compose precedent at head.
// Pure decisions -> PlayerUnlockPinchResumeLogic (unlock delay,
// pinch badge hold/kind/visibility), test-pinned. Signatures are
// app-identical for PlayerScreen call-site compat. This empties
// PlayerControls.kt of un-moved composables except the held
// P2pSwarmTelemetryBadge.
// No android/media3/LocalContext. Unwired. Compile UNVERIFIED;
// CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.rememberLiquidPressState
import com.tavro.ui.theme.tabularNumbers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.ic_player_aspect
import tavro.generated.resources.ic_player_aspect_styled
import tavro.generated.resources.ic_quality_2k
import tavro.generated.resources.ic_quality_4k
import tavro.generated.resources.ic_quality_all
import tavro.generated.resources.ic_quality_fhd
import tavro.generated.resources.ic_quality_hd
import tavro.generated.resources.ic_quality_sd
import tavro.generated.resources.player_aspect_16_9_badge
import tavro.generated.resources.player_aspect_fill_badge
import tavro.generated.resources.player_aspect_fit_badge
import tavro.generated.resources.player_aspect_stretch_badge
import tavro.generated.resources.player_start_over
import tavro.generated.resources.player_unlock_desc
import tavro.generated.resources.player_unlock_short

/**
 * Screen Unlock Circle (48dp Video-Overlay Glass circle).
 */
@Composable
fun PlayerUnlockCircle(
    visible: Boolean,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    var isUnlockedState by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration)),
        modifier = modifier
    ) {
        val unlockPressState = rememberLiquidPressState()
        val unlockPressProgress = animateLiquidPressProgress(unlockPressState.isPressed)
        val unlockPlayerDesc = stringResource(Res.string.player_unlock_desc)
        Box(
            modifier = Modifier
                .size(PlayerTokens.SizeLockCircle)
                .playerPressable(
                    pressState = unlockPressState,
                    liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                    role = Role.Button,
                    onClickLabel = unlockPlayerDesc,
                    onClick = {
                        isUnlockedState = true
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        scope.launch {
                            delay(PlayerUnlockDelayMs)
                            onUnlocked()
                            isUnlockedState = false
                        }
                    }
                )
                .tvFocusable(shape = PlayerTokens.RadiusCircle)
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusCircle,
                    pressState = unlockPressState,
                    pressProgress = unlockPressProgress
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isUnlockedState) LucideIcons.Unlock else LucideIcons.Lock,
                contentDescription = stringResource(Res.string.player_unlock_short),
                tint = Color.White,
                modifier = Modifier.size(PlayerTokens.IconHeader)
            )
        }
    }
}

/**
 * Aspect Ratio & Quality HUD Pill Badge.
 * GPU-only positioning (`graphicsLayer { translationY; scaleX; scaleY; alpha }`),
 * zero layout-thrashing Dp animations, and full `LocalReduceMotion` support.
 */
@Composable
fun PinchAspectBadge(
    label: String?,
    controlsVisible: Boolean = false,
    onDismissed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    var currentDisplayLabel by remember { mutableStateOf<String?>(null) }
    val badgeAlpha = remember { Animatable(0.0f) }
    val badgeScale = remember { Animatable(0.92f) }
    val badgeOffsetY = remember { Animatable(-12f) }
    var dismissJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(label, reduceMotion) {
        if (!label.isNullOrBlank()) {
            dismissJob?.cancel()
            val isFirstEnter = currentDisplayLabel == null
            currentDisplayLabel = label

            if (reduceMotion) {
                badgeScale.snapTo(1.0f)
                badgeOffsetY.snapTo(0.0f)
                badgeAlpha.animateTo(1.0f, tween(PlayerTokens.ReduceMotionFadeInMs))
            } else if (isFirstEnter) {
                badgeAlpha.snapTo(0.0f)
                badgeScale.snapTo(0.92f)
                badgeOffsetY.snapTo(-12f)
                launch {
                    badgeAlpha.animateTo(1.0f, tween(140, easing = FastOutSlowInEasing))
                }
                launch {
                    badgeOffsetY.animateTo(
                        targetValue = 0.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 650f)
                    )
                }
                launch {
                    badgeScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 650f)
                    )
                }
            } else {
                launch {
                    badgeScale.animateTo(
                        targetValue = 1.04f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 750f)
                    )
                    badgeScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 650f)
                    )
                }
            }

            val holdDuration = playerPinchBadgeHoldMs(label)

            dismissJob = launch {
                delay(holdDuration)
                try {
                    if (reduceMotion) {
                        badgeAlpha.animateTo(0.0f, tween(PlayerTokens.ReduceMotionFadeOutMs))
                    } else {
                        launch {
                            badgeScale.animateTo(
                                targetValue = 0.92f,
                                animationSpec = tween(
                                    durationMillis = 180,
                                    easing = PlayerTokens.EaseIn
                                )
                            )
                        }
                        launch {
                            badgeOffsetY.animateTo(
                                targetValue = -6f,
                                animationSpec = tween(
                                    durationMillis = 180,
                                    easing = PlayerTokens.EaseIn
                                )
                            )
                        }
                        badgeAlpha.animateTo(
                            targetValue = 0.0f,
                            animationSpec = tween(
                                durationMillis = 180,
                                easing = PlayerTokens.EaseIn
                            )
                        )
                    }
                } finally {
                    withContext(NonCancellable) {
                        badgeAlpha.snapTo(0.0f)
                        currentDisplayLabel = null
                        onDismissed()
                    }
                }
            }
        } else {
            dismissJob?.cancel()
            if (badgeAlpha.value > 0.01f) {
                try {
                    badgeAlpha.animateTo(
                        targetValue = 0.0f,
                        animationSpec = tween(
                            durationMillis = if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else 160,
                            easing = PlayerTokens.EaseIn
                        )
                    )
                } finally {
                    withContext(NonCancellable) {
                        badgeAlpha.snapTo(0.0f)
                        currentDisplayLabel = null
                        onDismissed()
                    }
                }
            } else {
                badgeAlpha.snapTo(0.0f)
                currentDisplayLabel = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dismissJob?.cancel()
        }
    }

    if (playerPinchBadgeVisible(badgeAlpha.value, currentDisplayLabel)) {
        val windowInsets = WindowInsets.displayCutout
        val statusInsets = WindowInsets.statusBars
        val baseTopDp = with(density) {
            maxOf(windowInsets.getTop(density), statusInsets.getTop(density), Dimens.spacing16.roundToPx()).toDp()
        }
        val targetShiftPx = with(density) { (if (controlsVisible) Dimens.spacing56 else 0.dp).toPx() }
        val animatedShiftPx by animateFloatAsState(
            targetValue = targetShiftPx,
            animationSpec = if (reduceMotion) snap() else spring(stiffness = 650f, dampingRatio = 0.76f),
            label = "badgeTopShiftPx"
        )
        val horizontalShiftPx = PlayerMotionMath.calculateBadgeCenterHorizontalShift(
            windowInsets.getLeft(density, LayoutDirection.Ltr).toFloat(),
            windowInsets.getRight(density, LayoutDirection.Ltr).toFloat()
        )

        val raw = currentDisplayLabel?.trim() ?: ""
        val (badgeIconRes, formattedLabel) = when (playerPinchBadgeKind(raw)) {
            PlayerPinchBadgeKind.ASPECT_FIT -> {
                Res.drawable.ic_player_aspect to stringResource(Res.string.player_aspect_fit_badge)
            }
            PlayerPinchBadgeKind.ASPECT_FILL -> {
                Res.drawable.ic_player_aspect to stringResource(Res.string.player_aspect_fill_badge)
            }
            PlayerPinchBadgeKind.ASPECT_16_9 -> {
                Res.drawable.ic_player_aspect_styled to stringResource(Res.string.player_aspect_16_9_badge)
            }
            PlayerPinchBadgeKind.ASPECT_STRETCH -> {
                Res.drawable.ic_player_aspect to stringResource(Res.string.player_aspect_stretch_badge)
            }
            PlayerPinchBadgeKind.QUALITY_4K -> {
                Res.drawable.ic_quality_4k to raw
            }
            PlayerPinchBadgeKind.QUALITY_2K -> {
                Res.drawable.ic_quality_2k to raw
            }
            PlayerPinchBadgeKind.QUALITY_FHD -> {
                Res.drawable.ic_quality_fhd to raw
            }
            PlayerPinchBadgeKind.QUALITY_HD -> {
                Res.drawable.ic_quality_hd to raw
            }
            PlayerPinchBadgeKind.QUALITY_SD -> {
                Res.drawable.ic_quality_sd to raw
            }
            PlayerPinchBadgeKind.QUALITY_ALL -> {
                Res.drawable.ic_quality_all to raw
            }
            PlayerPinchBadgeKind.ASPECT_GENERIC -> {
                Res.drawable.ic_player_aspect to raw
            }
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = baseTopDp + Dimens.spacing16),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                        translationX = horizontalShiftPx
                        translationY = badgeOffsetY.value.dp.toPx() + animatedShiftPx
                        alpha = badgeAlpha.value
                    }
                    .height(Dimens.chipHeight)
                    .widthIn(max = 320.dp)
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .padding(horizontal = Dimens.spacing16),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = formattedLabel,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (fadeIn(animationSpec = tween(140, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.94f, animationSpec = tween(140, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(animationSpec = tween(100, easing = LinearEasing)) +
                                        scaleOut(targetScale = 0.94f, animationSpec = tween(100, easing = LinearEasing))
                                )
                        }
                    },
                    label = "UnifiedHudBadgeContent"
                ) { textLabel ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Icon(
                            painter = painterResource(badgeIconRes),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                        Text(
                            text = textLabel,
                            style = PlayerTokens.AspectPillText.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Resume Notice Snackbar restyled with Video-Overlay Glass and white pill action.
 */
@Composable
fun ResumeNoticeSnackbar(
    resumeNotice: String?,
    onStartOver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    AnimatedVisibility(
        visible = resumeNotice != null,
        enter = if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) +
                slideInVertically(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) { it / 2 }
        },
        exit = if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) +
                slideOutVertically(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) { it / 2 }
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                .padding(start = Dimens.spacing16, end = Dimens.spacing8, top = Dimens.spacing4, bottom = Dimens.spacing4),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = resumeNotice ?: "",
                style = PlayerTokens.RowTitle.copy(fontSize = 13.sp).tabularNumbers(),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(Dimens.spacing12))
            val startOverLabel = stringResource(Res.string.player_start_over)
            Box(
                modifier = Modifier
                    .heightIn(min = Dimens.minTouchTarget)
                    .playerPressable(
                        isWhiteElement = true,
                        role = Role.Button,
                        onClickLabel = startOverLabel,
                        onClick = onStartOver
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = startOverLabel,
                        style = PlayerTokens.PillText,
                        color = PlayerTokens.LabelDark,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
