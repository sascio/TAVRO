// Expert DY round31 home-slot lane (sascio, 2026-12-31). Head 93772d2
// (PR #40 kmp/shared-integration, draft). Compile UNVERIFIED. UNWIRED:
// this feeds TavroAppShellSlots.home only when a caller composes it;
// entry install is NOT bound here (held), TavroApp()/ContentView are
// untouched, and no DI (S6a held), secret, GiftModels, StreamModels or
// draft_* reference is introduced. Census basis (DN APP-SLOTS-CENSUS):
// home has landed pieces only -- ContentRow (which itself composes the
// landed SectionHeader + rememberLocalizedCatalogHeader localizer) and
// TavroStickyHeaderBar -- but no screen assembly. CatalogRow is
// held-adjacent: rows are passed through opaquely to the landed
// ContentRow, NO field of CatalogRow/MediaItem is read here (no id,
// provider or title identity), LazyColumn keys are caller-resolved
// strings, and catalog dedupe (landed HomeCatalogDedupe, identity-
// reading) stays caller-side before rows are handed in. Hero /
// continue-watching / top-10 screen pieces have not landed, so they
// render through caller slots, never fabricated content.
package com.tavro.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.tavro.core.SectionLabelStyle
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem
import com.tavro.ui.components.ContentRow
import com.tavro.ui.components.EmptyState
import com.tavro.ui.components.ErrorState
import com.tavro.ui.components.TavroStickyHeaderBar
import com.tavro.ui.navigation.NavTab
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LiquidBackdropController
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.nav_home

/**
 * One caller-resolved home row: [key] is the caller's stable
 * LazyColumn identity for the row (this assembly never derives one
 * from the row itself), [row] is handed opaquely to the landed
 * [ContentRow], and [onSeeAllClick] forwards to its SectionHeader
 * see-all affordance (null hides it, matching ContentRow).
 */
data class HomeRowEntry(
    val key: String,
    val row: CatalogRow,
    val onSeeAllClick: (() -> Unit)? = null,
)

/** What the home body renders, resolved by [homeFeedState]. */
enum class HomeFeedState { LOADING, EMPTY, ERROR, CONTENT }

/**
 * Feed-state precedence, stale-while-revalidate: any caller content
 * (rows or a hero slot) wins over loading/error so a refresh or a
 * partial failure never blanks a populated home; with no content an
 * error outranks loading, and loading outranks empty.
 */
fun homeFeedState(
    isLoading: Boolean,
    errorMessage: String?,
    rowCount: Int,
    hasHero: Boolean,
): HomeFeedState = when {
    rowCount > 0 || hasHero -> HomeFeedState.CONTENT
    !errorMessage.isNullOrBlank() -> HomeFeedState.ERROR
    isLoading -> HomeFeedState.LOADING
    else -> HomeFeedState.EMPTY
}

/**
 * Header glass activation from scroll position: fully active once the
 * first item has scrolled past, otherwise the first item's offset as
 * a fraction of [thresholdPx]. Pure so the sticky header's
 * glassFraction seam is testable without composition.
 */
fun homeHeaderGlassFraction(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffsetPx: Int,
    thresholdPx: Int = 240,
): Float = when {
    firstVisibleItemIndex > 0 -> 1f
    thresholdPx <= 0 -> if (firstVisibleItemScrollOffsetPx > 0) 1f else 0f
    else -> (firstVisibleItemScrollOffsetPx.toFloat() / thresholdPx)
        .coerceIn(0f, 1f)
}

/**
 * First entry per caller key wins; later duplicates are dropped so a
 * caller key collision can never crash LazyColumn keying. Keys are
 * the only identity consulted -- row content is never inspected.
 */
fun <T> homeDedupeByCallerKey(
    entries: List<T>,
    key: (T) -> String,
): List<T> {
    val seen = HashSet<String>()
    return entries.filter { seen.add(key(it)) }
}

/**
 * Home slot content: landed sticky header (caller chrome) over a
 * lazy feed of landed [ContentRow]s, with loading/empty/error states
 * from landed components. All state and callbacks are caller-
 * resolved; scroll state may be hoisted via [listState] or is
 * remembered here, and it drives the header glass fraction.
 *
 * [headerContent] receives the header's floating-over-artwork flag;
 * null skips the header entirely (caller does its own chrome).
 * [pixelBannerKey]/[pixelBannerContent] forward to the landed header
 * exactly as it already expects them -- banner artwork stays caller-
 * resolved, default empty. [heroSlot] renders above the rows
 * (hero/continue-watching/top-10 when those land or via caller
 * composition); [footerSlot] renders after the last row.
 * [sectionLabelStyle] forwards to every ContentRow.
 */
@Composable
fun HomeSlotAssembly(
    modifier: Modifier = Modifier,
    rows: List<HomeRowEntry> = emptyList(),
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    onItemClick: (MediaItem) -> Unit = {},
    onItemLongClick: ((MediaItem) -> Unit)? = null,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    listState: LazyListState? = null,
    headerContent: (@Composable BoxScope.(isFloatingOverArtwork: Boolean) -> Unit)? = null,
    heroSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
    loadingSlot: (@Composable () -> Unit)? = null,
    emptyMessage: String = "Not wired yet",
    hazeState: HazeState? = null,
    liquidBackdropController: LiquidBackdropController? = null,
    pixelBannerKey: String? = null,
    pixelBannerContent: @Composable BoxScope.(String) -> Unit = {},
) {
    val feedListState = remember(listState) { listState ?: LazyListState() }
    val glassFraction by remember(feedListState) {
        derivedStateOf {
            homeHeaderGlassFraction(
                firstVisibleItemIndex = feedListState.firstVisibleItemIndex,
                firstVisibleItemScrollOffsetPx =
                    feedListState.firstVisibleItemScrollOffset,
            )
        }
    }
    val dedupedRows = remember(rows) {
        homeDedupeByCallerKey(rows) { it.key }
    }
    val feedState = homeFeedState(
        isLoading = isLoading,
        errorMessage = errorMessage,
        rowCount = dedupedRows.size,
        hasHero = heroSlot != null,
    )

    Column(modifier.fillMaxSize()) {
        if (headerContent != null) {
            TavroStickyHeaderBar(
                glassFraction = { glassFraction },
                hazeState = hazeState,
                liquidBackdropController = liquidBackdropController,
                pixelBannerKey = pixelBannerKey,
                pixelBannerContent = pixelBannerContent,
                content = headerContent,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (feedState) {
                HomeFeedState.CONTENT -> LazyColumn(
                    state = feedListState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (heroSlot != null) {
                        item(key = "home-hero", contentType = "home_hero") {
                            heroSlot()
                        }
                    }
                    items(
                        items = dedupedRows,
                        key = { it.key },
                        contentType = { "home_catalog_row" },
                    ) { entry ->
                        ContentRow(
                            row = entry.row,
                            onItemClick = onItemClick,
                            sectionLabelStyle = sectionLabelStyle,
                            onItemLongClick = onItemLongClick,
                            onSeeAllClick = entry.onSeeAllClick,
                        )
                    }
                    if (footerSlot != null) {
                        item(key = "home-footer", contentType = "home_footer") {
                            footerSlot()
                        }
                    }
                }
                HomeFeedState.LOADING -> {
                    val slot = loadingSlot
                    if (slot != null) {
                        slot()
                    } else {
                        Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                Modifier.padding(Dimens.spacing24),
                            )
                        }
                    }
                }
                HomeFeedState.ERROR -> {
                    val retry = onRetry
                    if (retry != null) {
                        ErrorState(
                            message = errorMessage.orEmpty(),
                            onRetry = retry,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        EmptyState(
                            title = stringResource(Res.string.nav_home),
                            message = errorMessage.orEmpty(),
                            modifier = Modifier.fillMaxSize(),
                            icon = NavTab.HOME.unselectedIcon,
                        )
                    }
                }
                HomeFeedState.EMPTY -> EmptyState(
                    title = stringResource(Res.string.nav_home),
                    message = emptyMessage,
                    modifier = Modifier.fillMaxSize(),
                    icon = NavTab.HOME.unselectedIcon,
                )
            }
        }
    }
}

/**
 * Feeder for the shell: `TavroAppShellSlots(home = homeShellSlot(...))`.
 * Constructing the slots/shell (and any entry install) stays with the
 * caller; this factory binds nothing by itself.
 */
fun homeShellSlot(
    modifier: Modifier = Modifier,
    rows: List<HomeRowEntry> = emptyList(),
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    onItemClick: (MediaItem) -> Unit = {},
    onItemLongClick: ((MediaItem) -> Unit)? = null,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    listState: LazyListState? = null,
    headerContent: (@Composable BoxScope.(isFloatingOverArtwork: Boolean) -> Unit)? = null,
    heroSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
    loadingSlot: (@Composable () -> Unit)? = null,
    emptyMessage: String = "Not wired yet",
    hazeState: HazeState? = null,
    liquidBackdropController: LiquidBackdropController? = null,
    pixelBannerKey: String? = null,
    pixelBannerContent: @Composable BoxScope.(String) -> Unit = {},
): @Composable () -> Unit = {
    HomeSlotAssembly(
        modifier = modifier,
        rows = rows,
        isLoading = isLoading,
        errorMessage = errorMessage,
        onRetry = onRetry,
        onItemClick = onItemClick,
        onItemLongClick = onItemLongClick,
        sectionLabelStyle = sectionLabelStyle,
        listState = listState,
        headerContent = headerContent,
        heroSlot = heroSlot,
        footerSlot = footerSlot,
        loadingSlot = loadingSlot,
        emptyMessage = emptyMessage,
        hazeState = hazeState,
        liquidBackdropController = liquidBackdropController,
        pixelBannerKey = pixelBannerKey,
        pixelBannerContent = pixelBannerContent,
    )
}
