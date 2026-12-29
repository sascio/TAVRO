package com.tavro.ui.library.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.R
import com.tavro.data.preferences.GlassStyle
import com.tavro.data.repository.Playlist
import com.tavro.ui.components.TavroDialogSpotlightScrim
import com.tavro.ui.components.IsolateSeparateWindowOverlayLocals
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.navigation.LocalNavbarVisible
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.ApplyWindowBlurEffect
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroDialogTokens
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalLiquidLightState
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.dialogContentMorph
import com.tavro.ui.theme.tavroGlassCard
import com.tavro.ui.theme.glassElevationShadow
import com.tavro.ui.theme.isLowEndHardware
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.liquidGlassPressable
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberLiquidPressState
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_PLAYLIST_TITLE_LENGTH = 40

/**
 * Centered optical glass modal for creating a new playlist:
 * - Unified with TavroGlassDialog & Wave 1-3 spotlight backdrop (76px OS blur)
 * - Live hairline-bounded preview row echoing the typed title
 * - Focus-aware glass input, inline duplicate validation, tabular counter, error shake
 * - Honors [LocalUiBlurEnabled], [LocalAmoledMode], low-end RAM fallback, and [LocalReduceMotion]
 */
@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    existingPlaylists: List<Playlist> = emptyList(),
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val glassStyle = LocalGlassStyle.current
    val motionSpec = TavroDialogTokens.motionFor(glassStyle)
    val isLiquidGlass = glassStyle == GlassStyle.LIQUID
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val navbarVisible = LocalNavbarVisible.current

    var title by remember { mutableStateOf("") }
    var isInputFocused by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isDismissing by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val dialogProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val shakeOffset = remember { Animatable(0f) }

    DisposableEffect(Unit) {
        navbarVisible.value = false
        onDispose {
            navbarVisible.value = true
        }
    }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            dialogProgress.snapTo(1f)
        } else {
            dialogProgress.animateTo(
                targetValue = 1f,
                animationSpec = motionSpec.enterSpring
            )
        }
    }

    LaunchedEffect(Unit) {
        delay(120)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    val trimmed = title.trim()
    val isDuplicate = remember(trimmed, existingPlaylists) {
        trimmed.isNotEmpty() && existingPlaylists.any { it.title.equals(trimmed, ignoreCase = true) }
    }
    val isValid = trimmed.isNotEmpty() && !isDuplicate
    val shakeAmplitudePx = with(density) { TavroDialogTokens.ErrorShakeAmplitudeDp.toPx() }
    val enterLiftPx = with(density) { motionSpec.enterLiftDp.toPx() }

    val dismissWithAnim: (() -> Unit) -> Unit = { action ->
        if (!isDismissing) {
            isDismissing = true
            if (reduceMotion) {
                action()
            } else {
                coroutineScope.launch {
                    dialogProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = motionSpec.exitDurationMs,
                            easing = TavroDialogTokens.ExitEasing
                        )
                    )
                    action()
                }
            }
        }
    }

    fun triggerShake() {
        if (!reduceMotion) {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.Reject)
            } catch (_: Exception) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            coroutineScope.launch {
                shakeOffset.snapTo(0f)
                shakeOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = TavroDialogTokens.errorShakeSpec(shakeAmplitudePx, reduceMotion = false)
                )
            }
        }
    }

    fun submit() {
        when {
            isDismissing -> Unit
            trimmed.isEmpty() -> {
                errorMessage = "Enter a name"
                triggerShake()
            }
            isDuplicate -> {
                errorMessage = "Name already used"
                triggerShake()
            }
            else -> {
                dismissWithAnim {
                    onConfirm(trimmed)
                    onDismiss()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { dismissWithAnim(onDismiss) },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        IsolateSeparateWindowOverlayLocals {
            ApplyWindowBlurEffect(
                enabled = uiBlurEnabled && !isLowEnd,
                blurRadiusPx = TavroDialogTokens.DefaultWindowBlurPx,
                dismissing = isDismissing
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                contentAlignment = Alignment.Center
            ) {
                TavroDialogSpotlightScrim(
                    alpha = if (reduceMotion) 1f else dialogProgress.value.coerceIn(0f, 1f),
                    overlayDepth = 0,
                    onClick = { dismissWithAnim(onDismiss) }
                )

                val imeVisible = WindowInsets.ime.getBottom(density) > 0
                val resolvedMaxHeight = TavroDialogTokens.maxDialogHeight(
                    availableHeight = maxHeight,
                    isCuratedHero = false,
                    imeVisible = imeVisible
                )

                Box(
                    modifier = modifier
                        .adaptiveHorizontalSafePadding(
                            baseStart = Dimens.spacing16,
                            baseEnd = Dimens.spacing16,
                            includeRailClearance = false
                        )
                        .widthIn(max = Dimens.maxDialogWidth)
                        .fillMaxWidth()
                        .heightIn(max = resolvedMaxHeight)
                        .graphicsLayer {
                            val animValue = dialogProgress.value.coerceIn(0f, 1.05f)
                            val scale = if (reduceMotion) 1f else {
                                motionSpec.initialScale + (1f - motionSpec.initialScale) * animValue
                            }
                            scaleX = scale
                            scaleY = scale
                            translationY = if (reduceMotion) 0f else (1f - animValue).coerceIn(0f, 1f) * enterLiftPx
                            alpha = if (reduceMotion) 1f else animValue.coerceIn(0f, 1f)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .glassElevationShadow(
                            cornerRadius = TavroDialogTokens.RadiusModal,
                            elevationAlpha = if (isLiquidGlass) 0.36f else 0.24f,
                            ambientBlur = 20.dp,
                            ambientDrop = 10.dp
                        )
                        .tavroGlassCard(
                            shape = TavroDialogTokens.ShapeModal,
                            hazeState = hazeState,
                            isAmoled = isAmoled,
                            blurRadius = TavroGlassTokens.AppleFrostBlurRadius,
                            useSpecularBrush = true,
                            scrimBacked = true
                        )
                        .dialogContentMorph(reduceMotion = reduceMotion)
                        .padding(TavroDialogTokens.PaddingStandard)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Icon tile matching TavroGlassDialog
                        val iconBorderModifier = if (isLiquidGlass) {
                            Modifier
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(
                                    0.75.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.08f)
                                        )
                                    ),
                                    ShapeM
                                )
                        } else {
                            Modifier
                                .background(TavroColors.SurfaceSubtle)
                                .border(
                                    Dimens.HairlineWidth,
                                    TavroColors.HairlineBorder,
                                    ShapeM
                                )
                        }
                        Box(
                            modifier = Modifier
                                .size(TavroDialogTokens.IconTileSize)
                                .clip(ShapeM)
                                .then(iconBorderModifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VideoLibrary,
                                contentDescription = null,
                                tint = TavroColors.TextWhite96,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing16))

                        Text(
                            text = stringResource(R.string.library_new_playlist),
                            style = AppGlassTypography.sheetTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing16))

                        // Live hairline-bounded preview mirroring typed title
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.HairlineWidth)
                                    .background(TavroColors.HairlineDivider)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(ShapeS)
                                        .background(TavroColors.SurfaceSubtle)
                                        .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeS),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.VideoLibrary,
                                        contentDescription = null,
                                        tint = if (trimmed.isNotEmpty()) TavroColors.TextWhite72 else TavroColors.TextWhite42,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                }
                                Spacer(modifier = Modifier.width(Dimens.spacing12))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (trimmed.isNotEmpty()) trimmed else "Untitled playlist",
                                        style = AppGlassTypography.body.copy(
                                            fontWeight = FontWeight.Medium,
                                            color = if (trimmed.isNotEmpty()) TavroColors.TextWhite96 else TavroColors.TextWhite42
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.library_titles_many, 0),
                                        style = AppGlassTypography.caption.tabularNumbers(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.HairlineWidth)
                                    .background(TavroColors.HairlineDivider)
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing16))

                        // Glass Input Field
                        val inputBorderColor = when {
                            errorMessage != null -> TavroColors.DestructiveText
                            isInputFocused -> Color.White.copy(alpha = 0.34f)
                            else -> TavroGlassTokens.HairlineBorder
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { translationX = shakeOffset.value }
                                .height(TavroDialogTokens.ButtonHeight)
                                .clip(ShapeM)
                                .background(TavroColors.SurfaceSubtle)
                                .border(
                                    width = if (isInputFocused || errorMessage != null) 0.75.dp else TavroGlassTokens.HairlineWidth,
                                    color = inputBorderColor,
                                    shape = ShapeM
                                )
                                .padding(horizontal = Dimens.spacing16),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (title.isEmpty()) {
                                Text(
                                    text = "Playlist name",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 14.5.sp,
                                        color = TavroColors.TextWhite42
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            BasicTextField(
                                value = title,
                                onValueChange = {
                                    if (it.length <= MAX_PLAYLIST_TITLE_LENGTH) {
                                        title = it
                                        errorMessage = null
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submit() }
                                ),
                                textStyle = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 14.5.sp,
                                    color = TavroColors.TextWhite96
                                ),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { isInputFocused = it.isFocused }
                            )
                        }

                        // Inline error + tabular character counter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Dimens.spacing8, start = Dimens.spacing4, end = Dimens.spacing4),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val helperText = errorMessage ?: if (isDuplicate) "Name already used" else null
                            if (helperText != null) {
                                Text(
                                    text = helperText,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 12.sp,
                                        color = TavroColors.DestructiveText
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Spacer(modifier = Modifier.width(Dimens.spacing8))

                            Text(
                                text = "${title.length}/$MAX_PLAYLIST_TITLE_LENGTH",
                                style = AppGlassTypography.caption.copy(
                                    fontSize = 11.sp,
                                    color = TavroColors.TextWhite45
                                ).tabularNumbers()
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing20))

                        // Action pills: Cancel left, Create right (high-contrast disabled state)
                        val lightState = LocalLiquidLightState.current
                        val cancelPressState = rememberLiquidPressState()
                        val createPressState = rememberLiquidPressState()
                        val cancelPressProgress = animateLiquidPressProgress(
                            cancelPressState.isPressed,
                            enabled = isLiquidGlass
                        )
                        val cancelText = stringResource(R.string.action_cancel)
                        val createText = "Create"

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(TavroDialogTokens.ButtonGap)
                        ) {
                            val cancelSurface = if (isLiquidGlass) {
                                Modifier
                                    .background(TavroDialogTokens.secondaryButtonBg(glassStyle))
                                    .liquidGlassButtonEdgeOverlay(
                                        shape = ShapeFull,
                                        isAmoled = isAmoled,
                                        pressProgress = cancelPressProgress,
                                        touchNormalized = cancelPressState.touchNormalized,
                                        lightState = lightState
                                    )
                            } else {
                                Modifier
                                    .background(TavroDialogTokens.secondaryButtonBg(glassStyle))
                                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeFull)
                            }

                            val cancelPressModifier = if (isLiquidGlass) {
                                Modifier.liquidGlassPressable(
                                    pressState = cancelPressState,
                                    swellScale = motionSpec.modalButtonSwellScale,
                                    onClickLabel = cancelText,
                                    onClick = { dismissWithAnim(onDismiss) }
                                )
                            } else {
                                Modifier.pressable(
                                    scaleDown = 0.98f,
                                    onClickLabel = cancelText,
                                    onClick = { dismissWithAnim(onDismiss) }
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(TavroDialogTokens.ButtonHeight)
                                    .clip(ShapeFull)
                                    .then(cancelSurface)
                                    .then(cancelPressModifier)
                                    .tvFocusable(shape = ShapeFull, focusedScale = 1.02f)
                                    .padding(horizontal = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cancelText,
                                    style = AppGlassTypography.secondaryButton,
                                    color = TavroDialogTokens.SecondaryButtonFg,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val createSurface = when {
                                isValid && isLiquidGlass -> Modifier
                                    .background(TavroDialogTokens.primaryButtonBg(glassStyle))
                                    .border(
                                        0.5.dp,
                                        Brush.verticalGradient(
                                            listOf(Color.White, Color.White.copy(alpha = 0.72f))
                                        ),
                                        ShapeFull
                                    )
                                isValid -> Modifier.background(TavroDialogTokens.primaryButtonBg(glassStyle))
                                else -> Modifier
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeFull)
                            }

                            val createPressModifier = if (isLiquidGlass) {
                                Modifier.liquidGlassPressable(
                                    pressState = createPressState,
                                    swellScale = if (isValid) motionSpec.modalButtonSwellScale else 1.0f,
                                    onClickLabel = createText,
                                    onClick = { submit() }
                                )
                            } else {
                                Modifier.pressable(
                                    scaleDown = 0.98f,
                                    role = Role.Button,
                                    onClickLabel = createText,
                                    onClick = { submit() }
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(TavroDialogTokens.ButtonHeight)
                                    .clip(ShapeFull)
                                    .then(createSurface)
                                    .then(createPressModifier)
                                    .tvFocusable(shape = ShapeFull, focusedScale = 1.02f)
                                    .padding(horizontal = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = createText,
                                    style = AppGlassTypography.primaryButton,
                                    color = if (isValid) TavroDialogTokens.PrimaryButtonFg else TavroColors.TextWhite42,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
