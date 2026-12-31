// Expert AS round11 (sascio): player scrubber/topbar slice, part 2 —
// PlayerScrubber from :app PlayerControls.kt L1042-1238, extracted to
// commonMain. Base head 23486ba (Big9 landed).
// Verbatim except:
//  - R.string.player_progress_desc -> Res.string.* (key + %1$s/%2$s
//    format already in commonMain/composeResources; CMP stringResource
//    with args already used in shared, e.g. media_card_imdb_a11y)
//  - Math.abs -> kotlin.math.abs (delta label now in pure logic)
//  - fraction/display/delta math -> PlayerControlsLogic pure functions
//    (test-pinned, semantics identical incl. coerceIn bounds)
// Pointer gesture (awaitEachGesture), haptics via LocalHapticFeedback,
// semantics ProgressBarRangeInfo — all common Compose APIs, verbatim.
// showRemainingTime/onToggleRemainingTime unused in app body too, kept
// for call-site compatibility. formatTimecode from PlayerControlsCommon
// (AO, landed). No LocalContext/media3/android. Delegates: read-only
// `by animateDpAsState` (getValue) + `var ... by remember` state
// (getValue+setValue both imported — setValue trap avoided explicitly).
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.player_progress_desc

@Composable
fun PlayerScrubber(
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    showRemainingTime: Boolean = true,
    onToggleRemainingTime: () -> Unit = {},
    onScrubStart: (positionMs: Long) -> Unit,
    onScrubProgress: (positionMs: Long) -> Unit,
    onScrubEnd: (positionMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val effectiveDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val currentEffectiveDuration by rememberUpdatedState(effectiveDuration)
    val currentOnScrubStart by rememberUpdatedState(onScrubStart)
    val currentOnScrubProgress by rememberUpdatedState(onScrubProgress)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)

    val activeFraction = playerScrubberActiveFraction(isDragging, dragFraction, currentPositionMs, effectiveDuration)
    val displayPositionMs = playerScrubberDisplayPositionMs(isDragging, dragFraction, isScrubbing, scrubPositionMs, currentPositionMs, effectiveDuration)
    val bufferedFraction = playerScrubberBufferedFraction(bufferedPositionMs, effectiveDuration)

    val reduceMotion = LocalReduceMotion.current
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "timelineTrackHeight"
    )
    val knobSize by animateDpAsState(
        targetValue = if (isDragging) Dimens.spacing16 else Dimens.spacing12,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "timelineKnobSize"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerTokens.TouchTargetMin),
        contentAlignment = Alignment.CenterStart
    ) {
        var componentWidthPx by remember { mutableFloatStateOf(0f) }
        var bubbleWidthPx by remember { mutableFloatStateOf(0f) }

        // Dynamic Floating Seek Bubble: tracks thumb position horizontally
        AnimatedVisibility(
            visible = isDragging && componentWidthPx > 0f,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                fadeIn(tween(PlayerTokens.ScrubBadgeEnterMs)) + scaleIn(
                    initialScale = 0.85f,
                    animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium)
                )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                fadeOut(tween(PlayerTokens.ScrubBadgeExitMs)) + scaleOut(targetScale = 0.85f)
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .graphicsLayer {
                    val halfWidth = if (bubbleWidthPx > 0f) bubbleWidthPx / 2f else 50.dp.toPx()
                    val thumbXPx = activeFraction * componentWidthPx
                    val minX = 0f
                    val maxX = (componentWidthPx - (if (bubbleWidthPx > 0f) bubbleWidthPx else 100.dp.toPx())).coerceAtLeast(minX)
                    translationX = (thumbXPx - halfWidth).coerceIn(minX, maxX)
                    translationY = (-56).dp.toPx()
                }
        ) {
            val hasHours = effectiveDuration >= 3600_000L
            val deltaFormatted = playerScrubberDeltaLabel(displayPositionMs, currentPositionMs, hasHours)

            Box(
                modifier = Modifier
                    .onSizeChanged { bubbleWidthPx = it.width.toFloat() }
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatTimecode(displayPositionMs, forceHours = hasHours),
                        style = PlayerTokens.ScrubBadgeTime
                    )
                    Text(
                        text = deltaFormatted,
                        style = PlayerTokens.ScrubBadgeOffset
                    )
                }
            }
        }

        val progressDesc = stringResource(
            Res.string.player_progress_desc,
            formatTimecode(displayPositionMs),
            formatTimecode(effectiveDuration)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(PlayerTokens.TouchTargetMin)
                .onSizeChanged { componentWidthPx = it.width.toFloat() }
                .semantics {
                    this.progressBarRangeInfo = ProgressBarRangeInfo(activeFraction, 0f..1f)
                    this.contentDescription = progressDesc
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isDragging = true
                        val w = size.width.toFloat()
                        dragFraction = if (w > 0f) (down.position.x / w).coerceIn(0f, 1f) else 0f
                        val dur = currentEffectiveDuration
                        val initialTarget = (dragFraction * dur).toLong()
                        currentOnScrubStart(initialTarget)
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val currentW = size.width.toFloat()
                            dragFraction = if (currentW > 0f) (change.position.x / currentW).coerceIn(0f, 1f) else 0f
                            val currentTarget = (dragFraction * currentEffectiveDuration).toLong()
                            currentOnScrubProgress(currentTarget)
                        }

                        isDragging = false
                        val finalTarget = (dragFraction * currentEffectiveDuration).toLong()
                        currentOnScrubEnd(finalTarget)
                    }
                }
        ) {
            val width = size.width
            val centerY = size.height / 2f
            val h = trackHeight.toPx()
            val radius = CornerRadius(h / 2f, h / 2f)

            // Unplayed track (white 18%)
            drawRoundRect(
                color = PlayerTokens.TrackUnplayed,
                topLeft = Offset(0f, centerY - h / 2f),
                size = Size(width, h),
                cornerRadius = radius
            )

            // Buffered range (white 32%)
            if (bufferedFraction > 0f) {
                drawRoundRect(
                    color = PlayerTokens.TrackBuffered,
                    topLeft = Offset(0f, centerY - h / 2f),
                    size = Size(width * bufferedFraction, h),
                    cornerRadius = radius
                )
            }

            // Played range (white 90%)
            val playedWidth = (width * activeFraction).coerceIn(0f, width)
            if (playedWidth > 0f) {
                drawRoundRect(
                    color = PlayerTokens.TrackPlayed,
                    topLeft = Offset(0f, centerY - h / 2f),
                    size = Size(playedWidth, h),
                    cornerRadius = radius
                )
            }

            // Knob: 12 dp white circle (grows to 16 dp)
            val knobR = knobSize.toPx() / 2f
            val knobX = playedWidth.coerceIn(knobR, width - knobR)
            drawCircle(
                color = Color.White,
                radius = knobR,
                center = Offset(knobX, centerY)
            )
        }
    }
}
