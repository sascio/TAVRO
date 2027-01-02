// Expert ES round35 saved-tab lane (sascio, 2026-12-31). Head 001caa6
// (PR #40 kmp/shared-integration, draft). Compile UNVERIFIED. UNWIRED:
// Saved tab UI assembly for the DQ LibrarySavedContract.savedSlot
// (items pre-sorted by librarySortSavedItems, filter/sort hoisted);
// savedTabSlot()/librarySavedTabContract() only build the slot value,
// nothing composes it until a caller does. Adapted from the shipped
// :app SavedWallTab (647L) onto landed commonMain parts
// (LibraryModels, LibrarySharedComponents, LibraryTokens,
// AppAsyncImage, theme motion/adaptive, CMP string resources).
// Caller seams carry NO identity: continue-watching is a caller slot
// (no PlaybackHistoryEntity/profile read here), downloads arrive as
// the SavedOfflineInfo projection (state + bytes only; no stream URL,
// headers, local path or account field is read), selection is plain
// ids, and every callback/state value is caller-resolved. Deltas vs
// :app: quietRecedeArtworkEffect is the held android RenderEffect part
// of ItemRemovalMotion, so artwork recede uses the landed frame's
// alpha/scale via graphicsLayer (blur/luma/saturation not bound);
// LocalContext/isLowEndHardware dropped with it; String.format ->
// landed formatOneDecimal; R.string -> Res.string (all present in
// composeResources). Held respected: GiftModels, StreamModels, entry
// install, DI S6a, secret migration, draft_* untouched.
package com.tavro.ui.library.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.MediaType
import com.tavro.download.DownloadState
import com.tavro.ui.components.AppAsyncImage
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.library.LibraryColors
import com.tavro.ui.library.LibraryFilter
import com.tavro.ui.library.LibraryItem
import com.tavro.ui.library.LibrarySavedContract
import com.tavro.ui.library.LibrarySortOrder
import com.tavro.ui.library.LibraryTypography
import com.tavro.ui.library.components.LibraryGlassDropdown
import com.tavro.ui.library.components.LibraryGlassIconTile
import com.tavro.ui.library.components.LibraryGlassPill
import com.tavro.ui.library.components.LibraryGlassToggle
import com.tavro.ui.library.components.LibraryProgressBar
import com.tavro.ui.library.components.SelectionIndicator
import com.tavro.ui.library.LibraryDimens
import com.tavro.ui.library.sanitizeTitle
import com.tavro.ui.platform.formatOneDecimal
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.ItemRemovalVisualState
import com.tavro.ui.theme.LocalNavigationLayout
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalWindowDimensions
import com.tavro.ui.theme.QuietRecedeMotionTokens
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.gpuStaggeredEntrance
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberAdaptiveHorizontalPadding
import com.tavro.ui.theme.rememberQuietRecedeFrame
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.library_empty_completed_subtitle
import tavro.generated.resources.library_empty_completed_title
import tavro.generated.resources.library_empty_favorites_subtitle
import tavro.generated.resources.library_empty_favorites_title
import tavro.generated.resources.library_empty_offline_subtitle
import tavro.generated.resources.library_empty_offline_title
import tavro.generated.resources.library_empty_saved_subtitle
import tavro.generated.resources.library_empty_saved_title
import tavro.generated.resources.library_empty_watchlist_subtitle
import tavro.generated.resources.library_empty_watchlist_title
import tavro.generated.resources.library_explore_titles
import tavro.generated.resources.library_filter_all
import tavro.generated.resources.library_filter_completed
import tavro.generated.resources.library_filter_favorites
import tavro.generated.resources.library_filter_watchlist
import tavro.generated.resources.library_offline_only
import tavro.generated.resources.library_type_movie

/**
 * Identity-free download projection for one saved item: only the
 * state/bytes the wall renders. The caller maps its download rows to
 * this; stream URLs, headers, paths and account data never enter.
 */
data class SavedOfflineInfo(
    val state: DownloadState? = null,
    val bytesDownloaded: Long = 0L,
) {
    val isCompleted: Boolean get() = state == DownloadState.COMPLETED
}

/**
 * Caller-resolved seams for [SavedWallTab]. Everything defaults to
 * inert so the DQ slot can bind before actions exist. Items arrive
 * pre-sorted (DQ) and pre-filtered by [LibraryFilter] (caller/VM);
 * this assembly owns only the offline-only display filter, exactly as
 * the shipped tab did. [continueWatchingSlot] renders the caller's
 * continue-watching card (identity/history stay caller-side);
 * [continueWatchingOfflineOk] is the caller's offline gate for it.
 */
data class SavedTabCallerContract(
    val offlineByKey: Map<String, SavedOfflineInfo> = emptyMap(),
    val isOfflineOnly: Boolean = false,
    val onToggleOfflineOnly: () -> Unit = {},
    val onSelectSortOrder: (LibrarySortOrder) -> Unit = {},
    val onSelectFilter: (LibraryFilter) -> Unit = {},
    val isSelectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val onToggleSelect: (String) -> Unit = {},
    val onStartSelect: (String) -> Unit = {},
    val onItemClick: (LibraryItem) -> Unit = {},
    val onExploreClick: (() -> Unit)? = null,
    val continueWatchingSlot: (@Composable () -> Unit)? = null,
    val continueWatchingOfflineOk: Boolean = true,
    val removalStates: Map<String, ItemRemovalVisualState> = emptyMap(),
    val gridState: LazyGridState? = null,
)

/** Category chips the shipped wall shows, in order. */
val savedFilterCategories: List<LibraryFilter> = listOf(
    LibraryFilter.ALL,
    LibraryFilter.WATCHLIST,
    LibraryFilter.FAVORITES,
    LibraryFilter.COMPLETED,
)

/** Offline projection for [item]: mediaId key first, then item id. */
fun savedOfflineInfoFor(
    item: LibraryItem,
    offlineByKey: Map<String, SavedOfflineInfo>,
): SavedOfflineInfo? = offlineByKey[item.mediaId] ?: offlineByKey[item.id]

/** Displayed items after the offline-only filter (order preserved). */
fun savedDisplayedItems(
    items: List<LibraryItem>,
    isOfflineOnly: Boolean,
    offlineByKey: Map<String, SavedOfflineInfo>,
): List<LibraryItem> =
    if (!isOfflineOnly) items
    else items.filter { savedOfflineInfoFor(it, offlineByKey)?.isCompleted == true }

/** Filter/sort rows show when there is anything to filter or undo. */
fun savedShowsFilterRows(
    itemsEmpty: Boolean,
    hasContinueWatching: Boolean,
    filter: LibraryFilter,
): Boolean = !itemsEmpty || hasContinueWatching || filter != LibraryFilter.ALL

enum class SavedEmptyKind { NONE, OFFLINE, WATCHLIST, FAVORITES, COMPLETED, SAVED }

/** Which empty state the wall shows; NONE while items are displayed. */
fun savedEmptyKind(
    isOfflineOnly: Boolean,
    displayedEmpty: Boolean,
    filter: LibraryFilter,
): SavedEmptyKind = when {
    !displayedEmpty -> SavedEmptyKind.NONE
    isOfflineOnly -> SavedEmptyKind.OFFLINE
    filter == LibraryFilter.WATCHLIST -> SavedEmptyKind.WATCHLIST
    filter == LibraryFilter.FAVORITES -> SavedEmptyKind.FAVORITES
    filter == LibraryFilter.COMPLETED -> SavedEmptyKind.COMPLETED
    else -> SavedEmptyKind.SAVED
}

/**
 * Poster sub-line (shipped semantics): TV = S/E (+ progress %), movie
 * = type label (+ year); completed download appends its size.
 */
fun savedPosterSubline(
    item: LibraryItem,
    movieLabel: String,
    offline: SavedOfflineInfo?,
): String = buildString {
    if (item.mediaType == MediaType.TV_SERIES) {
        append("S${item.seasonNumber ?: 1}:E${item.episodeNumber ?: 1}")
        if (item.progress > 0f) append(" · ${(item.progress * 100).toInt()}%")
    } else {
        append(movieLabel)
        if (item.year != null) append(" · ${item.year}")
    }
    if (offline?.isCompleted == true) {
        val gb = offline.bytesDownloaded / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) {
            append(" · ${formatOneDecimal(gb)} GB")
        } else if (offline.bytesDownloaded > 0) {
            append(" · ${offline.bytesDownloaded / (1024 * 1024)} MB")
        }
    }
}

/**
 * Saved wall: sort dropdown + offline-only toggle, category chips,
 * caller continue-watching slot, filter-aware empty states and the
 * 2:3 poster grid with selection/removal motion. Signature matches
 * the DQ savedSlot payload (items/filter/sortOrder) plus [caller].
 */
@Composable
fun SavedWallTab(
    items: List<LibraryItem>,
    filter: LibraryFilter,
    sortOrder: LibrarySortOrder,
    modifier: Modifier = Modifier,
    caller: SavedTabCallerContract = SavedTabCallerContract(),
    hazeState: HazeState? = null,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val revealedKeys = remember { mutableSetOf<Any>() }
    val reduceMotion = LocalReduceMotion.current
    val gridState = remember(caller.gridState) { caller.gridState ?: LazyGridState() }

    val displayedItems = remember(items, caller.isOfflineOnly, caller.offlineByKey) {
        savedDisplayedItems(items, caller.isOfflineOnly, caller.offlineByKey)
    }
    val hasContinue = caller.continueWatchingSlot != null &&
        (!caller.isOfflineOnly || caller.continueWatchingOfflineOk)
    val emptyKind = savedEmptyKind(caller.isOfflineOnly, displayedItems.isEmpty(), filter)

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    val gridColumns = windowDimensions.posterGridColumns(
        minItemWidth = 155.dp,
        gap = Dimens.spacing12,
        minCols = 2,
        maxCols = 6,
        reservedStartDp = navLayout.sideRailStartClearance,
    )

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(gridColumns),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        contentPadding = rememberAdaptiveHorizontalPadding(
            baseStart = windowDimensions.horizontalMargin,
            baseEnd = windowDimensions.horizontalMargin,
            top = Dimens.spacing8,
            bottom = navLayout.recommendedBottomContentPadding,
        ),
        modifier = modifier.fillMaxSize(),
    ) {
        if (savedShowsFilterRows(items.isEmpty(), caller.continueWatchingSlot != null, filter)) {
            item(key = "filter_row", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.spacing4),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val sortPairs = LibrarySortOrder.entries.map { it to stringResource(it.labelRes) }
                    val selectedSortLabel = sortPairs.firstOrNull { it.first == sortOrder }?.second
                        ?: sortOrder.label
                    LibraryGlassDropdown(
                        selectedLabel = selectedSortLabel,
                        options = sortPairs.map { it.second },
                        onSelect = { label ->
                            sortPairs.firstOrNull { it.second == label }?.first
                                ?.let(caller.onSelectSortOrder)
                        },
                        isExpanded = showSortMenu,
                        onToggleExpand = { showSortMenu = !showSortMenu },
                        onDismiss = { showSortMenu = false },
                        hazeState = null,
                    )
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Switch,
                                onClick = caller.onToggleOfflineOnly,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.library_offline_only),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.5.sp,
                                color = if (caller.isOfflineOnly) {
                                    LibraryColors.TextWhite
                                } else {
                                    TavroColors.TextWhite54
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing4))
                        LibraryGlassToggle(
                            checked = caller.isOfflineOnly,
                            onCheckedChange = { caller.onToggleOfflineOnly() },
                        )
                    }
                }
            }

            item(key = "category_filters_row", span = { GridItemSpan(maxLineSpan) }) {
                val labels = mapOf(
                    LibraryFilter.ALL to stringResource(Res.string.library_filter_all),
                    LibraryFilter.WATCHLIST to stringResource(Res.string.library_filter_watchlist),
                    LibraryFilter.FAVORITES to stringResource(Res.string.library_filter_favorites),
                    LibraryFilter.COMPLETED to stringResource(Res.string.library_filter_completed),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    savedFilterCategories.forEach { category ->
                        val isSelected = filter == category
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .pressable(
                                    scaleDown = TavroMotionTokens.PressScaleCompact,
                                    role = Role.Tab,
                                    onClick = { caller.onSelectFilter(category) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.background(Color.White)
                                        } else {
                                            Modifier
                                                .background(TavroColors.SurfaceSubtle)
                                                .border(
                                                    TavroGlassTokens.HairlineWidth,
                                                    TavroGlassTokens.HairlineBorder,
                                                    CircleShape,
                                                )
                                        },
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = labels[category] ?: category.label,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = if (isSelected) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        fontSize = 12.5.sp,
                                        color = if (isSelected) {
                                            TavroColors.TextDark
                                        } else {
                                            TavroColors.TextWhite72
                                        },
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (hasContinue) {
            item(key = "continue_watching_card", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (windowDimensions.isWideViewport) {
                        Alignment.Center
                    } else {
                        Alignment.CenterStart
                    },
                ) {
                    Box(modifier = Modifier.widthIn(max = 580.dp)) {
                        caller.continueWatchingSlot?.invoke()
                    }
                }
            }
        }

        if (emptyKind != SavedEmptyKind.NONE) {
            item(key = "empty_saved_state", span = { GridItemSpan(maxLineSpan) }) {
                val (emptyTitle, emptySubtitle) = when (emptyKind) {
                    SavedEmptyKind.OFFLINE ->
                        stringResource(Res.string.library_empty_offline_title) to
                            stringResource(Res.string.library_empty_offline_subtitle)
                    SavedEmptyKind.WATCHLIST ->
                        stringResource(Res.string.library_empty_watchlist_title) to
                            stringResource(Res.string.library_empty_watchlist_subtitle)
                    SavedEmptyKind.FAVORITES ->
                        stringResource(Res.string.library_empty_favorites_title) to
                            stringResource(Res.string.library_empty_favorites_subtitle)
                    SavedEmptyKind.COMPLETED ->
                        stringResource(Res.string.library_empty_completed_title) to
                            stringResource(Res.string.library_empty_completed_subtitle)
                    else ->
                        stringResource(Res.string.library_empty_saved_title) to
                            stringResource(Res.string.library_empty_saved_subtitle)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LibraryGlassIconTile(
                        icon = if (emptyKind == SavedEmptyKind.OFFLINE) {
                            Icons.Outlined.Download
                        } else {
                            LucideIcons.Bookmark
                        },
                        contentDescription = null,
                        size = Dimens.spacing48,
                        radius = 16.dp,
                        iconSize = Dimens.iconL,
                        hazeState = hazeState,
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                    Text(
                        text = emptyTitle,
                        style = LibraryTypography.title15,
                        color = LibraryColors.TextWhite,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Text(
                        text = emptySubtitle,
                        style = LibraryTypography.metadata11,
                        color = TavroColors.TextWhite54,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Dimens.spacing20),
                    )
                    if (caller.onExploreClick != null && filter == LibraryFilter.ALL &&
                        emptyKind != SavedEmptyKind.OFFLINE
                    ) {
                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                        LibraryGlassPill(
                            text = stringResource(Res.string.library_explore_titles),
                            onClick = caller.onExploreClick,
                            hazeState = hazeState,
                        )
                    }
                }
            }
        }

        itemsIndexed(items = displayedItems, key = { _, item -> item.id }) { index, item ->
            val visualState = caller.removalStates[item.id] ?: ItemRemovalVisualState.Idle
            Box(
                modifier = Modifier.animateItem(
                    fadeInSpec = null,
                    fadeOutSpec = null,
                    placementSpec = if (reduceMotion) {
                        QuietRecedeMotionTokens.ReduceMotionPlacementSpec
                    } else {
                        QuietRecedeMotionTokens.GridPlacementSpring
                    },
                ),
            ) {
                SavedPosterItem(
                    index = index,
                    item = item,
                    offline = savedOfflineInfoFor(item, caller.offlineByKey),
                    isSelectionMode = caller.isSelectionMode,
                    isSelected = item.id in caller.selectedIds,
                    visualState = visualState,
                    revealedKeys = revealedKeys,
                    onToggleSelect = { caller.onToggleSelect(item.id) },
                    onStartSelect = { caller.onStartSelect(item.id) },
                    onItemClick = { caller.onItemClick(item) },
                )
            }
        }
    }
}

/** Feeder for the DQ slot: `LibrarySavedContract(savedSlot = savedTabSlot(caller))`. */
fun savedTabSlot(
    caller: SavedTabCallerContract = SavedTabCallerContract(),
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
): @Composable (List<LibraryItem>, LibraryFilter, LibrarySortOrder) -> Unit =
    { items, filter, sortOrder ->
        SavedWallTab(
            items = items,
            filter = filter,
            sortOrder = sortOrder,
            modifier = modifier,
            caller = caller,
            hazeState = hazeState,
        )
    }

/** Whole DQ contract with the Saved wall bound; still unwired until composed. */
fun librarySavedTabContract(
    items: List<LibraryItem> = emptyList(),
    filter: LibraryFilter = LibraryFilter.ALL,
    sortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_ADDED,
    caller: SavedTabCallerContract = SavedTabCallerContract(),
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
): LibrarySavedContract = LibrarySavedContract(
    items = items,
    filter = filter,
    sortOrder = sortOrder,
    savedSlot = savedTabSlot(caller, modifier, hazeState),
)

/** Offline badge over the projection (mirrors landed OfflinePosterBadge states). */
@Composable
private fun SavedOfflineBadge(offline: SavedOfflineInfo?, modifier: Modifier = Modifier) {
    val state = offline?.state ?: return
    val a11yDesc = when (state) {
        DownloadState.QUEUED -> "Download queued"
        DownloadState.DOWNLOADING -> "Downloading"
        DownloadState.PAUSED -> "Download paused"
        DownloadState.COMPLETED -> "Downloaded and ready offline"
        DownloadState.FAILED -> "Download failed"
    }
    Box(
        modifier = modifier
            .size(LibraryDimens.badgeDiscSize)
            .clip(ShapeS)
            .background(TavroColors.SurfaceSubtle)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeS)
            .semantics { contentDescription = a11yDesc },
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            DownloadState.QUEUED -> Box(
                modifier = Modifier
                    .size(Dimens.iconS)
                    .clip(CircleShape)
                    .border(
                        TavroGlassTokens.HairlineWidth,
                        Color.White.copy(alpha = 0.45f),
                        CircleShape,
                    ),
            )
            DownloadState.DOWNLOADING -> CircularProgressIndicator(
                modifier = Modifier.size(Dimens.iconS),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.14f),
                strokeWidth = 1.5.dp,
                strokeCap = StrokeCap.Round,
            )
            DownloadState.PAUSED -> Icon(
                imageVector = LucideIcons.Pause,
                contentDescription = null,
                tint = TavroColors.TextWhite72,
                modifier = Modifier.size(Dimens.iconXS),
            )
            DownloadState.COMPLETED -> Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconS),
            )
            DownloadState.FAILED -> Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = TavroColors.TextWhite72,
                modifier = Modifier.size(Dimens.iconS),
            )
        }
    }
}

/**
 * Editorial poster item: 2:3 poster, hairline border, offline badge
 * top-right, selection indicator top-left, title/sub-line/progress.
 * Artwork recede = landed frame alpha/scale only (held blur unbound).
 */
@Composable
private fun SavedPosterItem(
    index: Int,
    item: LibraryItem,
    offline: SavedOfflineInfo?,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    visualState: ItemRemovalVisualState = ItemRemovalVisualState.Idle,
    revealedKeys: MutableSet<Any>,
    onToggleSelect: () -> Unit,
    onStartSelect: () -> Unit,
    onItemClick: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val recedeFrame = rememberQuietRecedeFrame(visualState = visualState)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(key = "saved_${item.id}", index = index, revealedKeys = revealedKeys)
            .pressable(
                enabled = visualState is ItemRemovalVisualState.Idle,
                scaleDown = TavroMotionTokens.PressScaleLarge,
                onClick = { if (isSelectionMode) onToggleSelect() else onItemClick() },
                onLongClick = { if (!isSelectionMode) onStartSelect() else onToggleSelect() },
            ),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(Dimens.posterAspectRatio)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (recedeFrame.isActive) {
                            Modifier.graphicsLayer {
                                alpha = recedeFrame.artworkAlpha
                                scaleX = recedeFrame.artworkScale
                                scaleY = recedeFrame.artworkScale
                            }
                        } else {
                            Modifier
                        },
                    )
                    .clip(ShapeS)
                    .background(LibraryColors.Surface),
            ) {
                AppAsyncImage(
                    model = item.posterUrl ?: item.backdropUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    titleForFallback = sanitizeTitle(item.title),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (recedeFrame.isActive) {
                            Modifier.graphicsLayer { alpha = recedeFrame.hairlineAlpha }
                        } else {
                            Modifier
                        },
                    )
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeS),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spacing8)
                    .then(
                        if (recedeFrame.isActive) {
                            Modifier.graphicsLayer { alpha = recedeFrame.badgeAlpha }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                SavedOfflineBadge(offline = offline)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isSelectionMode,
                enter = if (reduceMotion) {
                    fadeIn(snap())
                } else {
                    scaleIn(tween(160), initialScale = 0.85f) + fadeIn(tween(160))
                },
                exit = if (reduceMotion) {
                    fadeOut(snap())
                } else {
                    scaleOut(tween(85), targetScale = 0.85f) + fadeOut(tween(85))
                },
                modifier = Modifier.align(Alignment.TopStart).padding(Dimens.spacing8),
            ) {
                SelectionIndicator(isSelected = isSelected)
            }
        }

        Column(
            modifier = if (recedeFrame.isActive) {
                val driftPx = with(density) { recedeFrame.metadataOffsetYDpx.dp.toPx() }
                Modifier.graphicsLayer {
                    alpha = recedeFrame.metadataAlpha
                    translationY = driftPx
                }
            } else {
                Modifier
            },
        ) {
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Text(
                text = sanitizeTitle(item.title),
                style = LibraryTypography.title14,
                color = LibraryColors.TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(Dimens.spacing2))
            Text(
                text = savedPosterSubline(
                    item = item,
                    movieLabel = stringResource(Res.string.library_type_movie),
                    offline = offline,
                ),
                style = LibraryTypography.metadata11.tabularNumbers(),
                color = TavroColors.TextWhite54,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(Dimens.spacing4))
            LibraryProgressBar(
                progress = item.progress.coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
