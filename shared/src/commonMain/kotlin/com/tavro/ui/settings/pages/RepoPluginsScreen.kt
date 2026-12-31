// Expert DB round26 settings lane (sascio): head d8ccd1a, PR77 68c7dd0.
// Caller-resolved opaque-id seam: the repository manifest URL never crosses
// (its query can carry credentials) -- caller retains it behind
// [repositoryId] and passes only display title/host label plus flattened
// RepoPluginRows (installed/installing/testing/health pre-resolved
// caller-side, where URL/canonical-id matching lives). No secret/manifestUrl,
// GiftModels/StreamModels/entry/DI S6a/draft_* binding. Compile UNVERIFIED.
package com.tavro.ui.settings.pages

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.settings.models.RepoPluginRow
import com.tavro.ui.settings.models.RepoPluginsPageActions
import com.tavro.ui.settings.models.filterRepoPlugins
import com.tavro.ui.settings.models.repoPluginVersionLabel
import com.tavro.ui.settings.plugins.*
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.rememberCenteredContentPadding
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.rememberHazeState

/**
 * Screen 2: Repository Detail Screen.
 * Displays repository contents, category filter pills with right fade,
 * scraper rows with outline puzzle icons, download circles, and ProviderDetailSheet.
 */
@Composable
fun RepoPluginsScreen(
    // Opaque caller key for the repository; the real manifest URL (and any
    // credential query on it) stays caller-side and is never passed here.
    repositoryId: String,
    onBack: () -> Unit,
    // Display-only, caller-sanitized (repo index name / host label). Callers
    // must not pass a raw URL: no scheme/path/query belongs in shared UI.
    repositoryTitle: String = "Repository",
    hostLabel: String = "",
    plugins: List<RepoPluginRow> = emptyList(),
    isLoading: Boolean = false,
    loadError: Boolean = false,
    actions: RepoPluginsPageActions = RepoPluginsPageActions(),
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current

    var selectedCategory by remember { mutableStateOf("All") }
    // Id, not a row snapshot, so caller state updates (installing/testing/
    // health) refresh the open sheet; sheet closes if the row disappears.
    var selectedPluginIdForSheet by remember { mutableStateOf<String?>(null) }
    var pluginToUninstall by remember { mutableStateOf<RepoPluginRow?>(null) }
    var alreadyInstalledAlert by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isInstallingAll by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    val repoHazeState = rememberHazeState()

    // Caller owns fetch/cache (it holds the manifest URL); retry re-requests.
    fun loadRepo() {
        actions.requestLoad(repositoryId)
    }

    LaunchedEffect(repositoryId) {
        loadRepo()
    }

    val filteredPlugins = remember(plugins, selectedCategory) {
        filterRepoPlugins(plugins, selectedCategory)
    }

    val pageBg = if (isAmoled) PluginsGlassTokens.AmoledBackground else PluginsGlassTokens.BaseDarkBackground
    val repoTitle = repositoryTitle.ifBlank { "Repository" }

    val installedCount = plugins.count { it.isInstalled }
    val uninstalledCount = plugins.size - installedCount

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RepoPluginsTopHeader(
                repoTitle = repoTitle,
                hostLabel = hostLabel,
                isInstallingAll = isInstallingAll,
                totalPlugins = plugins.size,
                uninstalledCount = uninstalledCount,
                onBack = onBack,
                onInstallAll = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    isInstallingAll = true
                    actions.installAll(repositoryId) { count ->
                        isInstallingAll = false
                        toastMessage = "Installed $count scrapers"
                    }
                },
                onUpdateAll = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    isInstallingAll = true
                    actions.updateAll(repositoryId) { count ->
                        isInstallingAll = false
                        toastMessage = "Updated & reinstalled $count scrapers"
                    }
                },
            )

            RepoPluginsCategoryBar(
                selectedCategory = selectedCategory,
                pageBg = pageBg,
                onSelectCategory = { cat ->
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    selectedCategory = cat
                },
            )

            // Muted count subtitle (aligned with LazyColumn content bounds)
            if (!isLoading && !loadError && plugins.isNotEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${plugins.size} scrapers, $installedCount installed",
                        style = AppTypography.bodySmall.copy(
                            color = TavroColors.TextWhite54
                        ).tabularNumbers(),
                        modifier = Modifier
                            .widthIn(max = Dimens.maxWideContentWidth)
                            .fillMaxWidth()
                            .adaptiveHorizontalSafePadding(
                                baseStart = Dimens.spacing20,
                                baseEnd = Dimens.spacing20,
                                includeRailClearance = false
                            )
                            .padding(vertical = Dimens.spacing8)
                    )
                }
            }

            // Body Area
            when {
                isLoading -> {
                    // 6 Skeleton shimmer rows with 1.6s animation
                    Column(
                        modifier = Modifier
                            .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
                            .widthIn(max = Dimens.maxWideContentWidth)
                            .fillMaxSize()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        repeat(6) {
                            RepoScraperSkeletonRow()
                        }
                    }
                }

                loadError -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "Failed to load repository",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            PluginsWhitePillButton(
                                text = "Retry",
                                onClick = { loadRepo() }
                            )
                        }
                    }
                }

                filteredPlugins.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No scrapers available for $selectedCategory",
                            color = PluginsGlassTokens.TextTertiary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }

                else -> {
                    // Hairline-divided scraper rows sitting directly on background
                    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = rememberCenteredContentPadding(
                            maxContentWidth = Dimens.maxWideContentWidth,
                            baseStart = 20.dp,
                            baseEnd = 20.dp,
                            top = 8.dp,
                            bottom = 24.dp + navBarBottomInset,
                            includeRailClearance = false
                        )
                    ) {
                        items(filteredPlugins.distinctBy { it.id }, key = { it.id }) { plugin ->
                            val isInstalled = plugin.isInstalled
                            val isInstalling = plugin.isInstalling

                            RepoScraperRow(
                                plugin = plugin,
                                isInstalled = isInstalled,
                                isInstalling = isInstalling,
                                modifier = Modifier.animateItem(),
                                onRowClick = {
                                    if (isInstalled) {
                                        alreadyInstalledAlert = "Scraper Already Installed" to "\"${plugin.name}\" (v${repoPluginVersionLabel(plugin)}) is already installed on your device."
                                    } else {
                                        selectedPluginIdForSheet = plugin.id
                                    }
                                },
                                onInstallClick = {
                                    if (isInstalled) {
                                        alreadyInstalledAlert = "Scraper Already Installed" to "\"${plugin.name}\" (v${repoPluginVersionLabel(plugin)}) is already installed on your device."
                                    } else {
                                        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                        actions.installPlugin(plugin.id) { success ->
                                            toastMessage = if (success) "Installed ${plugin.name}" else "Failed to install ${plugin.name}"
                                        }
                                    }
                                },
                                onUninstallClick = { pluginToUninstall = plugin }
                            )

                            PluginsHairlineDivider(modifier = Modifier.padding(vertical = 12.dp))
                        }
                    }
                }
            }
        }

        // Glass Toast for feedback notifications
        PluginsGlassToast(
            message = toastMessage,
            onDismiss = { toastMessage = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .adaptiveHorizontalSafePadding(includeRailClearance = false)
                .padding(bottom = 16.dp)
        )
    }

    // Provider Details Modal Bottom Sheet
    plugins.firstOrNull { it.id == selectedPluginIdForSheet }?.let { plugin ->
        ProviderDetailSheet(
            plugin = plugin,
            isInstalled = plugin.isInstalled,
            isInstalling = plugin.isInstalling,
            isTesting = plugin.isTesting,
            health = plugin.health,
            onTest = { actions.testPlugin(plugin.id) },
            onInstall = {
                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                actions.installPlugin(plugin.id) { success ->
                    toastMessage = if (success) "Installed ${plugin.name}" else "Failed to install"
                }
            },
            onUninstall = {
                actions.uninstallPlugin(plugin.id) {
                    toastMessage = "Uninstalled ${plugin.name}"
                }
            },
            onDismiss = { selectedPluginIdForSheet = null },
            hazeState = repoHazeState
        )
    }

    // Modal: Already Installed Alert Dialog
    alreadyInstalledAlert?.let { (title, msg) ->
        com.tavro.ui.components.TavroGlassDialog(
            title = title,
            message = msg,
            confirmText = "Got it",
            dismissText = null,
            icon = Icons.Outlined.CheckCircle,
            onConfirm = { alreadyInstalledAlert = null },
            onDismiss = { alreadyInstalledAlert = null }
        )
    }

    // Modal: Uninstall Confirmation Dialog
    pluginToUninstall?.let { plugin ->
        PluginsSharedGlassDialog(
            title = "Uninstall ${plugin.name}?",
            message = "This provider will be removed from your stream aggregator and will no longer query for links.",
            confirmText = "Uninstall",
            dismissText = "Cancel",
            onConfirm = {
                pluginToUninstall = null
                actions.uninstallPlugin(plugin.id) {
                    toastMessage = "Uninstalled ${plugin.name}"
                }
            },
            onDismiss = { pluginToUninstall = null },
            itemPreview = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = plugin.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "v${repoPluginVersionLabel(plugin)}",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun RepoPluginsTopHeader(
    repoTitle: String,
    hostLabel: String,
    isInstallingAll: Boolean,
    totalPlugins: Int,
    uninstalledCount: Int,
    onBack: () -> Unit,
    onInstallAll: () -> Unit,
    onUpdateAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
            .widthIn(max = Dimens.maxWideContentWidth)
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PluginsGlassCircleButton(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            onClick = onBack,
            contentDescription = "Back"
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = repoTitle,
                style = TextStyle(
                    fontFamily = com.tavro.ui.theme.AppHeadingFontFamily,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hostLabel,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    color = PluginsGlassTokens.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isInstallingAll) {
            Box(
                modifier = Modifier.defaultMinSize(minHeight = Dimens.minTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(ShapeFull)
                        .background(TavroColors.SurfaceLow)
                        .border(
                            Dimens.HairlineWidth,
                            TavroColors.HairlineBorder,
                            ShapeFull
                        )
                        .padding(horizontal = Dimens.spacing12),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Text(
                            text = "Installing ${totalPlugins - uninstalledCount} of $totalPlugins",
                            style = AppTypography.labelMedium.copy(color = Color.White).tabularNumbers(),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else if (uninstalledCount > 0) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .pluginsPressable(scaleDown = 0.98f, onClick = onInstallAll),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(ShapeFull)
                        .background(Color.White)
                        .padding(horizontal = Dimens.spacing12),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Install all ($uninstalledCount)",
                        style = AppTypography.labelMedium.copy(
                            color = TavroColors.TextDark
                        ).tabularNumbers(),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        } else if (totalPlugins > 0) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .pluginsPressable(scaleDown = 0.98f, onClick = onUpdateAll),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(ShapeFull)
                        .background(TavroColors.SurfaceLow)
                        .border(
                            Dimens.HairlineWidth,
                            TavroColors.HairlineBorder,
                            ShapeFull
                        )
                        .padding(horizontal = Dimens.spacing12),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Update all",
                            style = AppTypography.labelMedium.copy(color = Color.White),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoPluginsCategoryBar(
    selectedCategory: String,
    pageBg: Color,
    onSelectCategory: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = Dimens.maxWideContentWidth)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.tavro.ui.settings.models.REPO_PLUGIN_CATEGORY_FILTERS.forEach { cat ->
                val isSelected = selectedCategory == cat
                val pillBg = if (isSelected) Color.White else PluginsGlassTokens.GlassFill
                val textColor = if (isSelected) PluginsGlassTokens.TextDark else Color.White.copy(alpha = 0.75f)

                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .pluginsPressable(scaleDown = 0.98f) { onSelectCategory(cat) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(PluginsGlassTokens.RadiusPill))
                            .background(pillBg)
                            .then(
                                if (!isSelected) Modifier.border(
                                    PluginsGlassTokens.HairlineWidth,
                                    PluginsGlassTokens.HairlineBorder,
                                    RoundedCornerShape(PluginsGlassTokens.RadiusPill)
                                ) else Modifier
                            )
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat,
                            color = textColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = AppFontFamily
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(24.dp)
                .height(34.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, pageBg)
                    )
                )
        )
    }
}

/**
 * Hairline-divided row sitting directly on background (no boxed card).
 */
@Composable
private fun RepoScraperRow(
    plugin: RepoPluginRow,
    isInstalled: Boolean,
    isInstalling: Boolean,
    onRowClick: () -> Unit,
    onInstallClick: () -> Unit,
    onUninstallClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pluginsPressable(scaleDown = 0.98f, onClick = onRowClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        Icon(
            imageVector = Icons.Outlined.Extension,
            contentDescription = null,
            tint = if (isInstalled) TavroColors.TextWhite96 else TavroColors.TextWhite45,
            modifier = Modifier.size(Dimens.iconM)
        )

        // Details
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
        ) {
            Text(
                text = plugin.name,
                style = AppTypography.bodyLarge.copy(
                    color = TavroColors.TextWhite96,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Meta line: "English — v1.0.0" + "Installed" badge if installed
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Text(
                    text = "English — v${repoPluginVersionLabel(plugin)}",
                    style = AppTypography.bodySmall.copy(
                        color = TavroColors.TextWhite54
                    ).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (isInstalled) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(PluginsGlassTokens.RadiusTiny))
                            .background(TavroColors.SurfaceLow)
                            .border(
                                Dimens.HairlineWidth,
                                TavroColors.HairlineBorder,
                                RoundedCornerShape(PluginsGlassTokens.RadiusTiny)
                            )
                            .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "Installed",
                                style = AppTypography.labelSmall.copy(
                                    color = TavroColors.TextWhite96,
                                    fontSize = 10.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (plugin.description.isNotBlank()) {
                Text(
                    text = plugin.description,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        color = PluginsGlassTokens.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Trailing Action Button (48dp touch targets)
        Crossfade(
            targetState = isInstalled to isInstalling,
            animationSpec = tween(durationMillis = 160),
            label = "scraperTrailingAction"
        ) { (installed, installing) ->
            if (installed) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .clip(CircleShape)
                        .pluginsPressable(scaleDown = 0.98f, onClick = onUninstallClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Uninstall",
                        tint = TavroColors.TextWhite45,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
            } else if (installing) {
                Box(
                    modifier = Modifier.size(Dimens.minTouchTarget),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pluginsRowGlass(shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .clip(CircleShape)
                        .pluginsPressable(scaleDown = 0.98f, onClick = onInstallClick),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = "Install",
                            tint = TavroColors.TextDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shimmer skeleton row for repository loading state.
 */
@Composable
private fun RepoScraperSkeletonRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(PluginsGlassTokens.RadiusIcon))
                .pluginsShimmer()
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 140.dp, height = 14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .pluginsShimmer()
            )
            Box(
                modifier = Modifier
                    .size(width = 90.dp, height = 10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .pluginsShimmer()
            )
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .pluginsShimmer()
        )
    }
}
