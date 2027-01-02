// Expert DQ round30 library-slot lane (sascio, 2026-12-31). Head 8e76417
// (PR #40 kmp/shared-integration, draft). Compile UNVERIFIED. UNWIRED:
// this feeds TavroAppShellSlots.library only when a caller composes it;
// entry install is NOT bound here (held), TavroApp()/ContentView are
// untouched, and no DI (S6a held), secret, GiftModels, StreamModels or
// draft_* reference is introduced. Census basis (DN APP-SLOTS-CENSUS):
// DownloadsLedgerTab + PlaylistsTab landed as caller-resolved tabs and
// LibraryModels landed (3 sections), but the Saved tab itself has not
// landed (models only: LibraryItem/LibraryFilter/LibrarySortOrder), so
// Saved renders through a caller slot or an honest placeholder, never
// fabricated content. Identity/secret stay caller-side: download rows
// are passed through opaquely to the landed tab (no field of
// DownloadItem is read here), selection is plain ids, and every state
// value + callback below is caller-resolved.
package com.tavro.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tavro.data.repository.Playlist
import com.tavro.download.DownloadItem
import com.tavro.download.StorageStats
import com.tavro.ui.components.EmptyState
import com.tavro.ui.components.PlatformBackHandler
import com.tavro.ui.icons.TavroIcons
import com.tavro.ui.library.components.CreatePlaylistDialog
import com.tavro.ui.library.components.LibraryGlassPill
import com.tavro.ui.library.tabs.DownloadsLedgerTab
import com.tavro.ui.library.tabs.PlaylistsTab
import com.tavro.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState

/**
 * Caller-resolved downloads contract: exactly the state/callbacks the
 * landed [DownloadsLedgerTab] already requires, grouped so the shell
 * caller fills one value instead of ten loose parameters. The caller
 * owns the download list, storage stats and selection mode; this
 * assembly only forwards them. [onClearSelection], when supplied, is
 * bound to back while selection mode is active (Android actual; iOS/
 * JVM actuals are no-ops, matching PlatformBackHandler's contract).
 */
data class LibraryDownloadsContract(
    val downloads: List<DownloadItem> = emptyList(),
    val storageStats: StorageStats? = null,
    val isSelectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val onToggleSelect: (String) -> Unit = {},
    val onStartSelect: (String) -> Unit = {},
    val onPlayDownload: (DownloadItem) -> Unit = {},
    val onPauseDownload: (String) -> Unit = {},
    val onResumeDownload: (String) -> Unit = {},
    val onExploreClick: (() -> Unit)? = null,
    val onMediaClick: ((mediaId: String, isTv: Boolean, provider: String?) -> Unit)? = null,
    val onClearSelection: (() -> Unit)? = null,
    val listState: LazyListState? = null,
)

/**
 * Caller-resolved playlists contract for the landed [PlaylistsTab].
 * When [onConfirmCreatePlaylist] is supplied, the landed
 * [CreatePlaylistDialog] is composed by this assembly (existing titles
 * checked against [playlists]) and create taps open it; when it is
 * null, create taps go to [onCreatePlaylistClick] exactly as the tab
 * already expects. Deletion stays the tab's own confirm dialog plus
 * the caller's [onDeletePlaylist]; null disables long-press delete.
 */
data class LibraryPlaylistsContract(
    val playlists: List<Playlist> = emptyList(),
    val onSelectPlaylist: (Playlist) -> Unit = {},
    val onCreatePlaylistClick: () -> Unit = {},
    val onConfirmCreatePlaylist: ((String) -> Unit)? = null,
    val onDeletePlaylist: ((String) -> Unit)? = null,
    val gridState: LazyGridState? = null,
)

/**
 * Caller-resolved Saved contract. The Saved tab UI has not landed, so
 * the caller supplies the models-only state (items/filter/sort, all
 * landed types) plus [savedSlot] to render it; a null slot renders the
 * honest placeholder. No filter/sort state is owned here.
 */
data class LibrarySavedContract(
    val items: List<LibraryItem> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_ADDED,
    val savedSlot: (@Composable (
        items: List<LibraryItem>,
        filter: LibraryFilter,
        sortOrder: LibrarySortOrder,
    ) -> Unit)? = null,
    val placeholderMessage: String = "Not wired yet",
)

/**
 * Section for a deep-link [route], or null when the route names the
 * library root only (caller keeps its current/default section).
 * Mirrors NavigationCommon: "downloads" and "library" resolve to the
 * library tab; the section is the trailing segment when present.
 * Unknown segments never fabricate a section.
 */
fun librarySectionForRoute(route: String?): LibrarySection? {
    val segments = route
        ?.substringBefore('?')
        ?.trim()
        ?.trim('/')
        ?.lowercase()
        ?.split('/')
        ?.filter { it.isNotEmpty() }
        .orEmpty()
    return when (segments.lastOrNull()) {
        "downloads" -> LibrarySection.DOWNLOADS
        "saved" -> LibrarySection.SAVED
        "playlist", "playlists" -> LibrarySection.PLAYLIST
        else -> null
    }
}

/**
 * True when [section] renders only through a caller slot and [saved]
 * does not supply it. Downloads/Playlist have landed tabs, so only
 * Saved (models only, tab unlanded) can need a slot.
 */
fun librarySectionNeedsCallerSlot(
    section: LibrarySection,
    saved: LibrarySavedContract,
): Boolean = when (section) {
    LibrarySection.SAVED -> saved.savedSlot == null
    LibrarySection.DOWNLOADS, LibrarySection.PLAYLIST -> false
}

/** Sections that would show the placeholder with this [saved] contract. */
fun libraryPlaceholderSections(
    saved: LibrarySavedContract,
): List<LibrarySection> =
    LibrarySection.entries.filter { librarySectionNeedsCallerSlot(it, saved) }

/** Selection set after toggling [id]; never mutates the input. */
fun libraryToggleSelection(selectedIds: Set<String>, id: String): Set<String> =
    if (id in selectedIds) selectedIds - id else selectedIds + id

/**
 * Saved items in [sortOrder] (landed model semantics only): recently
 * added = timestamp descending, title = case-insensitive A-Z, release
 * date = year descending with unknown years last. Stable for ties.
 */
fun librarySortSavedItems(
    items: List<LibraryItem>,
    sortOrder: LibrarySortOrder,
): List<LibraryItem> = when (sortOrder) {
    LibrarySortOrder.RECENTLY_ADDED ->
        items.sortedByDescending { it.timestamp }
    LibrarySortOrder.TITLE ->
        items.sortedBy { it.title.lowercase() }
    LibrarySortOrder.RELEASE_DATE ->
        items.sortedWith(
            compareBy<LibraryItem> { it.year == null }
                .thenByDescending { it.year ?: Int.MIN_VALUE },
        )
}

/**
 * Library slot content: section selector (landed section labels) over
 * the two landed tabs, with Saved through its caller slot/placeholder.
 * Section state is hoisted ([selectedSection]/[onSectionSelected]) so
 * deep links and the shell stay caller-owned; scroll states may be
 * hoisted through the contracts or are remembered here. [headerSlot]/
 * [footerSlot] are optional caller chrome (e.g. title/search entry);
 * nothing identity- or secret-bearing is read or rendered here.
 */
@Composable
fun LibrarySlotAssembly(
    selectedSection: LibrarySection,
    onSectionSelected: (LibrarySection) -> Unit,
    modifier: Modifier = Modifier,
    downloads: LibraryDownloadsContract = LibraryDownloadsContract(),
    playlists: LibraryPlaylistsContract = LibraryPlaylistsContract(),
    saved: LibrarySavedContract = LibrarySavedContract(),
    headerSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
    hazeState: HazeState? = null,
) {
    val downloadsListState = remember(downloads.listState) {
        downloads.listState ?: LazyListState()
    }
    val playlistsGridState = remember(playlists.gridState) {
        playlists.gridState ?: LazyGridState()
    }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    PlatformBackHandler(
        enabled = downloads.isSelectionMode &&
            downloads.onClearSelection != null &&
            selectedSection == LibrarySection.DOWNLOADS,
    ) {
        downloads.onClearSelection?.invoke()
    }

    Column(modifier.fillMaxSize()) {
        headerSlot?.invoke()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = Dimens.spacing16,
                    vertical = Dimens.spacing12,
                ),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
        ) {
            LibrarySection.entries.forEach { section ->
                LibraryGlassPill(
                    text = section.label,
                    onClick = { onSectionSelected(section) },
                    isPrimary = section == selectedSection,
                    hazeState = hazeState,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSection) {
                LibrarySection.DOWNLOADS -> DownloadsLedgerTab(
                    downloads = downloads.downloads,
                    storageStats = downloads.storageStats,
                    isSelectionMode = downloads.isSelectionMode,
                    selectedIds = downloads.selectedIds,
                    onToggleSelect = downloads.onToggleSelect,
                    onStartSelect = downloads.onStartSelect,
                    onPlayDownload = downloads.onPlayDownload,
                    onPauseDownload = downloads.onPauseDownload,
                    onResumeDownload = downloads.onResumeDownload,
                    onExploreClick = downloads.onExploreClick,
                    listState = downloadsListState,
                    onMediaClick = downloads.onMediaClick,
                    modifier = Modifier.fillMaxSize(),
                    hazeState = hazeState,
                )
                LibrarySection.SAVED -> {
                    val slot = saved.savedSlot
                    if (slot != null) {
                        slot(
                            librarySortSavedItems(saved.items, saved.sortOrder),
                            saved.filter,
                            saved.sortOrder,
                        )
                    } else {
                        EmptyState(
                            title = LibrarySection.SAVED.label,
                            message = saved.placeholderMessage,
                            modifier = Modifier.fillMaxSize(),
                            icon = TavroIcons.Library.outlined,
                        )
                    }
                }
                LibrarySection.PLAYLIST -> PlaylistsTab(
                    playlists = playlists.playlists,
                    onSelectPlaylist = playlists.onSelectPlaylist,
                    onCreatePlaylistClick = {
                        if (playlists.onConfirmCreatePlaylist != null) {
                            showCreatePlaylist = true
                        } else {
                            playlists.onCreatePlaylistClick()
                        }
                    },
                    gridState = playlistsGridState,
                    onDeletePlaylist = playlists.onDeletePlaylist,
                    modifier = Modifier.fillMaxSize(),
                    hazeState = hazeState,
                )
            }
        }
        footerSlot?.invoke()
    }

    val onConfirmCreate = playlists.onConfirmCreatePlaylist
    if (showCreatePlaylist && onConfirmCreate != null) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onConfirm = { title ->
                showCreatePlaylist = false
                onConfirmCreate(title)
            },
            existingPlaylists = playlists.playlists,
            hazeState = hazeState,
        )
    }
}

/**
 * Feeder for the shell: `TavroAppShellSlots(library = libraryShellSlot(...))`.
 * Constructing the slots/shell (and any entry install) stays with the
 * caller; this factory binds nothing by itself.
 */
fun libraryShellSlot(
    selectedSection: LibrarySection,
    onSectionSelected: (LibrarySection) -> Unit,
    modifier: Modifier = Modifier,
    downloads: LibraryDownloadsContract = LibraryDownloadsContract(),
    playlists: LibraryPlaylistsContract = LibraryPlaylistsContract(),
    saved: LibrarySavedContract = LibrarySavedContract(),
    headerSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
    hazeState: HazeState? = null,
): @Composable () -> Unit = {
    LibrarySlotAssembly(
        selectedSection = selectedSection,
        onSectionSelected = onSectionSelected,
        modifier = modifier,
        downloads = downloads,
        playlists = playlists,
        saved = saved,
        headerSlot = headerSlot,
        footerSlot = footerSlot,
        hazeState = hazeState,
    )
}
