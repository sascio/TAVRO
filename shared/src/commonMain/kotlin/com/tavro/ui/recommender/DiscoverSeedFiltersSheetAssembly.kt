// Expert FO round42 discover seed-picker/filters sheet lane
// (sascio, 2026-12-31). Head 109c6ec (PR #40 kmp/shared-integration,
// draft; FE/FH/FL visual chain landed) per task/board; board local +
// expert-fe-visual/REPORT.md + expert-fh-mood/REPORT.md +
// expert-fl-focus/REPORT.md plain-read, shipped SeedPickerSheet +
// RecommenderScreen MoodFiltersSheet/FilterSegmentedGroup/
// QuietSliderRow/QuietSwitchRow + RecommenderGlassPrimitives
// adaptive-sheet/segmented-bar plain-read, local tree (~d390a7a)
// plain-read only (no fetch/checkout/build; destination absent
// there). Compile UNVERIFIED. UNWIRED: no caller, screen, ViewModel,
// repository, DI (S6a held) or entry install (held) binds this yet;
// GiftModels/StreamModels/draft_* untouched.
//
// Safest sheet assembly for the FE slots (FL next-slice): shipped
// seed-picker + filters chrome as commonMain Compose surfaces
// binding exactly into FE DiscoverVisualSlots.seedPicker/.filters
// via [discoverSeedFiltersVisualSlots], preserving every FE/FH/FL
// slot in [base]; [discoverGlassSheetVisualSlots] composes FL glass
// + these sheets in one call. Deliberately NOT ported (caller seams
// / later slices): haze/liquid platform glass + window blur + Dialog
// host (in-hierarchy overlay chrome here, FH/FL parity), poster
// loading (artwork slot; caller resolves SeedMediaItem.posterUrl),
// seed search/history fetching (caller supplies result/suggestion
// lists + query state), taste-profile identity (only the history
// signal count crosses), key-setup sheet (secret-adjacent, held).
// Seed-sheet copy the shipped app hardcodes (no landed string) is
// caller-resolved via [DiscoverSeedPickerLabels] with the shipped
// English as defaults; every other label is a landed Res string
// verified in shared strings.xml.
//
// SECRET BOUNDARY: key is not read here at all -- not even the EY
// canCurate/keyDot boolean derivations are needed by these sheets
// (shipped seed/filters sheets have no key surface). No key, masked
// form, vault, catalog, client or repository is bound, referenced
// or accepted as a parameter; seed search stays a caller callback.
package com.tavro.ui.recommender

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.MediaType
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.action_clear
import tavro.generated.resources.action_done
import tavro.generated.resources.home_tab_anime
import tavro.generated.resources.home_tab_movies
import tavro.generated.resources.library_filter_all
import tavro.generated.resources.library_type_movie
import tavro.generated.resources.recommender_close
import tavro.generated.resources.recommender_filter_any
import tavro.generated.resources.recommender_filter_era
import tavro.generated.resources.recommender_filter_format
import tavro.generated.resources.recommender_filter_length
import tavro.generated.resources.recommender_filters
import tavro.generated.resources.recommender_era_classic
import tavro.generated.resources.recommender_era_nostalgic
import tavro.generated.resources.recommender_hide_watched_subtitle
import tavro.generated.resources.recommender_hide_watched_title
import tavro.generated.resources.recommender_history_learns_subtitle
import tavro.generated.resources.recommender_history_many_titles
import tavro.generated.resources.recommender_history_one_title
import tavro.generated.resources.recommender_reset
import tavro.generated.resources.recommender_reset_filters_desc
import tavro.generated.resources.recommender_runtime_long
import tavro.generated.resources.recommender_runtime_short
import tavro.generated.resources.recommender_runtime_standard
import tavro.generated.resources.recommender_similar_to
import tavro.generated.resources.recommender_slider_grounded
import tavro.generated.resources.recommender_slider_hidden_gems
import tavro.generated.resources.recommender_slider_mind_bending
import tavro.generated.resources.recommender_slider_well_known
import tavro.generated.resources.recommender_use_history_title
import tavro.generated.resources.search_type_anime
import tavro.generated.resources.search_type_series

// ---- Pure shipped derivations (unit-tested, no Compose) ----

/** Shipped seed cap: "Pick up to 3 titles" (EP withSeedAdded takeLast). */
const val DISCOVER_SEED_CAP: Int = 3

/** Shipped count line numerator/denominator, count coerced to cap. */
fun discoverSeedCountLabel(selectedCount: Int): String =
    "Pick up to $DISCOVER_SEED_CAP titles " +
        "(${selectedCount.coerceIn(0, DISCOVER_SEED_CAP)}/$DISCOVER_SEED_CAP)"

/** Shipped list heading: search (trimmed query >= 2) vs library. */
enum class DiscoverSeedListKind { SEARCHING, RESULTS, LIBRARY }

fun discoverSeedListKind(query: String, isSearching: Boolean): DiscoverSeedListKind =
    if (seedSearchQueryOrNull(query) != null) {
        if (isSearching) DiscoverSeedListKind.SEARCHING
        else DiscoverSeedListKind.RESULTS
    } else {
        DiscoverSeedListKind.LIBRARY
    }

/** Shipped empty state: no-matches (search) vs search hint (library). */
enum class DiscoverSeedEmptyKind { NO_MATCHES, SEARCH_HINT }

fun discoverSeedEmptyKind(query: String): DiscoverSeedEmptyKind =
    if (seedSearchQueryOrNull(query) != null) {
        DiscoverSeedEmptyKind.NO_MATCHES
    } else {
        DiscoverSeedEmptyKind.SEARCH_HINT
    }

/**
 * Caller-held seed-picker state (shipped SeedPickerSheet params).
 * Lists are caller-fetched; no search/history source crosses here.
 */
data class DiscoverSeedPickerState(
    val query: String = "",
    val searchResults: List<SeedMediaItem> = emptyList(),
    val isSearching: Boolean = false,
    val selectedSeeds: List<SeedMediaItem> = emptyList(),
    val historySuggestions: List<SeedMediaItem> = emptyList(),
) {
    /** Shipped list source: search results vs library suggestions. */
    val listItems: List<SeedMediaItem>
        get() = if (seedSearchQueryOrNull(query) != null) {
            searchResults
        } else {
            historySuggestions
        }
}

/** Shipped selection test: id match OR trimmed-lowercase title match. */
fun discoverSeedIsSelected(
    candidate: SeedMediaItem,
    selectedSeeds: List<SeedMediaItem>,
): Boolean {
    val title = candidate.title.trim().lowercase()
    return selectedSeeds.any {
        it.id == candidate.id || it.title.trim().lowercase() == title
    }
}

/** Shipped row toggle: selected removes by id, else adds the item. */
enum class DiscoverSeedToggleAction { ADD, REMOVE }

fun discoverSeedToggleAction(isSelected: Boolean): DiscoverSeedToggleAction =
    if (isSelected) DiscoverSeedToggleAction.REMOVE
    else DiscoverSeedToggleAction.ADD

/** Shipped meta type label kind: series/anime explicit, else movie. */
enum class DiscoverSeedTypeKind { MOVIE, SERIES, ANIME }

fun discoverSeedTypeKind(type: MediaType): DiscoverSeedTypeKind =
    when (type) {
        MediaType.TV_SERIES -> DiscoverSeedTypeKind.SERIES
        MediaType.ANIME -> DiscoverSeedTypeKind.ANIME
        else -> DiscoverSeedTypeKind.MOVIE
    }

/**
 * Shipped row meta parts in order: type label, year, star rating
 * (dropped when absent or the shipped "0.0" sentinel), source hint.
 * [typeLabel] is the landed string, resolved by the composable.
 */
fun discoverSeedMetaParts(
    item: SeedMediaItem,
    typeLabel: String,
): List<String> = listOfNotNull(
    typeLabel,
    item.year?.toString(),
    item.rating?.takeIf { it != "0.0" }?.let { "★ $it" },
    item.sourceHint,
)

/** Shipped filters reset tile: only while a filter is active. */
fun discoverFiltersResetVisible(mood: RecommenderMoodState): Boolean =
    mood.activeFilterCount > 0

/** Shipped history subtitle branch on the profile signal count. */
enum class DiscoverHistorySubtitleKind { LEARNS, ONE_TITLE, MANY_TITLES }

fun discoverHistorySubtitleKind(
    totalHistorySignals: Int,
): DiscoverHistorySubtitleKind = when {
    totalHistorySignals == 1 -> DiscoverHistorySubtitleKind.ONE_TITLE
    totalHistorySignals > 1 -> DiscoverHistorySubtitleKind.MANY_TITLES
    else -> DiscoverHistorySubtitleKind.LEARNS
}

/**
 * Segmented option label source. Shipped MoodFiltersSheet resolves
 * format/era/runtime through labelRes, overrides ANY with
 * recommender_filter_any, and falls back to the EP `label` for era
 * FRESH/MODERN (no landed string); the composable maps each kind.
 */
enum class DiscoverFilterLabelKind {
    ANY, ALL, MOVIES, SERIES, ANIME,
    ERA_FRESH, ERA_MODERN, ERA_NOSTALGIC, ERA_CLASSIC,
    RUNTIME_SHORT, RUNTIME_STANDARD, RUNTIME_LONG,
}

fun discoverFormatLabelKind(
    format: MediaFormatFilter,
): DiscoverFilterLabelKind = when (format) {
    MediaFormatFilter.ALL -> DiscoverFilterLabelKind.ALL
    MediaFormatFilter.MOVIES -> DiscoverFilterLabelKind.MOVIES
    MediaFormatFilter.SERIES -> DiscoverFilterLabelKind.SERIES
    MediaFormatFilter.ANIME -> DiscoverFilterLabelKind.ANIME
}

fun discoverEraLabelKind(era: EraFilter): DiscoverFilterLabelKind =
    when (era) {
        EraFilter.ANY -> DiscoverFilterLabelKind.ANY
        EraFilter.FRESH -> DiscoverFilterLabelKind.ERA_FRESH
        EraFilter.MODERN -> DiscoverFilterLabelKind.ERA_MODERN
        EraFilter.NOSTALGIC -> DiscoverFilterLabelKind.ERA_NOSTALGIC
        EraFilter.CLASSIC -> DiscoverFilterLabelKind.ERA_CLASSIC
    }

fun discoverRuntimeLabelKind(
    runtime: RuntimeFilter,
): DiscoverFilterLabelKind = when (runtime) {
    RuntimeFilter.ANY -> DiscoverFilterLabelKind.ANY
    RuntimeFilter.QUICK -> DiscoverFilterLabelKind.RUNTIME_SHORT
    RuntimeFilter.FEATURE -> DiscoverFilterLabelKind.RUNTIME_STANDARD
    RuntimeFilter.EPIC -> DiscoverFilterLabelKind.RUNTIME_LONG
}

/** Shipped segmented plate index: selection, stale values clamp to 0. */
fun <T> discoverSegmentedSelectedIndex(
    options: List<T>,
    selected: T,
): Int = options.indexOf(selected).coerceAtLeast(0)

/** Shipped slider values are 0f..1f (EP transitions clamp on write). */
fun discoverFilterSliderValue(value: Float): Float =
    value.coerceIn(0f, 1f)

// ---- Caller seams / slot binding ----

/**
 * Seed copy with no landed string: caller-resolved, shipped English
 * defaults verbatim (title/done/clear/type labels use Res instead).
 */
data class DiscoverSeedPickerLabels(
    val searchPlaceholder: String = "Search movies, series, anime…",
    val searching: String = "Searching…",
    val results: String = "Results",
    val fromLibrary: String = "From your library",
    val searchHint: String = "Search any title above to add it",
    val noMatches: (String) -> String = { "No matches for \"$it\"" },
    val addTitle: (String) -> String = { "Add $it" },
    val removeTitle: (String) -> String = { "Remove $it" },
)

/** Shipped SeedPickerSheet callbacks; all no-op defaults. */
data class DiscoverSeedPickerCallbacks(
    val onQueryChange: (String) -> Unit = {},
    val onAddSeed: (SeedMediaItem) -> Unit = {},
    val onRemoveSeed: (String) -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** Shipped MoodFiltersSheet callbacks; all no-op defaults. */
data class DiscoverFiltersCallbacks(
    val onFormatSelected: (MediaFormatFilter) -> Unit = {},
    val onEraSelected: (EraFilter) -> Unit = {},
    val onRuntimeSelected: (RuntimeFilter) -> Unit = {},
    val onMindBendChanged: (Float) -> Unit = {},
    val onDiscoveryChanged: (Float) -> Unit = {},
    val onBlendHistoryChanged: (Boolean) -> Unit = {},
    val onExcludeWatchedChanged: (Boolean) -> Unit = {},
    val onReset: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * Bind both sheets into the FE modal slots, preserving every other
 * slot from [base] (pass the FL discoverGlassVisualSlots result to
 * keep moodPad/hangingCard/focusedPanel; background/keySetup stay
 * caller's). FE modal slots take no argument, so caller state is
 * captured here: [seedState], [mood] and the history signal count
 * only (taste-profile identity never crosses). [artwork] fills the
 * poster boxes caller-side; default is the shipped empty glass box.
 */
fun discoverSeedFiltersVisualSlots(
    seedState: DiscoverSeedPickerState = DiscoverSeedPickerState(),
    mood: RecommenderMoodState = RecommenderMoodState(),
    totalHistorySignals: Int = 0,
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    reduceMotion: Boolean = false,
    seedLabels: DiscoverSeedPickerLabels = DiscoverSeedPickerLabels(),
    seedCallbacks: DiscoverSeedPickerCallbacks =
        DiscoverSeedPickerCallbacks(),
    filtersCallbacks: DiscoverFiltersCallbacks =
        DiscoverFiltersCallbacks(),
    artwork: (@Composable (SeedMediaItem) -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = base.copy(
    seedPicker = {
        DiscoverSeedPickerSheetAssembly(
            state = seedState,
            season = season,
            reduceMotion = reduceMotion,
            labels = seedLabels,
            callbacks = seedCallbacks,
            artwork = artwork,
        )
    },
    filters = {
        DiscoverFiltersSheetAssembly(
            mood = mood,
            totalHistorySignals = totalHistorySignals,
            season = season,
            reduceMotion = reduceMotion,
            callbacks = filtersCallbacks,
        )
    },
)

/**
 * One-call FE composition: FL glass (mood/hanging/focused) plus
 * these seed/filters sheets, over [base] (background/keySetup
 * untouched). Same caller seams as both binders; defaults safe.
 */
fun discoverGlassSheetVisualSlots(
    seedState: DiscoverSeedPickerState = DiscoverSeedPickerState(),
    mood: RecommenderMoodState = RecommenderMoodState(),
    totalHistorySignals: Int = 0,
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    moodCallbacks: DiscoverMoodHangingCallbacks =
        DiscoverMoodHangingCallbacks(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    totalPicks: Int = 1,
    isBookmarked: (CuratedPick) -> Boolean = { false },
    metaProvider: (CuratedPick) -> DiscoverFocusedPickMeta = {
        DiscoverFocusedPickMeta()
    },
    isCompactHeight: Boolean = false,
    reduceMotion: Boolean = false,
    seedLabels: DiscoverSeedPickerLabels = DiscoverSeedPickerLabels(),
    seedCallbacks: DiscoverSeedPickerCallbacks =
        DiscoverSeedPickerCallbacks(),
    filtersCallbacks: DiscoverFiltersCallbacks =
        DiscoverFiltersCallbacks(),
    pickArtwork: (@Composable (DiscoverPickRow) -> Unit)? = null,
    seedArtwork: (@Composable (SeedMediaItem) -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = discoverSeedFiltersVisualSlots(
    seedState = seedState,
    mood = mood,
    totalHistorySignals = totalHistorySignals,
    season = season,
    reduceMotion = reduceMotion,
    seedLabels = seedLabels,
    seedCallbacks = seedCallbacks,
    filtersCallbacks = filtersCallbacks,
    artwork = seedArtwork,
    base = discoverGlassVisualSlots(
        callbacks = callbacks,
        pickCallbacks = pickCallbacks,
        moodCallbacks = moodCallbacks,
        season = season,
        totalPicks = totalPicks,
        isBookmarked = isBookmarked,
        metaProvider = metaProvider,
        isCompactHeight = isCompactHeight,
        reduceMotion = reduceMotion,
        artwork = pickArtwork,
        base = base,
    ),
)

// ---- Sheet chrome ----

private fun sheetSeasonAccent(season: RecommenderSeason): Color =
    if (season == RecommenderSeason.WINTER) Color(0xFF9AC8EB)
    else Color(0xFFE8A4BC)

/**
 * Shipped RecommenderInlineGlassOverlay, commonMain-safe: dim scrim
 * tap dismisses, centred sheet (max 560dp) scales 0.955 -> 1 and
 * fades in over 200ms (snap under reduce-motion), season-accent
 * glass border. Dialog host/window blur/haze stay caller seams.
 */
@Composable
private fun DiscoverSheetOverlay(
    onDismiss: () -> Unit,
    season: RecommenderSeason,
    reduceMotion: Boolean,
    scrollable: Boolean,
    content: @Composable () -> Unit,
) {
    val anim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduceMotion) anim.snapTo(1f)
        else anim.animateTo(1f, tween(durationMillis = 200))
    }
    val progress = anim.value.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f * progress))
            .clickable(role = Role.Button, onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = if (reduceMotion) 1f
                    else 0.955f + 0.045f * progress
                    scaleX = s
                    scaleY = s
                    alpha = progress
                }
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1A1C22).copy(alpha = 0.96f),
                            Color(0xFF101116).copy(alpha = 0.96f),
                        ),
                    ),
                )
                .border(
                    0.5.dp,
                    sheetSeasonAccent(season).copy(alpha = 0.35f),
                    shape,
                )
                .clickable(role = Role.Button, onClick = {})
                .then(
                    if (scrollable) {
                        Modifier.verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    },
                )
                .padding(20.dp),
        ) { content() }
    }
}

@Composable
private fun DiscoverSheetIconTile(
    onClick: () -> Unit,
    label: String,
    sizeDp: Int,
    cornerDp: Int,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerDp.dp)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---- Seed picker sheet ----

/**
 * Shipped SeedPickerSheet, commonMain-safe: title + cap count, done
 * tile, 48dp search field (spinner / clear tile), pinned selected
 * chips (never trapped), heading + empty state / candidate rows
 * with add-check badge. Poster loading is the [artwork] slot.
 */
@Composable
fun DiscoverSeedPickerSheetAssembly(
    state: DiscoverSeedPickerState,
    modifier: Modifier = Modifier,
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    reduceMotion: Boolean = false,
    labels: DiscoverSeedPickerLabels = DiscoverSeedPickerLabels(),
    callbacks: DiscoverSeedPickerCallbacks =
        DiscoverSeedPickerCallbacks(),
    artwork: (@Composable (SeedMediaItem) -> Unit)? = null,
) {
    Box(modifier) {
        DiscoverSheetOverlay(
            onDismiss = callbacks.onDismiss,
            season = season,
            reduceMotion = reduceMotion,
            scrollable = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                Res.string.recommender_similar_to,
                            ),
                            color = Color.White.copy(alpha = 0.96f),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = discoverSeedCountLabel(
                                state.selectedSeeds.size,
                            ),
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 12.sp,
                        )
                    }
                    val doneLabel = stringResource(Res.string.action_done)
                    DiscoverSheetIconTile(
                        onClick = callbacks.onDismiss,
                        label = doneLabel,
                        sizeDp = 38,
                        cornerDp = 11,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = doneLabel,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                DiscoverSeedSearchField(state, labels, callbacks)

                if (state.selectedSeeds.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.selectedSeeds.forEach { seed ->
                            DiscoverSeedChip(
                                seed = seed,
                                labels = labels,
                                onRemove = {
                                    callbacks.onRemoveSeed(seed.id)
                                },
                                artwork = artwork,
                            )
                        }
                    }
                }

                Text(
                    text = when (
                        discoverSeedListKind(state.query, state.isSearching)
                    ) {
                        DiscoverSeedListKind.SEARCHING -> labels.searching
                        DiscoverSeedListKind.RESULTS -> labels.results
                        DiscoverSeedListKind.LIBRARY -> labels.fromLibrary
                    },
                    color = Color.White.copy(alpha = 0.54f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )

                val listItems = state.listItems
                if (listItems.isEmpty() && !state.isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when (
                                discoverSeedEmptyKind(state.query)
                            ) {
                                DiscoverSeedEmptyKind.NO_MATCHES ->
                                    labels.noMatches(state.query)
                                DiscoverSeedEmptyKind.SEARCH_HINT ->
                                    labels.searchHint
                            },
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 14.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = listItems,
                            key = { "${it.type.name}_${it.id}_${it.title}" },
                        ) { candidate ->
                            val isSelected = discoverSeedIsSelected(
                                candidate,
                                state.selectedSeeds,
                            )
                            DiscoverSeedCandidateRow(
                                item = candidate,
                                isSelected = isSelected,
                                labels = labels,
                                onToggle = {
                                    when (
                                        discoverSeedToggleAction(isSelected)
                                    ) {
                                        DiscoverSeedToggleAction.REMOVE ->
                                            callbacks.onRemoveSeed(
                                                candidate.id,
                                            )
                                        DiscoverSeedToggleAction.ADD ->
                                            callbacks.onAddSeed(candidate)
                                    }
                                },
                                artwork = artwork,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSeedSearchField(
    state: DiscoverSeedPickerState,
    labels: DiscoverSeedPickerLabels,
    callbacks: DiscoverSeedPickerCallbacks,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.54f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (state.query.isEmpty()) {
                Text(
                    text = labels.searchPlaceholder,
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 14.sp,
                )
            }
            BasicTextField(
                value = state.query,
                onValueChange = callbacks.onQueryChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color.White.copy(alpha = 0.96f),
                    fontSize = 14.sp,
                ),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.isSearching) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 1.8.dp,
                color = Color.White.copy(alpha = 0.72f),
            )
        } else if (state.query.isNotEmpty()) {
            val clearLabel = stringResource(Res.string.action_clear)
            DiscoverSheetIconTile(
                onClick = { callbacks.onQueryChange("") },
                label = clearLabel,
                sizeDp = 28,
                cornerDp = 8,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = clearLabel,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun DiscoverSeedChip(
    seed: SeedMediaItem,
    labels: DiscoverSeedPickerLabels,
    onRemove: () -> Unit,
    artwork: (@Composable (SeedMediaItem) -> Unit)?,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.11f))
            .border(0.5.dp, Color.White.copy(alpha = 0.24f), shape)
            .clickable(
                role = Role.Button,
                onClickLabel = labels.removeTitle(seed.title),
                onClick = onRemove,
            )
            .padding(start = 6.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 18.dp, height = 25.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        ) { artwork?.invoke(seed) }
        Text(
            text = seed.title,
            color = Color.White.copy(alpha = 0.96f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 124.dp),
        )
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = labels.removeTitle(seed.title),
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun DiscoverSeedCandidateRow(
    item: SeedMediaItem,
    isSelected: Boolean,
    labels: DiscoverSeedPickerLabels,
    onToggle: () -> Unit,
    artwork: (@Composable (SeedMediaItem) -> Unit)?,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Color.White.copy(alpha = if (isSelected) 0.11f else 0.04f),
            )
            .border(
                0.5.dp,
                Color.White.copy(alpha = if (isSelected) 0.30f else 0.10f),
                shape,
            )
            .clickable(
                role = Role.Button,
                onClickLabel = if (isSelected) {
                    labels.removeTitle(item.title)
                } else {
                    labels.addTitle(item.title)
                },
                onClick = onToggle,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.06f)),
        ) { artwork?.invoke(item) }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            val typeLabel = stringResource(
                when (discoverSeedTypeKind(item.type)) {
                    DiscoverSeedTypeKind.SERIES ->
                        Res.string.search_type_series
                    DiscoverSeedTypeKind.ANIME ->
                        Res.string.search_type_anime
                    DiscoverSeedTypeKind.MOVIE ->
                        Res.string.library_type_movie
                },
            )
            Text(
                text = discoverSeedMetaParts(item, typeLabel)
                    .joinToString(" · "),
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val badgeShape = RoundedCornerShape(9.dp)
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(badgeShape)
                .background(
                    if (isSelected) Color.White
                    else Color.White.copy(alpha = 0.08f),
                )
                .border(
                    0.5.dp,
                    if (isSelected) Color.White
                    else Color.White.copy(alpha = 0.14f),
                    badgeShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isSelected) {
                    Icons.Outlined.Check
                } else {
                    Icons.Outlined.Add
                },
                contentDescription = null,
                tint = if (isSelected) Color(0xFF0A0B0E)
                else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

// ---- Filters sheet ----

/**
 * Shipped MoodFiltersSheet, commonMain-safe: title + reset tile
 * (active filters only) + close tile, format/era/length segmented
 * glass bars, grounded/mind-bending + well-known/hidden-gems quiet
 * sliders, hairline, history + hide-watched quiet switches. All
 * labels are landed Res strings (era 2020s/2010s shipped fallback).
 */
@Composable
fun DiscoverFiltersSheetAssembly(
    mood: RecommenderMoodState,
    modifier: Modifier = Modifier,
    totalHistorySignals: Int = 0,
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    reduceMotion: Boolean = false,
    callbacks: DiscoverFiltersCallbacks = DiscoverFiltersCallbacks(),
) {
    Box(modifier) {
        DiscoverSheetOverlay(
            onDismiss = callbacks.onDismiss,
            season = season,
            reduceMotion = reduceMotion,
            scrollable = true,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.recommender_filters),
                        color = Color.White.copy(alpha = 0.96f),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (discoverFiltersResetVisible(mood)) {
                            val resetShape = RoundedCornerShape(10.dp)
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(resetShape)
                                    .background(
                                        Color.White.copy(alpha = 0.08f),
                                    )
                                    .border(
                                        0.5.dp,
                                        Color.White.copy(alpha = 0.14f),
                                        resetShape,
                                    )
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = stringResource(
                                            Res.string
                                                .recommender_reset_filters_desc,
                                        ),
                                        onClick = callbacks.onReset,
                                    )
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        Res.string.recommender_reset,
                                    ),
                                    color = Color.White.copy(alpha = 0.82f),
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        val closeLabel = stringResource(
                            Res.string.recommender_close,
                        )
                        DiscoverSheetIconTile(
                            onClick = callbacks.onDismiss,
                            label = closeLabel,
                            sizeDp = 36,
                            cornerDp = 11,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = closeLabel,
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }

                DiscoverFilterSegmentedGroup(
                    label = stringResource(
                        Res.string.recommender_filter_format,
                    ),
                    options = MediaFormatFilter.entries,
                    selected = mood.format,
                    optionLabel = {
                        discoverFilterLabel(discoverFormatLabelKind(it))
                    },
                    onSelect = callbacks.onFormatSelected,
                    reduceMotion = reduceMotion,
                )
                DiscoverFilterSegmentedGroup(
                    label = stringResource(
                        Res.string.recommender_filter_era,
                    ),
                    options = EraFilter.entries,
                    selected = mood.era,
                    optionLabel = {
                        discoverFilterLabel(discoverEraLabelKind(it))
                    },
                    onSelect = callbacks.onEraSelected,
                    reduceMotion = reduceMotion,
                )
                DiscoverFilterSegmentedGroup(
                    label = stringResource(
                        Res.string.recommender_filter_length,
                    ),
                    options = RuntimeFilter.entries,
                    selected = mood.runtime,
                    optionLabel = {
                        discoverFilterLabel(discoverRuntimeLabelKind(it))
                    },
                    onSelect = callbacks.onRuntimeSelected,
                    reduceMotion = reduceMotion,
                )

                DiscoverQuietSliderRow(
                    left = stringResource(
                        Res.string.recommender_slider_grounded,
                    ),
                    right = stringResource(
                        Res.string.recommender_slider_mind_bending,
                    ),
                    value = mood.mindBend,
                    onValueChange = callbacks.onMindBendChanged,
                )
                DiscoverQuietSliderRow(
                    left = stringResource(
                        Res.string.recommender_slider_well_known,
                    ),
                    right = stringResource(
                        Res.string.recommender_slider_hidden_gems,
                    ),
                    value = mood.discoveryDepth,
                    onValueChange = callbacks.onDiscoveryChanged,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.10f)),
                )

                DiscoverQuietSwitchRow(
                    title = stringResource(
                        Res.string.recommender_use_history_title,
                    ),
                    subtitle = when (
                        discoverHistorySubtitleKind(totalHistorySignals)
                    ) {
                        DiscoverHistorySubtitleKind.ONE_TITLE ->
                            stringResource(
                                Res.string.recommender_history_one_title,
                            )
                        DiscoverHistorySubtitleKind.MANY_TITLES ->
                            stringResource(
                                Res.string.recommender_history_many_titles,
                                totalHistorySignals,
                            )
                        DiscoverHistorySubtitleKind.LEARNS ->
                            stringResource(
                                Res.string
                                    .recommender_history_learns_subtitle,
                            )
                    },
                    checked = mood.blendWatchHistory,
                    onCheckedChange = callbacks.onBlendHistoryChanged,
                )
                DiscoverQuietSwitchRow(
                    title = stringResource(
                        Res.string.recommender_hide_watched_title,
                    ),
                    subtitle = stringResource(
                        Res.string.recommender_hide_watched_subtitle,
                    ),
                    checked = mood.excludeAlreadyWatched,
                    onCheckedChange = callbacks.onExcludeWatchedChanged,
                )
            }
        }
    }
}

/** Landed label per kind; era decades keep the shipped EP label. */
@Composable
private fun discoverFilterLabel(kind: DiscoverFilterLabelKind): String =
    when (kind) {
        DiscoverFilterLabelKind.ANY ->
            stringResource(Res.string.recommender_filter_any)
        DiscoverFilterLabelKind.ALL ->
            stringResource(Res.string.library_filter_all)
        DiscoverFilterLabelKind.MOVIES ->
            stringResource(Res.string.home_tab_movies)
        DiscoverFilterLabelKind.SERIES ->
            stringResource(Res.string.search_type_series)
        DiscoverFilterLabelKind.ANIME ->
            stringResource(Res.string.home_tab_anime)
        DiscoverFilterLabelKind.ERA_FRESH -> EraFilter.FRESH.label
        DiscoverFilterLabelKind.ERA_MODERN -> EraFilter.MODERN.label
        DiscoverFilterLabelKind.ERA_NOSTALGIC ->
            stringResource(Res.string.recommender_era_nostalgic)
        DiscoverFilterLabelKind.ERA_CLASSIC ->
            stringResource(Res.string.recommender_era_classic)
        DiscoverFilterLabelKind.RUNTIME_SHORT ->
            stringResource(Res.string.recommender_runtime_short)
        DiscoverFilterLabelKind.RUNTIME_STANDARD ->
            stringResource(Res.string.recommender_runtime_standard)
        DiscoverFilterLabelKind.RUNTIME_LONG ->
            stringResource(Res.string.recommender_runtime_long)
    }

@Composable
private fun <T> DiscoverFilterSegmentedGroup(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    reduceMotion: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.54f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        DiscoverSegmentedGlassBar(
            options = options,
            selected = selected,
            optionLabel = optionLabel,
            onSelect = onSelect,
            reduceMotion = reduceMotion,
        )
    }
}

/**
 * Shipped RecommenderSegmentedGlassBar, commonMain-safe: 40dp track
 * (12dp radius, 3dp inset), luminous plate glides by spring (snap
 * under reduce-motion), reselection is a no-op, radio semantics.
 */
@Composable
private fun <T> DiscoverSegmentedGlassBar(
    options: List<T>,
    selected: T,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    reduceMotion: Boolean,
) {
    if (options.isEmpty()) return
    val selectedIdx = discoverSegmentedSelectedIndex(options, selected)
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIdx.toFloat(),
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.8f, stiffness = 520f)
        },
        label = "segmentedSlideIndex",
    )
    val trackShape = RoundedCornerShape(12.dp)
    val plateShape = RoundedCornerShape(9.dp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(trackShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), trackShape)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size.toFloat()
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = animatedIndex * segmentWidth.toPx()
                }
                .clip(plateShape)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.94f),
                        1.0f to Color(0xFFE7EAF0).copy(alpha = 0.88f),
                    ),
                )
                .border(
                    0.6.dp,
                    Color.White.copy(alpha = 0.95f),
                    plateShape,
                ),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, opt ->
                val active = idx == selectedIdx
                val text = optionLabel(opt)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(plateShape)
                        .clickable(
                            role = Role.RadioButton,
                            onClickLabel = text,
                            onClick = { if (!active) onSelect(opt) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = text,
                        color = if (active) Color(0xFF0A0B0E)
                        else Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = if (active) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Medium
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverQuietSliderRow(
    left: String,
    right: String,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = left,
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
            )
            Text(
                text = right,
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
            )
        }
        Slider(
            value = discoverFilterSliderValue(value),
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White.copy(alpha = 0.60f),
                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
        )
    }
}

@Composable
private fun DiscoverQuietSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 12.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A0B0E),
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Color.White.copy(alpha = 0.72f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.14f),
            ),
        )
    }
}
