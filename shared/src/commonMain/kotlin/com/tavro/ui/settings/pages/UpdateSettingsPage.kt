// TAVRO update chain slice (sascio, round19 BZ): PR77 UpdateSettingsPage.kt
// verbatim body, caller-resolved seam only — update/download state, prefs
// flags, currentVersion, formattedLastCheckTime params (defaults = original
// initials: Idle/Idle/autoCheck true/prerelease false/"Never"/"1.0.0");
// check/download/install/skip/prefs/open-url/walkthrough caller callbacks
// (includePrereleases toggle ke baad check bhi caller karega, original
// order). Platform update/prefs/context/date-format bind NAHI; koi
// account/secret/telemetry identity nahi, sirf presence/state.
// Compile UNVERIFIED (lead push + CI gate).
package com.tavro.ui.settings.pages

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavro.data.update.AppUpdateConfig
import com.tavro.data.update.ApkDownloadState
import com.tavro.data.update.ReleaseInfo
import com.tavro.data.update.UpdateCheckState
import com.tavro.ui.components.UpdateInfoDialog
import com.tavro.ui.settings.components.*
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.tabularNumbers

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdateSettingsPage(
    onBack: () -> Unit,
    onNavigateHome: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    updateState: UpdateCheckState = UpdateCheckState.Idle,
    downloadState: ApkDownloadState = ApkDownloadState.Idle,
    autoCheckUpdates: Boolean = true,
    includePrereleases: Boolean = false,
    formattedLastCheckTime: String = "Never",
    currentVersion: String = "1.0.0",
    onCheckForUpdates: () -> Unit = {},
    onDownloadAndInstall: (ReleaseInfo) -> Unit = {},
    onTriggerInstall: (String, String) -> Unit = { _, _ -> },
    onSkipVersion: (String) -> Unit = {},
    onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    onIncludePrereleasesChange: (Boolean) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onReplayWalkthrough: () -> Unit = {}
) {
    var showUpdateDialog by remember { mutableStateOf(false) }
    var activeDialogRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    val isChecking = updateState is UpdateCheckState.Checking

    val availableRelease = (updateState as? UpdateCheckState.UpdateAvailable)?.release
    val upToDateRelease = (updateState as? UpdateCheckState.UpToDate)?.latestRelease
    val displayRelease = availableRelease ?: upToDateRelease

    fun openUrl(url: String) = onOpenUrl(url)

    val dialogRelease = activeDialogRelease ?: availableRelease ?: upToDateRelease

    SettingsScaffold(
        title = "Application Updates",
        onBack = onBack,
        modifier = modifier,
        overlay = { hazeState ->
            if (showUpdateDialog && dialogRelease != null) {
                UpdateInfoDialog(
                    release = dialogRelease,
                    currentVersion = currentVersion,
                    downloadState = downloadState,
                    hazeState = hazeState,
                    onDismiss = { showUpdateDialog = false },
                    onDownloadAndInstall = onDownloadAndInstall,
                    onTriggerInstall = onTriggerInstall,
                    onSkipVersion = { ver ->
                        onSkipVersion(ver)
                        showUpdateDialog = false
                    }
                )
            }
        }
    ) { hazeState ->

        // Hero Status Block (Hairline-divided at bottom matching AboutSettingsPage)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 22.dp)
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
        ) {
            // Glass Emblem Tile + Headline / Subtitle Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 52x52dp Glass Emblem Tile
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .settingsGlass(
                            shape = RoundedCornerShape(SettingsTokens.RadiusTileEmblem),
                            hazeState = hazeState,
                            blurRadius = 18.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdateAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Dynamic Status Column
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                    modifier = Modifier.weight(1f)
                ) {
                    val statusHeadline = when (val state = updateState) {
                        is UpdateCheckState.Checking -> "Checking for updates..."
                        is UpdateCheckState.UpdateAvailable -> "Update v${state.release.versionName} Available"
                        is UpdateCheckState.UpToDate -> "TAVRO is up to date"
                        is UpdateCheckState.Error -> "Update check failed"
                        is UpdateCheckState.Idle -> "Current Version: v$currentVersion"
                    }

                    val errorMessage = (updateState as? UpdateCheckState.Error)?.message

                    Text(
                        text = statusHeadline,
                        style = AppTypography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = if (errorMessage != null) TavroColors.DestructiveText else TavroColors.TextWhite96
                        ).tabularNumbers()
                    )

                    Text(
                        text = errorMessage ?: "Installed v$currentVersion — Checked $formattedLastCheckTime",
                        style = AppTypography.bodySmall.copy(
                            color = if (errorMessage != null) TavroColors.DestructiveText.copy(alpha = 0.85f) else TavroColors.TextWhite54
                        ).tabularNumbers(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            // Metadata Chips Row (wraps cleanly on narrow screens)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                SettingsMetadataChip(
                    text = "v$currentVersion",
                    hazeState = hazeState
                )
                SettingsMetadataChip(
                    text = if (includePrereleases) "Pre-release Channel" else "Stable Channel",
                    hazeState = hazeState
                )
                SettingsMetadataChip(
                    text = "GitHub Releases",
                    hazeState = hazeState
                )
            }

            Spacer(modifier = Modifier.height(Dimens.spacing16))

            // Action Buttons Row inside the Hero Block
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsPillButton(
                    text = when {
                        isChecking -> "Checking..."
                        availableRelease != null -> "Refresh"
                        else -> "Check for Updates"
                    },
                    onClick = onCheckForUpdates,
                    isSolidWhite = updateState !is UpdateCheckState.UpdateAvailable,
                    isLoading = isChecking,
                    enabled = !isChecking,
                    hazeState = hazeState,
                    modifier = if (availableRelease != null) Modifier.weight(0.85f) else Modifier.weight(1f)
                )

                if (availableRelease != null) {
                    SettingsPillButton(
                        text = "Install v${availableRelease.versionName}",
                        onClick = {
                            activeDialogRelease = availableRelease
                            showUpdateDialog = true
                        },
                        isSolidWhite = true,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1.15f)
                    )
                }
            }
        }

        // Section 1: Update Preferences
        OpenSettingsSectionHeader(title = "Update Preferences")

        OpenSettingsToggleRow(
            title = "Automatic Update Checks",
            subtitle = "Check GitHub Releases automatically when launching TAVRO",
            checked = autoCheckUpdates,
            onCheckedChange = onAutoCheckUpdatesChange,
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = "Receive Pre-Release Updates",
            subtitle = "Include beta and release-candidate builds from GitHub",
            checked = includePrereleases,
            onCheckedChange = { enabled ->
                onIncludePrereleasesChange(enabled)
                onCheckForUpdates()
            },
            hazeState = hazeState
        )

        // Section 2: Latest Release Information
        OpenSettingsSectionHeader(title = "Latest Release Information")

        if (displayRelease != null) {
            OpenSettingsRow(
                title = "Latest GitHub Release",
                subtitle = "${displayRelease.releaseTitle} (${displayRelease.tagName}) — ${displayRelease.publishedAt}",
                onClick = {
                    activeDialogRelease = displayRelease
                    showUpdateDialog = true
                },
                trailingContent = {
                    SettingsMetadataChip(
                        text = displayRelease.tagName,
                        hazeState = hazeState
                    )
                }
            )

            val changelogFirstLine = displayRelease.changelog.lines().firstOrNull { it.isNotBlank() }
                ?: "Tap to read full release notes"

            OpenSettingsRow(
                title = "Release Notes & Changelog",
                subtitle = changelogFirstLine,
                onClick = {
                    activeDialogRelease = displayRelease
                    showUpdateDialog = true
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )

            OpenSettingsRow(
                title = "Direct APK Asset",
                subtitle = if (displayRelease.apkDownloadUrl != null) {
                    "Universal Release APK available for in-app install"
                } else {
                    "Open release page on GitHub"
                },
                onClick = {
                    activeDialogRelease = displayRelease
                    showUpdateDialog = true
                },
                trailingContent = {
                    SettingsPillButton(
                        text = if (displayRelease.apkDownloadUrl != null) "Download" else "Open",
                        isSolidWhite = false,
                        onClick = {
                            activeDialogRelease = displayRelease
                            showUpdateDialog = true
                        },
                        hazeState = hazeState
                    )
                }
            )
        } else {
            OpenSettingsRow(
                title = "Release Feed",
                subtitle = "Tap 'Check for Updates' above to query GitHub Releases",
                trailingContent = {
                    SettingsMetadataChip(
                        text = "GitHub API",
                        hazeState = hazeState
                    )
                }
            )
        }

        // Section 3: Source & Releases
        OpenSettingsSectionHeader(title = "Source & Releases")

        OpenSettingsRow(
            title = "GitHub Releases Page",
            subtitle = "Browse all historical versions and APKs on GitHub",
            onClick = { openUrl(AppUpdateConfig.GITHUB_RELEASES_URL) },
            trailingContent = {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = SettingsTokens.TextWhite42,
                    modifier = Modifier.size(16.dp)
                )
            }
        )

        // Section 4: Setup & Onboarding
        OpenSettingsSectionHeader(title = "Setup & Onboarding")

        OpenSettingsRow(
            title = "Replay Setup Walkthrough",
            subtitle = "Test the 3-step interactive spotlight guide",
            onClick = {
                onNavigateHome?.invoke() ?: onBack()
                onReplayWalkthrough()
            },
            trailingContent = {
                SettingsMetadataChip(
                    text = "Guide",
                    hazeState = hazeState
                )
            }
        )
    }
}
