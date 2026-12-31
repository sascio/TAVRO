// Expert FP round42 discover background/atlas lane (sascio,
// 2026-12-31). Head 109c6ec (PR #40 kmp/shared-integration, draft;
// FE/FH/FL landed) per task/board; expert-fe-visual +
// expert-fh-mood + expert-fl-focus REPORT.md plain-read, shipped
// RecommenderScreen background stack + OrganicMotionBackground
// (drawSkyAndMist/step/currentBaseSky/currentAtmosphereTint) +
// SeasonalBotanicalAtlas plain-read, local tree plain-read only
// (no fetch/checkout/build; destination absent there). Compile
// UNVERIFIED. UNWIRED: no caller, screen, ViewModel, DI (S6a held)
// or entry install (held) binds this yet; GiftModels/StreamModels/
// draft_* untouched.
//
// Safest background/atlas assembly for the FE slot (FL next-slice):
// the shipped stack's commonMain-exact layers -- vignette sky,
// base sky, moonlight wash, two cross-drifting mist passes,
// vignette gradient -- plus shipped smoothing/pacing derivations,
// binding exactly into FE DiscoverVisualSlots.background via
// [discoverBackgroundVisualSlots], preserving every FH/FL slot in
// [base]; [discoverCompleteVisualSlots] composes FL glass +
// background in one call. Deliberately NOT ported (caller seams /
// later slices): the bough/cluster/particle simulation scene
// (Android Bitmap/BitmapShader atlas generation, nativeCanvas
// paints, pendulum anchors -- caller draws it in [atlasOverlay]
// from the resolved [DiscoverBackgroundScene]), poster colour
// extraction (caller-resolved accent Color only), tilt light,
// haptics, sheets. Atlas bitmaps cross ONLY as caller-resolved
// commonMain [ImageBitmap]s in [DiscoverAtlasImages]; nothing
// here loads, generates or caches textures, and absent atlas is
// honest sky+moon only (shipped pre-atlas frame), never fabricated
// artwork. Haze: commonMain DOES support it (haze.shared dep +
// GlassOverlayHost hazeSource parity), but shipped Recommender
// passes hazeState = null everywhere ("Zero-Haze canopy"), so the
// default stays null and a caller binding a state only registers
// this layer as a haze source; liquid-glass edges stay platform.
// No text renders here, so zero Res string refs (decorative
// layer; season strings verified in shared strings.xml but the
// FE header owns them).
//
// SECRET BOUNDARY: key is not read here at all -- not even the EY
// canCurate/keyDot boolean derivations are needed by a background
// (shipped background has no key surface; the state overload reads
// season/mood/fetching/canopy only). No key, masked form, vault,
// catalog, client or repository is bound, referenced or accepted
// as a parameter.
package com.tavro.ui.recommender

import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// ---- Pure shipped derivations (unit-tested, no Compose state) ----

/** Shipped vignette/base sky (identical values in both places). */
fun discoverBackgroundSky(season: RecommenderSeason, isAmoled: Boolean): Color =
    when {
        isAmoled && season == RecommenderSeason.WINTER -> Color(0xFF03060B)
        isAmoled -> Color(0xFF050408)
        season == RecommenderSeason.WINTER -> Color(0xFF060B12)
        else -> Color(0xFF09070E)
    }

/** Shipped sky cross-fade: sakura/winter lerp by smoothed blend. */
fun discoverBackgroundSkyBlended(winterBlend: Float, isAmoled: Boolean): Color =
    lerp(
        discoverBackgroundSky(RecommenderSeason.SAKURA, isAmoled),
        discoverBackgroundSky(RecommenderSeason.WINTER, isAmoled),
        winterBlend.coerceIn(0f, 1f),
    )

private fun sanitizedUnit(value: Float, fallback: Float = 0.5f): Float =
    (if (value.isFinite()) value else fallback).coerceIn(0f, 1f)

/**
 * Shipped currentAtmosphereTint: season tint lightens with warmth
 * (0.35 + warmth*0.45), seasons lerp by winter blend, and a
 * caller-resolved poster accent mixes in at accentMix*0.36 once
 * the mix passes the shipped 0.01 gate.
 */
fun discoverAtmosphereTint(
    winterBlend: Float,
    warmth: Float,
    posterAccent: Color? = null,
    accentMix: Float = 0f,
): Color {
    val warm = 0.35f + sanitizedUnit(warmth) * 0.45f
    val sakura = lerp(Color(0xFF6B4158), Color(0xFFD69CB0), warm)
    val winter = lerp(Color(0xFF436582), Color(0xFFA9CCE4), warm)
    var base = lerp(sakura, winter, winterBlend.coerceIn(0f, 1f))
    if (posterAccent != null && accentMix > 0.01f) {
        base = lerp(
            base,
            posterAccent.copy(alpha = 1f),
            accentMix.coerceIn(0f, 1f) * 0.36f,
        )
    }
    return base
}

/** Shipped moonlight wash: centre/radius fractions + alpha. */
data class DiscoverMoonWash(
    val centerXFraction: Float = 0.72f,
    val centerYFraction: Float = 0.22f,
    val radiusMaxFraction: Float = 0.78f,
    val alpha: Float,
)

fun discoverMoonWash(isGathering: Boolean): DiscoverMoonWash =
    DiscoverMoonWash(alpha = if (isGathering) 0.25f else 0.16f)

/** One shipped mist pass: alpha, stretch and drift coefficients. */
data class DiscoverMistLayer(
    val alpha: Float,
    val scaleX: Float,
    val scaleY: Float,
    val driftXPerSec: Float,
    val driftYPerSec: Float,
    val shearX: Float,
)

/**
 * Shipped two cross-drifting mist passes. Empty until the atlas
 * fade passes 0.01 (shipped guard); alphas scale by the fade.
 */
fun discoverMistLayers(
    isGathering: Boolean,
    atlasAlpha: Float,
): List<DiscoverMistLayer> {
    val fade = atlasAlpha.coerceIn(0f, 1f)
    if (fade <= 0.01f) return emptyList()
    return listOf(
        DiscoverMistLayer(
            alpha = (if (isGathering) 0.24f else 0.15f) * fade,
            scaleX = 1.15f, scaleY = 0.78f,
            driftXPerSec = 10f, driftYPerSec = -5.5f, shearX = 28f,
        ),
        DiscoverMistLayer(
            alpha = (if (isGathering) 0.17f else 0.10f) * fade,
            scaleX = 0.85f, scaleY = 0.62f,
            driftXPerSec = -7.5f, driftYPerSec = 4.2f, shearX = 18f,
        ),
    )
}

/** Shipped vignette gradient stops (fraction to sky alpha). */
fun discoverVignetteStops(): List<Pair<Float, Float>> = listOf(
    0.0f to 0.40f,
    0.22f to 0f,
    0.74f to 0f,
    1.0f to 0.72f,
)

private fun safeDt(dtSec: Float): Float =
    if (dtSec.isFinite()) dtSec.coerceIn(0.001f, 0.042f) else 0.016f

/** Shipped winter-blend smoothing step (rate 2.6/s toward season). */
fun discoverWinterBlendStep(
    current: Float,
    season: RecommenderSeason,
    dtSec: Float,
): Float {
    val target = if (season == RecommenderSeason.WINTER) 1f else 0f
    val from = current.coerceIn(0f, 1f)
    return from + (target - from) * (safeDt(dtSec) * 2.6f).coerceIn(0f, 1f)
}

/** Shipped warmth/pace smoothing step (slowEase rate 2.1/s). */
fun discoverSmoothedMoodStep(current: Float, target: Float, dtSec: Float): Float {
    val from = sanitizedUnit(current)
    return from + (sanitizedUnit(target) - from) *
        (safeDt(dtSec) * 2.1f).coerceIn(0f, 1f)
}

/** Shipped poster-accent mix step (in 1.5/s, out 1.6/s). */
fun discoverAccentMixStep(
    current: Float,
    hasAccent: Boolean,
    dtSec: Float,
): Float {
    val from = current.coerceIn(0f, 1f)
    val target = if (hasAccent) 1f else 0f
    val rate = if (hasAccent) 1.5f else 1.6f
    return from + (target - from) * (safeDt(dtSec) * rate).coerceIn(0f, 1f)
}

/** Shipped atlas fade-in (4.5/s once textures are ready). */
fun discoverAtlasFadeStep(
    current: Float,
    atlasReady: Boolean,
    dtSec: Float,
): Float =
    if (atlasReady) {
        (current.coerceIn(0f, 1f) + safeDt(dtSec) * 4.5f).coerceAtMost(1f)
    } else {
        current.coerceIn(0f, 1f)
    }

/** Shipped elapsed-time rate: pace + gathering speed the scene. */
fun discoverBackgroundTimeRate(pace: Float, isGathering: Boolean): Float =
    0.34f + sanitizedUnit(pace) * 0.22f + (if (isGathering) 0.34f else 0f)

/** Shipped frame pacing: paused poll, static, boost, ambient 60. */
enum class DiscoverBackgroundPacing { PAUSED, STATIC, HIGH_RATE, AMBIENT }

fun discoverBackgroundPacing(
    isPaused: Boolean,
    reduceMotion: Boolean,
    wantsHighFrameRate: Boolean,
): DiscoverBackgroundPacing = when {
    isPaused -> DiscoverBackgroundPacing.PAUSED
    reduceMotion -> DiscoverBackgroundPacing.STATIC
    wantsHighFrameRate -> DiscoverBackgroundPacing.HIGH_RATE
    else -> DiscoverBackgroundPacing.AMBIENT
}

/** Shipped hanging filament count (fetching placeholders = 6). */
fun discoverHangingFilamentCount(
    showCanopy: Boolean,
    isFetching: Boolean,
    pickCount: Int,
): Int = when {
    !showCanopy -> 0
    isFetching -> 6
    else -> pickCount.coerceIn(0, 6)
}

/** Shipped canopy zone resolution with height floor. */
data class DiscoverCanopyZone(val topPx: Float, val bottomPx: Float) {
    val heightPx: Float get() = bottomPx - topPx
}

fun discoverCanopyZone(
    canopyTopPx: Float,
    canopyBottomPx: Float,
    viewportHeightPx: Float,
    density: Float,
): DiscoverCanopyZone {
    val h = viewportHeightPx.coerceAtLeast(0f)
    val measured = canopyBottomPx > canopyTopPx
    val top = if (measured) canopyTopPx else h * 0.045f
    val bottom = if (measured) canopyBottomPx else h * 0.54f
    val floor = 160f * density.coerceAtLeast(0f)
    return DiscoverCanopyZone(top, max(bottom, top + floor))
}

/** Shipped cluster season alphas for the caller scene overlay. */
data class DiscoverClusterAlphas(val sakura: Float, val winter: Float)

fun discoverClusterAlphas(winterBlend: Float, atlasAlpha: Float): DiscoverClusterAlphas {
    val blend = winterBlend.coerceIn(0f, 1f)
    val fade = atlasAlpha.coerceIn(0f, 1f)
    return DiscoverClusterAlphas(
        sakura = (1f - blend) * fade,
        winter = blend * fade,
    )
}

// ---- Caller-resolved atlas seam ----

/**
 * Caller-resolved atlas images (shipped SeasonalBotanicalAtlas
 * inventory: mist, 4 sakura clusters, 2 petals, 4 winter
 * clusters, 3 snow sprites; bark shaders stay platform-side).
 * All default absent: sky+moon+vignette still render honestly.
 */
data class DiscoverAtlasImages(
    val twilightMist: ImageBitmap? = null,
    val sakuraClusters: List<ImageBitmap> = emptyList(),
    val sakuraPetals: List<ImageBitmap> = emptyList(),
    val winterClusters: List<ImageBitmap> = emptyList(),
    val snowSprites: List<ImageBitmap> = emptyList(),
)

/** Atlas inventory counts, for readiness without bitmap fakes. */
data class DiscoverAtlasCounts(
    val hasMist: Boolean = false,
    val sakuraClusters: Int = 0,
    val sakuraPetals: Int = 0,
    val winterClusters: Int = 0,
    val snowSprites: Int = 0,
)

fun DiscoverAtlasImages?.toCounts(): DiscoverAtlasCounts =
    if (this == null) {
        DiscoverAtlasCounts()
    } else {
        DiscoverAtlasCounts(
            hasMist = twilightMist != null,
            sakuraClusters = sakuraClusters.size,
            sakuraPetals = sakuraPetals.size,
            winterClusters = winterClusters.size,
            snowSprites = snowSprites.size,
        )
    }

enum class DiscoverAtlasReadiness { ABSENT, MIST_ONLY, PARTIAL, FULL }

/** Shipped full inventory: mist + 4/2/4 clusters-petals + 3 snow. */
fun discoverAtlasReadiness(counts: DiscoverAtlasCounts): DiscoverAtlasReadiness =
    when {
        counts.hasMist && counts.sakuraClusters >= 4 &&
            counts.sakuraPetals >= 2 && counts.winterClusters >= 4 &&
            counts.snowSprites >= 3 -> DiscoverAtlasReadiness.FULL
        counts.hasMist && counts.sakuraClusters == 0 &&
            counts.sakuraPetals == 0 && counts.winterClusters == 0 &&
            counts.snowSprites == 0 -> DiscoverAtlasReadiness.MIST_ONLY
        !counts.hasMist && counts.sakuraClusters == 0 &&
            counts.sakuraPetals == 0 && counts.winterClusters == 0 &&
            counts.snowSprites == 0 -> DiscoverAtlasReadiness.ABSENT
        else -> DiscoverAtlasReadiness.PARTIAL
    }

// ---- Resolved inputs / scene handed to the caller overlay ----

/** Background inputs; explicit because FE background takes none. */
data class DiscoverBackgroundInputs(
    val season: RecommenderSeason = RecommenderSeason.SAKURA,
    val warmth: Float = 0.45f,
    val pace: Float = 0.48f,
    val isGathering: Boolean = false,
    val hangingCount: Int = 0,
    val focusedIndex: Int = -1,
)

/**
 * EY state to background inputs. Reads season/mood/fetching/
 * canopy only -- never any key derivation on the state.
 */
fun discoverBackgroundInputs(state: DiscoverAssemblyState): DiscoverBackgroundInputs =
    DiscoverBackgroundInputs(
        season = state.composer.season,
        warmth = state.composer.mood.warmth,
        pace = state.composer.mood.pace,
        isGathering = state.isFetching,
        hangingCount = state.canopy.hangingCount,
        focusedIndex = state.canopy.focusedIndex,
    )

/**
 * Everything the caller scene overlay (boughs/clusters/particles,
 * platform atlas) needs per frame, already smoothed/derived.
 */
data class DiscoverBackgroundScene(
    val inputs: DiscoverBackgroundInputs,
    val sky: Color,
    val tint: Color,
    val winterBlend: Float,
    val atlasAlpha: Float,
    val clusterAlphas: DiscoverClusterAlphas,
    val elapsedSec: Float,
    val atlas: DiscoverAtlasImages?,
    val readiness: DiscoverAtlasReadiness,
)

// ---- Caller seams / slot binding ----

/**
 * Bind the background into the FE slot, preserving every other
 * slot from [base] (pass the FL discoverGlassVisualSlots result
 * to keep moodPad/hangingCard/focusedPanel; modals stay caller's).
 * [posterAccent] is caller-resolved colour only; [atlas] is
 * caller-resolved images only; [atlasOverlay] draws the platform
 * bough/cluster scene over sky/mist; [hazeState] defaults null
 * (shipped zero-haze) and only registers a haze source if bound.
 */
fun discoverBackgroundVisualSlots(
    inputs: DiscoverBackgroundInputs = DiscoverBackgroundInputs(),
    isAmoled: Boolean = false,
    isPaused: Boolean = false,
    reduceMotion: Boolean = false,
    wantsHighFrameRate: Boolean = false,
    posterAccent: Color? = null,
    atlas: DiscoverAtlasImages? = null,
    hazeState: HazeState? = null,
    atlasOverlay: (@Composable (DiscoverBackgroundScene) -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = base.copy(
    background = {
        DiscoverBackgroundAtlasAssembly(
            inputs = inputs,
            isAmoled = isAmoled,
            isPaused = isPaused,
            reduceMotion = reduceMotion,
            wantsHighFrameRate = wantsHighFrameRate,
            posterAccent = posterAccent,
            atlas = atlas,
            hazeState = hazeState,
            atlasOverlay = atlasOverlay,
        )
    },
)

/**
 * One-call complete FE composition: FL glass (FH mood/hanging +
 * focused panel) plus this background, over [base] (modals
 * untouched). Same caller seams as both binders; all defaults
 * unwired-safe.
 */
fun discoverCompleteVisualSlots(
    inputs: DiscoverBackgroundInputs = DiscoverBackgroundInputs(),
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    moodCallbacks: DiscoverMoodHangingCallbacks = DiscoverMoodHangingCallbacks(),
    totalPicks: Int = 1,
    isBookmarked: (CuratedPick) -> Boolean = { false },
    metaProvider: (CuratedPick) -> DiscoverFocusedPickMeta = {
        DiscoverFocusedPickMeta()
    },
    isCompactHeight: Boolean = false,
    isAmoled: Boolean = false,
    isPaused: Boolean = false,
    reduceMotion: Boolean = false,
    wantsHighFrameRate: Boolean = false,
    posterAccent: Color? = null,
    atlas: DiscoverAtlasImages? = null,
    hazeState: HazeState? = null,
    atlasOverlay: (@Composable (DiscoverBackgroundScene) -> Unit)? = null,
    artwork: (@Composable (DiscoverPickRow) -> Unit)? = null,
    base: DiscoverVisualSlots = DiscoverVisualSlots(),
): DiscoverVisualSlots = discoverBackgroundVisualSlots(
    inputs = inputs,
    isAmoled = isAmoled,
    isPaused = isPaused,
    reduceMotion = reduceMotion,
    wantsHighFrameRate = wantsHighFrameRate,
    posterAccent = posterAccent,
    atlas = atlas,
    hazeState = hazeState,
    atlasOverlay = atlasOverlay,
    base = discoverGlassVisualSlots(
        callbacks = callbacks,
        pickCallbacks = pickCallbacks,
        moodCallbacks = moodCallbacks,
        season = inputs.season,
        totalPicks = totalPicks,
        isBookmarked = isBookmarked,
        metaProvider = metaProvider,
        isCompactHeight = isCompactHeight,
        reduceMotion = reduceMotion,
        artwork = artwork,
        base = base,
    ),
)

// ---- Background surface ----

/**
 * Shipped background stack, commonMain-safe: vignette sky
 * (650ms tween, snap reduce-motion), sky fill, moonlight wash
 * with shipped drift, two mist passes from the caller mist image
 * (single stretched draw per pass; shipped BitmapShader tiling
 * stays platform-side), caller scene overlay, vignette gradient.
 * Frame loop mirrors shipped pacing (paused 90ms poll, ambient
 * 16ms gate, high-rate boost, reduce-motion static frame at the
 * shipped t=31.419). Decorative: no semantics, no text.
 */
@Composable
fun DiscoverBackgroundAtlasAssembly(
    inputs: DiscoverBackgroundInputs = DiscoverBackgroundInputs(),
    modifier: Modifier = Modifier,
    isAmoled: Boolean = false,
    isPaused: Boolean = false,
    reduceMotion: Boolean = false,
    wantsHighFrameRate: Boolean = false,
    posterAccent: Color? = null,
    atlas: DiscoverAtlasImages? = null,
    hazeState: HazeState? = null,
    atlasOverlay: (@Composable (DiscoverBackgroundScene) -> Unit)? = null,
) {
    val atlasReady = atlas?.twilightMist != null
    var winterBlend by remember {
        mutableFloatStateOf(
            if (inputs.season == RecommenderSeason.WINTER) 1f else 0f,
        )
    }
    var smoothWarmth by remember { mutableFloatStateOf(sanitizedUnit(inputs.warmth)) }
    var smoothPace by remember { mutableFloatStateOf(sanitizedUnit(inputs.pace)) }
    var accentMix by remember { mutableFloatStateOf(0f) }
    var atlasAlpha by remember { mutableFloatStateOf(0f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(
        inputs, isPaused, reduceMotion, wantsHighFrameRate,
        posterAccent, atlasReady,
    ) {
        if (reduceMotion) {
            // Shipped static frame: snapped season, fixed t.
            winterBlend =
                if (inputs.season == RecommenderSeason.WINTER) 1f else 0f
            smoothWarmth = sanitizedUnit(inputs.warmth)
            smoothPace = sanitizedUnit(inputs.pace)
            accentMix = if (posterAccent != null) 1f else 0f
            atlasAlpha = if (atlasReady) 1f else 0f
            elapsedSec = 31.419f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            if (isPaused) {
                lastNanos = 0L
                delay(90L)
                continue
            }
            withFrameNanos { now ->
                val ambientGate = !wantsHighFrameRate &&
                    lastNanos != 0L && now - lastNanos < 16_000_000L
                if (!ambientGate) {
                    val dt = if (lastNanos == 0L) {
                        0.016f
                    } else {
                        ((now - lastNanos) / 1_000_000_000.0).toFloat()
                    }
                    lastNanos = now
                    winterBlend = discoverWinterBlendStep(
                        winterBlend, inputs.season, dt,
                    )
                    smoothWarmth = discoverSmoothedMoodStep(
                        smoothWarmth, inputs.warmth, dt,
                    )
                    smoothPace = discoverSmoothedMoodStep(
                        smoothPace, inputs.pace, dt,
                    )
                    accentMix = discoverAccentMixStep(
                        accentMix, posterAccent != null, dt,
                    )
                    atlasAlpha = discoverAtlasFadeStep(
                        atlasAlpha, atlasReady, dt,
                    )
                    elapsedSec += safeDt(dt) *
                        discoverBackgroundTimeRate(smoothPace, inputs.isGathering)
                }
            }
        }
    }

    val vignetteSky by animateColorAsState(
        targetValue = discoverBackgroundSky(inputs.season, isAmoled),
        animationSpec = if (reduceMotion) snap() else tween(650),
        label = "SeasonVignette",
    )
    val sky = discoverBackgroundSkyBlended(winterBlend, isAmoled)
    val tint = discoverAtmosphereTint(
        winterBlend, smoothWarmth, posterAccent, accentMix,
    )
    val scene = DiscoverBackgroundScene(
        inputs = inputs,
        sky = sky,
        tint = tint,
        winterBlend = winterBlend,
        atlasAlpha = atlasAlpha,
        clusterAlphas = discoverClusterAlphas(winterBlend, atlasAlpha),
        elapsedSec = elapsedSec,
        atlas = atlas,
        readiness = discoverAtlasReadiness(atlas.toCounts()),
    )

    val root = modifier.fillMaxSize().background(vignetteSky)
    Box(
        modifier = if (hazeState != null) {
            root.hazeSource(state = hazeState, zIndex = 0f)
        } else {
            root
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas
            drawRect(sky)
            val moon = discoverMoonWash(inputs.isGathering)
            val driftX = if (reduceMotion) {
                0f
            } else {
                sin(elapsedSec * 0.13f) * (w * 0.045f)
            }
            val driftY = if (reduceMotion) {
                0f
            } else {
                cos(elapsedSec * 0.10f) * (h * 0.032f)
            }
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tint.copy(alpha = moon.alpha),
                        Color.Transparent,
                    ),
                    center = Offset(
                        w * moon.centerXFraction + driftX,
                        h * moon.centerYFraction + driftY,
                    ),
                    radius = max(w, h) * moon.radiusMaxFraction,
                ),
            )
            val mist = atlas?.twilightMist
            if (mist != null) {
                discoverMistLayers(inputs.isGathering, atlasAlpha)
                    .forEach { layer ->
                        val dstW = (w * layer.scaleX).roundToInt()
                            .coerceAtLeast(1)
                        val dstH = (h * layer.scaleY).roundToInt()
                            .coerceAtLeast(1)
                        // Drift in shipped dp/sec, density-scaled.
                        val offX = (elapsedSec * layer.driftXPerSec *
                            density).roundToInt()
                        val offY = (elapsedSec * layer.driftYPerSec *
                            density).roundToInt()
                        drawImage(
                            image = mist,
                            dstOffset = IntOffset(
                                ((offX % dstW) + dstW) % dstW - dstW / 2,
                                ((offY % dstH) + dstH) % dstH - dstH / 2,
                            ),
                            dstSize = IntSize(dstW, dstH),
                            alpha = layer.alpha,
                            colorFilter = ColorFilter.tint(
                                tint.copy(alpha = 1f),
                                BlendMode.SrcIn,
                            ),
                        )
                    }
            }
        }
        atlasOverlay?.invoke(scene)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    *discoverVignetteStops().map { (fraction, alpha) ->
                        fraction to vignetteSky.copy(alpha = alpha)
                    }.toTypedArray(),
                ),
            ),
        )
    }
}
