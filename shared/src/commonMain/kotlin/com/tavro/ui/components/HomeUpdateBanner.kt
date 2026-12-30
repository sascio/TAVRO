package com.tavro.ui.components

import com.tavro.ui.theme.platformSupportsLiquidGlass

import com.tavro.ui.theme.platformIsLowEndDevice

import androidx.compose.animation.*
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavro.data.preferences.GlassStyle
import com.tavro.data.preferences.PreferencesRepository
import com.tavro.data.update.ApkDownloadState
import com.tavro.data.update.AppUpdateManager
import com.tavro.data.update.ReleaseInfo
import com.tavro.data.update.UpdateCheckState
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Obsidian frosted glass banner notifying the user that a new version of Tavro is available.
 * Designed identically to [OfflineBanner] to preserve visual cohesion.
 */
@Composable
fun HomeUpdateBanner(
    onOpenUpdatePopup: (ReleaseInfo, String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    val updateManager = remember(context) { AppUpdateManager.getInstance(context) }
    val updateState by updateManager.updateState.collectAsState()
    val bannerDismissed by updateManager.bannerDismissedForSession.collectAsState()
    val downloadState by updateManager.downloadState.collectAsState()
    val preferencesRepository = remember(context) { PreferencesRepository.getInstance(context) }
    val skippedVersion by preferencesRepository.skippedUpdateVersion.collectAsState(initial = "")
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val canBlur = uiBlurEnabled && !isLowEnd && platformSupportsLiquidGlass() && hazeState != null
    val bannerFill = TavroGlassTokens.chromeFill(isAmoled)
    val fallbackFill = TavroGlassTokens.fallbackFill(isAmoled)

    val availableRelease = (updateState as? UpdateCheckState.UpdateAvailable)?.release
    val currentVersion = (updateState as? UpdateCheckState.UpdateAvailable)?.currentVersion.orEmpty()
    val isDownloading = downloadState is ApkDownloadState.Downloading
    val isReadyToInstall = downloadState is ApkDownloadState.ReadyToInstall
    val isVisible = availableRelease != null && availableRelease.versionName != skippedVersion &&
        (!bannerDismissed || isDownloading || isReadyToInstall)

    // StreamBridge-style banner state: download progress fills the banner,
    // subtitle carries status, action button downloads/installs directly.
    val downloadError = (downloadState as? ApkDownloadState.Error)?.message
    val targetProgress = when (val state = downloadState) {
        is ApkDownloadState.Downloading -> state.progressFraction
        is ApkDownloadState.ReadyToInstall -> 1f
        else -> 0f
    }.coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 180),
        label = "updateBannerProgress"
    )
    val bannerSubtitle = when (val state = downloadState) {
        is ApkDownloadState.Downloading ->
            "Downloading update: ${(state.progressFraction * 100).toInt().coerceIn(0, 100)}%"
        is ApkDownloadState.ReadyToInstall -> "Update ready to install"
        is ApkDownloadState.Error -> state.message
        ApkDownloadState.Idle -> "Update available"
    }

    AnimatedVisibility(
        visible = isVisible,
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
        if (availableRelease != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .clip(ShapeFull)
                        .then(
                            if (canBlur) {
                                Modifier.hazeEffect(state = hazeState!!) {
                                    backgroundColor = TavroGlassTokens.backdropBaseColor(isAmoled)
                                    blurRadius = if (isLiquidGlass) {
                                        TavroLiquidGlassTokens.CrystalBlurRadius
                                    } else {
                                        TavroGlassTokens.AppleFrostBlurRadius
                                    }
                                    tints = if (isLiquidGlass) {
                                        TavroLiquidGlassTokens.crystalHazeTints(
                                            isAmoled = isAmoled,
                                            variant = LiquidGlassVariant.DARK_CRYSTAL
                                        )
                                    } else {
                                        TavroGlassTokens.appleDarkTints(
                                            material = TavroGlassTokens.AppleHazeMaterial.THIN,
                                            isAmoled = isAmoled
                                        )
                                    }
                                    noiseFactor = if (isLiquidGlass) 0f else TavroGlassTokens.NoiseFactor
                                    fallbackTint = HazeTint(fallbackFill)
                                }
                            } else {
                                Modifier.background(fallbackFill)
                            }
                        )
                        .then(
                            if (isLiquidGlass) {
                                Modifier.liquidGlassButtonEdgeOverlay(shape = ShapeFull, isAmoled = isAmoled)
                            } else {
                                Modifier.appleFrostedEdgeIllumination(
                                    shape = ShapeFull,
                                    isAmoled = isAmoled,
                                    showBodySheen = canBlur,
                                    showInnerTopGlow = canBlur
                                )
                            }
                        )
                        .drawBehind {
                            if (progress > 0f) {
                                drawRect(
                                    color = Color.White.copy(alpha = 0.16f),
                                    size = Size(width = size.width * progress, height = size.height)
                                )
                            }
                        }
                        .padding(start = Dimens.spacing16, end = Dimens.spacing4, top = Dimens.spacing4, bottom = Dimens.spacing4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = if (isReadyToInstall) LucideIcons.Check else LucideIcons.Download,
                        contentDescription = null,
                        tint = TavroColors.TextWhite88,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = buildString {
                                append("TAVRO v${availableRelease.versionName}")
                                if (availableRelease.apkSizeBytes > 0L) {
                                    append(" \u2022 ")
                                    append(formatUpdateFileSize(availableRelease.apkSizeBytes))
                                }
                            },
                            style = AppTypography.labelMedium.tabularNumbers(),
                            color = TavroColors.TextWhite96,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = bannerSubtitle,
                            style = AppTypography.bodySmall.tabularNumbers(),
                            color = if (downloadError != null) {
                                TavroColors.DestructiveText
                            } else {
                                TavroColors.TextWhite54
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Release notes
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .clip(ShapeFull)
                            .pressable(
                                role = Role.Button,
                                onClickLabel = "View release notes",
                                onClick = { onOpenUpdatePopup(availableRelease, currentVersion) }
                            )
                            .tvFocusable(shape = ShapeFull)
                            .semantics { contentDescription = "View release notes" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.Info,
                            contentDescription = null,
                            tint = TavroColors.TextWhite88,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                    }
                    if (!isDownloading) {
                        Box(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(Color.White)
                                .pressable(
                                    role = Role.Button,
                                    onClickLabel = when {
                                        isReadyToInstall -> "Install update"
                                        downloadError != null -> "Retry update download"
                                        else -> "Download and install update"
                                    },
                                    onClick = {
                                        val ready = downloadState as? ApkDownloadState.ReadyToInstall
                                        if (ready != null) {
                                            updateManager.triggerInstallApk(
                                                ready.apkFile,
                                                availableRelease.htmlUrl
                                            )
                                        } else {
                                            updateManager.downloadAndInstallUpdate(availableRelease)
                                        }
                                    }
                                )
                                .tvFocusable(shape = ShapeFull)
                                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    isReadyToInstall -> "Install"
                                    downloadError != null -> "Retry"
                                    else -> "Update"
                                },
                                style = AppTypography.labelMedium,
                                color = Color.Black,
                                maxLines = 1
                            )
                        }
                    }
                    if (!isDownloading) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(ShapeFull)
                                .pressable(
                                    role = Role.Button,
                                    onClickLabel = "Dismiss update banner",
                                    onClick = onDismiss
                                )
                                .tvFocusable(shape = ShapeFull)
                                .semantics { contentDescription = "Dismiss update banner" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.Close,
                                contentDescription = null,
                                tint = TavroColors.TextWhite54,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatUpdateFileSize(sizeBytes: Long): String {
    if (sizeBytes <= 0L) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var value = sizeBytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    val rounded = if (value >= 10 || unitIndex == 0) {
        value.toInt().toString()
    } else {
        ((value * 10).toInt() / 10.0).toString()
    }
    return "$rounded ${units[unitIndex]}"
}
