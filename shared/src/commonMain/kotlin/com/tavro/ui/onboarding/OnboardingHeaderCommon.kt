package com.tavro.ui.onboarding

// Slice B extraction (sascio): OnboardingProgressBar/OnboardingTopRow/
// OnboardingBackButton/OnboardingSkipChip verbatim from ui-push
// OnboardingComponents.kt; Res package fixed tavro.shared.generated -> tavro.generated
// with per-accessor imports. PR #77: exclude these decls from OnboardingComponents.kt at combine.
import tavro.generated.resources.Res
import tavro.generated.resources.onboarding_back
import tavro.generated.resources.onboarding_skip
import tavro.generated.resources.onboarding_skip_desc
import tavro.generated.resources.onboarding_step_progress
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

/**
 * 1. STEP PROGRESS BAR
 * Equal segments across the content width, 2 dp tall, 4 dp gap, fully rounded.
 * GPU-scaled via [graphicsLayer] (no fractional layout thrashing) and honors [LocalReduceMotion].
 */
@Composable
fun OnboardingProgressBar(
    currentStep: Int,
    totalSteps: Int = 5,
    modifier: Modifier = Modifier,
) {
    val stepDescription = stringResource(Res.string.onboarding_step_progress, currentStep, totalSteps)
    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.spacing2)
            .semantics {
                this.contentDescription = stepDescription
                this.stateDescription = stepDescription
            },
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 1..totalSteps) {
            val fillFraction by animateFloatAsState(
                targetValue = if (i <= currentStep) 1f else 0f,
                animationSpec = if (reduceMotion) snap() else TavroMotionTokens.SpringSnappy,
                label = "progressSegmentFill_$i"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(TavroColors.SurfaceSelected),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = fillFraction.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                            alpha = if (fillFraction > 0.01f) 1f else 0f
                        }
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
    }
}

/**
 * 2. TOP ROW (48 dp touch-safe height):
 * - Page 1 (Welcome): Skip chip on right.
 * - Pages 2 & 3: Glass back button on left and Skip chip on right.
 */
@Composable
fun OnboardingTopRow(
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.minTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBackButton) {
            OnboardingBackButton(
                onClick = onBack,
                hazeState = hazeState,
                isAmoled = isAmoled,
            )
        } else if (leadingContent != null) {
            leadingContent()
        } else {
            Spacer(modifier = Modifier.size(Dimens.minTouchTarget))
        }

        OnboardingSkipChip(
            onClick = onSkip,
            hazeState = hazeState,
            isAmoled = isAmoled,
        )
    }
}

/**
 * Glass back button: 40 dp visual circle inside 48 dp touch target, 0.5 dp hairline border.
 */
@Composable
fun OnboardingBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) TavroMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else TavroMotionTokens.SpringPress,
        label = "backPressScale",
    )

    val backLabel = stringResource(Res.string.onboarding_back)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = backLabel,
                onClick = onClick,
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacing40)
                .onboardingGlassSurface(
                    shape = CircleShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = backLabel,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconM),
            )
        }
    }
}

/**
 * Skip chip: 32 dp visual glass pill inside 48 dp minimum touch target.
 */
@Composable
fun OnboardingSkipChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) TavroMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else TavroMotionTokens.SpringPress,
        label = "skipPressScale",
    )

    val skipLabel = stringResource(Res.string.onboarding_skip)
    val skipDesc = stringResource(Res.string.onboarding_skip_desc)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = skipDesc,
                onClick = onClick,
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.spacing32)
                .onboardingGlassSurface(
                    shape = CircleShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = skipLabel,
                style = AppTypography.labelMedium.copy(
                    color = Color.White,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
