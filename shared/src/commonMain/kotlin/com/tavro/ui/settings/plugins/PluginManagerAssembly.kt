// Expert GM round52 (sascio): head ebddfb2 (task-stated; local checkout
// d390a7a). Visual assembly only, from shipped PluginManagerScreen.kt
// (1536L): pinned header, category chips and the three tab contents with
// their cards, layout/strings verbatim (shipped file has no
// stringResource/R.string; all copy is hardcoded). State and actions cross
// only via PluginManagerModels opaque-id rows; no ViewModel, PluginManifest,
// repository URL, PluginRepositoryService, file picker, clipboard or
// snackbar. NOT in this safest slice (caller-owned behind actions):
// add-source sheet, add-catalog dialog, already-installed alert.
// Destination absent in commonMain (plugins/ holds PluginsGlassComponents
// + ProviderDetailSheet only). Held/secret untouched. Compile UNVERIFIED.
package com.tavro.ui.settings.plugins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.ui.components.AppFilterChip
import com.tavro.ui.components.EmptyState
import com.tavro.ui.components.SecondaryButton
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.settings.models.CommunityPluginCardState
import com.tavro.ui.settings.models.CommunityPluginRow
import com.tavro.ui.settings.models.InstalledPluginCardState
import com.tavro.ui.settings.models.InstalledPluginRow
import com.tavro.ui.settings.models.PluginHealthState
import com.tavro.ui.settings.models.PluginManagerActions
import com.tavro.ui.settings.models.PluginManagerTab
import com.tavro.ui.settings.models.ProviderRepoRow
import com.tavro.ui.settings.models.SavedRepositoryRow
import com.tavro.ui.settings.models.communityPluginCardStates
import com.tavro.ui.settings.models.installedPluginCardStates
import com.tavro.ui.settings.models.pluginManagerTabLabel
import com.tavro.ui.settings.models.providerRepoCountLabel
import com.tavro.ui.settings.models.providerRepoDescription
import com.tavro.ui.settings.models.providerUninstalledCount
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Background
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.Outline
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.SurfaceHigh
import com.tavro.ui.theme.SurfaceLow
import com.tavro.ui.theme.SurfaceMid
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextSecondary
import com.tavro.ui.theme.TextTertiary
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberCenteredContentPadding
import com.tavro.ui.theme.rememberWindowDimensions
import com.tavro.ui.theme.tabularNumbers

/**
 * Sources screen assembly. The caller owns all state (tab, rows, in-flight
 * ids, health, active name, selected provider) and every side effect;
 * [selectedProviderRepoId] is resolved against [providerRepos] here so no
 * repository object or URL crosses the seam.
 */
@Composable
fun PluginManagerAssembly(
    selectedTab: PluginManagerTab,
    installedPlugins: List<InstalledPluginRow>,
    communityPlugins: List<CommunityPluginRow>,
    providerRepos: List<ProviderRepoRow>,
    selectedProviderRepoId: String?,
    savedRepositories: List<SavedRepositoryRow>,
    installingIds: Set<String> = emptySet(),
    testingIds: Set<String> = emptySet(),
    healthById: Map<String, PluginHealthState> = emptyMap(),
    activePluginName: String = "",
    isRefreshing: Boolean = false,
    actions: PluginManagerActions = PluginManagerActions(),
    modifier: Modifier = Modifier,
) {
    val windowDimensions = rememberWindowDimensions()
    val horizontalMargin = windowDimensions.horizontalMargin

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pinned Clean Header (shipped verbatim)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin, vertical = Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = actions.onBack,
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable { actions.onBack() }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Text(
                        text = "Sources",
                        style = AppTypography.titleLarge,
                        color = TextPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    IconButton(
                        onClick = actions.onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable { actions.onRefresh() }
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = TextPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = actions.onAddSource,
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable { actions.onAddSource() }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add Source",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Category Filter Chips (shipped verbatim)
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalMargin),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing12)
            ) {
                item {
                    AppFilterChip(
                        text = pluginManagerTabLabel(
                            PluginManagerTab.INSTALLED, installedPlugins.size
                        ),
                        selected = selectedTab == PluginManagerTab.INSTALLED,
                        onClick = { actions.onSelectTab(PluginManagerTab.INSTALLED) }
                    )
                }
                item {
                    AppFilterChip(
                        text = pluginManagerTabLabel(
                            PluginManagerTab.MARKETPLACE, communityPlugins.size
                        ),
                        selected = selectedTab == PluginManagerTab.MARKETPLACE,
                        onClick = { actions.onSelectTab(PluginManagerTab.MARKETPLACE) }
                    )
                }
                item {
                    AppFilterChip(
                        text = pluginManagerTabLabel(
                            PluginManagerTab.REPOSITORIES, savedRepositories.size
                        ),
                        selected = selectedTab == PluginManagerTab.REPOSITORIES,
                        onClick = { actions.onSelectTab(PluginManagerTab.REPOSITORIES) }
                    )
                }
            }

            // Tab Content
            when (selectedTab) {
                PluginManagerTab.INSTALLED -> InstalledTabContent(
                    states = installedPluginCardStates(
                        installed = installedPlugins,
                        community = communityPlugins,
                        installingIds = installingIds,
                        testingIds = testingIds,
                        healthById = healthById,
                        activePluginName = activePluginName,
                    ),
                    horizontalMargin = horizontalMargin,
                    actions = actions,
                )

                PluginManagerTab.MARKETPLACE -> MarketplaceTabContent(
                    providerRepos = providerRepos,
                    selectedRepo = providerRepos.find { it.id == selectedProviderRepoId },
                    installedPlugins = installedPlugins,
                    installingIds = installingIds,
                    horizontalMargin = horizontalMargin,
                    actions = actions,
                )

                PluginManagerTab.REPOSITORIES -> RepositoriesTabContent(
                    savedRepositories = savedRepositories,
                    horizontalMargin = horizontalMargin,
                    actions = actions,
                )
            }
        }
    }
}

/** Tab 1: Installed Sources Content (shipped layout). */
@Composable
private fun InstalledTabContent(
    states: List<InstalledPluginCardState>,
    horizontalMargin: Dp,
    actions: PluginManagerActions,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxWideContentWidth,
            baseStart = horizontalMargin,
            baseEnd = horizontalMargin,
            top = Dimens.spacing8,
            bottom = 48.dp,
            includeRailClearance = false
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        items(states, key = { it.row.id }) { state ->
            InstalledSourceCard(
                state = state,
                onSetActive = { actions.onSetActive(state.row.id) },
                onTest = { actions.onTest(state.row.id) },
                onUpdate = state.updateRow?.let { update ->
                    { actions.onInstall(update.id) }
                },
                onUninstall = if (state.canUninstall) {
                    { actions.onUninstall(state.row.id) }
                } else {
                    null
                },
            )
        }
    }
}

/** Card for an installed source (shipped layout/strings). */
@Composable
private fun InstalledSourceCard(
    state: InstalledPluginCardState,
    onSetActive: () -> Unit,
    onTest: () -> Unit,
    onUpdate: (() -> Unit)? = null,
    onUninstall: (() -> Unit)?,
) {
    val row = state.row
    val isNotWorking = state.health?.isWorking == false

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(SurfaceLow)
            .border(
                width = if (state.isActive) Dimens.StrokeWidth else Dimens.HairlineWidth,
                color = when {
                    isNotWorking -> Outline
                    state.isActive -> Color.White.copy(alpha = 0.5f)
                    else -> Outline
                },
                shape = ShapeM
            )
            .padding(Dimens.spacing16)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (row.isEnabled) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isNotWorking -> Color.White.copy(alpha = 0.4f)
                                        state.isActive -> Color.White
                                        else -> TextTertiary
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                    }
                    Text(
                        text = row.name,
                        style = AppTypography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Text(
                        text = "v${row.versionName}",
                        style = AppTypography.labelSmall.tabularNumbers(),
                        color = TextTertiary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    // Language badge
                    Box(
                        modifier = Modifier
                            .clip(ShapeFull)
                            .background(SurfaceMid)
                            .border(HairlineWidth, Outline, ShapeFull)
                            .padding(horizontal = Dimens.spacing8, vertical = 2.dp)
                    ) {
                        Text(
                            text = row.languageLabel,
                            style = AppTypography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    if (state.hasUpdate) {
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Surface(
                            shape = ShapeFull,
                            color = PluginsGlassTokens.GlassFill,
                            border = BorderStroke(HairlineWidth, Outline)
                        ) {
                            Text(
                                text = "Update available",
                                style = AppTypography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(
                                    horizontal = Dimens.spacing8, vertical = 2.dp
                                )
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    // Test Action
                    if (state.isTesting) {
                        Box(
                            modifier = Modifier.size(Dimens.minTouchTarget),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = TextPrimary,
                                strokeWidth = 2.dp
                            )
                        }
                    } else {
                        TextButton(
                            onClick = onTest,
                            modifier = Modifier.tvFocusable(shape = ShapeFull)
                        ) {
                            Text(
                                text = "Test",
                                style = AppTypography.labelMedium,
                                color = if (isNotWorking) {
                                    Color.White.copy(alpha = 0.60f)
                                } else {
                                    TextSecondary
                                }
                            )
                        }
                    }

                    if (state.isInstalling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else if (state.hasUpdate && onUpdate != null) {
                        Button(
                            onClick = onUpdate,
                            shape = ShapeFull,
                            contentPadding = PaddingValues(
                                horizontal = Dimens.spacing12, vertical = Dimens.spacing4
                            ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = PluginsGlassTokens.TextDark
                            ),
                            modifier = Modifier.tvFocusable(shape = ShapeFull)
                        ) {
                            Text(
                                text = "Update",
                                style = AppTypography.labelSmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (state.isActive) {
                        Surface(
                            shape = ShapeFull,
                            color = PluginsGlassTokens.GlassFill,
                            border = BorderStroke(HairlineWidth, Outline)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(
                                    horizontal = Dimens.spacing8, vertical = Dimens.spacing4
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Active",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Active",
                                    style = AppTypography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        TextButton(
                            onClick = onSetActive,
                            modifier = Modifier.tvFocusable(shape = ShapeFull)
                        ) {
                            Text(
                                text = "Use",
                                style = AppTypography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }

                    if (onUninstall != null) {
                        IconButton(
                            onClick = onUninstall,
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .tvFocusable(shape = ShapeFull)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Uninstall",
                                tint = PluginsGlassTokens.TextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Health Status row if tested
            if (state.health != null) {
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    if (isNotWorking) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Not working",
                            tint = Color.White.copy(alpha = 0.60f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Not working",
                            style = AppTypography.labelSmall,
                            color = Color.White.copy(alpha = 0.60f),
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Working",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Working",
                            style = AppTypography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            if (row.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Text(
                    text = row.description,
                    style = AppTypography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Text(
                text = "Last updated: v${row.versionName}",
                style = AppTypography.labelSmall,
                color = TextTertiary
            )
        }
    }
}

/** Tab 2: Community Sources with Provider Box Hierarchy (shipped layout). */
@Composable
private fun MarketplaceTabContent(
    providerRepos: List<ProviderRepoRow>,
    selectedRepo: ProviderRepoRow?,
    installedPlugins: List<InstalledPluginRow>,
    installingIds: Set<String>,
    horizontalMargin: Dp,
    actions: PluginManagerActions,
) {
    if (selectedRepo == null) {
        // LEVEL 1: PROVIDER BOXES OVERVIEW
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = rememberCenteredContentPadding(
                maxContentWidth = Dimens.maxWideContentWidth,
                baseStart = horizontalMargin,
                baseEnd = horizontalMargin,
                top = Dimens.spacing8,
                bottom = 48.dp,
                includeRailClearance = false
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            item {
                // Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeM)
                        .background(SurfaceMid)
                        .border(HairlineWidth, Outline, ShapeM)
                        .padding(Dimens.spacing16)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Provider Repositories",
                                style = AppTypography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Select a provider box to browse its plugins and sources",
                                style = AppTypography.bodyMedium,
                                color = TextSecondary
                            )
                        }

                        IconButton(
                            onClick = actions.onSyncCommunity,
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .tvFocusable(shape = ShapeFull)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Sync",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (providerRepos.isEmpty()) {
                item {
                    EmptyState(
                        title = "No provider repositories found",
                        message = "Tap Sync to load official git provider repositories.",
                        actionLabel = "Sync Now",
                        onActionClick = actions.onSyncCommunity,
                        modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacing24)
                    )
                }
            } else {
                items(providerRepos.distinctBy { it.id }, key = { it.id }) { repo ->
                    ProviderBoxCard(
                        repo = repo,
                        onClick = { actions.onSelectProviderRepo(repo.id) }
                    )
                }
            }
        }
    } else {
        // LEVEL 2: PLUGINS LIST FOR SELECTED PROVIDER
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = rememberCenteredContentPadding(
                maxContentWidth = Dimens.maxWideContentWidth,
                baseStart = horizontalMargin,
                baseEnd = horizontalMargin,
                top = Dimens.spacing8,
                bottom = 48.dp,
                includeRailClearance = false
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            item {
                // Navigation Header for Provider Box
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeM)
                        .background(SurfaceMid)
                        .border(HairlineWidth, Outline, ShapeM)
                        .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { actions.onSelectProviderRepo(null) },
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable { actions.onSelectProviderRepo(null) }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Providers",
                            tint = TextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(Dimens.spacing8))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedRepo.name,
                            style = AppTypography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${selectedRepo.plugins.size} plugins available from this repository",
                            style = AppTypography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    val uninstalledCount =
                        providerUninstalledCount(selectedRepo, installedPlugins)
                    if (uninstalledCount > 0) {
                        TextButton(
                            onClick = { actions.onInstallAllInRepo(selectedRepo.id) }
                        ) {
                            Text(
                                text = "Install All ($uninstalledCount)",
                                color = Color.White,
                                style = AppTypography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (selectedRepo.plugins.isEmpty()) {
                item {
                    EmptyState(
                        title = "No plugins in this provider",
                        message = "This repository has no public plugins available.",
                        modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacing24)
                    )
                }
            } else {
                val states = communityPluginCardStates(
                    plugins = selectedRepo.plugins,
                    installed = installedPlugins,
                    installingIds = installingIds,
                )
                items(states, key = { it.row.id }) { state ->
                    CommunitySourceCard(
                        state = state,
                        onInstall = { actions.onInstall(state.row.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderBoxCard(
    repo: ProviderRepoRow,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(SurfaceLow)
            .border(HairlineWidth, Outline, ShapeM)
            .tvFocusable(shape = ShapeM)
            .pressable { onClick() }
            .padding(Dimens.spacing16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Provider Box Avatar
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(ShapeM)
                        .background(SurfaceMid)
                        .border(HairlineWidth, Outline, ShapeM),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Dns,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = repo.name,
                            style = AppTypography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Box(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(PluginsGlassTokens.GlassFill)
                                .border(Dimens.HairlineWidth, Outline, ShapeFull)
                                .padding(horizontal = Dimens.spacing8, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Verified",
                                style = AppTypography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.spacing4))

                    Text(
                        text = providerRepoDescription(repo),
                        style = AppTypography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                    Box(
                        modifier = Modifier
                            .clip(ShapeFull)
                            .background(PluginsGlassTokens.GlassFill)
                            .border(Dimens.HairlineWidth, Outline, ShapeFull)
                            .padding(horizontal = Dimens.spacing8, vertical = 2.dp)
                    ) {
                        Text(
                            text = providerRepoCountLabel(repo),
                            style = AppTypography.labelSmall.tabularNumbers(),
                            color = PluginsGlassTokens.TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            IconButton(
                onClick = onClick,
                modifier = Modifier.size(Dimens.minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "View Plugins",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CommunitySourceCard(
    state: CommunityPluginCardState,
    onInstall: () -> Unit
) {
    val row = state.row
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(SurfaceLow)
            .border(HairlineWidth, Outline, ShapeM)
            .padding(Dimens.spacing16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.name,
                        style = AppTypography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Text(
                        text = "v${row.versionName}",
                        style = AppTypography.labelSmall.tabularNumbers(),
                        color = TextTertiary,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (state.typesLabel != null) {
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Box(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(SurfaceMid)
                                .border(Dimens.HairlineWidth, Outline, ShapeFull)
                                .padding(horizontal = Dimens.spacing8, vertical = 2.dp)
                        ) {
                            Text(
                                text = state.typesLabel,
                                style = AppTypography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (row.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = row.description,
                        style = AppTypography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Text(
                    text = state.statusText,
                    style = AppTypography.labelSmall.tabularNumbers(),
                    color = if (state.hasUpdate) Color.White else TextTertiary
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            if (state.isInstalling) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = TextPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                val btnColor = when {
                    state.hasUpdate -> Color.White
                    state.isInstalled -> SurfaceHigh
                    else -> TextPrimary
                }
                val contentColor = when {
                    state.hasUpdate -> PluginsGlassTokens.TextDark
                    state.isInstalled -> TextPrimary
                    else -> SurfaceLow
                }
                Button(
                    onClick = onInstall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = btnColor,
                        contentColor = contentColor
                    ),
                    shape = ShapeFull,
                    contentPadding = PaddingValues(
                        horizontal = Dimens.spacing16, vertical = Dimens.spacing8
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = Dimens.minTouchTarget)
                        .tvFocusable(shape = ShapeFull)
                ) {
                    Text(text = state.buttonText, style = AppTypography.labelMedium)
                }
            }
        }
    }
}

/**
 * Tab 3: Repositories Content (shipped layout; row text is the caller's
 * sanitised display label instead of the shipped raw URL).
 */
@Composable
private fun RepositoriesTabContent(
    savedRepositories: List<SavedRepositoryRow>,
    horizontalMargin: Dp,
    actions: PluginManagerActions,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxWideContentWidth,
            baseStart = horizontalMargin,
            baseEnd = horizontalMargin,
            top = Dimens.spacing8,
            bottom = 48.dp,
            includeRailClearance = false
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        items(savedRepositories.distinctBy { it.id }, key = { it.id }) { repo ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(SurfaceLow)
                    .border(HairlineWidth, Outline, ShapeM)
                    .padding(Dimens.spacing16)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = repo.displayLabel,
                            style = AppTypography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { actions.onRemoveRepo(repo.id) },
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable { actions.onRemoveRepo(repo.id) }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Remove",
                            tint = PluginsGlassTokens.TextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        item {
            SecondaryButton(
                text = "Add Repository",
                icon = Icons.Filled.Add,
                onClick = actions.onAddRepo,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
