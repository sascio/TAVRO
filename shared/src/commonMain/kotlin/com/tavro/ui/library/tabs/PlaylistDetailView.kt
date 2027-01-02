// Expert GC round47 (sascio, 2026-12-31). Head b8e3e73 per task.
// Compile UNVERIFIED. UNWIRED staging assembly of shipped :app
// PlaylistDetailView (657L, FZ census slice #3) onto landed commonMain
// parts: Playlist/PlaylistItem models, PlaylistMosaic,
// LibrarySharedComponents (pill/icon-tile/hairline/progress),
// TavroGlassDialog, TavroStickyHeaderBar, AnchoredInWindowGlassPopup,
// HeaderGlassActionButton, theme tokens/motion, coil3, haze.
// Caller seams ONLY: history arrives as the identity-free
// PlaylistHistoryInfo projection keyed by mediaId (no
// PlaybackHistoryEntity id/profile/provider read), and every action
// (back/resume/download/play/delete/remove) is a hoisted callback.
// No repository, no getInstance, no VM, no navigation read here.
// Deltas vs shipped: BackHandler -> PlatformBackHandler (landed
// expect); LibraryGlassBack/OverflowButton are still absent in
// commonMain (Expert H held extraction), so private wrappers below
// reproduce shipped LibrarySharedComponents bodies verbatim over the
// now-landed HeaderGlassActionButton + liquidButtonIconMotion —
// delete the wrappers when that extraction lands. Strings: shipped
// file hardcodes English; 6 keys verified present in shared
// composeResources values/strings.xml and bound via Res.string
// (delete title/message, delete/remove/cancel actions, titles
// one/many — delete-message copy follows the resource/PlaylistsTab
// wording "cannot be recovered", shipped detail said "cannot be
// undone"); remaining shipped literals kept verbatim, missing keys
// listed in PLAYLIST-DETAIL-CONTRACT.md. Held respected: gifts,
// stream models, entry install/DI, secret side untouched.
package com.tavro.ui.library.tabs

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import com.tavro.ui.components.AnchoredInWindowGlassPopup
import com.tavro.ui.components.HeaderGlassActionButton
import com.tavro.ui.components.PlatformBackHandler
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.components.TavroStickyHeaderBar
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.library.LibraryColors
import com.tavro.ui.library.LibraryTypography
import com.tavro.ui.library.components.LibraryGlassIconTile
import com.tavro.ui.library.components.LibraryGlassPill
import com.tavro.ui.library.components.LibraryHairlineDivider
import com.tavro.ui.library.components.LibraryProgressBar
import com.tavro.ui.library.components.PlaylistMosaic
import com.tavro.ui.library.sanitizeTitle
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LiquidBackdropController
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalNavigationLayout
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalWindowDimensions
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroHeaderTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.animateHeaderVisibilityProgress
import com.tavro.ui.theme.gpuStaggeredEntrance
import com.tavro.ui.theme.headerMotionGraphics
import com.tavro.ui.theme.liquidBackdropSource
import com.tavro.ui.theme.liquidButtonIconMotion
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberActiveScreenLiquidBackdropController
import com.tavro.ui.theme.tabularNumbers
import com.tavro.ui.theme.tavroGlassCard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.action_cancel
import tavro.generated.resources.library_action_delete
import tavro.generated.resources.library_action_remove
import tavro.generated.resources.library_delete_playlist_message
import tavro.generated.resources.library_delete_playlist_title
import tavro.generated.resources.library_titles_many
import tavro.generated.resources.library_titles_one

/**
 * Identity-free history projection for one playlist item, keyed by
 * mediaId in the caller's map. Carries only what the detail rows
 * render; caller maps its own history rows into this shape.
 */
data class PlaylistHistoryInfo(
    val isCompleted: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null
)

/** Pure row derivation: progress bar, remaining label, sub-line. */
data class PlaylistRowState(
    val progress: Float,
    val hasProgress: Boolean,
    val remainingLabel: String,
    val subline: String
)

/** Shipped mosaic source: first 4 backdrop-or-poster urls, in order. */
fun playlistPosters(items: List<PlaylistItem>): List<String> =
    items.mapNotNull { it.backdropUrl ?: it.posterUrl }.take(4)

/** Shipped fallback runtime: 50m per series item, else duration/110m. */
fun playlistDefaultDurationMs(item: PlaylistItem): Long =
    if (item.isTvSeries) 50L * 60000L
    else (item.durationMinutes?.toLong() ?: 110L) * 60000L

fun playlistEffectiveDurationMs(item: PlaylistItem, history: PlaylistHistoryInfo?): Long =
    if (history != null && history.durationMs > 0L) history.durationMs
    else playlistDefaultDurationMs(item)

/** Shipped headline total: unfinished remainder + untouched runtime. */
fun playlistTotalRemainingMinutes(
    items: List<PlaylistItem>,
    historyMap: Map<String, PlaylistHistoryInfo>
): Int {
    var totalMinutes = 0
    for (item in items) {
        val history = historyMap[item.mediaId]
        if (history != null) {
            if (!history.isCompleted) {
                val remainingMs = (playlistEffectiveDurationMs(item, history) -
                    history.currentPositionMs).coerceAtLeast(0L)
                totalMinutes += (remainingMs / 60000).toInt()
            }
        } else {
            totalMinutes += if (item.isTvSeries) 50 else (item.durationMinutes ?: 110)
        }
    }
    return totalMinutes
}

/** Shipped headline format: "2h 5m left" / "2h left" / "45m left". */
fun formatPlaylistRemainingTime(totalRemainingMinutes: Int): String =
    if (totalRemainingMinutes >= 60) {
        val h = totalRemainingMinutes / 60
        val m = totalRemainingMinutes % 60
        if (m > 0) "${h}h ${m}m left" else "${h}h left"
    } else {
        "${totalRemainingMinutes}m left"
    }

/** Shipped resume gate; empty list is vacuously true (pill hidden). */
fun playlistAllCompleted(
    items: List<PlaylistItem>,
    historyMap: Map<String, PlaylistHistoryInfo>
): Boolean = items.all { historyMap[it.mediaId]?.isCompleted == true }

fun playlistResumeLabel(allCompleted: Boolean): String =
    if (allCompleted) "Replay all" else "Resume all"

/** Delete overflow shows only for user playlists with a callback. */
fun playlistCanDelete(playlist: Playlist, hasOnDeletePlaylist: Boolean): Boolean =
    !playlist.isSystem && hasOnDeletePlaylist

/** Long-press remove likewise; system playlists are read-only here. */
fun playlistCanRemoveItem(playlist: Playlist, hasOnRemoveItem: Boolean): Boolean =
    !playlist.isSystem && hasOnRemoveItem

/** Shipped StaggeredPlaylistRow derivation, verbatim thresholds. */
fun playlistRowState(item: PlaylistItem, history: PlaylistHistoryInfo?): PlaylistRowState {
    val effectiveDurationMs = playlistEffectiveDurationMs(item, history)
    val progress = if (history != null && effectiveDurationMs > 0L) {
        (history.currentPositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val hasProgress = history != null && !history.isCompleted &&
        (history.currentPositionMs > 5000L || progress > 0.02f)
    val remainingLabel = if (history != null && !history.isCompleted) {
        val remMs = (effectiveDurationMs - history.currentPositionMs).coerceAtLeast(0L)
        val remM = (remMs / 60000).toInt().coerceAtLeast(1)
        if (hasProgress) "${remM}m left" else "${remM}m"
    } else if (history?.isCompleted == true) {
        "Finished"
    } else {
        val fullM = if (item.isTvSeries) 50 else (item.durationMinutes ?: 110)
        "${fullM}m"
    }
    val subline = when {
        hasProgress && item.isTvSeries -> {
            val s = history?.seasonNumber ?: 1
            val e = history?.episodeNumber ?: 1
            "Continue · S$s E$e"
        }
        hasProgress -> "Continue"
        history?.isCompleted == true -> "Completed"
        else -> "Not started"
    }
    return PlaylistRowState(progress, hasProgress, remainingLabel, subline)
}

@Composable
fun PlaylistDetailView(
    playlist: Playlist,
    historyMap: Map<String, PlaylistHistoryInfo>,
    onBack: () -> Unit,
    onResumeAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onPlayItem: (PlaylistItem, PlaylistHistoryInfo?) -> Unit,
    onDeletePlaylist: ((String) -> Unit)? = null,
    onRemoveItem: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    liquidBackdropController: LiquidBackdropController? = null
) {
    PlatformBackHandler(onBack = onBack)

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var itemToRemove by remember { mutableStateOf<PlaylistItem?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val revealedKeys = remember(playlist.id) { mutableSetOf<Any>() }

    if (showDeleteConfirm) {
        TavroGlassDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = stringResource(Res.string.library_delete_playlist_title),
            message = stringResource(
                Res.string.library_delete_playlist_message,
                sanitizeTitle(playlist.title)
            ),
            confirmText = stringResource(Res.string.library_action_delete),
            dismissText = stringResource(Res.string.action_cancel),
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                showDeleteConfirm = false
                onDeletePlaylist?.invoke(playlist.id)
                onBack()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (itemToRemove != null) {
        val targetItem = itemToRemove!!
        TavroGlassDialog(
            onDismissRequest = { itemToRemove = null },
            title = "Remove from Playlist?",
            message = "Remove \"${sanitizeTitle(targetItem.title)}\" from this playlist?",
            confirmText = stringResource(Res.string.library_action_remove),
            dismissText = stringResource(Res.string.action_cancel),
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                val key = targetItem.uniqueKey
                itemToRemove = null
                onRemoveItem?.invoke(key)
            },
            onDismiss = { itemToRemove = null }
        )
    }

    val posters = remember(playlist.items) { playlistPosters(playlist.items) }
    val totalRemainingMinutes = remember(playlist.items, historyMap) {
        playlistTotalRemainingMinutes(playlist.items, historyMap)
    }
    val formattedRemainingTime = remember(totalRemainingMinutes) {
        formatPlaylistRemainingTime(totalRemainingMinutes)
    }

    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val glassStyle = LocalGlassStyle.current
    val playlistHazeState = rememberHazeState()
    val resolvedBackdropController = rememberActiveScreenLiquidBackdropController(
        sharedOverride = liquidBackdropController
    )
    val pageBg = if (isAmoled) TavroColors.AmoledBackground else TavroColors.Background
    val listState = rememberLazyListState()
    val scrollOffsetPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1000f
            else listState.firstVisibleItemScrollOffset.toFloat()
        }
    }
    val headerScrollFraction by remember {
        derivedStateOf {
            TavroHeaderTokens.scrollRevealFraction(
                scrollOffsetPx = scrollOffsetPx,
                distancePx = with(density) { TavroHeaderTokens.ScrollTransitionDistance.toPx() }
            )
        }
    }
    val isScrolled by remember {
        derivedStateOf { headerScrollFraction > 0.55f }
    }
    val titleVisibilityProgress = animateHeaderVisibilityProgress(
        visible = isScrolled,
        glassStyle = glassStyle,
        reduceMotion = reduceMotion
    )

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = playlistHazeState)
                .liquidBackdropSource(resolvedBackdropController, active = resolvedBackdropController != null)
                .background(pageBg)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navLayout.recommendedBottomContentPadding)
            ) {
                // 1. Full-width Hero Collage header
                item(key = "playlist_hero_mosaic") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (windowDimensions.isCompactHeight) 116.dp else 156.dp)
                    ) {
                        PlaylistMosaic(
                            posters = posters,
                            cornerRadius = 0.dp,
                            overlayAlpha = 0.75f,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.spacing72)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, pageBg)
                                    )
                                )
                        )
                    }
                }

                // 2. Headline Block & Action Row
                item(key = "playlist_caption") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveHorizontalSafePadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = Dimens.maxWideContentWidth)
                                .fillMaxWidth()
                                .padding(
                                    horizontal = windowDimensions.horizontalMargin,
                                    vertical = Dimens.spacing12
                                )
                        ) {
                            Text(
                                text = sanitizeTitle(playlist.title),
                                style = LibraryTypography.pageHeadline,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            val countText = if (playlist.items.size == 1) {
                                stringResource(Res.string.library_titles_one)
                            } else {
                                stringResource(Res.string.library_titles_many, playlist.items.size)
                            }
                            val metaLine = if (playlist.items.isNotEmpty()) {
                                "$countText · $formattedRemainingTime"
                            } else countText
                            Text(
                                text = metaLine,
                                style = LibraryTypography.metadata11.tabularNumbers(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (playlist.items.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(Dimens.spacing16))
                                val allCompleted = remember(playlist.items, historyMap) {
                                    playlistAllCompleted(playlist.items, historyMap)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LibraryGlassPill(
                                        text = playlistResumeLabel(allCompleted),
                                        icon = LucideIcons.Play,
                                        isPrimary = true,
                                        onClick = onResumeAll,
                                        hazeState = null
                                    )
                                    LibraryGlassPill(
                                        text = "Download all",
                                        icon = Icons.Outlined.Download,
                                        isPrimary = false,
                                        onClick = onDownloadAll,
                                        hazeState = null
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                            LibraryHairlineDivider()
                        }
                    }
                }

                // 3. Empty state or Continuity Rows
                if (playlist.items.isEmpty()) {
                    item(key = "playlist_empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            LibraryGlassIconTile(
                                icon = Icons.Outlined.VideoLibrary,
                                contentDescription = null,
                                size = Dimens.spacing48,
                                radius = 16.dp,
                                iconSize = Dimens.iconL,
                                hazeState = null
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                            Text(
                                text = "This playlist is empty",
                                style = LibraryTypography.title15,
                                color = LibraryColors.TextWhite
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            Text(
                                text = "Add movies or series from any details screen.",
                                style = LibraryTypography.metadata11,
                                color = TavroColors.TextWhite54,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = playlist.items,
                        key = { _, item -> "detail_item_${item.uniqueKey}" }
                    ) { index, item ->
                        val history = historyMap[item.mediaId]
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .adaptiveHorizontalSafePadding(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = Dimens.maxWideContentWidth)
                                    .fillMaxWidth()
                            ) {
                                StaggeredPlaylistRow(
                                    index = index,
                                    item = item,
                                    history = history,
                                    revealedKeys = revealedKeys,
                                    onClick = { onPlayItem(item, history) },
                                    onLongClick = if (
                                        playlistCanRemoveItem(playlist, onRemoveItem != null)
                                    ) {
                                        { itemToRemove = item }
                                    } else null
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pinned Sticky Header matching Home Header frosted/liquid tokens
        TavroStickyHeaderBar(
            modifier = Modifier.align(Alignment.TopCenter),
            visible = true,
            glassFraction = { headerScrollFraction },
            hazeState = playlistHazeState,
            liquidBackdropController = resolvedBackdropController,
            showArtworkScrim = true,
            horizontalBasePadding = Dimens.spacing12
        ) { isFloatingOverArtwork ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistGlassBackButton(
                    onClick = onBack,
                    hazeState = playlistHazeState,
                    floatingOverArtwork = isFloatingOverArtwork
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Dimens.spacing12)
                        .headerMotionGraphics(
                            progress = titleVisibilityProgress,
                            isAppearing = isScrolled,
                            glassStyle = glassStyle,
                            reduceMotion = reduceMotion
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isScrolled || titleVisibilityProgress > 0.01f) {
                        Text(
                            text = sanitizeTitle(playlist.title),
                            style = LibraryTypography.title15,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (playlistCanDelete(playlist, onDeletePlaylist != null)) {
                    var overflowBounds by remember { mutableStateOf<Rect?>(null) }
                    Box(modifier = Modifier.onGloballyPositioned { overflowBounds = it.boundsInRoot() }) {
                        PlaylistGlassOverflowButton(
                            onClick = { showOverflowMenu = true },
                            hazeState = playlistHazeState,
                            floatingOverArtwork = isFloatingOverArtwork
                        )

                        val popupDensity = LocalDensity.current
                        AnchoredInWindowGlassPopup(
                            overlayKey = "playlist_overflow_menu",
                            visible = showOverflowMenu,
                            triggerBoundsInRoot = overflowBounds,
                            alignment = Alignment.TopEnd,
                            verticalOffsetPx = with(popupDensity) {
                                Dimens.minTouchTarget.roundToPx()
                            },
                            onDismissRequest = { showOverflowMenu = false }
                        ) { inWindowHaze ->
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 180.dp)
                                    .tavroGlassCard(
                                        shape = ShapeM,
                                        hazeState = inWindowHaze ?: playlistHazeState,
                                        isAmoled = isAmoled,
                                        useSpecularBrush = true
                                    )
                                    .pressable(
                                        scaleDown = 0.98f,
                                        role = Role.Button,
                                        onClickLabel = "Delete playlist",
                                        onClick = {
                                            showOverflowMenu = false
                                            showDeleteConfirm = true
                                        }
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = TavroColors.DestructiveText,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                                Text(
                                    text = "Delete playlist",
                                    style = LibraryTypography.metadata11.copy(
                                        fontSize = 13.sp,
                                        color = TavroColors.DestructiveText
                                    )
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(Dimens.minTouchTarget))
                }
            }
        }
    }
}

/**
 * Shipped LibraryGlassBackButton body, private until the held
 * LibrarySharedComponents extraction lands in commonMain.
 */
@Composable
private fun PlaylistGlassBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    floatingOverArtwork: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = "Go back",
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = floatingOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion
    ) { pressProgress ->
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = "Back",
            tint = Color.White,
            modifier = Modifier
                .size(Dimens.iconM)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    nudgeX = (-2).dp,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}

/** Shipped LibraryGlassOverflowButton body; see back button note. */
@Composable
private fun PlaylistGlassOverflowButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    floatingOverArtwork: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = "More options",
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = floatingOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion
    ) { pressProgress ->
        Icon(
            imageVector = Icons.Outlined.MoreVert,
            contentDescription = "More options",
            tint = Color.White,
            modifier = Modifier
                .size(Dimens.iconM)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}

/**
 * Editorial playlist row with GPU-only entrance, tabular remaining
 * time, and 68dp+ touch row. Shipped body; derivation hoisted to
 * [playlistRowState] for tests.
 */
@Composable
private fun StaggeredPlaylistRow(
    index: Int,
    item: PlaylistItem,
    history: PlaylistHistoryInfo?,
    revealedKeys: MutableSet<Any>,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val state = playlistRowState(item, history)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(
                key = "pl_row_${item.uniqueKey}",
                index = index,
                revealedKeys = revealedKeys
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .pressable(
                    scaleDown = TavroMotionTokens.PressScaleLarge,
                    role = Role.Button,
                    onLongClick = onLongClick,
                    onClick = onClick
                )
                .padding(horizontal = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 56.dp)
                    .clip(ShapeS)
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeS)
                    .background(LibraryColors.Surface)
            ) {
                val posterUrl = item.posterUrl ?: item.backdropUrl
                if (!posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = sanitizeTitle(item.title),
                    style = LibraryTypography.title15,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = state.subline,
                    style = LibraryTypography.metadata11.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                LibraryProgressBar(
                    progress = if (state.hasProgress) state.progress else 0f,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Text(
                text = state.remainingLabel,
                style = LibraryTypography.metadata11.tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = 68.dp, end = Dimens.spacing16)
        )
    }
}
