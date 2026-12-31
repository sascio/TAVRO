// Expert W round6 navigation/home (sascio): EXTRACTION of PR77 TopHeaderBar.kt
// lines 476-561 (HeaderGlassActionButton) verbatim. HELD: TavroHeaderBackdrop +
// TavroStickyHeaderBar (LiquidGlassBackdropLayer absent/held + PixelArtBannerBackdrop
// gifts lane absent) and TopHeaderBar composable (PluginRegistry/LocalContext/
// AppLaunchCoordinator). Future whole-file landing must merge held parts, not
// overwrite. Unblocks LibraryGlassBackButton/OverflowButton (Expert H held).
// Compile UNVERIFIED (lead push + CI gate). Exclude PR77 copy at combine.
package com.tavro.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroHeaderTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.adaptiveGlassSurface
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.glassElevationShadow
import com.tavro.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState

@Composable
fun HeaderGlassActionButton(
    onClickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    floatingOverArtwork: Boolean = false,
    hazeState: HazeState? = null,
    isAmoled: Boolean = LocalAmoledMode.current,
    reduceMotion: Boolean = LocalReduceMotion.current,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    cornerRadius: Dp = TavroHeaderTokens.ActionButtonCornerRadius,
    size: Dp = TavroHeaderTokens.ActionButtonSize,
    innerPadding: Dp = 0.dp,
    scrollDockFraction: Float? = null,
    content: @Composable BoxScope.(Float) -> Unit
) {
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = enabled
    )
    val clampedDock = scrollDockFraction?.coerceIn(0f, 1f)
    val resolvedElevation = if (clampedDock != null) {
        TavroHeaderTokens.ActionButtonElevationAlpha +
            (0.05f - TavroHeaderTokens.ActionButtonElevationAlpha) * clampedDock
    } else if (floatingOverArtwork) {
        TavroHeaderTokens.ActionButtonElevationAlpha
    } else {
        0.05f
    }
    val resolvedCustomFill = clampedDock?.let { frac ->
        lerp(
            TavroGlassTokens.appleDarkFillColor(TavroGlassTokens.AppleHazeMaterial.ULTRA_THIN, isAmoled),
            TavroGlassTokens.appleDarkFillColor(TavroGlassTokens.AppleHazeMaterial.THIN, isAmoled),
            frac
        )
    }

    val buttonSurface = Modifier
        .glassElevationShadow(
            cornerRadius = cornerRadius,
            elevationAlpha = resolvedElevation
        )
        .adaptiveGlassSurface(
            shape = shape,
            cornerRadius = cornerRadius,
            hazeState = hazeState,
            appleHazeMaterial = if (floatingOverArtwork) {
                TavroGlassTokens.AppleHazeMaterial.ULTRA_THIN
            } else {
                TavroGlassTokens.AppleHazeMaterial.THIN
            },
            pressProgress = pressProgress,
            isAmoled = isAmoled,
            touchPointNormalized = pressState.touchNormalized,
            pressState = pressState,
            customFillColor = resolvedCustomFill
        )

    Box(
        modifier = modifier
            .size(Dimens.minTouchTarget)
            .aspectRatio(1f)
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = enabled,
                liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                frostedScaleDown = TavroMotionTokens.PressScaleCompact,
                onClickLabel = onClickLabel,
                onClick = onClick
            )
            .tvFocusable(shape = ShapeFull),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .aspectRatio(1f)
                .then(buttonSurface)
                .let { if (innerPadding > 0.dp) it.padding(innerPadding) else it },
            contentAlignment = Alignment.Center,
            content = { content(pressProgress) }
        )
    }
}
