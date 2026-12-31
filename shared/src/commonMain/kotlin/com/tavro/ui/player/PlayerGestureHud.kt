// Expert AO round10 (sascio): player controls/gestures slice, part 2 —
// gesture HUD leaves from :app PlayerGestures.kt: VerticalSliderCapsule
// (L807) and SeekRippleOverlay (L916, private in :app, public here so
// the future common PlayerGestureOverlay can compose it across files).
// Base head b663ec4 (Big8 landed AK shell; its controls slot is the
// consumer). Bodies verbatim: PlayerMotionMath (landed), PlayerTokens
// (landed PlayerTokensCommon), LucideIcons volume set (landed),
// TavroRadii/HairlineWidth/Dimens/TavroColors (landed theme),
// material-icons LightMode/NavigateBefore/Next (already used in shared
// commonMain, e.g. MediaDetailsBackSearchOrb).
// The overlay state machine itself (pointerInput, AudioManager,
// brightness window writes, haptics) is platform work — its pure
// decisions are extracted in PlayerGestureLogic.kt (part 3); the
// Android actual will drive these HUDs with the same values.
// Delegates: animateFloat/animateFloatAsState `by` only — getValue
// import kept, no setValue needed (read-only).
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroRadii

/**
 * Vertical slider capsule (Section 3.4): volume/brightness fill through
 * critically damped spring (k=1200, zeta=1.0) on GPU layers only
 * (scaleY, bottom transform origin). (:app PlayerGestures L807)
 */
@Composable
fun VerticalSliderCapsule(
    isVolume: Boolean,
    percentage: Int,
) {
    val reduceMotion = LocalReduceMotion.current
    val targetFill = (percentage / 100f).coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = targetFill,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(dampingRatio = PlayerMotionMath.SPRING_VOLUME_ZETA, stiffness = PlayerMotionMath.SPRING_VOLUME_K)
        },
        label = "capsuleFill",
    )

    val weights = PlayerMotionMath.computeVolumeIconWeights(animatedFill)
    val iconTint = lerp(Color.White, PlayerTokens.LabelDark, weights.tintProgress)
    val capsuleShape = RoundedCornerShape(TavroRadii.pill)

    Box(
        modifier = Modifier
            .width(Dimens.spacing48)
            .height(120.dp)
            .clip(capsuleShape)
            .background(PlayerTokens.LowEndFallbackFill)
            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, capsuleShape),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleY = animatedFill
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(TavroColors.TextWhite88),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Dimens.spacing12),
            contentAlignment = Alignment.Center,
        ) {
            if (isVolume) {
                Box(contentAlignment = Alignment.Center) {
                    if (weights.alphaMute > 0.01f) {
                        Icon(
                            imageVector = LucideIcons.VolumeMute,
                            contentDescription = "Mute",
                            tint = iconTint,
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .graphicsLayer {
                                    alpha = weights.alphaMute
                                    scaleX = weights.scaleMute
                                    scaleY = weights.scaleMute
                                },
                        )
                    }
                    if (weights.alphaDown > 0.01f) {
                        Icon(
                            imageVector = LucideIcons.VolumeDown,
                            contentDescription = "Volume Down",
                            tint = iconTint,
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .graphicsLayer {
                                    alpha = weights.alphaDown
                                    scaleX = weights.scaleDown
                                    scaleY = weights.scaleDown
                                },
                        )
                    }
                    if (weights.alphaUp > 0.01f) {
                        Icon(
                            imageVector = LucideIcons.VolumeUp,
                            contentDescription = "Volume Up",
                            tint = iconTint,
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .graphicsLayer {
                                    alpha = weights.alphaUp
                                    scaleX = weights.scaleUp
                                    scaleY = weights.scaleUp
                                },
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Outlined.LightMode,
                    contentDescription = "Brightness",
                    tint = iconTint,
                    modifier = Modifier.size(Dimens.iconM),
                )
            }
        }
    }
}

/**
 * Seek ripple overlay (Section 3.2/4.1): radial shockwave Canvas +
 * GPU-transformed chevrons + underdamped text bounce. Caller sizes it
 * to the tapped half (PlayerGestures L655-687) and passes the
 * accumulator's display string. (:app PlayerGestures L916)
 */
@Composable
fun SeekRippleOverlay(
    isForward: Boolean,
    rippleAnchor: Offset,
    waveProgress: Float,
    overlayAlpha: Float,
    textScale: Float,
    displayString: String,
) {
    if (overlayAlpha <= 0.001f || displayString.isEmpty()) return

    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    val chevronCycleProgress = if (reduceMotion) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "chevrons")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = PlayerMotionMath.T_CHEVRON_CYCLE_S,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "chevronTime",
        )
        anim
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        if (!reduceMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val halfWidth = size.width
                val fullWidth = halfWidth * 2f
                val localAnchorX = if (isForward) {
                    (rippleAnchor.x - halfWidth).coerceIn(0f, halfWidth)
                } else {
                    rippleAnchor.x.coerceIn(0f, halfWidth)
                }
                val rMin = PlayerMotionMath.computeRMin(fullWidth, size.height)
                val rMax = PlayerMotionMath.computeRMax(
                    tapX = rippleAnchor.x,
                    tapY = rippleAnchor.y,
                    width = fullWidth,
                    height = size.height,
                    isForward = isForward,
                )
                val radius = PlayerMotionMath.radialExpansion(waveProgress, rMin, rMax)
                val waveAlpha = PlayerMotionMath.alphaDecay(waveProgress, aPeak = 0.14f) * overlayAlpha
                if (waveAlpha > 0.002f) {
                    drawCircle(
                        color = Color.White.copy(alpha = waveAlpha),
                        radius = radius,
                        center = Offset(localAnchorX, rippleAnchor.y.coerceIn(0f, size.height)),
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                alpha = overlayAlpha
            },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-4).dp),
            ) {
                for (idx in 0 until 3) {
                    val rawChevronAlpha = if (reduceMotion) 0.85f else PlayerMotionMath.chevronOpacity(idx, chevronCycleProgress, isForward)
                    val chevronAlpha = rawChevronAlpha * overlayAlpha
                    val chevronOffsetPx = if (reduceMotion) 0f else with(density) {
                        PlayerMotionMath.chevronMicroTranslationDp(rawChevronAlpha, isForward).dp.toPx()
                    }
                    Icon(
                        imageVector = if (isForward) Icons.AutoMirrored.Outlined.NavigateNext else Icons.AutoMirrored.Outlined.NavigateBefore,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(Dimens.iconL)
                            .graphicsLayer {
                                translationX = chevronOffsetPx
                                alpha = chevronAlpha
                            },
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing4))

            Text(
                text = displayString,
                style = PlayerTokens.Timecode.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                ),
                modifier = Modifier.graphicsLayer {
                    scaleX = textScale
                    scaleY = textScale
                },
            )
        }
    }
}
