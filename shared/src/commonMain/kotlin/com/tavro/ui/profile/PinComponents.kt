// Expert V round5 (sascio): PR77 extraction lines 554-847 verbatim (SetupPinStep + PinCreatorDialog).
// HELD: PinDots/PinKeypad/KeypadButton (landed PinComponentsCommon.kt, clash) and PinChallengeDialog
// (283-552, needs AvatarWithThinRing -> ProfileAvatarImage LocalContext/CustomAvatarRepository absent).
// Same-package deps landed: PinDots, PinKeypad, ProfileGlassPill, ProfileGlassTokens. Unwired, compile UNVERIFIED.
package com.tavro.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.ApplyWindowBlurEffect
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeDialog
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.tavroGlassCard
import com.tavro.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Reusable 4-dot PIN indicator with GPU-only `graphicsLayer` horizontal shake (`10.dp`)
 * and per-dot spring pop on digit entry. Honors [LocalReduceMotion].
 */

private enum class SetupPinStep {
    ENTER_NEW,
    CONFIRM_NEW
}

/**
 * 2-Step PIN Creator Dialog: Enter PIN -> Confirm PIN -> Verified.
 * Supports compact landscape 2-column layout, Haze blur fallback, and [LocalReduceMotion].
 */
@Composable
fun PinCreatorDialog(
    onDismissRequest: () -> Unit,
    onPinConfirmed: (String) -> Unit,
    hazeState: HazeState? = null
) {
    var step by remember { mutableStateOf(SetupPinStep.ENTER_NEW) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    val currentEntered = if (step == SetupPinStep.ENTER_NEW) firstPin else confirmPin

    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            dialogAnim.animateTo(
                targetValue = 1f,
                animationSpec = TavroMotionTokens.SpringDialogScale
            )
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(action: () -> Unit) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            action()
        }
    }

    fun onDigitPress(digit: String) {
        if (isError) {
            isError = false
            errorMessage = null
        }
        if (currentEntered.length < 4) {
            val updated = currentEntered + digit
            if (step == SetupPinStep.ENTER_NEW) {
                firstPin = updated
                if (updated.length == 4) {
                    step = SetupPinStep.CONFIRM_NEW
                }
            } else {
                confirmPin = updated
                if (updated.length == 4) {
                    if (updated == firstPin) {
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } catch (_: Exception) {}
                        animateDismiss { onPinConfirmed(updated) }
                    } else {
                        isError = true
                        errorMessage = "PINs do not match. Try again."
                        firstPin = ""
                        confirmPin = ""
                        step = SetupPinStep.ENTER_NEW
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.Reject)
                        } catch (_: Exception) {
                            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                        }
                    }
                }
            }
        }
    }

    fun onBackspacePress() {
        if (isError) {
            isError = false
            errorMessage = null
        }
        if (step == SetupPinStep.ENTER_NEW) {
            if (firstPin.isNotEmpty()) {
                firstPin = firstPin.dropLast(1)
            }
        } else {
            if (confirmPin.isNotEmpty()) {
                confirmPin = confirmPin.dropLast(1)
            } else {
                step = SetupPinStep.ENTER_NEW
            }
        }
    }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) TavroGlassTokens.ScrimAlpha else (TavroGlassTokens.ScrimAlpha * animVal).coerceIn(0f, TavroGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else TavroMotionTokens.DialogInitialScale + (1f - TavroMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    Dialog(
        onDismissRequest = { animateDismiss(onDismissRequest) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyWindowBlurEffect(dismissing = isClosing)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateDismiss(onDismissRequest) }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .widthIn(max = if (windowDims.isCompactHeight) 560.dp else Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        alpha = animVal.coerceIn(0f, 1f)
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                    }
                    .tavroGlassCard(
                        shape = ShapeDialog,
                        hazeState = hazeState
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24)
            ) {
                if (windowDims.isCompactHeight) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing20)
                    ) {
                        Column(
                            modifier = Modifier.weight(0.95f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedContent(
                                targetState = step,
                                transitionSpec = {
                                    if (reduceMotion) EnterTransition.None.togetherWith(ExitTransition.None)
                                    else fadeIn(tween(Motion.DurationEnter)).togetherWith(fadeOut(tween(Motion.DurationExit)))
                                },
                                label = "PinSetupStepAnimCompact"
                            ) { currentStep ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (currentStep == SetupPinStep.ENTER_NEW) "Set 4-Digit PIN" else "Confirm PIN",
                                        style = AppGlassTypography.sheetTitle,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                                    Text(
                                        text = if (currentStep == SetupPinStep.ENTER_NEW) {
                                            "Create a PIN to protect this profile"
                                        } else {
                                            "Re-enter the 4-digit PIN to confirm"
                                        },
                                        style = AppGlassTypography.sheetSubtitle,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                            PinDots(
                                pinLength = currentEntered.length,
                                isError = isError
                            )
                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(Dimens.spacing8))
                                Text(
                                    text = errorMessage ?: "",
                                    style = AppGlassTypography.caption.copy(color = TavroColors.DestructiveText),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                            ProfileGlassPill(
                                text = "Cancel",
                                onClick = { animateDismiss(onDismissRequest) },
                                visualHeight = 36.dp,
                                fontSize = 12
                            )
                        }

                        PinKeypad(
                            onDigitClick = ::onDigitPress,
                            onBackspaceClick = ::onBackspacePress,
                            buttonSize = Dimens.spacing48,
                            modifier = Modifier.weight(1.05f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                if (reduceMotion) EnterTransition.None.togetherWith(ExitTransition.None)
                                else fadeIn(tween(Motion.DurationEnter)).togetherWith(fadeOut(tween(Motion.DurationExit)))
                            },
                            label = "PinSetupStepAnim"
                        ) { currentStep ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (currentStep == SetupPinStep.ENTER_NEW) "Set 4-Digit PIN" else "Confirm PIN",
                                    style = AppGlassTypography.sheetTitle,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(Dimens.spacing4))
                                Text(
                                    text = if (currentStep == SetupPinStep.ENTER_NEW) {
                                        "Create a PIN to protect this profile"
                                    } else {
                                        "Re-enter the 4-digit PIN to confirm"
                                    },
                                    style = AppGlassTypography.sheetSubtitle,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing20))

                        PinDots(
                            pinLength = currentEntered.length,
                            isError = isError
                        )

                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            Text(
                                text = errorMessage ?: "",
                                style = AppGlassTypography.caption.copy(color = TavroColors.DestructiveText),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing24))

                        PinKeypad(
                            onDigitClick = ::onDigitPress,
                            onBackspaceClick = ::onBackspacePress,
                            buttonSize = Dimens.spacing64
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing16))

                        ProfileGlassPill(
                            text = "Cancel",
                            onClick = { animateDismiss(onDismissRequest) },
                            visualHeight = Dimens.spacing40,
                            fontSize = 13
                        )
                    }
                }
            }
        }
    }
}
