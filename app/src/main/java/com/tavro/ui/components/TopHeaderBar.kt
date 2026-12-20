package com.tavro.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tavro.core.registry.PluginRegistry
import com.tavro.data.preferences.GlassStyle
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.splash.AppLaunchCoordinator
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroHeaderHazeTokens
import com.tavro.ui.theme.TavroHeaderTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.LiquidBackdropController
import com.tavro.ui.theme.LiquidGlassBackdropLayer
import com.tavro.ui.theme.LiquidGlassPreset
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.adaptiveGlassSurface
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.animateHeaderVisibilityProgress
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.appleFrostedEdgeIllumination
import com.tavro.ui.theme.glassElevationShadow
import com.tavro.ui.theme.headerBottomEdgeIllumination
import com.tavro.ui.theme.headerMotionGraphics
import com.tavro.ui.theme.headerScrollRevealTransform
import com.tavro.ui.theme.isLowEndHardware
import com.tavro.ui.theme.liquidButtonIconMotion
import com.tavro.ui.theme.liquidGlassPressable
import com.tavro.ui.theme.rememberLiquidPressState
import com.tavro.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Shared Top Header Bar surface implementing Tavro's canonical Home Header design tokens:
 * - Supports both **Frosted Glass** ([TavroHeaderHazeTokens]: 36dp diffusion blur, smoked cool-grey tint, bottom-only edge glow & hairline)
 *   and **Liquid Glass** ([LiquidGlassPreset.HEADER_BAR]: optical AGSL backdrop bending along the bottom meniscus, smoked cool-grey rim).
 * - Drives continuous scroll activation & distinct Frosted vs Liquid appear/disappear transforms.
 */
@Composable
fun BoxScope.TavroHeaderBackdrop(
    glassFraction: () -> Float,
    hazeState: HazeState?,
    liquidBackdropController: LiquidBackdropController? = null,
    showArtworkScrim: Boolean = false,
    pixelBannerKey: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val glassStyle = LocalGlassStyle.current
    val isLiquidGlass = glassStyle == GlassStyle.LIQUID
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val fallbackColor = TavroHeaderHazeTokens.fallbackColor(isAmoled)

    val canUseHeaderLiquidGpu = isLiquidGlass &&
        uiBlurEnabled &&
        !isLowEnd &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        liquidBackdropController != null
    val isUsingHaze = uiBlurEnabled && !isLowEnd && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val isBarGlassActive by remember(glassFraction) {
        derivedStateOf { glassFraction().coerceIn(0f, 1f) > TavroHeaderTokens.GlassActivationThreshold }
    }

    if (showArtworkScrim) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val currentFraction = glassFraction().coerceIn(0f, 1f)
                    val topScrimAlpha = (1f - currentFraction).coerceIn(0f, 1f) * TavroHeaderTokens.ArtworkScrimMaxAlpha
                    if (topScrimAlpha > 0.002f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = topScrimAlpha),
                                TavroHeaderTokens.ArtworkScrimMidStop to Color.Black.copy(
                                    alpha = topScrimAlpha * TavroHeaderTokens.ArtworkScrimMidAlphaFactor
                                ),
                                1.0f to Color.Transparent
                            )
                        )
                    }
                }
        )
    }

    if (isBarGlassActive) {
        Box(
            modifier = modifier
                .matchParentSize()
                .clipToBounds()
                .headerScrollRevealTransform(
                    fractionProvider = glassFraction,
                    glassStyle = glassStyle,
                    reduceMotion = reduceMotion
                )
        ) {
            if (canUseHeaderLiquidGpu) {
                LiquidGlassBackdropLayer(
                    shape = RectangleShape,
                    cornerRadius = 1.dp,
                    hazeState = hazeState,
                    preset = LiquidGlassPreset.HEADER_BAR,
                    backdropControllerOverride = liquidBackdropController,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                // Extend 1px past top/left (clipped cleanly by outer clipToBounds) so Haze 1.7.2 never sees
                // effect.positionOnScreen == Offset.Zero and skips the area draw loop.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .layout { measurable, constraints ->
                            val w = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 else constraints.minWidth + 2
                            val h = if (constraints.hasBoundedHeight) constraints.maxHeight + 2 else constraints.minHeight + 2
                            val placeable = measurable.measure(
                                androidx.compose.ui.unit.Constraints.fixed(w.coerceAtLeast(2), h.coerceAtLeast(2))
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(-1, -1)
                            }
                        }
                        .clip(RectangleShape)
                        .then(
                            if (isUsingHaze) {
                                Modifier.hazeEffect(state = hazeState!!) {
                                    backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                                    blurRadius = TavroHeaderHazeTokens.BlurRadius
                                    tints = TavroHeaderHazeTokens.tints(isAmoled)
                                    noiseFactor = TavroHeaderHazeTokens.NoiseFactor
                                    fallbackTint = HazeTint(fallbackColor)
                                }
                            } else {
                                Modifier.background(fallbackColor)
                            }
                        )
                )
            }
            if (!pixelBannerKey.isNullOrBlank()) {
                com.tavro.ui.gifts.PixelArtBannerBackdrop(
                    bannerKey = pixelBannerKey,
                    topScrimAlpha = 0.56f,
                    bottomScrimAlpha = 0.36f,
                    horizontalLeftScrimAlpha = 0.78f,
                    showBottomAccentHairline = true,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = 0.46f }
                )
            }
            if (!canUseHeaderLiquidGpu) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .headerBottomEdgeIllumination(
                            glowColor = TavroHeaderHazeTokens.BottomGlowColor,
                            glowAlpha = TavroHeaderHazeTokens.BottomGlowAlpha,
                            glowHeight = TavroHeaderHazeTokens.BottomGlowHeight,
                            rimBrush = TavroHeaderHazeTokens.bottomRimBrush(isAmoled),
                            rimWidth = TavroHeaderHazeTokens.BottomRimWidth
                        )
                )
            }
        }
    }
}

/**
 * Canonical Sticky Screen Header Container matching Home Header geometry, status bar inset,
 * optional toggle appear/disappear physics (Frosted matte vs Liquid meniscus), and adaptive bottom-edge lighting.
 */
@Composable
fun TavroStickyHeaderBar(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    glassFraction: () -> Float = { 1f },
    hazeState: HazeState? = null,
    liquidBackdropController: LiquidBackdropController? = null,
    showArtworkScrim: Boolean = false,
    pixelBannerKey: String? = null,
    horizontalBasePadding: Dp? = null,
    includeRailClearance: Boolean = true,
    maxContentWidth: Dp = Dp.Unspecified,
    extraBottomContent: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.(isFloatingOverArtwork: Boolean) -> Unit
) {
    val windowDimensions = rememberWindowDimensions()
    val reduceMotion = LocalReduceMotion.current
    val glassStyle = LocalGlassStyle.current

    val visibilityProgress = animateHeaderVisibilityProgress(
        visible = visible,
        glassStyle = glassStyle,
        reduceMotion = reduceMotion
    )

    if (!visible && visibilityProgress <= TavroHeaderTokens.GlassActivationThreshold) return

    val resolvedHorizontalMargin = horizontalBasePadding ?: windowDimensions.horizontalMargin
    val isFloatingOverArtwork by remember(glassFraction) {
        derivedStateOf { glassFraction().coerceIn(0f, 1f) < TavroHeaderTokens.FloatingButtonsThreshold }
    }
    val resolvedBarHeight = TavroHeaderTokens.barHeight(windowDimensions.isCompactHeight)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .headerMotionGraphics(
                progress = visibilityProgress,
                isAppearing = visible,
                glassStyle = glassStyle,
                reduceMotion = reduceMotion
            )
    ) {
        TavroHeaderBackdrop(
            glassFraction = glassFraction,
            hazeState = hazeState,
            liquidBackdropController = liquidBackdropController,
            showArtworkScrim = showArtworkScrim,
            pixelBannerKey = pixelBannerKey
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars.union(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Top)
                    )
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(resolvedBarHeight)
                    .adaptiveHorizontalSafePadding(
                        baseStart = resolvedHorizontalMargin,
                        baseEnd = resolvedHorizontalMargin,
                        includeRailClearance = includeRailClearance
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = if (maxContentWidth != Dp.Unspecified) {
                        Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    contentAlignment = Alignment.Center
                ) {
                    content(isFloatingOverArtwork)
                }
            }

            if (extraBottomContent != null) {
                extraBottomContent()
            }
        }
    }
}

/**
 * Top Header Bar over the Home feed.
 */
@Composable
fun TopHeaderBar(
    registry: PluginRegistry = PluginRegistry.Default,
    modifier: Modifier = Modifier,
    isScrolled: Boolean = false,
    scrollFraction: () -> Float = { if (isScrolled) 1f else 0f },
    hazeState: HazeState? = null,
    hasUpdateAvailable: Boolean = false,
    onUpdateBadgeClick: (() -> Unit)? = null,
    liquidBackdropController: LiquidBackdropController? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val profileManager = remember { com.tavro.data.profile.ProfileManager.getInstance(context) }
    val activeProfile by profileManager.activeProfile.collectAsState()
    var showProfileSheet by remember { mutableStateOf(false) }
    val isIgnitionActive by AppLaunchCoordinator.isIgnitionActive.collectAsState()
    val isHeaderRevealReady by AppLaunchCoordinator.isHeaderRevealReady.collectAsState()

    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val headerRevealTarget = !isIgnitionActive || isHeaderRevealReady || reduceMotion
    val headerRevealAnim = remember { Animatable(if (headerRevealTarget) 1f else 0f) }

    LaunchedEffect(headerRevealTarget, reduceMotion) {
        if (!headerRevealTarget) {
            headerRevealAnim.snapTo(0f)
        } else if (reduceMotion || !isIgnitionActive) {
            headerRevealAnim.snapTo(1f)
        } else {
            headerRevealAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
            )
        }
    }

    TavroStickyHeaderBar(
        modifier = modifier,
        visible = true,
        glassFraction = scrollFraction,
        hazeState = hazeState,
        liquidBackdropController = liquidBackdropController,
        showArtworkScrim = true,
        pixelBannerKey = activeProfile.equippedPixelBannerKey()
    ) { isButtonsFloatingOverArtwork ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "TAVRO",
                style = AppTypography.titleMedium.copy(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    letterSpacing = 0.2.em
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInRoot()
                        AppLaunchCoordinator.reportWordmarkTarget(pos)
                    }
                    .graphicsLayer {
                        val hp = headerRevealAnim.value
                        alpha = hp
                        translationY = if (!reduceMotion && hp < 0.999f) {
                            (1f - hp) * with(density) { -3.dp.toPx() }
                        } else {
                            0f
                        }
                    }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                modifier = if (isIgnitionActive && !reduceMotion) {
                    Modifier.graphicsLayer {
                        val hp = headerRevealAnim.value
                        alpha = hp
                        translationY = if (hp < 0.999f) {
                            (1f - hp) * with(density) { -3.dp.toPx() }
                        } else {
                            0f
                        }
                    }
                } else {
                    Modifier
                }
            ) {
                if (hasUpdateAvailable && onUpdateBadgeClick != null) {
                    HeaderGlassActionButton(
                        onClickLabel = "Update available",
                        onClick = onUpdateBadgeClick,
                        floatingOverArtwork = isButtonsFloatingOverArtwork,
                        hazeState = hazeState,
                        isAmoled = isAmoled,
                        reduceMotion = reduceMotion
                    ) { pressProgress ->
                        Icon(
                            imageVector = LucideIcons.Download,
                            contentDescription = "Update available",
                            tint = Color.White,
                            modifier = Modifier
                                .size(Dimens.iconS)
                                .liquidButtonIconMotion(
                                    pressProgress = pressProgress,
                                    nudgeY = 2.dp,
                                    scaleBoost = 0.16f,
                                    reduceMotion = reduceMotion
                                )
                        )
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

                val headerEntitlements = com.tavro.data.gifts.LocalEntitlements.current
                val hasCollectorLook = (activeProfile.avatarId.startsWith("gift:") &&
                    headerEntitlements.hasCosmetic(com.tavro.core.gifts.CosmeticSlot.AVATAR_PRESET, activeProfile.avatarId)) ||
                    (activeProfile.equippedPixelBannerKey()?.let { key ->
                        headerEntitlements.hasCosmetic(com.tavro.core.gifts.CosmeticSlot.PIXEL_BANNER, key)
                    } == true)

                HeaderGlassActionButton(
                    onClickLabel = "Profile: ${activeProfile.name}",
                    onClick = { showProfileSheet = true },
                    floatingOverArtwork = isButtonsFloatingOverArtwork,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                    reduceMotion = reduceMotion,
                    innerPadding = Dimens.spacing2
                ) { pressProgress ->
                    val innerAvatarSize = TavroHeaderTokens.ActionButtonSize - Dimens.spacing4
                    com.tavro.ui.profile.ProfileAvatarImage(
                        avatarId = activeProfile.avatarId,
                        size = innerAvatarSize,
                        modifier = Modifier
                            .size(innerAvatarSize)
                            .aspectRatio(1f)
                            .liquidButtonIconMotion(
                                pressProgress = pressProgress,
                                scaleBoost = 0.05f,
                                reduceMotion = reduceMotion
                            ),
                        borderColor = if (hasCollectorLook) GoldAccent.copy(alpha = 0.72f) else Color.Transparent,
                        borderWidth = if (hasCollectorLook) 1.25.dp else 0.dp,
                        contentDescription = "Profile: ${activeProfile.name}"
                    )
                }
            }
        }
    }

    var showProfileManagement by remember { mutableStateOf(false) }

    if (showProfileSheet) {
        com.tavro.ui.profile.QuickProfileSwitcherDialog(
            onDismissRequest = { showProfileSheet = false },
            onManageProfilesClick = {
                showProfileSheet = false
                showProfileManagement = true
            }
        )
    }

    if (showProfileManagement) {
        com.tavro.ui.profile.ProfileManagementSheet(
            onDismiss = { showProfileManagement = false }
        )
    }
}

/**
 * Canonical header action button extracted from the Home Header.
 * Renders a 48dp accessible hit target housing an adaptive 40dp glass circle (or custom shape)
 * with crisp hold-only pure-white fill and dark icon contrast inversion.
 */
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
    content: @Composable BoxScope.(Float) -> Unit
) {
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = enabled
    )

    val buttonSurface = Modifier
        .glassElevationShadow(
            cornerRadius = cornerRadius,
            elevationAlpha = if (floatingOverArtwork) TavroHeaderTokens.ActionButtonElevationAlpha else 0.05f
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
            pressState = pressState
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
