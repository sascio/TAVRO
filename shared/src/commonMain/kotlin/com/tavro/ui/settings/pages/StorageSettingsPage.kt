// TAVRO storage settings slice (sascio, round24 CT): PR77 68c7dd0
// StorageSettingsPage.kt verbatim body, caller-resolved seam only —
// telemetry/prefs/backup state params (defaults = app view-model initials)
// and caller callbacks for every effect. Platform bind NAHI: no context,
// activity-result launchers, download/cache/backup engines, file or date
// formatting; the caller owns folder/export/import pickers, volume loading,
// cache clearing, backup export/inspect/restore and app restart, and feeds
// results back through params (volumes, backup state, unwritable-path
// warning, formatted date labels). Backup is identity/secret-adjacent, so
// only counts cross this seam (StorageSettingsModels); no profile, PIN,
// token or inspection payload is representable here. Compile UNVERIFIED
// (lead push + CI gate).
package com.tavro.ui.settings.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.components.LocalSnackbarController
import com.tavro.ui.settings.components.*
import com.tavro.ui.settings.models.StorageBackupSummary
import com.tavro.ui.settings.models.StorageBackupUiState
import com.tavro.ui.settings.models.StorageCacheBreakdown
import com.tavro.ui.settings.models.StorageCacheCategory
import com.tavro.ui.settings.models.StorageDownloadVolume
import com.tavro.ui.settings.models.formatStorageBytes
import com.tavro.ui.settings.models.formatStorageBytesSplit
import com.tavro.ui.settings.models.formatStorageDecimal
import com.tavro.ui.settings.models.storageCacheCategoryEntries
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.tabularNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Redesigned "Storage & cache" Settings Screen.
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("Storage & cache").
 * - Hero Telemetry Block: Large 38sp Medium readout on baseline with tabular figures (`tnum`).
 * - Thin 2dp horizontal progress bar (white 90% cache + white 38% config) with 3dp gap.
 * - Legend with 6dp solid circle and 6dp hollow ring.
 * - Open hairline-divided sections (CACHE MAINTENANCE, DOWNLOADS & OFFLINE STORAGE, CONFIGURATION BACKUP).
 * - Custom Glass Toggle (48x28dp) for Download over Wi-Fi only.
 * - Shared Glass Confirmation Dialog for cache clearing (white Cancel pill on left, glass Clear cache pill on right).
 * - Signature Synchronized Cache-Drain Animation: 550ms numeric countdown + 550ms 2dp bar drain + 400ms track release pulse.
 * - Reduce-motion fallback support.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    cacheSizeBytes: Long = 0L,
    cacheBreakdown: StorageCacheBreakdown = StorageCacheBreakdown(),
    clearingCategory: StorageCacheCategory? = null,
    autoCleanupEnabled: Boolean = true,
    maxCacheLimitMb: Int = 500,
    cacheRetentionDays: Int = 7,
    autoClearP2pOnExit: Boolean = true,
    lastAutoCleanTimestamp: Long = 0L,
    lastAutoCleanReclaimedBytes: Long = 0L,
    /** Caller-formatted last-auto-clean date label (platform date format stays caller-side). */
    lastAutoCleanLabel: String? = null,
    downloadsSizeBytes: Long = 0L,
    configSizeBytes: Long = 0L,
    customDownloadDir: String? = null,
    defaultDownloadDir: String = "",
    isCalculating: Boolean = true,
    isClearing: Boolean = false,
    wifiOnlyDownloads: Boolean = true,
    /** Caller-loaded volumes; request a load via [onRequestDownloadVolumes]. */
    availableDownloadVolumes: List<StorageDownloadVolume> = emptyList(),
    backupUiState: StorageBackupUiState = StorageBackupUiState.Idle,
    /** Caller-set when a picked folder is not writable; page shows the warning dialog. */
    unwritablePathWarning: String? = null,
    onAutoCleanupEnabledChange: (Boolean) -> Unit = {},
    onMaxCacheLimitMbChange: (Int) -> Unit = {},
    onCacheRetentionDaysChange: (Int) -> Unit = {},
    onAutoClearP2pOnExitChange: (Boolean) -> Unit = {},
    /** Suspends until the caller's cache clear finishes (drain animation awaits it). */
    onClearAllCache: suspend () -> Unit = {},
    /** Completion receives reclaimed bytes for the snackbar, as in the original. */
    onClearCacheCategory: (StorageCacheCategory, (Long) -> Unit) -> Unit = { _, _ -> },
    onWifiOnlyDownloadsChange: (Boolean) -> Unit = {},
    onCustomDownloadDirChange: (String?) -> Unit = {},
    /** Caller loads volumes into [availableDownloadVolumes] (async ok; dialog opens at once). */
    onRequestDownloadVolumes: () -> Unit = {},
    /** Caller owns the folder picker + writability check; reports via params above. */
    onBrowseDownloadFolder: () -> Unit = {},
    onDismissUnwritablePathWarning: () -> Unit = {},
    /** Caller owns the export picker + backup write (identity/secret stays caller-side). */
    onExportConfiguration: () -> Unit = {},
    /** Caller owns the import picker + inspection; reports via [backupUiState]. */
    onImportConfiguration: () -> Unit = {},
    /** Caller applies the inspection it retained; page only confirmed. */
    onConfirmRestore: () -> Unit = {},
    onDismissBackupState: () -> Unit = {},
    onRestartApp: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarController = LocalSnackbarController.current

    var showClearConfirmation by remember { mutableStateOf(false) }
    var showDownloadVolumeDialog by remember { mutableStateOf(false) }
    var isDrainAnimating by remember { mutableStateOf(false) }
    var startingDrainBytes by remember { mutableStateOf(0L) }

    val isExporting = backupUiState is StorageBackupUiState.Exporting
    val isImporting = backupUiState is StorageBackupUiState.Inspecting || backupUiState is StorageBackupUiState.Restoring

    // Handle snackbar notification for export completion
    LaunchedEffect(backupUiState) {
        val state = backupUiState
        if (state is StorageBackupUiState.ExportSuccess) {
            snackbarController.show(state.message)
            onDismissBackupState()
        }
    }

    // Animated float tracking the displayed byte size for the 550ms countdown roll-down
    val animatedByteSize = remember { Animatable(cacheSizeBytes.toFloat().coerceAtLeast(0f)) }

    // Pulse alpha sweep across the 2dp track upon drain completion
    val trackPulseAlpha = remember { Animatable(0f) }

    // Keep animatedByteSize in sync when not in the middle of clearing
    LaunchedEffect(cacheSizeBytes) {
        if (!isDrainAnimating && !isClearing) {
            animatedByteSize.snapTo(cacheSizeBytes.toFloat())
        }
    }

    val (currentNumeral, currentUnit) = remember(animatedByteSize.value, isDrainAnimating) {
        if (isDrainAnimating) {
            val v = animatedByteSize.value
            if (startingDrainBytes >= 1024L * 1024L * 1024L) {
                val gbs = maxOf(0f, v) / (1024f * 1024f * 1024f)
                val unit = if (v <= 0.001f) "MB" else "GB"
                formatStorageDecimal(gbs, 2) to unit
            } else {
                val mbs = maxOf(0f, v) / (1024f * 1024f)
                formatStorageDecimal(mbs, 2) to "MB"
            }
        } else {
            formatStorageBytesSplit(animatedByteSize.value.toLong().coerceAtLeast(0L))
        }
    }

    // Trigger the cache drain sequence
    fun triggerCacheClear() {
        showClearConfirmation = false
        isDrainAnimating = true
        startingDrainBytes = animatedByteSize.value.toLong()

        coroutineScope.launch {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}

            // Await actual IO file deletion
            onClearAllCache()

            if (reduceMotion) {
                // Immediate update for reduced motion
                animatedByteSize.snapTo(0f)
                isDrainAnimating = false
            } else {
                // Snappy 220ms cubic-bezier roll-down & bar drain
                val drainEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

                launch {
                    animatedByteSize.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220, easing = drainEasing)
                    )
                }

                delay(220L)

                // Track Release Pulse (200ms sweep shimmer)
                launch {
                    trackPulseAlpha.animateTo(
                        targetValue = 0.20f,
                        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                    )
                    trackPulseAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                    )
                }

                delay(200L)
                isDrainAnimating = false
            }

            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}

            snackbarController.show("Cache cleared successfully")
        }
    }

    SettingsScaffold(
        title = "Storage & cache",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Hero Telemetry Block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacing2, bottom = Dimens.spacing20)
                .drawBehind {
                    // 0.5dp white 14% hairline divider along bottom edge
                    drawLine(
                        color = TavroColors.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = Dimens.HairlineWidth.toPx()
                    )
                }
        ) {
            // Section label: "Local disk usage"
            Text(
                text = "Local disk usage",
                style = AppGlassTypography.sectionLabel.copy(color = TavroColors.TextWhite45)
            )

            Spacer(modifier = Modifier.height(Dimens.spacing8))

            // Typographic Readout Row on Baseline
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isCalculating && cacheSizeBytes == 0L) "—" else "$currentNumeral $currentUnit",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 38.sp,
                        lineHeight = 38.sp,
                        letterSpacing = (-1.14).sp,
                        fontFeatureSettings = "tnum",
                        color = Color.White
                    )
                )

                Text(
                    text = if (isCalculating && cacheSizeBytes == 0L) "Calculating..." else "Cached",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        lineHeight = 22.sp,
                        color = SettingsTokens.TextWhite54
                    ),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Thin 2dp Horizontal Progress Bar
            val currentCache = animatedByteSize.value.toLong().coerceAtLeast(0L)
            val totalBytesSum = maxOf(currentCache + downloadsSizeBytes + configSizeBytes, 1024L * 1024L * 64L).toFloat()
            val cacheFraction = (currentCache.toFloat() / totalBytesSum).coerceIn(0f, 0.70f)
            val downloadsFraction = (downloadsSizeBytes.toFloat() / totalBytesSum).coerceIn(0f, 0.70f)
            val configFraction = (configSizeBytes.toFloat() / totalBytesSum).coerceIn(0.04f, 0.25f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.spacing2)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gapPx = 3.dp.toPx()
                    val cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    var cursorX = 0f

                    if (cacheFraction > 0.005f) {
                        val w = (size.width * cacheFraction).coerceAtMost(size.width - cursorX)
                        if (w > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.90f),
                                topLeft = Offset(cursorX, 0f),
                                size = Size(w, size.height),
                                cornerRadius = cornerRadius
                            )
                            cursorX += w + gapPx
                        }
                    }

                    if (downloadsFraction > 0.005f && cursorX < size.width) {
                        val w = (size.width * downloadsFraction).coerceAtMost(size.width - cursorX)
                        if (w > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.60f),
                                topLeft = Offset(cursorX, 0f),
                                size = Size(w, size.height),
                                cornerRadius = cornerRadius
                            )
                            cursorX += w + gapPx
                        }
                    }

                    if (configFraction > 0f && cursorX < size.width) {
                        val w = (size.width * configFraction).coerceAtMost(size.width - cursorX)
                        if (w > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.38f),
                                topLeft = Offset(cursorX, 0f),
                                size = Size(w, size.height),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    if (trackPulseAlpha.value > 0.01f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = trackPulseAlpha.value),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = cornerRadius
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            // Legend Row
            val (dlNumeral, dlUnit) = remember(downloadsSizeBytes) { formatStorageBytesSplit(downloadsSizeBytes) }
            val (cfgNumeral, cfgUnit) = remember(configSizeBytes) { formatStorageBytesSplit(configSizeBytes) }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                // Item 1: Cache
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.90f))
                    )
                    Text(
                        text = "Cache $currentNumeral $currentUnit",
                        style = AppTypography.labelSmall.copy(
                            color = TavroColors.TextWhite54
                        ).tabularNumbers()
                    )
                }

                // Item 2: Downloads
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.60f))
                    )
                    Text(
                        text = "Downloads $dlNumeral $dlUnit",
                        style = AppTypography.labelSmall.copy(
                            color = TavroColors.TextWhite54
                        ).tabularNumbers()
                    )
                }

                // Item 3: Data & Config
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    )
                    Text(
                        text = "Config $cfgNumeral $cfgUnit",
                        style = AppTypography.labelSmall.copy(
                            color = TavroColors.TextWhite54
                        ).tabularNumbers()
                    )
                }
            }
        }

        val retentionOptions = remember {
            listOf(
                PopoverOption(3, "3 Days", "Aggressive cleanup for tight storage"),
                PopoverOption(7, "7 Days", "Recommended balance of speed and space"),
                PopoverOption(14, "14 Days", "Extended cache for recent posters"),
                PopoverOption(30, "30 Days", "Minimal pruning up to 1 month")
            )
        }
        val cacheLimitOptions = remember { listOf(250, 500, 1024, 2048) }

        // Section 1: Smart Auto-Cleanup & Cache Maintenance
        OpenSettingsSectionHeader(title = "Cache Maintenance")

        OpenSettingsToggleRow(
            title = "Automatic cache cleanup",
            subtitle = "Prunes expired video & P2P chunks automatically while keeping posters fast",
            checked = autoCleanupEnabled,
            onCheckedChange = { onAutoCleanupEnabledChange(it) },
            hazeState = hazeState
        )

        // Max Cache Limit Pill Selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Max cache limit",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            color = if (autoCleanupEnabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite42
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Evicts oldest P2P & stream chunks first when exceeded",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = SettingsTokens.TextWhite54
                        )
                    )
                }

                SettingsMetadataChip(
                    text = if (maxCacheLimitMb >= 1024) "${maxCacheLimitMb / 1024} GB" else "$maxCacheLimitMb MB",
                    hazeState = hazeState
                )
            }

            MonochromeSegmentedPillRow(
                options = cacheLimitOptions,
                selected = maxCacheLimitMb,
                onSelected = { onMaxCacheLimitMbChange(it) },
                hazeState = hazeState,
                labelProvider = { if (it >= 1024) "${it / 1024}G" else "${it}M" },
                isAllowed = { autoCleanupEnabled }
            )
        }

        OpenSettingsRow(
            title = "Auto-delete stale cache after",
            subtitle = if (lastAutoCleanTimestamp > 0L) {
                val (recNum, recUnit) = formatStorageBytesSplit(lastAutoCleanReclaimedBytes)
                "Last auto-clean: ${lastAutoCleanLabel ?: ""} ($recNum $recUnit freed)"
            } else {
                "Automatically expires unused video & P2P files"
            },
            enabled = autoCleanupEnabled,
            trailingContent = {
                FrostedGlassDropdown(
                    options = retentionOptions,
                    selected = cacheRetentionDays,
                    onSelected = { if (autoCleanupEnabled) onCacheRetentionDaysChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 230.dp
                )
            }
        )

        OpenSettingsToggleRow(
            title = "Auto-clear P2P cache on exit",
            subtitle = "Frees BitTorrent stream chunks right after leaving playback",
            checked = autoClearP2pOnExit,
            onCheckedChange = { onAutoClearP2pOnExitChange(it) },
            hazeState = hazeState
        )

        val isCacheEmpty = animatedByteSize.value <= 0f && !isDrainAnimating && !isCalculating
        OpenSettingsRow(
            title = "Clear all cache",
            subtitle = "Frees artwork, video buffers, P2P pieces & HTTP temp files",
            trailingContent = {
                val pillText = when {
                    isDrainAnimating || isClearing || isCalculating -> ""
                    isCacheEmpty -> "Cleared"
                    else -> "Clear all"
                }

                SettingsPillButton(
                    text = pillText,
                    onClick = {
                        if (!isCacheEmpty && !isDrainAnimating && !isCalculating) {
                            showClearConfirmation = true
                        }
                    },
                    isLoading = isDrainAnimating || isClearing || isCalculating,
                    enabled = !isCacheEmpty && !isDrainAnimating && !isCalculating,
                    hazeState = hazeState
                )
            }
        )

        // Section 1B: Cache Breakdown by User Category
        OpenSettingsSectionHeader(title = "Cache Breakdown")

        val categoryEntries = storageCacheCategoryEntries
        categoryEntries.forEach { (category, label, desc) ->
            val catBytes = cacheBreakdown.bytesFor(category)
            val (catNum, catUnit) = formatStorageBytesSplit(catBytes)
            val isCatClearing = clearingCategory == category
            val isCatEmpty = catBytes <= 0L && !isCatClearing && !isCalculating
            OpenSettingsRow(
                title = label,
                subtitle = "$desc — $catNum $catUnit",
                trailingContent = {
                    SettingsPillButton(
                        text = if (isCatClearing) "" else if (isCatEmpty) "Empty" else "Clear",
                        onClick = {
                            onClearCacheCategory(category) { reclaimed ->
                                val (rNum, rUnit) = formatStorageBytesSplit(reclaimed)
                                snackbarController.show("Cleared $label ($rNum $rUnit)")
                            }
                        },
                        isLoading = isCatClearing,
                        enabled = !isCatEmpty && !isCatClearing && !isClearing && !isCalculating,
                        hazeState = hazeState
                    )
                }
            )
        }

        // Section 2: Downloads & Offline Storage
        OpenSettingsSectionHeader(title = "Downloads & Offline Storage")

        OpenSettingsToggleRow(
            title = "Download over Wi-Fi only",
            subtitle = "Prevents downloading large media tracks over cellular data",
            checked = wifiOnlyDownloads,
            onCheckedChange = { onWifiOnlyDownloadsChange(it) },
            hazeState = hazeState
        )

        val isCustomDownloadDirSet = !customDownloadDir.isNullOrBlank()
        val displayDownloadDir = if (isCustomDownloadDirSet) customDownloadDir!! else defaultDownloadDir

        OpenSettingsRow(
            title = "Download directory",
            subtitle = if (isCustomDownloadDirSet) "Custom: $displayDownloadDir" else "Default: $displayDownloadDir",
            trailingContent = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    if (isCustomDownloadDirSet) {
                        SettingsPillButton(
                            text = "Reset",
                            onClick = {
                                onCustomDownloadDirChange(null)
                                snackbarController.show("Reset to default download location")
                            },
                            hazeState = hazeState
                        )
                    }
                    SettingsPillButton(
                        text = "Change",
                        onClick = {
                            onRequestDownloadVolumes()
                            showDownloadVolumeDialog = true
                        },
                        hazeState = hazeState
                    )
                }
            }
        )

        // Section 3: Configuration Backup
        OpenSettingsSectionHeader(title = "Configuration Backup")

        OpenSettingsRow(
            title = "Export configuration",
            subtitle = "Save preferences, user profiles, and repository configurations to JSON",
            enabled = !isExporting && !isImporting,
            onClick = {
                if (!isExporting && !isImporting) {
                    onExportConfiguration()
                }
            },
            trailingContent = {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 1.7.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )

        OpenSettingsRow(
            title = "Import configuration",
            subtitle = "Restore app layout, user profiles, and repository sources from backup file",
            enabled = !isImporting && !isExporting,
            onClick = {
                if (!isImporting && !isExporting) {
                    onImportConfiguration()
                }
            },
            trailingContent = {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 1.7.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )

        // Shared Glass Confirmation Dialog for Cache Clear
        if (showClearConfirmation) {
            TavroGlassDialog(
                title = "Clear all cache?",
                message = "This will free $currentNumeral $currentUnit of cached artwork, video buffers, P2P pieces, and temporary files. Your offline downloads and settings stay intact.",
                confirmText = "Clear all",
                dismissText = "Cancel",
                icon = Icons.Outlined.CleaningServices,
                onConfirm = { triggerCacheClear() },
                onDismiss = { showClearConfirmation = false }
            )
        }

        if (showDownloadVolumeDialog) {
            val activeDirPath = customDownloadDir ?: defaultDownloadDir
            TavroGlassDialog(
                title = "Download location",
                message = "Choose a verified app storage volume so direct, HLS, and torrent downloads save cleanly.",
                confirmText = "Browse Folder",
                dismissText = "Cancel",
                icon = Icons.Outlined.CheckCircleOutline,
                itemPreview = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableDownloadVolumes.forEach { volume ->
                            val isSelected = activeDirPath == volume.path ||
                                (customDownloadDir.isNullOrBlank() && volume.isDefault)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .clip(ShapeM)
                                    .background(
                                        if (isSelected) TavroColors.SurfaceHigh
                                        else TavroColors.SurfaceLow
                                    )
                                    .border(
                                        width = if (isSelected) Dimens.StrokeWidth else Dimens.HairlineWidth,
                                        color = if (isSelected) TavroColors.HairlineBorderBright
                                        else TavroColors.HairlineBorder,
                                        shape = ShapeM
                                    )
                                    .settingsPressable {
                                        val nextDir = if (volume.isDefault) null else volume.path
                                        onCustomDownloadDirChange(nextDir)
                                        showDownloadVolumeDialog = false
                                        snackbarController.show("Download storage set to ${volume.label}")
                                    }
                                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = volume.label,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
                                        )
                                    )
                                    Text(
                                        text = "${formatStorageBytes(volume.availableBytes)} free",
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 11.sp,
                                            color = SettingsTokens.TextWhite54,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircleOutline,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                onConfirm = {
                    showDownloadVolumeDialog = false
                    onBrowseDownloadFolder()
                },
                onDismiss = { showDownloadVolumeDialog = false }
            )
        }

        if (unwritablePathWarning != null) {
            TavroGlassDialog(
                title = "Folder not supported",
                message = "Android restricts direct file and torrent writes to \"$unwritablePathWarning\".\n\nPlease select an app storage volume (Internal Storage or SD Card) instead.",
                confirmText = "Choose App Storage",
                dismissText = "Dismiss",
                icon = Icons.Outlined.ErrorOutline,
                onConfirm = {
                    onDismissUnwritablePathWarning()
                    onRequestDownloadVolumes()
                    showDownloadVolumeDialog = true
                },
                onDismiss = { onDismissUnwritablePathWarning() }
            )
        }

        // Configuration Restore Confirmation Dialog with Glass Inspection Preview Card
        when (val state = backupUiState) {
            is StorageBackupUiState.ReadyToRestore -> {
                TavroGlassDialog(
                    title = "Restore configuration?",
                    message = "Restoring this backup will replace current settings, profiles, and repository configurations.",
                    confirmText = "Restore backup",
                    dismissText = "Cancel",
                    icon = Icons.Outlined.SettingsBackupRestore,
                    itemPreview = {
                        BackupInspectionPreviewCard(state.summary)
                    },
                    onConfirm = {
                        onConfirmRestore()
                    },
                    onDismiss = {
                        onDismissBackupState()
                    }
                )
            }
            is StorageBackupUiState.RestoreSuccess -> {
                TavroGlassDialog(
                    title = "Backup restored",
                    message = "Configuration has been restored successfully. Restart TAVRO now to apply all changes.",
                    confirmText = "Restart now",
                    dismissText = "Later",
                    icon = Icons.Outlined.CheckCircleOutline,
                    onConfirm = {
                        onRestartApp()
                    },
                    onDismiss = {
                        onDismissBackupState()
                    }
                )
            }
            is StorageBackupUiState.RestoreError -> {
                TavroGlassDialog(
                    title = "Restore failed",
                    message = state.message,
                    confirmText = "Dismiss",
                    dismissText = null,
                    icon = Icons.Outlined.ErrorOutline,
                    onConfirm = {
                        onDismissBackupState()
                    }
                )
            }
            is StorageBackupUiState.ExportError -> {
                TavroGlassDialog(
                    title = "Export failed",
                    message = state.message,
                    confirmText = "Dismiss",
                    dismissText = null,
                    icon = Icons.Outlined.ErrorOutline,
                    onConfirm = {
                        onDismissBackupState()
                    }
                )
            }
            else -> {}
        }
    }
}

/**
 * Editorial Frosted-Glass Card displaying metadata of a verified configuration snapshot before restore.
 */
@Composable
private fun BackupInspectionPreviewCard(summary: StorageBackupSummary?) {
    if (summary == null) return

    val formattedDate = summary.exportedAtLabel?.takeIf { it.isNotBlank() }
        ?: "Unknown date"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(TavroColors.SurfaceLow)
            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeM)
            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val headerTitle = if (!summary.deviceModel.isNullOrBlank()) {
                "Backup (${summary.deviceModel})"
            } else {
                "Backup snapshot"
            }
            Text(
                text = headerTitle,
                style = AppGlassTypography.sectionLabel.copy(color = TavroColors.TextWhite45),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(end = Dimens.spacing8)
            )
            Text(
                text = formattedDate,
                style = AppTypography.labelSmall.copy(color = TavroColors.TextWhite72).tabularNumbers()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BackupStatItem(label = "Settings", count = summary.preferencesCount)
            BackupStatItem(label = "Profiles", count = summary.profilesCount)
            BackupStatItem(label = "Sources", count = summary.repositoriesCount)
            BackupStatItem(label = "Addons", count = summary.addonsCount)
        }

        if (summary.playlistsCount > 0 || summary.savedContentCount > 0 || summary.historyCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BackupStatItem(label = "Playlists", count = summary.playlistsCount)
                BackupStatItem(label = "Saved", count = summary.savedContentCount)
                BackupStatItem(label = "History", count = summary.historyCount)
            }
        }
    }
}

@Composable
private fun BackupStatItem(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = AppTypography.titleSmall.copy(
                fontWeight = FontWeight.Medium,
                color = TavroColors.TextWhite96
            ).tabularNumbers()
        )
        Spacer(modifier = Modifier.height(Dimens.spacing2))
        Text(
            text = label,
            style = AppTypography.labelSmall.copy(
                color = TavroColors.TextWhite54
            )
        )
    }
}
