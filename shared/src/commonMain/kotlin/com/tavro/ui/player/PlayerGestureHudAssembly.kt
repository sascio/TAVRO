// Expert BY round19 (sascio): gesture HUD assembly — the HUD children
// of :app PlayerGestureOverlay (PlayerGestures.kt L666-795 at ab0f8ce)
// composed over the landed leaves (VerticalSliderCapsule /
// SeekRippleOverlay, PlayerGestureHud.kt) and the verbatim state model
// (PlayerGestureHudState). Bodies/animations mirror :app: ripple
// halves (L666-703), vertical slider AnimatedVisibility with kinetic
// edge slide (L704-734), top-center 2x pill (L736-795).
//
// Caller-resolved, nothing invented: [state] is the platform gesture
// actual's register snapshot; [isHolding2x] is uiState.isFastForwarding2x
// and [controlsVisible] is uiState.controlsVisible, exactly the values
// :app PlayerScreen passes the overlay (L643-644) and the pill padding
// reads (L769). The pointerInput matrix itself (taps/pinch/drag,
// AudioManager, brightness window writes, haptics) stays platform work
// behind this assembly — this file only renders HUD state.
// Window-inset/cutout/status-bar padding is omitted, matching the
// existing shell overlays until window wiring lands (BU precedent);
// horizontal slider padding (Dimens.spacing20) and the pill's
// controlsVisible top padding are kept verbatim.
// Delegates: none (no `by`), so no getValue/setValue trap.
// No android/media3/LocalContext/getInstance. Unwired beyond the
// shell. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion

@Composable
fun PlayerGestureHudAssembly(
    state: PlayerGestureHudState,
    isHolding2x: Boolean,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    Box(modifier = modifier.fillMaxSize()) {
        // Double-Tap Seek Ripple Overlay (Left half, app L666-684)
        if (state.isBackwardRippleVisible) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.5f)
                    .align(Alignment.CenterStart)
            ) {
                SeekRippleOverlay(
                    isForward = false,
                    rippleAnchor = state.rippleAnchor,
                    waveProgress = state.waveProgress,
                    overlayAlpha = state.overlayAlpha,
                    textScale = state.textScale,
                    displayString = state.displayString
                )
            }
        }

        // Double-Tap Seek Ripple Overlay (Right half, app L685-703)
        if (state.isForwardRippleVisible) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.5f)
                    .align(Alignment.CenterEnd)
            ) {
                SeekRippleOverlay(
                    isForward = true,
                    rippleAnchor = state.rippleAnchor,
                    waveProgress = state.waveProgress,
                    overlayAlpha = state.overlayAlpha,
                    textScale = state.textScale,
                    displayString = state.displayString
                )
            }
        }

        // Vertical Sliders (Brightness left, Volume right) with kinetic
        // edge slide (app L704-734; cutout inset omitted, see header)
        AnimatedVisibility(
            visible = state.hudVisible,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                (if (state.isVolumeHud) {
                    slideInHorizontally(initialOffsetX = { it / 2 }, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.72f))
                } else {
                    slideInHorizontally(initialOffsetX = { -it / 2 }, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.72f))
                }) + fadeIn(tween(PlayerTokens.HudEnterMs))
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                (if (state.isVolumeHud) {
                    slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(PlayerTokens.HudExitMs, easing = PlayerTokens.EaseIn))
                } else {
                    slideOutHorizontally(targetOffsetX = { -it / 2 }, animationSpec = tween(PlayerTokens.HudExitMs, easing = PlayerTokens.EaseIn))
                }) + fadeOut(tween(PlayerTokens.HudExitMs, easing = PlayerTokens.EaseIn))
            },
            modifier = Modifier
                .align(if (state.isVolumeHud) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = Dimens.spacing20)
        ) {
            VerticalSliderCapsule(
                isVolume = state.isVolumeHud,
                percentage = state.hudPercentage
            )
        }

        // Top-center 2x Speed Pill (app L736-795; status-bar/cutout
        // insets omitted, see header)
        AnimatedVisibility(
            visible = isHolding2x,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                fadeIn(tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)
                    ) +
                    slideInVertically(
                        initialOffsetY = { -with(density) { 6.dp.roundToPx() } },
                        animationSpec = tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)
                    )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                fadeOut(tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)) +
                    scaleOut(
                        targetScale = 0.94f,
                        animationSpec = tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)
                    ) +
                    slideOutVertically(
                        targetOffsetY = { -with(density) { 6.dp.roundToPx() } },
                        animationSpec = tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)
                    )
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (controlsVisible) 64.dp else 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                    Icon(
                        imageVector = LucideIcons.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "2x",
                        style = PlayerTokens.PillText.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
