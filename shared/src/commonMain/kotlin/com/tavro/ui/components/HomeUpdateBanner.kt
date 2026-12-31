// TAVRO expert GA banners slice (sascio, 2026-12-31): shipped
// app HomeUpdateBanner.kt (307L) -> commonMain. Visual body verbatim;
// seam swaps ONLY (caller-resolved, no LocalContext/getInstance/secret):
//  - AppUpdateManager.getInstance flows -> params: availableRelease +
//    currentVersion (from UpdateCheckState.UpdateAvailable, else null/""),
//    bannerDismissedForSession, downloadState (landed common models in
//    data/update/UpdateModels.kt; ReadyToInstall.apkFile is String there).
//  - PreferencesRepository.skippedUpdateVersion -> skippedVersion param
//    (shipped initial "").
//  - updateManager.triggerInstallApk(file, htmlUrl) -> onInstallReady
//    (apkPath, htmlUrl); downloadAndInstallUpdate(release) ->
//    onDownloadAndInstall(release). APK install/download stays platform.
//  - Context.isLowEndHardware -> platformIsLowEndDevice(), Build >= S ->
//    platformSupportsWindowBlur() (landed expects, TavroGlassCardCommon
//    precedent); GlassStyle -> com.tavro.core.GlassStyle.
//  - Visibility/progress/subtitle/labels/title/size -> BannersLogic pure
//    derivations (behaviour-identical, commonTest-covered).
// Strings: shipped hardcoded English kept verbatim — shared strings.xml
// (1039 keys, checked 2026-12-31) has NO matching update-banner keys;
// adding Res keys + 7 locales is a separate slice, not invented here.
// Destination absent in commonMain + all expert-*/staging lanes (checked).
// Compile UNVERIFIED; CI at exact head is the gate.
package com.tavro.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavro.core.GlassStyle
import com.tavro.data.update.ApkDownloadState
import com.tavro.data.update.ReleaseInfo
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Obsidian frosted glass banner notifying the user that a new version of Tavro is available.
 * Designed identically to [OfflineBanner] to preserve visual cohesion.
 *
 * All update state is caller-resolved; download/install execution stays
 * with the caller/platform via [onDownloadAndInstall] / [onInstallReady].
 */
@Composable
fun HomeUpdateBanner(
    availableRelease: ReleaseInfo?,
    currentVersion: String,
    downloadState: ApkDownloadState,
    bannerDismissedForSession: Boolean,
    skippedVersion: String,
    onOpenUpdatePopup: (ReleaseInfo, String) -> Unit,
    onDismiss: () -> Unit,
    onDownloadAndInstall: (ReleaseInfo) -> Unit,
    onInstallReady: (apkPath: String, htmlUrl: String) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val canBlur = canBlurBanner(
        uiBlurEnabled = uiBlurEnabled,
        isLowEnd = isLowEnd,
        supportsWindowBlur = platformSupportsWindowBlur(),
        hasHazeState = hazeState != null,
    )
    val bannerFill = TavroGlassTokens.chromeFill(isAmoled)
    val fallbackFill = TavroGlassTokens.fallbackFill(isAmoled)

    val derived = deriveHomeUpdateBanner(
        availableRelease = availableRelease,
        skippedVersion = skippedVersion,
        bannerDismissedForSession = bannerDismissedForSession,
        downloadState = downloadState,
    )
    val isDownloading = derived.isDownloading
    val isReadyToInstall = derived.isReadyToInstall
    val downloadError = derived.downloadError

    // StreamBridge-style banner state: download progress fills the banner,
    // subtitle carries status, action button downloads/installs directly.
    val progress by animateFloatAsState(
        targetValue = derived.targetProgress,
        animationSpec = tween(durationMillis = 180),
        label = "updateBannerProgress"
    )

    AnimatedVisibility(
        visible = derived.isVisible,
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
                            text = updateBannerTitle(availableRelease.versionName, availableRelease.apkSizeBytes),
                            style = AppTypography.labelMedium.tabularNumbers(),
                            color = TavroColors.TextWhite96,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = derived.subtitle,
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
                                    onClickLabel = derived.primaryClickLabel,
                                    onClick = {
                                        val ready = downloadState as? ApkDownloadState.ReadyToInstall
                                        if (ready != null) {
                                            onInstallReady(ready.apkFile, availableRelease.htmlUrl)
                                        } else {
                                            onDownloadAndInstall(availableRelease)
                                        }
                                    }
                                )
                                .tvFocusable(shape = ShapeFull)
                                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = derived.primaryLabel.orEmpty(),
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
