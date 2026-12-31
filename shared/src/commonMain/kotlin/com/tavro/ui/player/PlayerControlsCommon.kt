// Expert AO round10 (sascio): player controls/gestures slice, part 1 —
// the clean leaf pieces of :app PlayerControls.kt (2680L) + the hold-2x
// pill from PlayerGestures.kt, extracted to commonMain so the AK
// PlayerScreenShell controls slot has real children to compose.
// Base head b663ec4 (Big8: AK PlayerScreenController/Shell landed).
//
// Verbatim from :app unless noted:
//  - formatTimecode (PlayerControls L154): String.format is JVM-only, so
//    padding is padStart(2, '0') — output identical, pinned by tests.
//  - PlayerTopGradient / PlayerBottomGradient (L171/L196): PlayerTokens
//    TopScrim/BottomScrim + durations already landed in
//    PlayerTokensCommon; LocalReduceMotion landed in ui.theme.
//  - BufferingSpinnerArc (L895) verbatim.
//  - BufferingSpinner (L930): the P2pSwarmTelemetryBadge branch is NOT
//    copied — it needs R.string + com.tavro.core.p2p.formatP2pSpeed
//    (p2p parser held since AG). It becomes the [below] slot; caller
//    passes the badge when that slice lands. isStartup/onTryAnotherSource
//    were unused in the app body too, dropped honestly.
//  - Hold2xPill: PlayerGestures L730-800 AnimatedVisibility pill,
//    parameterised on visible/controlsVisible; statusBars/cutout insets
//    stay with the caller (window wiring, K8), top padding rule kept.
// Held: PlayerTopBar/CenterCluster/Scrubber/ActionDock/BottomControls
// (LucideIcons + R.string + tvFocusable + liquid-press seams — own K7
// child batches), P2p badge, UnlockCircle/PinchAspectBadge/
// ResumeNoticeSnackbar. No LocalContext/media3/android, no delegates
// except animateFloat `by` (getValue import kept — setValue trap note:
// read-only delegate needs getValue only).
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion

/**
 * Formats milliseconds to "MM:SS" or "H:MM:SS" timecode.
 * If forceHours is true or hours > 0, formats as "H:MM:SS" (or "0:MM:SS")
 * to ensure stable character width. (:app PlayerControls L154)
 */
fun formatTimecode(millis: Long, forceHours: Boolean = false): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    fun two(v: Long) = v.toString().padStart(2, '0')
    return if (hours > 0 || forceHours) {
        "$hours:${two(minutes)}:${two(seconds)}"
    } else {
        "${two(minutes)}:${two(seconds)}"
    }
}

/** Top scrim: black ~55% at top edge fading to 0 by 30% height. */
@Composable
fun PlayerTopGradient(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.35f)
                .background(PlayerTokens.TopScrim),
        )
    }
}

/** Bottom scrim: black fading from 0 at ~50% height to ~78% at bottom. */
@Composable
fun PlayerBottomGradient(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(PlayerTokens.BottomScrim),
        )
    }
}

/** Thin buffering spinner (2.5 dp stroke, 36 dp arc, 1.1s rotation). */
@Composable
fun BufferingSpinnerArc(
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val angle = if (reduceMotion) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "bufferingSpinner")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(PlayerTokens.BufferingCycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "spinnerAngle",
        )
        anim
    }

    Canvas(modifier = modifier.size(36.dp)) {
        drawArc(
            color = PlayerTokens.LabelDark,
            startAngle = angle,
            sweepAngle = 270f,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset.Zero,
            size = size,
        )
    }
}

/**
 * Centered 56 dp Video-Overlay Glass spinner for hidden-controls
 * buffering and startup. [below] is where :app composed the P2P swarm
 * badge (held: R.string + p2p speed formatter); empty by default.
 */
@Composable
fun BufferingSpinner(
    modifier: Modifier = Modifier,
    below: @Composable () -> Unit = {},
) {
    val reduceMotion = LocalReduceMotion.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacing56)
                .videoOverlayGlass(shape = PlayerTokens.RadiusCircle),
            contentAlignment = Alignment.Center,
        ) {
            val angle = if (reduceMotion) {
                0f
            } else {
                val infiniteTransition = rememberInfiniteTransition(label = "glassSpinner")
                val anim by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(PlayerTokens.BufferingCycleMs, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "glassSpinnerAngle",
                )
                anim
            }

            Canvas(modifier = Modifier.size(36.dp)) {
                drawArc(
                    color = Color.White.copy(alpha = 0.90f),
                    startAngle = angle,
                    sweepAngle = 270f,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    topLeft = Offset.Zero,
                    size = size,
                )
            }
        }

        // :app put spacing12 + badge here only for P2P; slot owns its gap.
        below()
    }
}

/**
 * Top-center hold-for-2x pill (PlayerGestures L730-800). Caller aligns
 * TopCenter and applies status-bar/cutout insets; the 64/14 dp top
 * offset rule (controls visible or not) is kept here.
 */
@Composable
fun Hold2xPill(
    visible: Boolean,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            fadeIn(tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)) +
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut),
                ) +
                slideInVertically(
                    initialOffsetY = { -with(density) { 6.dp.roundToPx() } },
                    animationSpec = tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut),
                )
        },
        exit = if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            fadeOut(tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)) +
                scaleOut(
                    targetScale = 0.94f,
                    animationSpec = tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn),
                ) +
                slideOutVertically(
                    targetOffsetY = { -with(density) { 6.dp.roundToPx() } },
                    animationSpec = tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn),
                )
        },
        modifier = modifier.padding(top = if (controlsVisible) 64.dp else 14.dp),
    ) {
        Box(
            modifier = Modifier
                .height(26.dp)
                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = LucideIcons.FastForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "2x",
                    style = PlayerTokens.PillText.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
