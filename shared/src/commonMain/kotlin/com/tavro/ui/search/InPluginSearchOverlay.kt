// TAVRO expert GE round48, FZ slice #4 (sascio): commonMain assembly of
// shipped app InPluginSearchOverlay.kt (363L), visual/state body verbatim.
// Compile UNVERIFIED. Unwired: nothing composes this until a caller does.
//
// Caller seams (registry/repository are NOT in commonMain; no getInstance):
// - activePluginName: caller collects PluginRegistry.activePlugin and
//   passes plugin.name (shipped read it internally).
// - onSearch: caller runs ProviderRepository.search(query, isGlobal=false);
//   this overlay keeps shipped debounce/cancel/trim/error mapping and
//   passes the trimmed query.
// - BackHandler -> landed PlatformBackHandler (Android back; iOS shell
//   owns swipe-back, same as AppBottomSheet precedent).
// Strings: search_clear_desc ("Clear search", values + 7 locales verified
// in shared composeResources) bound via Res.string. Remaining shipped
// literals have no exact shared key and stay verbatim (see REPORT.md).
package com.tavro.ui.search

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tavro.core.model.MediaItem
import com.tavro.ui.components.EmptyState
import com.tavro.ui.components.ErrorState
import com.tavro.ui.components.PlatformBackHandler
import com.tavro.ui.components.PosterCard
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextSecondary
import com.tavro.ui.theme.TextTertiary
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.gpuStaggeredEntrance
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberWindowDimensions
import com.tavro.ui.util.UserError
import com.tavro.ui.util.toUserError
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.search_clear_desc

@Composable
fun InPluginSearchOverlay(
    activePluginName: String,
    onSearch: suspend (String) -> List<MediaItem>,
    onDismiss: () -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val density = LocalDensity.current

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<UserError?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val revealedKeys = remember { mutableSetOf<Any>() }
    val windowDimensions = rememberWindowDimensions()
    val gridColumns = windowDimensions.posterGridColumns(
        minItemWidth = PluginSearchGridMinItemWidth,
        minCols = PLUGIN_SEARCH_GRID_MIN_COLS,
        maxCols = PLUGIN_SEARCH_GRID_MAX_COLS,
        reservedStartDp = 0.dp
    )

    val overlayAnim = remember { Animatable(pluginSearchInitialAlpha(reduceMotion)) }
    var isDismissing by remember { mutableStateOf(false) }
    val dismissWithAnim: () -> Unit = {
        if (canStartPluginSearchDismiss(isDismissing)) {
            isDismissing = true
            keyboardController?.hide()
            scope.launch {
                if (!reduceMotion) {
                    overlayAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
                    )
                }
                onDismiss()
            }
        }
    }

    PlatformBackHandler { dismissWithAnim() }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            overlayAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)
            )
        }
        try {
            focusRequester.requestFocus()
        } catch (_: Throwable) {}
    }

    fun triggerSearch(q: String, immediate: Boolean = false) {
        searchJob?.cancel()
        if (!shouldRunPluginSearch(q)) {
            results = emptyList()
            isLoading = false
            searchError = null
            return
        }
        searchJob = scope.launch {
            val debounceMs = pluginSearchDebounceMs(immediate)
            if (debounceMs > 0L) delay(debounceMs)
            isLoading = true
            searchError = null
            try {
                results = onSearch(normalizedPluginSearchQuery(q))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                results = emptyList()
                searchError = e.toUserError()
            } finally {
                isLoading = false
            }
        }
    }

    val slidePx = with(density) { PluginSearchSlideDistance.toPx() }
    val bgColor = if (isAmoled) TavroColors.AmoledBackground else TavroColors.Background
    val overlayHazeState = rememberHazeState()
    val clearSearchLabel = stringResource(Res.string.search_clear_desc)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAnim.value
                translationY = pluginSearchSlideFraction(overlayAnim.value) * slidePx
            }
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* absorb backdrop taps */ }
            .statusBarsPadding()
    ) {
        SearchAmbientHazeBackground(
            hazeState = overlayHazeState,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .adaptiveHorizontalSafePadding(
                        baseStart = windowDimensions.horizontalMargin,
                        baseEnd = windowDimensions.horizontalMargin,
                        includeRailClearance = false
                    )
            ) {
                // Search Input Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Back Button (48dp touch target)
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .searchGlassSurface(
                                shape = ShapeFull,
                                hazeState = overlayHazeState
                            )
                            .tvFocusable(shape = ShapeFull)
                            .pressable(role = Role.Button, onClickLabel = "Close search") { dismissWithAnim() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Close search",
                            tint = TextPrimary,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                    }

                    Spacer(modifier = Modifier.width(Dimens.spacing8))

                    // Search Box Container
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(Dimens.minTouchTarget)
                            .searchGlassSurface(
                                shape = ShapeFull,
                                hazeState = overlayHazeState,
                                isActive = pluginSearchClearVisible(query)
                            )
                            .padding(start = Dimens.spacing16, end = Dimens.spacing4),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = if (pluginSearchClearVisible(query)) TextPrimary else TextTertiary,
                                modifier = Modifier.size(Dimens.iconM)
                            )

                            Spacer(modifier = Modifier.width(Dimens.spacing8))

                            Box(modifier = Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = pluginSearchPlaceholder(activePluginName),
                                        style = AppTypography.bodyLarge.copy(color = TextTertiary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = {
                                        query = it
                                        triggerSearch(it)
                                    },
                                    singleLine = true,
                                    textStyle = AppTypography.bodyLarge.copy(color = TextPrimary),
                                    cursorBrush = SolidColor(TextPrimary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        keyboardController?.hide()
                                        triggerSearch(query, immediate = true)
                                    }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                )
                            }

                            if (pluginSearchClearVisible(query)) {
                                Box(
                                    modifier = Modifier
                                        .size(Dimens.minTouchTarget)
                                        .clip(ShapeFull)
                                        .tvFocusable(shape = ShapeFull)
                                        .pressable(role = Role.Button, onClickLabel = clearSearchLabel) {
                                            query = ""
                                            results = emptyList()
                                            searchError = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = clearSearchLabel,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                }
                            }
                        }
                    }
                }

                // Body Content: Loading / Error / Empty / Responsive Grid
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .hazeSource(state = overlayHazeState)
                ) {
                    when (
                        pluginSearchBody(
                            isLoading = isLoading,
                            hasError = searchError != null,
                            query = query,
                            resultCount = results.size
                        )
                    ) {
                        PluginSearchBody.LOADING -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(Dimens.iconXL),
                                    color = TextPrimary.copy(alpha = 0.75f),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        PluginSearchBody.ERROR -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                ErrorState(
                                    error = searchError!!,
                                    onRetry = { triggerSearch(query, immediate = true) }
                                )
                            }
                        }
                        PluginSearchBody.EMPTY_RESULTS -> {
                            EmptyState(
                                title = "No results found",
                                message = pluginSearchEmptyMessage(query, activePluginName)
                            )
                        }
                        PluginSearchBody.PROMPT -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Type to search movies and series",
                                    style = AppTypography.bodyLarge,
                                    color = TextTertiary
                                )
                            }
                        }
                        PluginSearchBody.RESULTS -> {
                            val distinctResults = remember(results) {
                                distinctPluginSearchResults(results)
                            }
                            val navBottomPad = WindowInsets.navigationBars
                                .asPaddingValues().calculateBottomPadding()
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(gridColumns),
                                contentPadding = PaddingValues(
                                    top = Dimens.spacing8,
                                    bottom = navBottomPad + Dimens.spacing24
                                ),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.posterGap),
                                verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    distinctResults,
                                    key = { _, item -> item.id }
                                ) { index, item ->
                                    PosterCard(
                                        id = item.id,
                                        posterUrl = pluginSearchPosterUrl(item),
                                        title = item.title,
                                        year = item.year,
                                        type = pluginSearchTypeLabel(item.type),
                                        onClick = { onMediaClick(item) },
                                        width = Dp.Unspecified,
                                        modifier = Modifier.gpuStaggeredEntrance(
                                            key = item.id,
                                            index = index,
                                            revealedKeys = revealedKeys,
                                            translateY = 10.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
