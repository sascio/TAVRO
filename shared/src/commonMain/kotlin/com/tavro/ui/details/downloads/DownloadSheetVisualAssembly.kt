// TAVRO expert-GB round47 slice FZ#2 (sascio): details download-sheet visual
// assembly. Shipped source: DownloadSourceRow (274L) + DownloadHeroCard
// (481L) + DownloadQualitySheet (29L delegate) = 784L. Destination absent in
// shared/commonMain + staging lanes (verified). Staging sirf, unwired,
// compile UNVERIFIED.
//
// Caller seams (held / StreamItem-bound, NAHI chhua):
// - StreamItem (core/streams HELD) assembly me import NAHI hota. Caller har
//   label resolve karke DownloadSourceVisualState deta hai: size numeral/unit
//   + numeric (parseStreamSize + calculateEstimatedStreamSize fallback caller
//   ki), hierarchyTitle (formatStreamHierarchyLabel), metadataPills
//   (buildStreamMetadataPills; hero includeResolution=true, row
//   showResolution = commonResolution==null caller decide karta hai),
//   sourceLabel (sourceName ?: addonName), accessibilityLabel
//   (getStreamAccessibilityDescription; hero par "Best match: " prefix
//   assembly lagata hai, shipped parity).
// - Quality labels caller-resolved: qualityLabel = caller ka final label
//   (shipped hero: extractResolution(quality, name ?: title) ?: quality).
//   Assembly koi quality cap/filter/rank NAHI lagata — 720p ya kisi cap ki
//   semantics invent NAHI ki gayi; jo label aaya wahi dikhta hai.
// - editorialPress + EditorialDownloadIndicator DownloadTokens remainder
//   (held) me hain: pressModifier / indicator slots caller ke, default
//   honest plain chrome (combinedClickable + state glyph). Resolver,
//   coordinator, DownloadSourcesSheet container (991L) is slice se bahar —
//   DownloadQualitySheetVisual sirf hero+rows body hai, sheet/dismiss/
//   onDownloadStarted caller seam.
// Landed deps: DownloadTokens/isReduceMotion/StreamDownloadState
// (DownloadTokensCommon), StreamMetadataPill (MetadataBadges), AppFontFamily,
// Dimens, Motion, TavroRadii, HairlineWidth. Strings: shipped trio me koi
// Res.string NAHI, saare hardcoded literals verbatim ("Best match", "Direct",
// "seeds", "seeds · X", "Download", "Starting…", "Added", "tnum").
// Delta note: shipped row comment 45ms stagger/320ms kehta hai, landed tokens
// ENTRANCE_ROW_STAGGER_MS=20 / ENTRANCE_ROW_DURATION_MS=Motion.DurationEnter
// hain — landed tokens hi use hue. java.util.Locale String.format ki jagah
// pure formatDownloadTwoDecimals (commonMain).
package com.tavro.ui.details.downloads

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.StreamMetadataPill
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.TavroRadii
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/** Caller-resolved visual state; koi StreamItem/quality logic andar NAHI. */
data class DownloadSourceVisualState(
    val sizeNumeral: String,
    val sizeUnit: String,
    /** Count-up ke liye; null = seedha sizeNumeral (koi count-up NAHI). */
    val sizeNumericValue: Float? = null,
    val hierarchyTitle: String = "",
    val metadataPills: List<String> = emptyList(),
    val sourceLabel: String = "",
    val isTorrent: Boolean = false,
    val seeders: Int? = null,
    /** Caller-resolved quality label (direct hero header); cap caller ki. */
    val qualityLabel: String? = null,
    val accessibilityLabel: String = "",
)

// ---------- Pure derivations (tests me covered) ----------

fun downloadHeroPillLabel(state: StreamDownloadState): String = when (state) {
    StreamDownloadState.IDLE -> "Download"
    StreamDownloadState.STARTING -> "Starting…"
    StreamDownloadState.ADDED -> "Added"
}

fun downloadRowTorrentMetaLabel(sourceLabel: String): String =
    if (sourceLabel.isNotBlank()) "seeds · $sourceLabel" else "seeds"

fun downloadPressEnabled(enabled: Boolean, state: StreamDownloadState): Boolean =
    enabled && state != StreamDownloadState.ADDED

fun downloadHierarchyVisible(hierarchyTitle: String, sourceLabel: String): Boolean =
    hierarchyTitle.isNotBlank() && !hierarchyTitle.equals(sourceLabel, ignoreCase = true)

fun downloadPillEmphasized(pillIndex: Int, showResolution: Boolean): Boolean =
    pillIndex == 0 && showResolution

fun downloadRowEntranceDelayMs(index: Int): Long =
    minOf(index.coerceAtLeast(0), DownloadTokens.ENTRANCE_ROW_MAX_STAGGER_INDEX) *
        DownloadTokens.ENTRANCE_ROW_STAGGER_MS.toLong()

/** 1.3x font-scale resilience: shipped threshold 1.15, sizes verbatim. */
fun downloadHeroSizeNumeralSp(fontScale: Float): Float = if (fontScale > 1.15f) 42f else 58f

fun downloadHeroSeedsNumeralSp(fontScale: Float): Float = if (fontScale > 1.15f) 22f else 28f

/** Shipped "%.2f" (Locale.US) ka pure commonMain roop. */
fun formatDownloadTwoDecimals(value: Float): String {
    val cents = (value * 100f).roundToLong()
    val sign = if (cents < 0) "-" else ""
    val abs = if (cents < 0) -cents else cents
    val frac = (abs % 100).toString().padStart(2, '0')
    return "$sign${abs / 100}.$frac"
}

fun downloadCountUpSize(
    numericValue: Float?,
    progress: Float,
    finalNumeral: String,
    reduceMotion: Boolean,
): String = when {
    numericValue == null || progress >= 0.99f || reduceMotion -> finalNumeral
    else -> formatDownloadTwoDecimals(numericValue * progress)
}

fun downloadCountUpSeeds(seeders: Int?, progress: Float, reduceMotion: Boolean): Int =
    if (progress >= 0.99f || reduceMotion) seeders ?: 0
    else ((seeders ?: 0) * progress).toInt()

fun downloadHeroAccessibilityLabel(accessibilityLabel: String): String =
    "Best match: $accessibilityLabel"

/** Direct hero header label: caller qualityLabel as-is, blank = chhupa. */
fun downloadHeroHeaderLabel(state: DownloadSourceVisualState): String? =
    if (state.isTorrent) state.sourceLabel.takeIf { it.isNotBlank() }
    else state.qualityLabel?.takeIf { it.isNotBlank() }

// ---------- Caller slots (held remainder ke liye) ----------

/** EditorialDownloadIndicator ka seam; default plain state glyph. */
typealias DownloadIndicatorSlot = @Composable (StreamDownloadState, Color, Dp) -> Unit

@Composable
fun DefaultDownloadIndicator(state: StreamDownloadState, tintColor: Color, iconSize: Dp) {
    val glyph = when (state) {
        StreamDownloadState.IDLE -> "↓"
        StreamDownloadState.STARTING -> "…"
        StreamDownloadState.ADDED -> "✓"
    }
    Text(
        text = glyph,
        style = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = iconSize.value.sp,
            color = tintColor,
        ),
        maxLines = 1,
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.defaultDownloadPress(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Modifier = combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)

// ---------- Source row (shipped DownloadSourceRow visual parity) ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadSourceRowVisual(
    state: DownloadSourceVisualState,
    index: Int,
    showResolution: Boolean,
    downloadState: StreamDownloadState,
    enabled: Boolean,
    isInitialEntrance: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    pressModifier: Modifier? = null,
    indicator: DownloadIndicatorSlot = { s, tint, size -> DefaultDownloadIndicator(s, tint, size) },
) {
    val reduceMotion = isReduceMotion()
    val isDirect = !state.isTorrent
    val tierColor = remember(state.seeders, isDirect) {
        DownloadTokens.getHealthTierColor(state.seeders, isDirect)
    }

    val rowAlpha = remember { Animatable(if (reduceMotion || !isInitialEntrance) 1f else 0f) }
    val rowTranslateY = remember { Animatable(if (reduceMotion || !isInitialEntrance) 0f else 12f) }

    LaunchedEffect(isInitialEntrance) {
        if (!reduceMotion && isInitialEntrance) {
            delay(downloadRowEntranceDelayMs(index))
            launch {
                rowAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = DownloadTokens.ENTRANCE_ROW_DURATION_MS,
                        easing = Motion.EaseOutQuint,
                    ),
                )
            }
            launch {
                rowTranslateY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = DownloadTokens.ENTRANCE_ROW_DURATION_MS,
                        easing = Motion.EaseOutQuint,
                    ),
                )
            }
        } else {
            rowAlpha.snapTo(1f)
            rowTranslateY.snapTo(0f)
        }
    }

    val pressEnabled = downloadPressEnabled(enabled, downloadState)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DownloadTokens.rowMinHeight)
            .graphicsLayer {
                alpha = rowAlpha.value
                translationY = rowTranslateY.value.dp.toPx()
            }
            .then(
                pressModifier
                    ?: Modifier.defaultDownloadPress(pressEnabled, onClick, onLongClick)
            )
            .semantics {
                this.role = Role.Button
                this.contentDescription = state.accessibilityLabel
            }
            .padding(vertical = DownloadTokens.rowPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = state.sizeNumeral,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        lineHeight = 28.sp,
                        letterSpacing = (-0.04).em,
                        fontFeatureSettings = "tnum",
                        color = tierColor,
                    ),
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    text = state.sizeUnit,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        color = DownloadTokens.textMuted,
                    ),
                    modifier = Modifier
                        .padding(start = Dimens.spacing4)
                        .alignByBaseline(),
                )
            }

            if (downloadHierarchyVisible(state.hierarchyTitle, state.sourceLabel)) {
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = state.hierarchyTitle,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = DownloadTokens.textSecondary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.metadataPills.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                ) {
                    state.metadataPills.forEachIndexed { pillIdx, pill ->
                        StreamMetadataPill(
                            text = pill,
                            emphasized = downloadPillEmphasized(pillIdx, showResolution),
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center,
        ) {
            if (state.isTorrent) {
                Text(
                    text = (state.seeders ?: 0).toString(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                        lineHeight = 22.sp,
                        letterSpacing = (-0.04).em,
                        fontFeatureSettings = "tnum",
                        color = tierColor,
                    ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = downloadRowTorrentMetaLabel(state.sourceLabel),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        color = DownloadTokens.textMuted,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "Direct",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                        lineHeight = 22.sp,
                        letterSpacing = (-0.04).em,
                        fontFeatureSettings = "tnum",
                        color = tierColor,
                    ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = state.sourceLabel,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        color = DownloadTokens.textMuted,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))
        indicator(downloadState, tierColor, 20.dp)
    }
}

// ---------- Hero card (shipped DownloadHeroCard visual parity) ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadHeroCardVisual(
    state: DownloadSourceVisualState,
    downloadState: StreamDownloadState,
    enabled: Boolean,
    isInitialEntrance: Boolean,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
    pressModifier: Modifier? = null,
    indicator: DownloadIndicatorSlot = { s, tint, size -> DefaultDownloadIndicator(s, tint, size) },
) {
    val reduceMotion = isReduceMotion()
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val sizeNumeralSp = downloadHeroSizeNumeralSp(fontScale).sp
    val seedsNumeralSp = downloadHeroSeedsNumeralSp(fontScale).sp
    val pillSlideOffsetPx = with(density) { 8.dp.roundToPx() }

    val cardScale = remember { Animatable(if (reduceMotion || !isInitialEntrance) 1f else 0.96f) }
    val cardAlpha = remember { Animatable(if (reduceMotion || !isInitialEntrance) 1f else 0f) }
    val cardTranslateY = remember { Animatable(if (reduceMotion || !isInitialEntrance) 0f else 16f) }
    val countUpProgress = remember { Animatable(if (reduceMotion || !isInitialEntrance) 1f else 0f) }

    LaunchedEffect(isInitialEntrance) {
        if (!reduceMotion && isInitialEntrance) {
            delay(DownloadTokens.ENTRANCE_HERO_DELAY_MS.toLong())
            launch {
                cardScale.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 400f))
            }
            launch {
                cardAlpha.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 400f))
            }
            launch {
                cardTranslateY.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 400f))
            }
            launch {
                countUpProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = DownloadTokens.COUNT_UP_DURATION_MS,
                        easing = EaseOutCubic,
                    ),
                )
            }
        } else {
            cardScale.snapTo(1f)
            cardAlpha.snapTo(1f)
            cardTranslateY.snapTo(0f)
            countUpProgress.snapTo(1f)
        }
    }

    val displaySize = downloadCountUpSize(
        numericValue = state.sizeNumericValue,
        progress = countUpProgress.value,
        finalNumeral = state.sizeNumeral,
        reduceMotion = reduceMotion,
    )
    val displaySeeds = downloadCountUpSeeds(state.seeders, countUpProgress.value, reduceMotion)
    val accessibilityLabel = downloadHeroAccessibilityLabel(state.accessibilityLabel)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = cardScale.value
                scaleY = cardScale.value
                alpha = cardAlpha.value
                translationY = cardTranslateY.value.dp.toPx()
            }
            .clip(RoundedCornerShape(DownloadTokens.heroCornerRadius))
            .background(DownloadTokens.heroSurface)
            .padding(
                horizontal = DownloadTokens.heroPaddingHorizontal,
                vertical = DownloadTokens.heroPaddingVertical,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            DownloadHeroStatsHeaderVisual(
                state = state,
                displaySize = displaySize,
                displaySeeds = displaySeeds,
                sizeNumeralSp = sizeNumeralSp,
                seedsNumeralSp = seedsNumeralSp,
            )

            if (downloadHierarchyVisible(state.hierarchyTitle, state.sourceLabel)) {
                Spacer(modifier = Modifier.height(Dimens.spacing12))
                Text(
                    text = state.hierarchyTitle,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = DownloadTokens.onHero.copy(alpha = 0.78f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.metadataPills.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                val pillShape = TavroRadii.concentricShape(
                    DownloadTokens.heroCornerRadius,
                    DownloadTokens.heroPaddingHorizontal,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    state.metadataPills.forEach { pill ->
                        Box(
                            modifier = Modifier
                                .clip(pillShape)
                                .background(DownloadTokens.onHero.copy(alpha = 0.08f))
                                .border(HairlineWidth, DownloadTokens.onHero.copy(alpha = 0.12f), pillShape)
                                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = pill,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum",
                                    color = DownloadTokens.onHero.copy(alpha = 0.82f),
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing16))

            DownloadHeroActionPillVisual(
                downloadState = downloadState,
                enabled = enabled,
                reduceMotion = reduceMotion,
                pillSlideOffsetPx = pillSlideOffsetPx,
                accessibilityLabel = accessibilityLabel,
                onDownloadClick = onDownloadClick,
                pressModifier = pressModifier,
                indicator = indicator,
            )
        }
    }
}

@Composable
private fun DownloadHeroStatsHeaderVisual(
    state: DownloadSourceVisualState,
    displaySize: String,
    displaySeeds: Int,
    sizeNumeralSp: androidx.compose.ui.unit.TextUnit,
    seedsNumeralSp: androidx.compose.ui.unit.TextUnit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Best match",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                color = DownloadTokens.onHero,
            ),
        )
        // Torrent: sourceLabel; Direct: caller-resolved qualityLabel as-is.
        downloadHeroHeaderLabel(state)?.let { headerLabel ->
            Text(
                text = headerLabel,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = DownloadTokens.onHero.copy(alpha = 0.62f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    Spacer(modifier = Modifier.height(Dimens.spacing12))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = displaySize,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = sizeNumeralSp,
                    lineHeight = sizeNumeralSp,
                    letterSpacing = (-0.04).em,
                    fontFeatureSettings = "tnum",
                    color = DownloadTokens.onHero,
                ),
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = state.sizeUnit,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.sp,
                    color = DownloadTokens.onHero.copy(alpha = 0.62f),
                ),
                modifier = Modifier
                    .padding(start = Dimens.spacing4)
                    .alignByBaseline(),
            )
        }

        if (state.isTorrent) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = displaySeeds.toString(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = seedsNumeralSp,
                        lineHeight = seedsNumeralSp,
                        letterSpacing = (-0.04).em,
                        fontFeatureSettings = "tnum",
                        color = DownloadTokens.accentCrimson,
                    ),
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = "seeds",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        color = DownloadTokens.onHero.copy(alpha = 0.62f),
                    ),
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Direct",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = seedsNumeralSp,
                        lineHeight = seedsNumeralSp,
                        letterSpacing = (-0.04).em,
                        fontFeatureSettings = "tnum",
                        color = DownloadTokens.onHero,
                    ),
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = state.sourceLabel,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.sp,
                        color = DownloadTokens.onHero.copy(alpha = 0.62f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DownloadHeroActionPillVisual(
    downloadState: StreamDownloadState,
    enabled: Boolean,
    reduceMotion: Boolean,
    pillSlideOffsetPx: Int,
    accessibilityLabel: String,
    onDownloadClick: () -> Unit,
    pressModifier: Modifier?,
    indicator: DownloadIndicatorSlot,
) {
    val pressEnabled = downloadPressEnabled(enabled, downloadState)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(DownloadTokens.pillHeight)
            .clip(RoundedCornerShape(DownloadTokens.pillCornerRadius))
            .background(DownloadTokens.onHero)
            .then(
                pressModifier
                    ?: Modifier.defaultDownloadPress(pressEnabled, onDownloadClick)
            )
            .semantics {
                this.role = Role.Button
                this.contentDescription = accessibilityLabel
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            indicator(downloadState, Color.White, 17.dp)
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier.widthIn(min = 72.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = downloadState,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(animationSpec = snap()) togetherWith fadeOut(animationSpec = snap())
                        } else {
                            (slideInVertically(
                                animationSpec = tween(200),
                                initialOffsetY = { pillSlideOffsetPx },
                            ) + fadeIn(animationSpec = tween(200))) togetherWith
                                (slideOutVertically(
                                    animationSpec = tween(200),
                                    targetOffsetY = { -pillSlideOffsetPx },
                                ) + fadeOut(animationSpec = tween(200)))
                        }
                    },
                    label = "heroPillLabel",
                ) { state ->
                    Text(
                        text = downloadHeroPillLabel(state),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = Color.White,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---------- Quality-sheet body (shipped delegate ka visual hissa) ----------

/**
 * Shipped DownloadQualitySheet sirf DownloadSourcesSheet ko delegate karta
 * hai; container/resolver/coordinator caller seam hai. Ye body shipped
 * order rakhta hai: hero, heroGapBottom spacer, rows hairline divider ke
 * saath. Tabs/skeleton/header caller apne slot se upar lagaye (landed
 * DownloadTabs/DownloadSkeleton). Quality/rows caller-resolved hain —
 * ranking, partition, cap sab caller ka.
 */
@Composable
fun DownloadQualitySheetVisual(
    heroState: DownloadSourceVisualState?,
    heroDownloadState: StreamDownloadState,
    rowStates: List<DownloadSourceVisualState>,
    rowDownloadStates: List<StreamDownloadState>,
    showResolutionInRows: Boolean,
    enabled: Boolean,
    isInitialEntrance: Boolean,
    onHeroDownloadClick: () -> Unit,
    onRowClick: (Int) -> Unit,
    onRowLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    indicator: DownloadIndicatorSlot = { s, tint, size -> DefaultDownloadIndicator(s, tint, size) },
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (heroState != null) {
            DownloadHeroCardVisual(
                state = heroState,
                downloadState = heroDownloadState,
                enabled = enabled,
                isInitialEntrance = isInitialEntrance,
                onDownloadClick = onHeroDownloadClick,
                indicator = indicator,
            )
            Spacer(modifier = Modifier.height(DownloadTokens.heroGapBottom))
        }
        rowStates.forEachIndexed { index, rowState ->
            DownloadSourceRowVisual(
                state = rowState,
                index = index,
                showResolution = showResolutionInRows,
                downloadState = rowDownloadStates.getOrElse(index) { StreamDownloadState.IDLE },
                enabled = enabled,
                isInitialEntrance = isInitialEntrance,
                onClick = { onRowClick(index) },
                onLongClick = onRowLongClick?.let { handler -> { handler(index) } },
                indicator = indicator,
            )
            if (index < rowStates.lastIndex) {
                HorizontalDivider(
                    thickness = DownloadTokens.hairlineHeight,
                    color = DownloadTokens.hairline,
                )
            }
        }
    }
}
