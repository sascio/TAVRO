package com.tavro.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.R
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroHeaderTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.liquidButtonIconMotion
import dev.chrisbanes.haze.HazeState

/**
 * Canonical design tokens for Tavro's glass Back button — extracted from
 * the Media Details Back Orb (`MediaDetailsBackSearchOrb` / `MediaDetailsGlassIconButton`)
 * so every screen shares identical geometry, glass materiality, and tactile motion.
 */
object TavroBackButtonTokens {
    val VisualSize: Dp = 40.dp
    val TouchTargetSize: Dp = Dimens.minTouchTarget
    val CornerRadius: Dp = 20.dp
    val IconSize: Dp = 18.dp
    val IconTint: Color = Color.White.copy(alpha = 0.96f)
    val IconPressNudgeX: Dp = (-2).dp
    const val IconPressScaleBoost: Float = 0.16f
    const val LiquidSwellScale: Float = TavroMotionTokens.LiquidButtonSwellScaleCircle
    const val FrostedPressScale: Float = TavroMotionTokens.PressScaleCompact
    val ArtworkElevationAlpha: Float = TavroHeaderTokens.ActionButtonElevationAlpha
    const val SurfaceElevationAlpha: Float = 0.05f
}

/**
 * Reusable Tavro Glass Back button powered by [TavroBackButtonTokens],
 * [HeaderGlassActionButton] (`adaptiveGlassSurface`, `glassElevationShadow`,
 * `adaptiveGlassPressable`), and [liquidButtonIconMotion] (matching Media Details).
 */
@Composable
fun TavroBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false,
    isAmoled: Boolean = LocalAmoledMode.current,
    reduceMotion: Boolean = LocalReduceMotion.current,
    enabled: Boolean = true,
    scrollDockFraction: Float? = null,
    contentDescription: String = stringResource(R.string.onboarding_back)
) {
    val haptic = LocalHapticFeedback.current
    HeaderGlassActionButton(
        onClickLabel = contentDescription,
        onClick = {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}
            onClick()
        },
        modifier = modifier,
        floatingOverArtwork = isOverArtwork,
        hazeState = hazeState,
        isAmoled = isAmoled,
        reduceMotion = reduceMotion,
        enabled = enabled,
        size = TavroBackButtonTokens.VisualSize,
        cornerRadius = TavroBackButtonTokens.CornerRadius,
        scrollDockFraction = scrollDockFraction
    ) { pressProgress ->
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = contentDescription,
            tint = TavroBackButtonTokens.IconTint,
            modifier = Modifier
                .size(TavroBackButtonTokens.IconSize)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    nudgeX = TavroBackButtonTokens.IconPressNudgeX,
                    scaleBoost = TavroBackButtonTokens.IconPressScaleBoost,
                    reduceMotion = reduceMotion
                )
        )
    }
}
