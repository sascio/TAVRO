package com.tavro.ui.components

import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.*
import com.tavro.ui.util.ConnectivityObserver
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay

/**
 * Calm, consumer-grade Offline Awareness banner.
 * Shows an obsidian glass warning pill when offline, and a brief "Back online" confirmation when reconnected.
 */
@Composable
fun OfflineBanner(
    modifier: Modifier = Modifier,
    isNetworkConnected: Boolean? = null,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    val observedConnected by remember(context) {
        ConnectivityObserver.getInstance(context).isConnected
    }.collectAsState(initial = true)

    val isConnected = isNetworkConnected ?: observedConnected
    var wasOffline by remember { mutableStateOf(false) }
    var showBackOnline by remember { mutableStateOf(false) }

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null
    val bannerFill = TavroGlassTokens.chromeFill(isAmoled)
    val fallbackFill = TavroGlassTokens.fallbackFill(isAmoled)

    LaunchedEffect(isConnected) {
        if (!isConnected) {
            wasOffline = true
            showBackOnline = false
        } else if (wasOffline) {
            showBackOnline = true
            delay(3000L)
            showBackOnline = false
            wasOffline = false
        }
    }

    AnimatedVisibility(
        visible = !isConnected || showBackOnline,
        enter = if (reduceMotion) fadeIn(snap()) else {
            expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
        },
        exit = if (reduceMotion) fadeOut(snap()) else {
            shrinkVertically(tween(Motion.DurationExit, easing = HudExitEasing)) +
                fadeOut(tween(Motion.DurationExit, easing = HudExitEasing))
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            val isLiquidGlass = LocalGlassStyle.current == com.tavro.data.preferences.GlassStyle.LIQUID
            val glassPerfMode = com.tavro.ui.theme.LocalGlassPerformanceMode.current
            val pillSurfaceModifier = Modifier
                .clip(ShapeFull)
                .then(
                    if (canBlur) {
                        Modifier.hazeEffect(state = hazeState!!) {
                            backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                            blurRadius = if (isLiquidGlass) {
                                TavroLiquidGlassTokens.CrystalBlurRadius
                            } else {
                                TavroGlassTokens.BlurRadiusCompact
                            }
                            tints = if (isLiquidGlass) {
                                TavroLiquidGlassTokens.crystalHazeTints(
                                    isAmoled = isAmoled,
                                    variant = LiquidGlassVariant.DARK_CRYSTAL
                                )
                            } else {
                                listOf(HazeTint(bannerFill))
                            }
                            noiseFactor = if (isLiquidGlass) 0f else TavroGlassTokens.NoiseFactor
                            inputScale = dev.chrisbanes.haze.HazeInputScale.Fixed(
                                TavroGlassTokens.effectiveHazeInputScale(glassPerfMode)
                            )
                            fallbackTint = HazeTint(fallbackFill)
                        }
                    } else {
                        Modifier.background(fallbackFill)
                    }
                )

            if (!isConnected) {
                Row(
                    modifier = pillSurfaceModifier
                        .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeFull)
                        .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = LucideIcons.WifiOff,
                        contentDescription = "Offline",
                        tint = TavroColors.TextWhite72,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                    Text(
                        text = "Offline — showing cached & downloaded titles",
                        style = AppTypography.labelMedium,
                        color = TavroColors.TextWhite88,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            } else if (showBackOnline) {
                Row(
                    modifier = pillSurfaceModifier
                        .border(Dimens.HairlineWidth, TavroColors.HairlineBorderActive, ShapeFull)
                        .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = LucideIcons.Wifi,
                        contentDescription = "Online",
                        tint = TavroColors.TextWhite96,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                    Text(
                        text = "Back online",
                        style = AppTypography.labelMedium,
                        color = TavroColors.TextWhite96,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}


/**
 * Slim, tappable "cached results" notice shown when a fetch failed and stale
 * disk data was served instead (P3 offline UX). The ViewModels clear the
 * flag as soon as a fresh fetch succeeds; tapping retries immediately.
 * Visual language mirrors [OfflineBanner] for cohesion.
 */
@Composable
fun StaleResultsNotice(
    stale: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null
    val bannerFill = TavroGlassTokens.chromeFill(isAmoled)
    val fallbackFill = TavroGlassTokens.fallbackFill(isAmoled)

    AnimatedVisibility(
        visible = stale,
        enter = if (reduceMotion) fadeIn(snap()) else {
            expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
        },
        exit = if (reduceMotion) fadeOut(snap()) else {
            shrinkVertically(tween(Motion.DurationExit, easing = HudExitEasing)) +
                fadeOut(tween(Motion.DurationExit, easing = HudExitEasing))
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            val isLiquidGlass = LocalGlassStyle.current == com.tavro.data.preferences.GlassStyle.LIQUID
            Row(
                modifier = Modifier
                    .clip(ShapeFull)
                    .then(
                        if (canBlur) {
                            Modifier.hazeEffect(state = hazeState!!) {
                                backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                                blurRadius = if (isLiquidGlass) {
                                    TavroLiquidGlassTokens.CrystalBlurRadius
                                } else {
                                    TavroGlassTokens.BlurRadiusCompact
                                }
                                tints = if (isLiquidGlass) {
                                    TavroLiquidGlassTokens.crystalHazeTints(
                                        isAmoled = isAmoled,
                                        variant = LiquidGlassVariant.DARK_CRYSTAL
                                    )
                                } else {
                                    listOf(HazeTint(bannerFill))
                                }
                                noiseFactor = if (isLiquidGlass) 0f else TavroGlassTokens.NoiseFactor
                                fallbackTint = HazeTint(fallbackFill)
                            }
                        } else {
                            Modifier.background(fallbackFill)
                        }
                    )
                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeFull)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Icon(
                    imageVector = LucideIcons.Clock,
                    contentDescription = "Cached data",
                    tint = TavroColors.TextWhite72,
                    modifier = Modifier.size(Dimens.iconS)
                )
                Text(
                    text = "Showing cached results — may be outdated. Tap to retry",
                    style = AppTypography.labelMedium,
                    color = TavroColors.TextWhite88,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}
