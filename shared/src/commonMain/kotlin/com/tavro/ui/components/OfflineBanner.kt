// TAVRO expert GA banners slice (sascio, 2026-12-31): shipped
// app OfflineBanner.kt (255L, incl. StaleResultsNotice) -> commonMain.
// Visual bodies verbatim; seam swaps ONLY:
//  - LocalContext + ConnectivityObserver.getInstance -> caller-resolved
//    `isConnected: Boolean` (caller collects the platform flow; shipped
//    initial=true, so caller should seed true to avoid a false pill).
//  - Context.isLowEndHardware -> platformIsLowEndDevice() (landed expect),
//    Build.VERSION >= S -> platformSupportsWindowBlur() (landed expect);
//    TavroGlassCardCommon precedent.
//  - GlassStyle -> com.tavro.core.GlassStyle (landed; LocalGlassStyle landed).
//  - Visibility derivation -> offlineBannerKind/canBlurBanner (BannersLogic).
// Strings: shipped hardcoded English kept verbatim — shared strings.xml
// (1039 keys, checked 2026-12-31) has NO matching banner keys, and adding
// Res keys + 7 locales is a separate slice, not invented here.
// Destination absent in commonMain + all expert-*/staging lanes (checked).
// Compile UNVERIFIED; CI at exact head is the gate.
package com.tavro.ui.components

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
import androidx.compose.ui.text.style.TextOverflow
import com.tavro.core.GlassStyle
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay

/**
 * Calm, consumer-grade Offline Awareness banner.
 * Shows an obsidian glass warning pill when offline, and a brief "Back online" confirmation when reconnected.
 *
 * [isConnected] is caller-resolved (platform connectivity flow); seed it
 * `true` before the first emission, matching shipped behaviour.
 */
@Composable
fun OfflineBanner(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    var wasOffline by remember { mutableStateOf(false) }
    var showBackOnline by remember { mutableStateOf(false) }

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val canBlur = canBlurBanner(
        uiBlurEnabled = uiBlurEnabled,
        isLowEnd = isLowEnd,
        supportsWindowBlur = platformSupportsWindowBlur(),
        hasHazeState = hazeState != null,
    )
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

    val kind = offlineBannerKind(isConnected, showBackOnline)
    AnimatedVisibility(
        visible = kind != OfflineBannerKind.HIDDEN,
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
            val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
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
                            fallbackTint = HazeTint(fallbackFill)
                        }
                    } else {
                        Modifier.background(fallbackFill)
                    }
                )

            if (kind == OfflineBannerKind.OFFLINE) {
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
            } else if (kind == OfflineBannerKind.BACK_ONLINE) {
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
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val canBlur = canBlurBanner(
        uiBlurEnabled = uiBlurEnabled,
        isLowEnd = isLowEnd,
        supportsWindowBlur = platformSupportsWindowBlur(),
        hasHazeState = hazeState != null,
    )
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
            val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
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
