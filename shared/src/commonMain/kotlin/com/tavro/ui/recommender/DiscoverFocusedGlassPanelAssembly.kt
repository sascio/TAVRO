// Expert FL round41 discover focused panel lane (sascio, 2026-12-31).
// Head f02b043 (PR #40 kmp/shared-integration, draft; Big36 FH
// landed) per task/board; board local + expert-fe-visual/REPORT.md +
// expert-fh-mood/REPORT.md plain-read, shipped RecommenderScreen
// FocusedPickGlassPanel + canopy swipe wrapper plain-read, local
// tree plain-read only (no fetch/checkout/build; destination absent
// there). Compile UNVERIFIED. UNWIRED: no caller, screen, ViewModel,
// repository, DI (S6a held) or entry install (held) binds this yet;
// GiftModels/StreamModels/draft_* untouched.
//
// Safest focused-panel assembly for the FE slot (FH next-slice):
// shipped panel chrome (progress ticks, meta/title, hide tile,
// reason, Watch/bookmark/more-like row) + shipped swipe-to-select
// wrapper as commonMain Compose surfaces binding exactly into FE
// DiscoverVisualSlots.focusedPanel via
// [discoverFocusedPanelVisualSlots], preserving every FH slot in
// [base]; [discoverGlassVisualSlots] composes FH + FL in one call.
// Deliberately NOT ported (caller seams / later slices): organic
// background/atlas, haze/liquid platform glass, poster/backdrop
// colour extraction, AnimatedContent pick transition, refinement
// dock (FE default already renders it), sheets. Year/rating and
// bookmark state are not on the FB identity, so they cross only as
// caller-resolved [DiscoverFocusedPickMeta] / a boolean predicate;
// defaults are honest (type + position meta, unbookmarked), never
// fabricated item data. Opening/bookmark/more/dismiss stay FB
// CuratedPickCallbacks; swipe selection stays EY onSelectPick.
//
// SECRET BOUNDARY: key is not read here at all -- not even the EY
// canCurate/keyDot boolean derivations are needed by this panel
// (shipped panel has no key surface). No key, masked form, vault,
// catalog, client or repository is bound, referenced or accepted
// as a parameter.
package com.tavro.ui.recommender

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.MediaType
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.details_tab_more_like_this
import tavro.generated.resources.library_type_movie
import tavro.generated.resources.recommender_hide_desc
import tavro.generated.resources.recommender_hide_title_desc
import tavro.generated.resources.recommender_more_like_title_desc
import tavro.generated.resources.recommender_remove_bookmark_desc
import tavro.generated.resources.recommender_save_desc
import tavro.generated.resources.recommender_save_watchlist_desc
import tavro.generated.resources.recommender_watch
import tavro.generated.resources.recommender_watch_title_desc
import tavro.generated.resources.search_type_anime
import tavro.generated.resources.search_type_series

// ---- Pure shipped derivations (unit-tested, no Compose) ----

/** Shipped meta type label kind: series/anime explicit, else movie. */
enum class DiscoverFocusedTypeKind { MOVIE, SERIES, ANIME }

fun discoverFocusedTypeKind(type: MediaType): DiscoverFocusedTypeKind =
    when (type) {
        MediaType.TV_SERIES -> DiscoverFocusedTypeKind.SERIES
        MediaType.ANIME -> DiscoverFocusedTypeKind.ANIME
        else -> DiscoverFocusedTypeKind.MOVIE
    }

/**
 * Caller-resolved item meta the FB identity does not carry (shipped
 * item.year / item.rating). Nulls are dropped from the meta line;
 * the caller resolves the full item via FB CuratedPickMediaResolver.
 */
data class DiscoverFocusedPickMeta(
    val year: Int? = null,
    val rating: String? = null,
)

/** Shipped position label, index/total coerced into a sane range. */
fun discoverFocusedPositionLabel(index: Int, totalPicks: Int): String {
    val total = totalPicks.coerceAtLeast(1)
    val position = (index + 1).coerceIn(1, total)
    return "$position/$total"
}

/**
 * Shipped meta parts in order: year, type label, star rating
 * (dropped when absent or the shipped "0.0" sentinel), position.
 * [typeLabel] is the landed string, resolved by the composable.
 */
fun discoverFocusedMetaParts(
    meta: DiscoverFocusedPickMeta,
    typeLabel: String,
    index: Int,
    totalPicks: Int,
): List<String> = listOfNotNull(
    meta.year?.toString(),
    typeLabel,
    meta.rating?.takeIf { it != "0.0" }?.let { "★ $it" },
    discoverFocusedPositionLabel(index, totalPicks),
)

/** One shipped progress tick: active 22dp/0.85, inactive 8dp/0.22. */
data class DiscoverFocusedTick(
    val widthDp: Float,
    val alpha: Float,
    val isActive: Boolean,
)

/** Ticks only when more than one pick (shipped guard). */
fun discoverFocusedTicks(index: Int, totalPicks: Int): List<DiscoverFocusedTick> {
    if (totalPicks <= 1) return emptyList()
    return (0 until totalPicks).map { i ->
        val active = i == index
        DiscoverFocusedTick(
            widthDp = if (active) 22f else 8f,
            alpha = if (active) 0.85f else 0.22f,
            isActive = active,
        )
    }
}

/** Shipped compact/normal panel metrics (dp/sp values). */
data class DiscoverFocusedPanelLayout(
    val verticalPaddingDp: Float,
    val sectionSpacingDp: Float,
    val titleFontSizeSp: Float,
    val titleLineHeightSp: Float,
    val actionHeightDp: Float,
)

fun discoverFocusedPanelLayout(isCompactHeight: Boolean): DiscoverFocusedPanelLayout =
    if (isCompactHeight) {
        DiscoverFocusedPanelLayout(12f, 6f, 17f, 21f, 42f)
    } else {
        DiscoverFocusedPanelLayout(15f, 8f, 19f, 23f, 46f)
    }

/** Shipped swipe: past -70px next, past +70px previous, bounded. */
enum class DiscoverFocusedSwipeAction { PREVIOUS, NEXT, NONE }

fun discoverFocusedSwipeAction(
    accumulatedPx: Float,
    index: Int,
    totalPicks: Int,
): DiscoverFocusedSwipeAction = when {
    accumulatedPx < -70f && index < totalPicks - 1 ->
        DiscoverFocusedSwipeAction.NEXT
    accumulatedPx > 70f && index > 0 ->
        DiscoverFocusedSwipeAction.PREVIOUS
    else -> DiscoverFocusedSwipeAction.NONE
}

// ---- Caller seams / slot binding ----

/**
 * Bind the focused panel into the FE slot, preserving every other
 * slot from [base] (pass the FH discoverMoodHangingVisualSlots
 * result to keep moodPad/hangingCard; background/modals stay
 * caller's). [totalPicks] and [season] are explicit because FE
 * focusedPanel rows carry neither; the caller passes its pick count
 * and state.composer.season. [isBookmarked] is a boolean predicate
 * only (shipped bookmarkedIds membership stays caller-side);
 * [metaProvider] resolves year/rating caller-side.
 */
fun discoverFocusedPanelVisualSlots(
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    totalPicks: Int = 1,
    isBookmarked: (CuratedPick) -> Boolean = { false },
    metaProvider: (CuratedPick) -> DiscoverFocusedPickMeta = {
        DiscoverFocusedPickMeta()
    },
    isCompactHeight: Boolean = false,
    reduceMotion: Boolean = false,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = base.copy(
    focusedPanel = { row ->
        DiscoverFocusedGlassPanelAssembly(
            row = row,
            totalPicks = totalPicks,
            isBookmarked = isBookmarked(row.pick),
            meta = metaProvider(row.pick),
            season = season,
            isCompactHeight = isCompactHeight,
            reduceMotion = reduceMotion,
            callbacks = callbacks,
            pickCallbacks = pickCallbacks,
        )
    },
)

/**
 * One-call FE glass composition: FH mood-pad/hanging slots plus
 * this focused panel, over [base] (background/modals untouched).
 * Same caller seams as both binders; all defaults unwired-safe.
 */
fun discoverGlassVisualSlots(
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    moodCallbacks: DiscoverMoodHangingCallbacks = DiscoverMoodHangingCallbacks(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    totalPicks: Int = 1,
    isBookmarked: (CuratedPick) -> Boolean = { false },
    metaProvider: (CuratedPick) -> DiscoverFocusedPickMeta = {
        DiscoverFocusedPickMeta()
    },
    isCompactHeight: Boolean = false,
    reduceMotion: Boolean = false,
    artwork: (@Composable (DiscoverPickRow) -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = discoverFocusedPanelVisualSlots(
    pickCallbacks = pickCallbacks,
    callbacks = callbacks,
    season = season,
    totalPicks = totalPicks,
    isBookmarked = isBookmarked,
    metaProvider = metaProvider,
    isCompactHeight = isCompactHeight,
    reduceMotion = reduceMotion,
    base = discoverMoodHangingVisualSlots(
        callbacks = callbacks,
        pickCallbacks = pickCallbacks,
        moodCallbacks = moodCallbacks,
        season = season,
        reduceMotion = reduceMotion,
        artwork = artwork,
        base = base,
    ),
)

// ---- Glass surface ----

private fun focusedSeasonHighlight(season: RecommenderSeason): Color =
    if (season == RecommenderSeason.WINTER) Color(0xFFD8EEFF)
    else Color(0xFFFFDCE8)

/**
 * Shipped canopy swipe wrapper + panel: horizontal drag past the
 * shipped threshold selects the neighbouring pick via EY
 * onSelectPick; accumulation resets per focused pick.
 */
@Composable
fun DiscoverFocusedGlassPanelAssembly(
    row: DiscoverPickRow,
    modifier: Modifier = Modifier,
    totalPicks: Int = 1,
    isBookmarked: Boolean = false,
    meta: DiscoverFocusedPickMeta = DiscoverFocusedPickMeta(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    isCompactHeight: Boolean = false,
    reduceMotion: Boolean = false,
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
) {
    var swipeAccum by remember(row.pick.uid) { mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(totalPicks, row.index) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when (
                            discoverFocusedSwipeAction(
                                swipeAccum, row.index, totalPicks,
                            )
                        ) {
                            DiscoverFocusedSwipeAction.NEXT ->
                                callbacks.onSelectPick(row.index + 1)
                            DiscoverFocusedSwipeAction.PREVIOUS ->
                                callbacks.onSelectPick(row.index - 1)
                            DiscoverFocusedSwipeAction.NONE -> Unit
                        }
                        swipeAccum = 0f
                    },
                    onDragCancel = { swipeAccum = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        swipeAccum += dragAmount
                    },
                )
            },
    ) {
        DiscoverFocusedGlassPanel(
            row = row,
            totalPicks = totalPicks,
            isBookmarked = isBookmarked,
            meta = meta,
            season = season,
            isCompactHeight = isCompactHeight,
            reduceMotion = reduceMotion,
            pickCallbacks = pickCallbacks,
        )
    }
}

/**
 * Shipped FocusedPickGlassPanel, commonMain-safe: 22dp glass,
 * progress ticks, meta/title + hide tile, reason, Watch prominent
 * + bookmark pop + more-like row. Haze/liquid platform glass is a
 * caller seam (season/accent gradient chrome here, FH parity).
 */
@Composable
fun DiscoverFocusedGlassPanel(
    row: DiscoverPickRow,
    modifier: Modifier = Modifier,
    totalPicks: Int = 1,
    isBookmarked: Boolean = false,
    meta: DiscoverFocusedPickMeta = DiscoverFocusedPickMeta(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    isCompactHeight: Boolean = false,
    reduceMotion: Boolean = false,
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
) {
    val layout = discoverFocusedPanelLayout(isCompactHeight)
    val shape = RoundedCornerShape(22.dp)
    val highlight = focusedSeasonHighlight(season)
    val accent = discoverAccentArgbOrNull(row.accentHex)
        ?.let { Color(it.toULong()) }

    val hideDesc = stringResource(
        Res.string.recommender_hide_title_desc, row.pick.identity.title,
    )
    val bookmarkDesc = stringResource(
        if (isBookmarked) Res.string.recommender_remove_bookmark_desc
        else Res.string.recommender_save_watchlist_desc,
    ) + " · " + stringResource(Res.string.recommender_save_desc)
    val moreLikeDesc = stringResource(
        Res.string.recommender_more_like_title_desc, row.pick.identity.title,
    )
    val hideLabel = stringResource(Res.string.recommender_hide_desc)
    val bookmarkPop = remember { Animatable(1f) }
    LaunchedEffect(isBookmarked) {
        if (!reduceMotion) {
            bookmarkPop.snapTo(0.84f)
            bookmarkPop.animateTo(
                1f, spring(dampingRatio = 0.48f, stiffness = 520f),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        highlight.copy(alpha = 0.14f),
                        Color(0xFF0A0D14).copy(alpha = 0.68f),
                    ),
                ),
                shape,
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (accent ?: Color.White).copy(alpha = 0.42f),
                        highlight.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.16f),
                    ),
                ),
                shape = shape,
            )
            .padding(
                horizontal = 18.dp,
                vertical = layout.verticalPaddingDp.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(layout.sectionSpacingDp.dp),
    ) {
        val ticks = discoverFocusedTicks(row.index, totalPicks)
        if (ticks.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    4.dp, Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ticks.forEachIndexed { i, tick ->
                    val tickWidth by animateDpAsState(
                        targetValue = tick.widthDp.dp,
                        animationSpec = if (reduceMotion) snap()
                        else tween(200),
                        label = "pickTickWidth_$i",
                    )
                    Box(
                        modifier = Modifier
                            .width(tickWidth)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = tick.alpha)),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val typeLabel = stringResource(
                    when (discoverFocusedTypeKind(row.pick.identity.type)) {
                        DiscoverFocusedTypeKind.SERIES ->
                            Res.string.search_type_series
                        DiscoverFocusedTypeKind.ANIME ->
                            Res.string.search_type_anime
                        DiscoverFocusedTypeKind.MOVIE ->
                            Res.string.library_type_movie
                    },
                )
                Text(
                    text = discoverFocusedMetaParts(
                        meta, typeLabel, row.index, totalPicks,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall
                        .copy(color = Color.White.copy(alpha = 0.54f)),
                )
                Text(
                    text = row.pick.identity.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = layout.titleFontSizeSp.sp,
                        lineHeight = layout.titleLineHeightSp.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.96f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Shipped hide tile; undo toast stays caller-side.
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(
                        0.7.dp,
                        Color.White.copy(alpha = 0.18f),
                        RoundedCornerShape(10.dp),
                    )
                    .semantics { contentDescription = hideDesc }
                    .clickable(role = Role.Button) {
                        pickCallbacks.onDismissPick(row.pick)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = hideLabel,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Text(
            text = row.pick.reason,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                lineHeight = 18.5.sp,
                color = Color.White.copy(alpha = 0.82f),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(1.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { pickCallbacks.onOpenPick(row.pick) },
                modifier = Modifier
                    .weight(1f)
                    .height(layout.actionHeightDp.dp),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF4F1EC),
                    contentColor = Color(0xFF0A0B0E),
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = stringResource(
                            Res.string.recommender_watch_title_desc,
                            row.pick.identity.title,
                        ),
                        tint = Color(0xFF0A0B0E),
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = stringResource(Res.string.recommender_watch),
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color(0xFF0A0B0E),
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(layout.actionHeightDp.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(
                        0.7.dp,
                        Color.White.copy(alpha = 0.18f),
                        RoundedCornerShape(13.dp),
                    )
                    .semantics { contentDescription = bookmarkDesc }
                    .clickable(role = Role.Button) {
                        pickCallbacks.onToggleBookmark(row.pick)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isBookmarked) {
                        Icons.Outlined.Bookmark
                    } else {
                        Icons.Outlined.BookmarkBorder
                    },
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.96f),
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = bookmarkPop.value
                            scaleY = bookmarkPop.value
                        },
                )
            }

            Button(
                onClick = { pickCallbacks.onMoreLikeThis(row.pick) },
                modifier = Modifier
                    .height(layout.actionHeightDp.dp)
                    .semantics { contentDescription = moreLikeDesc },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = Color.White.copy(alpha = 0.96f),
                ),
            ) {
                Text(
                    text = stringResource(
                        Res.string.details_tab_more_like_this,
                    ),
                    style = MaterialTheme.typography.labelMedium
                        .copy(color = Color.White.copy(alpha = 0.96f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
