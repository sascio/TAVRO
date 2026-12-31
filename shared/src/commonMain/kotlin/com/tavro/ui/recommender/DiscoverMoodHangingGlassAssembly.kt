// Expert FH round40 discover mood-pad/hanging glass lane (sascio,
// 2026-12-31). Head 81eb1ca (PR #40 kmp/shared-integration, draft;
// Big34 FE landed) per task/board; board local + expert-fe-visual/
// REPORT.md plain-read, shipped RecommenderScreen CalmGlassMoodPad /
// CanopyShowcaseStage / HangingBranchSlot plain-read, local tree
// plain-read only (no fetch/checkout/build; destination absent
// there). Compile UNVERIFIED. UNWIRED: no caller, screen, ViewModel,
// repository, DI (S6a held) or entry install (held) binds this yet;
// GiftModels/StreamModels/draft_* untouched.
//
// Safest glass assembly for the FE slots (FE next-slice): shipped
// mood-pad geometry/gesture mapping + hanging-card chrome/scale/tap
// semantics as commonMain Compose surfaces that bind exactly into
// FE DiscoverVisualSlots.moodPad / .hangingCard via
// [discoverMoodHangingVisualSlots]. Deliberately NOT ported (caller
// seams / later slices): organic background/atlas, branch-welded
// simulation anchors/sway/drag-pluck physics, haptics, haze/liquid
// platform glass, poster image loading (artwork slot; caller
// resolves the full item via FB CuratedPickMediaResolver), focused
// glass panel and sheets. Defaults are honest glass chrome over
// EY/FB data, never fabricated artwork.
//
// SECRET BOUNDARY: key is not read here at all -- not even the EY
// canCurate/keyDot boolean derivations are needed by these surfaces.
// No key, masked form, vault, catalog, client or repository is
// bound, referenced or accepted as a parameter.
package com.tavro.ui.recommender

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.recommender_pad_dark
import tavro.generated.resources.recommender_pad_fast
import tavro.generated.resources.recommender_pad_light
import tavro.generated.resources.recommender_pad_slow
import kotlin.math.abs

// ---- Pure shipped derivations (unit-tested, no Compose) ----

/** Mood-pad point: shipped warmth = x/width, pace = 1 - y/height. */
data class DiscoverMoodPadPoint(
    val warmth: Float,
    val pace: Float,
    /** Shipped quadrant: +1 warmth > .5, +2 pace > .5 (haptic cue). */
    val quadrant: Int,
)

/** Null until the pad is measured (shipped padSize guard). */
fun discoverMoodPadPoint(
    offsetX: Float,
    offsetY: Float,
    widthPx: Int,
    heightPx: Int,
): DiscoverMoodPadPoint? {
    if (widthPx <= 0 || heightPx <= 0) return null
    val warmth = (offsetX / widthPx.toFloat()).coerceIn(0f, 1f)
    val pace = (1f - offsetY / heightPx.toFloat()).coerceIn(0f, 1f)
    return DiscoverMoodPadPoint(
        warmth = warmth,
        pace = pace,
        quadrant = (if (warmth > 0.5f) 1 else 0) +
            (if (pace > 0.5f) 2 else 0),
    )
}

/** Shipped axis-label alphas: 0.54 base, +0.44 toward each pole. */
data class DiscoverMoodPadLabelAlphas(
    val fast: Float,
    val slow: Float,
    val light: Float,
    val dark: Float,
)

fun discoverMoodPadLabelAlphas(
    warmth: Float,
    pace: Float,
): DiscoverMoodPadLabelAlphas {
    val w = warmth.coerceIn(0f, 1f)
    val p = pace.coerceIn(0f, 1f)
    return DiscoverMoodPadLabelAlphas(
        fast = 0.54f + ((p - 0.5f) * 2f).coerceIn(0f, 1f) * 0.44f,
        slow = 0.54f + ((0.5f - p) * 2f).coerceIn(0f, 1f) * 0.44f,
        light = 0.54f + ((w - 0.5f) * 2f).coerceIn(0f, 1f) * 0.44f,
        dark = 0.54f + ((0.5f - w) * 2f).coerceIn(0f, 1f) * 0.44f,
    )
}

/** Shipped hanging-slot chrome derivations (simulation excluded). */
data class DiscoverHangingGlassState(
    val scale: Float,
    val alpha: Float,
    val borderWidthDp: Float,
    /** Shipped sheen column: slot % 3 -> 0.20 / 0.50 / 0.80. */
    val normX: Float,
    val zIndex: Float,
)

fun discoverHangingGlassState(
    slotIndex: Int,
    isSelected: Boolean,
    isFetching: Boolean = false,
): DiscoverHangingGlassState = DiscoverHangingGlassState(
    scale = when {
        isFetching -> 0.96f
        isSelected -> 1.065f
        else -> 0.92f
    },
    alpha = when {
        isFetching -> 0.92f
        isSelected -> 1.0f
        else -> 0.72f
    },
    borderWidthDp = when {
        isSelected && !isFetching -> 1.25f
        isFetching -> 0.75f
        else -> 0.7f
    },
    normX = when (slotIndex.coerceAtLeast(0) % 3) {
        0 -> 0.20f
        1 -> 0.50f
        else -> 0.80f
    },
    zIndex = if (isSelected) 3f else 1f,
)

/** Shipped poster sizing from the canopy zone height (dp values). */
data class DiscoverHangingPosterSize(
    val widthDp: Float,
    val heightDp: Float,
)

fun discoverHangingPosterSize(zoneHeightDp: Float): DiscoverHangingPosterSize {
    val height = (zoneHeightDp * 0.295f).coerceIn(78f, 120f)
    return DiscoverHangingPosterSize(
        widthDp = (height * 0.67f).coerceIn(54f, 84f),
        heightDp = height,
    )
}

/** Shipped fetching-sheen proximity for a slot column. */
fun discoverHangingSheenProximity(sheenPhase: Float, slotIndex: Int): Float {
    val normX = discoverHangingGlassState(slotIndex, isSelected = false).normX
    return (1f - abs(sheenPhase - normX) / 0.38f).coerceIn(0f, 1f)
}

/** Shipped hanging tap: first tap selects, selected tap opens. */
enum class DiscoverHangingTapAction { SELECT, OPEN }

fun discoverHangingTapAction(row: DiscoverPickRow): DiscoverHangingTapAction =
    if (row.isFocused) DiscoverHangingTapAction.OPEN
    else DiscoverHangingTapAction.SELECT

/**
 * FB-sanitised accent (#RRGGBB / #AARRGGBB) as ARGB, or null.
 * Colour construction stays in the composables below.
 */
fun discoverAccentArgbOrNull(accentHex: String?): Long? {
    val hex = sanitizedAccentHex(accentHex) ?: return null
    val body = hex.drop(1)
    val value = body.toLongOrNull(radix = 16) ?: return null
    return if (body.length == 6) 0xFF000000L or value else value
}

// ---- Caller seams ----

/**
 * Mood gesture detail beyond EY onMoodChanged(warmth, pace): root
 * position + drag delta feed the caller's organic background gust,
 * quadrant changes feed its haptic. All no-op defaults.
 */
data class DiscoverMoodGesture(
    val warmth: Float,
    val pace: Float,
    val rootX: Float,
    val rootY: Float,
    val dx: Float,
    val dy: Float,
    val isTap: Boolean,
)

data class DiscoverMoodHangingCallbacks(
    val onMoodGesture: (DiscoverMoodGesture) -> Unit = {},
    val onQuadrantChanged: (quadrant: Int, isTap: Boolean) -> Unit = { _, _ -> },
)

/**
 * Bind the glass surfaces into the FE slots, preserving every other
 * slot from [base] (background/focusedPanel/modals stay caller's).
 * [season] is explicit because FE hangingCard rows carry none; the
 * caller passes state.composer.season. [artwork] null = editorial
 * title/reason fallback, never fabricated poster art.
 */
fun discoverMoodHangingVisualSlots(
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    moodCallbacks: DiscoverMoodHangingCallbacks = DiscoverMoodHangingCallbacks(),
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    reduceMotion: Boolean = false,
    artwork: (@Composable (DiscoverPickRow) -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = base.copy(
    moodPad = { composer ->
        DiscoverMoodPadGlass(
            composer = composer,
            callbacks = callbacks,
            moodCallbacks = moodCallbacks,
            reduceMotion = reduceMotion,
        )
    },
    hangingCard = { row ->
        DiscoverHangingGlassCard(
            row = row,
            season = season,
            callbacks = callbacks,
            pickCallbacks = pickCallbacks,
            artwork = artwork,
            reduceMotion = reduceMotion,
        )
    },
)

// ---- Glass surfaces ----

private fun seasonHighlight(season: RecommenderSeason): Color =
    if (season == RecommenderSeason.WINTER) Color(0xFFD8EEFF)
    else Color(0xFFFFDCE8)

/**
 * Shipped CalmGlassMoodPad, commonMain-safe: 220dp / 22dp glass,
 * spring orb (snap under reduce-motion), tap ripple, axis labels.
 * Haptic + background gust are [moodCallbacks] caller seams.
 */
@Composable
fun DiscoverMoodPadGlass(
    composer: DiscoverComposerState,
    modifier: Modifier = Modifier,
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    moodCallbacks: DiscoverMoodHangingCallbacks = DiscoverMoodHangingCallbacks(),
    reduceMotion: Boolean = false,
) {
    val currentCallbacks by rememberUpdatedState(callbacks)
    val currentMoodCallbacks by rememberUpdatedState(moodCallbacks)
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var padLeftInRoot by remember { mutableFloatStateOf(0f) }
    var padTopInRoot by remember { mutableFloatStateOf(0f) }
    var lastQuadrant by remember { mutableIntStateOf(-1) }
    var tapPulseSeq by remember { mutableIntStateOf(0) }

    val visualWarmth by animateFloatAsState(
        targetValue = composer.mood.warmth.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap()
        else spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "moodPadWarmth",
    )
    val visualPace by animateFloatAsState(
        targetValue = composer.mood.pace.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap()
        else spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "moodPadPace",
    )
    val ripple = remember { Animatable(1f) }
    LaunchedEffect(tapPulseSeq) {
        if (tapPulseSeq > 0 && !reduceMotion) {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(durationMillis = 420))
        }
    }

    fun updateFromOffset(offset: Offset, dragDelta: Offset, isTap: Boolean) {
        val point = discoverMoodPadPoint(
            offset.x, offset.y, padSize.width, padSize.height,
        ) ?: return
        if (point.quadrant != lastQuadrant || isTap) {
            lastQuadrant = point.quadrant
            if (isTap) tapPulseSeq++
            currentMoodCallbacks.onQuadrantChanged(point.quadrant, isTap)
        }
        currentCallbacks.onMoodChanged(point.warmth, point.pace)
        currentMoodCallbacks.onMoodGesture(
            DiscoverMoodGesture(
                warmth = point.warmth,
                pace = point.pace,
                rootX = offset.x + padLeftInRoot,
                rootY = offset.y + padTopInRoot,
                dx = dragDelta.x,
                dy = dragDelta.y,
                isTap = isTap,
            ),
        )
    }

    val orbColor = if (composer.season == RecommenderSeason.WINTER) {
        lerp(Color(0xFF6B9EC4), Color(0xFFDDF0FF), visualWarmth)
    } else {
        lerp(Color(0xFF9F6E88), Color(0xFFF8CFD9), visualWarmth)
    }
    val alphas = discoverMoodPadLabelAlphas(visualWarmth, visualPace)
    val labelShadow = Shadow(
        color = Color.Black.copy(alpha = 0.65f),
        offset = Offset(0f, 1.5f),
        blurRadius = 6f,
    )
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                padLeftInRoot = bounds.left
                padTopInRoot = bounds.top
            }
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        lerp(Color(0xFF0A0D14), seasonHighlight(composer.season), 0.07f)
                            .copy(alpha = 0.62f),
                        Color(0xFF0A0D14).copy(alpha = 0.68f),
                    ),
                ),
                shape,
            )
            .border(0.85.dp, Color.White.copy(alpha = 0.18f), shape)
            .onSizeChanged { padSize = it }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    // Shipped tap gust delta.
                    updateFromOffset(offset, Offset(24f, -10f), isTap = true)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    updateFromOffset(change.position, dragAmount, isTap = false)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 22.dp.toPx()
            val px = (visualWarmth * size.width)
                .coerceIn(pad, (size.width - pad).coerceAtLeast(pad))
            val py = ((1f - visualPace) * size.height)
                .coerceIn(pad, (size.height - pad).coerceAtLeast(pad))
            val hair = Color.White.copy(alpha = 0.065f)
            drawLine(
                hair,
                Offset(size.width * 0.5f, 34.dp.toPx()),
                Offset(size.width * 0.5f, size.height - 34.dp.toPx()),
                strokeWidth = 0.6.dp.toPx(),
            )
            drawLine(
                hair,
                Offset(50.dp.toPx(), size.height * 0.5f),
                Offset(size.width - 50.dp.toPx(), size.height * 0.5f),
                strokeWidth = 0.6.dp.toPx(),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        orbColor.copy(alpha = 0.30f),
                        orbColor.copy(alpha = 0.06f),
                        Color.Transparent,
                    ),
                    center = Offset(px, py),
                    radius = size.width * 0.44f,
                ),
                center = Offset(px, py),
                radius = size.width * 0.44f,
            )
            val rp = ripple.value
            if (rp < 0.99f) {
                drawCircle(
                    color = orbColor.copy(alpha = (1f - rp) * 0.42f),
                    radius = (14f + rp * 34f).dp.toPx(),
                    center = Offset(px, py),
                    style = Stroke(width = (1.4f * (1f - rp * 0.5f)).dp.toPx()),
                )
            }
            drawCircle(orbColor.copy(alpha = 0.24f), 22.dp.toPx(), Offset(px, py))
            drawCircle(
                Color.White.copy(alpha = 0.86f),
                12.dp.toPx(),
                Offset(px, py),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(Color(0xFFFFFAF7), 5.5.dp.toPx(), Offset(px, py))
        }
        val labelStyle = MaterialTheme.typography.labelSmall
        Text(
            stringResource(Res.string.recommender_pad_fast),
            style = labelStyle.copy(
                color = Color.White.copy(alpha = alphas.fast),
                shadow = labelShadow,
            ),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 13.dp),
        )
        Text(
            stringResource(Res.string.recommender_pad_slow),
            style = labelStyle.copy(
                color = Color.White.copy(alpha = alphas.slow),
                shadow = labelShadow,
            ),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 13.dp),
        )
        Text(
            stringResource(Res.string.recommender_pad_dark),
            style = labelStyle.copy(
                color = Color.White.copy(alpha = alphas.dark),
                shadow = labelShadow,
            ),
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 15.dp),
        )
        Text(
            stringResource(Res.string.recommender_pad_light),
            style = labelStyle.copy(
                color = Color.White.copy(alpha = alphas.light),
                shadow = labelShadow,
            ),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 15.dp),
        )
    }
}

/**
 * Shipped HangingBranchSlot chrome without the simulation: 12dp
 * frame, focus scale/alpha, season/accent border, title over scrim.
 * Sway/drag-pluck anchors stay caller-side; tap keeps shipped
 * select-then-open semantics via EY/FB callbacks.
 */
@Composable
fun DiscoverHangingGlassCard(
    row: DiscoverPickRow,
    modifier: Modifier = Modifier,
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    artwork: (@Composable (DiscoverPickRow) -> Unit)? = null,
    reduceMotion: Boolean = false,
) {
    val glass = discoverHangingGlassState(row.index, isSelected = row.isFocused)
    val scale by animateFloatAsState(
        targetValue = glass.scale,
        animationSpec = if (reduceMotion) snap()
        else spring(dampingRatio = 0.80f, stiffness = 380f),
        label = "hangingScale_${row.index}",
    )
    val alpha by animateFloatAsState(
        targetValue = glass.alpha,
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "hangingAlpha_${row.index}",
    )
    val shape = RoundedCornerShape(12.dp)
    val highlight = seasonHighlight(season)
    val accent = discoverAccentArgbOrNull(row.accentHex)
        ?.let { Color(it.toULong()) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .clip(shape)
            .background(Color(0xFF0E1016), shape)
            .border(
                width = glass.borderWidthDp.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (accent ?: Color.White).copy(
                            alpha = if (row.isFocused) 0.90f else 0.28f,
                        ),
                        highlight.copy(alpha = if (row.isFocused) 0.58f else 0.18f),
                        Color.White.copy(alpha = 0.24f),
                    ),
                ),
                shape = shape,
            )
            .clickable(role = Role.Button) {
                when (discoverHangingTapAction(row)) {
                    DiscoverHangingTapAction.SELECT ->
                        callbacks.onSelectPick(row.index)
                    DiscoverHangingTapAction.OPEN ->
                        pickCallbacks.onOpenPick(row.pick)
                }
            },
    ) {
        if (artwork != null) {
            artwork(row)
        } else {
            // Editorial fallback: season-tinted glass, no fake poster.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        colors = listOf(
                            highlight.copy(alpha = 0.18f),
                            Color(0xFF141821),
                            Color(0xFF0B0D12),
                        ),
                    ),
                ),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.56f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = 0.86f),
                ),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = row.pick.identity.title,
                style = MaterialTheme.typography.titleSmall
                    .copy(color = Color.White.copy(alpha = 0.96f)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.pick.reason,
                style = MaterialTheme.typography.bodySmall
                    .copy(color = Color.White.copy(alpha = 0.82f)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Fetching hanging placeholder chrome. FE hangingCard is not
 * invoked while fetching (no rows), so this binds only where the
 * caller owns a canopy/background slot; sheen phase is caller-fed.
 */
@Composable
fun DiscoverHangingGlassPlaceholder(
    slotIndex: Int,
    modifier: Modifier = Modifier,
    season: RecommenderSeason = RecommenderSeason.SAKURA,
    sheenPhase: Float = -1f,
) {
    val glass = discoverHangingGlassState(
        slotIndex, isSelected = false, isFetching = true,
    )
    val shape = RoundedCornerShape(12.dp)
    val highlight = seasonHighlight(season)
    val prox = discoverHangingSheenProximity(sheenPhase, slotIndex)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .graphicsLayer {
                scaleX = glass.scale
                scaleY = glass.scale
                alpha = glass.alpha
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .clip(shape)
            .background(Color(0xFF10131C).copy(alpha = 0.44f), shape)
            .border(
                width = glass.borderWidthDp.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        highlight.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.10f),
                    ),
                ),
                shape = shape,
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.05f + prox * 0.15f),
                        highlight.copy(alpha = 0.03f + prox * 0.22f),
                        Color.Transparent,
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
        }
    }
}
