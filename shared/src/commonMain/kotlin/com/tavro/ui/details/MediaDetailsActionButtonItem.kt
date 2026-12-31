// TAVRO expert AT round11 (sascio): details action tile extraction,
// base 23486ba, verbatim from PR77 MediaDetailsScreen.kt
// ActionButtonItem 3559-3729 (decl absent at 23486ba; deps landed:
// rememberLiquidPressState/animateLiquidPressProgress/
// adaptiveGlassPressable/glassElevationShadow/adaptiveGlassSurface
// signatures checked at 23486ba, tvFocusable, LiquidGlassVariant,
// ShapeCard, Motion/TavroMotionTokens, LucideIcons Pause/Play,
// LocalReduceMotion/LocalAmoledMode, AppSmallFontFamily,
// Res.string library_action_pause/details_resume). Delta sirf:
// private -> internal (same-module future DetailsActionBlock reuse);
// body unchanged. Unwired, no new expect. Delegated val x1
// (animatedProgress) - getValue import present, setValue nahi chahiye.
// Compile UNVERIFIED; lead push + CI gate.
// PR77: exclude ActionButtonItem from MediaDetailsScreen at combine
// (duplicate-declaration break otherwise).
package com.tavro.ui.details

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.AppSmallFontFamily
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LiquidGlassVariant
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeCard
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.adaptiveGlassSurface
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.glassElevationShadow
import com.tavro.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.details_resume
import tavro.generated.resources.library_action_pause

@Composable
internal fun ActionButtonItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    isDownloading: Boolean = false,
    isPaused: Boolean = false,
    downloadProgress: Float = 0f,
    showDot: Boolean = false,
    hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = true
    )

    val animatedProgress by animateFloatAsState(
        targetValue = downloadProgress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "actionDownloadProgress"
    )

    val tileShape = ShapeCard

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            val tileSize = minOf(46.dp, maxWidth)
            Box(
                modifier = Modifier
                    .size(tileSize)
                    .adaptiveGlassPressable(
                        pressState = pressState,
                        enabled = true,
                        liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                        frostedScaleDown = TavroMotionTokens.PressScaleCompact,
                        onClickLabel = label,
                        onClick = onClick
                    )
                    .tvFocusable(shape = tileShape)
                    .glassElevationShadow(cornerRadius = 15.dp, elevationAlpha = if (isActive) 0.20f else 0.14f)
                    .adaptiveGlassSurface(
                        shape = tileShape,
                        cornerRadius = 15.dp,
                        hazeState = hazeState,
                        appleHazeMaterial = TavroGlassTokens.AppleHazeMaterial.THIN,
                        pressProgress = pressProgress,
                        isAmoled = isAmoled,
                        variant = LiquidGlassVariant.DARK_CRYSTAL,
                        touchPointNormalized = pressState.touchNormalized,
                        pressState = pressState
                    )
                    .then(
                        if (isActive) {
                            Modifier.background(Color.White.copy(alpha = 0.08f), tileShape)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {

            if (isDownloading) {
                Box(contentAlignment = Alignment.Center) {
                    if (downloadProgress <= 0.001f) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        CircularProgressIndicator(
                            progress = { animatedProgress.coerceAtLeast(0.04f) },
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                    Icon(
                        imageVector = LucideIcons.Pause,
                        contentDescription = stringResource(Res.string.library_action_pause),
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            } else if (isPaused) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { animatedProgress.coerceAtLeast(0.04f) },
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = Color.White.copy(alpha = 0.5f),
                        trackColor = Color.White.copy(alpha = 0.2f),
                        strokeCap = StrokeCap.Round
                    )
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = stringResource(Res.string.details_resume),
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            } else {
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (scaleIn(tween(Motion.DurationFast, easing = Motion.EaseOutQuint), initialScale = 0.95f) +
                                fadeIn(tween(Motion.DurationFast)))
                                .togetherWith(
                                    scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.95f) +
                                        fadeOut(tween(Motion.DurationExit))
                                )
                        }
                    },
                    label = "actionIconAnim"
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label,
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                letterSpacing = 0.2.sp,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.70f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
