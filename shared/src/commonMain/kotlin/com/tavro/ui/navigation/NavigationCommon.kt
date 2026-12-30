// Extracted common subset of excluded FloatingNavbar.kt (NavTab/PRIMARY_PILL_TABS/
// normalizeNavTabRoute/LocalNavbarHazeState, lines 149-188) and AppNavHost.kt
// (LocalNavbarVisible line 84; scroll-visibility helpers lines 123-312).
// FloatingNavbar/AppNavHost stay out (android Paint/BlurMaskFilter, ProfileAvatarImage,
// GlassOverlayHost, screens, LocalContext/getInstance, java.net, no navigation-compose dep).
// When those land, their duplicate declarations MUST be deleted (this file is canonical).
// Res package corrected tavro.shared.generated -> tavro.generated (packageOfResClass)
// + 5 nav_* accessor imports added. Compile/device UNVERIFIED (sascio, local staging).
package com.tavro.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.tavro.ui.icons.NavIconSet
import com.tavro.ui.icons.TavroIcons
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.distinctUntilChanged
import tavro.generated.resources.Res
import tavro.generated.resources.nav_discover
import tavro.generated.resources.nav_home
import tavro.generated.resources.nav_library
import tavro.generated.resources.nav_profile
import tavro.generated.resources.nav_search

enum class NavTab(
    val route: String,
    val labelRes: org.jetbrains.compose.resources.StringResource,
    val iconSet: NavIconSet
) {
    HOME("home", Res.string.nav_home, TavroIcons.Home),
    SEARCH("search", Res.string.nav_search, TavroIcons.Search),
    DISCOVER("recommender", Res.string.nav_discover, TavroIcons.Discover),
    LIBRARY("library", Res.string.nav_library, TavroIcons.Library),
    PROFILE("profile", Res.string.nav_profile, TavroIcons.Profile);

    val selectedIcon: ImageVector get() = iconSet.filled
    val unselectedIcon: ImageVector get() = iconSet.outlined
}

val PRIMARY_PILL_TABS: List<NavTab> = listOf(
    NavTab.HOME,
    NavTab.SEARCH,
    NavTab.DISCOVER,
    NavTab.LIBRARY
)

/**
 * Normalizes a navigation route for matching against [NavTab] items.
 * Strips query parameters from '?' onward, trims path slashes, and resolves route aliases & subpaths.
 */
fun normalizeNavTabRoute(route: String?): String {
    if (route.isNullOrBlank()) return NavTab.HOME.route
    val base = route.substringBefore('?').trim().trim('/')
    return when {
        base == "recommender" || base.startsWith("recommender/") -> NavTab.DISCOVER.route
        base == "settings" || base.startsWith("settings/") || base == "profile" || base.startsWith("profile/") -> NavTab.PROFILE.route
        base == "downloads" || base.startsWith("downloads/") || base == "library" || base.startsWith("library/") -> NavTab.LIBRARY.route
        base == "search" || base.startsWith("search/") -> NavTab.SEARCH.route
        base == "home" || base.startsWith("home/") -> NavTab.HOME.route
        else -> base
    }
}

val LocalNavbarHazeState = compositionLocalOf<HazeState?> { null }

val LocalNavbarVisible = compositionLocalOf { mutableStateOf(true) }

internal fun computeScrollDelta(
    currentIndex: Int,
    currentOffset: Int,
    previousIndex: Int,
    previousOffset: Int,
    itemDimension: Int,
    thresholdPx: Float
): Float {
    return if (currentIndex > previousIndex) {
        val estimatedPassed = (currentIndex - previousIndex) * itemDimension - previousOffset + currentOffset
        maxOf(thresholdPx, estimatedPassed.toFloat())
    } else if (currentIndex < previousIndex) {
        val estimatedPassed = (currentIndex - previousIndex) * itemDimension - previousOffset + currentOffset
        minOf(-thresholdPx, estimatedPassed.toFloat())
    } else {
        (currentOffset - previousOffset).toFloat()
    }
}

/**
 * Accumulates directional scroll deltas against a threshold before requesting navbar visibility changes.
 * Direction reversals immediately reset opposing accumulation, preventing flutter and jitter.
 */
internal class ScrollDirectionAccumulator(val thresholdPx: Float) {
    var accumulatedScroll = 0f
        private set

    /**
     * Updates the accumulator with [delta].
     * Returns true if navbar should show, false if navbar should hide, or null if threshold not reached.
     */
    fun onDelta(delta: Float): Boolean? {
        if (delta > 0f) {
            if (accumulatedScroll < 0f) {
                accumulatedScroll = 0f
            }
            accumulatedScroll += delta
            if (accumulatedScroll >= thresholdPx) {
                accumulatedScroll = 0f
                return false
            }
        } else if (delta < 0f) {
            if (accumulatedScroll > 0f) {
                accumulatedScroll = 0f
            }
            accumulatedScroll += delta
            if (accumulatedScroll <= -thresholdPx) {
                accumulatedScroll = 0f
                return true
            }
        }
        return null
    }

    fun reset() {
        accumulatedScroll = 0f
    }
}

private data class NavbarScrollSnapshot(
    val index: Int,
    val offset: Int,
    val isScrollInProgress: Boolean
)

/**
 * Resolves navbar visibility change for a scroll-state emission:
 * - Always reveals the navbar near the top of content (including programmatic scroll-to-top).
 * - Ignores passive layout/data shifts while [isScrollInProgress] is false so async prepends
 *   (such as Search recent history loading above index 0) never hide the navbar.
 * - Accumulates genuine user drag/fling deltas when [isScrollInProgress] is true.
 */
internal fun resolveNavbarScrollStep(
    currentIndex: Int,
    currentOffset: Int,
    previousIndex: Int,
    previousOffset: Int,
    isScrollInProgress: Boolean,
    itemDimension: Int,
    thresholdPx: Float,
    accumulator: ScrollDirectionAccumulator
): Boolean? {
    val isNearTop = currentIndex == 0 && currentOffset < thresholdPx
    if (isNearTop) {
        accumulator.reset()
        return true
    }
    if (!isScrollInProgress) {
        accumulator.reset()
        return null
    }
    val delta = computeScrollDelta(
        currentIndex = currentIndex,
        currentOffset = currentOffset,
        previousIndex = previousIndex,
        previousOffset = previousOffset,
        itemDimension = itemDimension,
        thresholdPx = thresholdPx
    )
    return accumulator.onDelta(delta)
}

@Composable
fun ObserveScrollForNavbar(lazyListState: androidx.compose.foundation.lazy.LazyListState) {
    // Side navigation rail occupies a dedicated edge gutter and must remain accessible during scroll.
    if (com.tavro.ui.theme.LocalNavigationLayout.current.hasSideRail) return

    val navbarVisible = LocalNavbarVisible.current
    val thresholdPx = with(LocalDensity.current) { 28.dp.toPx() }

    LaunchedEffect(lazyListState, thresholdPx) {
        var previousIndex = lazyListState.firstVisibleItemIndex
        var previousOffset = lazyListState.firstVisibleItemScrollOffset
        val accumulator = ScrollDirectionAccumulator(thresholdPx)

        snapshotFlow {
            NavbarScrollSnapshot(
                index = lazyListState.firstVisibleItemIndex,
                offset = lazyListState.firstVisibleItemScrollOffset,
                isScrollInProgress = lazyListState.isScrollInProgress
            )
        }
            .distinctUntilChanged()
            .collect { (currentIndex, currentOffset, isScrolling) ->
                val itemSize = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: thresholdPx.toInt()
                val visibilityChange = resolveNavbarScrollStep(
                    currentIndex = currentIndex,
                    currentOffset = currentOffset,
                    previousIndex = previousIndex,
                    previousOffset = previousOffset,
                    isScrollInProgress = isScrolling,
                    itemDimension = itemSize,
                    thresholdPx = thresholdPx,
                    accumulator = accumulator
                )

                previousIndex = currentIndex
                previousOffset = currentOffset

                if (visibilityChange != null) {
                    navbarVisible.value = visibilityChange
                }
            }
    }
}

@Composable
fun ObserveScrollForNavbar(gridState: androidx.compose.foundation.lazy.grid.LazyGridState) {
    // Side navigation rail occupies a dedicated edge gutter and must remain accessible during scroll.
    if (com.tavro.ui.theme.LocalNavigationLayout.current.hasSideRail) return

    val navbarVisible = LocalNavbarVisible.current
    val thresholdPx = with(LocalDensity.current) { 28.dp.toPx() }

    LaunchedEffect(gridState, thresholdPx) {
        var previousIndex = gridState.firstVisibleItemIndex
        var previousOffset = gridState.firstVisibleItemScrollOffset
        val accumulator = ScrollDirectionAccumulator(thresholdPx)

        snapshotFlow {
            NavbarScrollSnapshot(
                index = gridState.firstVisibleItemIndex,
                offset = gridState.firstVisibleItemScrollOffset,
                isScrollInProgress = gridState.isScrollInProgress
            )
        }
            .distinctUntilChanged()
            .collect { (currentIndex, currentOffset, isScrolling) ->
                val itemHeight = gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: thresholdPx.toInt()
                val visibilityChange = resolveNavbarScrollStep(
                    currentIndex = currentIndex,
                    currentOffset = currentOffset,
                    previousIndex = previousIndex,
                    previousOffset = previousOffset,
                    isScrollInProgress = isScrolling,
                    itemDimension = itemHeight,
                    thresholdPx = thresholdPx,
                    accumulator = accumulator
                )

                previousIndex = currentIndex
                previousOffset = currentOffset

                if (visibilityChange != null) {
                    navbarVisible.value = visibilityChange
                }
            }
    }
}

