// Expert FW round45 discover full composition lane (sascio, 2026-12-31).
// Head 44c27b6 (PR #40 kmp/shared-integration, draft; ~98% MVP) per
// task; FE/FH/FL/FO/FP/FS staging plain-read (landed visual-slot APIs),
// local tree plain-read only (no fetch/checkout/build; destination
// absent there). Compile UNVERIFIED. UNWIRED: no caller, screen,
// ViewModel, repository, DI (S6a held) or entry install (held) binds
// this yet; GiftModels/StreamModels/draft_* untouched.
//
// Ek-call full composition: every FE DiscoverVisualSlots slot bound
// from the landed lane binders -- FP background/atlas, FH mood pad +
// hanging card, FL focused panel, FO seed picker + filters, FS
// key-setup sheet -- over the FE composer visual assembly. This file
// adds no new surface and no new string; it only groups the
// caller-resolved inputs each binder already takes, keeps season /
// mood / pick-count / presence consistent across lanes, and derives
// slot coverage so a caller can audit completeness before wiring.
//
// Caller-resolved inputs only, snapshot semantics (FO/FS parity):
// modal slots take no argument, so seed/mood/key-setup state is
// captured at composition time; the caller recomposes with fresh
// state/config when its own state changes. Artwork, atlas images,
// poster accent, bookmark predicate, focused meta, entry field and
// models section stay caller seams exactly as their lanes defined
// them; defaults are the lanes' honest defaults (editorial fallback,
// sky+moon+vignette, unbound entry placeholder), never fabricated.
//
// SECRET BOUNDARY: key crosses ONLY as the [DiscoverFullKeySetupConfig]
// hasKey presence boolean (state overload: EY keyPresence.hasGeminiKey
// underneath). No key value, masked form, vault, catalog, client,
// repository or model id is bound, referenced or accepted as a
// parameter; verify/save/clear stay FS no-arg caller requests, and
// the entry field value never enters this composition.
package com.tavro.ui.recommender

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeState

// ---- Slot coverage (pure) ----

/** Every FE visual slot, in shipped back-to-front / modal order. */
enum class DiscoverFullSlot {
    BACKGROUND,
    MOOD_PAD,
    HANGING_CARD,
    FOCUSED_PANEL,
    KEY_SETUP,
    SEED_PICKER,
    FILTERS,
}

/** Bound/missing audit over a [DiscoverVisualSlots] value. */
data class DiscoverFullCoverage(
    val bound: List<DiscoverFullSlot>,
    val missing: List<DiscoverFullSlot>,
    /** Modals whose FE slot is bound, in [DiscoverModal] order. */
    val boundModals: List<DiscoverModal>,
) {
    val isComplete: Boolean get() = missing.isEmpty()
    val boundCount: Int get() = bound.size
}

/** Coverage derivation; modal binding via the FE slot lookup. */
fun discoverFullCoverage(slots: DiscoverVisualSlots): DiscoverFullCoverage {
    val bound = buildList {
        if (slots.background != null) add(DiscoverFullSlot.BACKGROUND)
        if (slots.moodPad != null) add(DiscoverFullSlot.MOOD_PAD)
        if (slots.hangingCard != null) add(DiscoverFullSlot.HANGING_CARD)
        if (slots.focusedPanel != null) add(DiscoverFullSlot.FOCUSED_PANEL)
        if (slots.keySetup != null) add(DiscoverFullSlot.KEY_SETUP)
        if (slots.seedPicker != null) add(DiscoverFullSlot.SEED_PICKER)
        if (slots.filters != null) add(DiscoverFullSlot.FILTERS)
    }
    return DiscoverFullCoverage(
        bound = bound,
        missing = DiscoverFullSlot.entries.filter { it !in bound },
        boundModals = DiscoverModal.entries.filter {
            discoverVisualModalSlot(it, slots) != null
        },
    )
}

/** True when all seven FE slots are bound. */
fun discoverFullCompositionComplete(slots: DiscoverVisualSlots): Boolean =
    discoverFullCoverage(slots).isComplete

// ---- Caller-resolved config groups ----

/**
 * FP background inputs. [inputs] season is overridden by the
 * composition season (see [discoverFullBackgroundInputs]) so the
 * sky can never disagree with the glass/sheet accents; warmth, pace,
 * gathering and canopy counts pass through verbatim.
 */
data class DiscoverFullBackgroundConfig(
    val inputs: DiscoverBackgroundInputs = DiscoverBackgroundInputs(),
    val isAmoled: Boolean = false,
    val isPaused: Boolean = false,
    val wantsHighFrameRate: Boolean = false,
    val posterAccent: Color? = null,
    val atlas: DiscoverAtlasImages? = null,
    val hazeState: HazeState? = null,
    val atlasOverlay: (@Composable (DiscoverBackgroundScene) -> Unit)? = null,
)

/**
 * FH mood/hanging + FL focused inputs. [totalPicks] is explicit
 * because FE focused rows carry no count; [isBookmarked] is a
 * boolean predicate only and [metaProvider] resolves year/rating
 * caller-side (FL parity). [pickArtwork] null = editorial fallback.
 */
data class DiscoverFullGlassConfig(
    val moodCallbacks: DiscoverMoodHangingCallbacks =
        DiscoverMoodHangingCallbacks(),
    val totalPicks: Int = 1,
    val isBookmarked: (CuratedPick) -> Boolean = { false },
    val metaProvider: (CuratedPick) -> DiscoverFocusedPickMeta = {
        DiscoverFocusedPickMeta()
    },
    val isCompactHeight: Boolean = false,
    val pickArtwork: (@Composable (DiscoverPickRow) -> Unit)? = null,
)

/**
 * FO seed/filters inputs. Lists are caller-fetched; only the history
 * signal count crosses (taste-profile identity never does). [mood]
 * is the filters sheet's captured mood state.
 */
data class DiscoverFullSheetConfig(
    val seedState: DiscoverSeedPickerState = DiscoverSeedPickerState(),
    val mood: RecommenderMoodState = RecommenderMoodState(),
    val totalHistorySignals: Int = 0,
    val seedLabels: DiscoverSeedPickerLabels = DiscoverSeedPickerLabels(),
    val seedCallbacks: DiscoverSeedPickerCallbacks =
        DiscoverSeedPickerCallbacks(),
    val filtersCallbacks: DiscoverFiltersCallbacks =
        DiscoverFiltersCallbacks(),
    val seedArtwork: (@Composable (SeedMediaItem) -> Unit)? = null,
)

/**
 * FS key-setup inputs, presence boolean only. [hasKey] is the whole
 * secret boundary: [entryReady]/[isVerifying] are caller booleans,
 * banners are caller-resolved display text (never key/masked
 * material), callbacks are no-arg requests, and [entryField] /
 * [modelsSection] are caller-owned surfaces whose values and model
 * ids never cross here.
 */
data class DiscoverFullKeySetupConfig(
    val hasKey: Boolean = false,
    val isVerifying: Boolean = false,
    val entryReady: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val labels: DiscoverKeySetupLabels = DiscoverKeySetupLabels(),
    val callbacks: DiscoverKeySetupCallbacks = DiscoverKeySetupCallbacks(),
    val entryField: (@Composable () -> Unit)? = null,
    val modelsSection: (@Composable () -> Unit)? = null,
)

/**
 * Whole discover composition config. One [season] and one
 * [reduceMotion] feed every lane, so background, glass and sheets
 * cannot drift apart; [callbacks]/[pickCallbacks] are the EY/FB
 * seams shared by FE/FH/FL. All defaults unwired-safe.
 */
data class DiscoverFullCompositionConfig(
    val season: RecommenderSeason = RecommenderSeason.SAKURA,
    val reduceMotion: Boolean = false,
    val callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    val pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    val background: DiscoverFullBackgroundConfig =
        DiscoverFullBackgroundConfig(),
    val glass: DiscoverFullGlassConfig = DiscoverFullGlassConfig(),
    val sheets: DiscoverFullSheetConfig = DiscoverFullSheetConfig(),
    val keySetup: DiscoverFullKeySetupConfig = DiscoverFullKeySetupConfig(),
)

// ---- Pure derivations over the config ----

/** Background inputs with the composition season forced in. */
fun discoverFullBackgroundInputs(
    config: DiscoverFullCompositionConfig,
): DiscoverBackgroundInputs =
    config.background.inputs.copy(season = config.season)

/** Focused-panel pick count, coerced into the FL sane range. */
fun discoverFullTotalPicks(config: DiscoverFullCompositionConfig): Int =
    config.glass.totalPicks.coerceAtLeast(1)

/** History signal count for the filters subtitle, never negative. */
fun discoverFullHistorySignals(config: DiscoverFullCompositionConfig): Int =
    config.sheets.totalHistorySignals.coerceAtLeast(0)

/**
 * FS sheet state from the presence boolean only; the boolean is
 * wrapped in EP [RecommenderKeyPresence] here and nowhere else.
 */
fun discoverFullKeySetupState(
    config: DiscoverFullCompositionConfig,
): DiscoverKeySetupState = DiscoverKeySetupState(
    keyPresence = RecommenderKeyPresence(
        hasGeminiKey = config.keySetup.hasKey,
    ),
    isVerifying = config.keySetup.isVerifying,
    entryReady = config.keySetup.entryReady,
    statusBanner = config.keySetup.statusBanner,
    errorMessage = config.keySetup.errorMessage,
)

/**
 * Config with every state-derived field taken from EY [state]:
 * season, background inputs (FP derivation: season/mood/fetching/
 * canopy only), filters mood, focused pick count and the key
 * presence boolean. Everything else -- callbacks, artwork, atlas,
 * seed lists, sheet labels, entry/models seams -- stays exactly as
 * the caller resolved it in [config]. Pure; safe to call per
 * recomposition.
 */
fun discoverFullConfigFromState(
    state: DiscoverAssemblyState,
    config: DiscoverFullCompositionConfig = DiscoverFullCompositionConfig(),
): DiscoverFullCompositionConfig = config.copy(
    season = state.composer.season,
    background = config.background.copy(
        inputs = discoverBackgroundInputs(state),
    ),
    glass = config.glass.copy(totalPicks = state.pickCount),
    sheets = config.sheets.copy(mood = state.composer.mood),
    keySetup = config.keySetup.copy(
        hasKey = state.composer.keyPresence.hasGeminiKey,
    ),
)

// ---- Ek-call composition ----

/**
 * Bind all seven FE slots in one call, chaining the landed lane
 * binders: FP background, then FL glass (FH mood/hanging + focused
 * panel), then FO seed/filters, then FS key-setup. Each binder
 * preserves the slots before it, so the result is complete by
 * construction ([discoverFullCompositionComplete] holds); a caller
 * wanting one surface different overrides it afterwards with
 * [DiscoverVisualSlots.copy]. There is deliberately no base
 * parameter: a full composition replaces every slot.
 */
fun discoverFullVisualSlots(
    config: DiscoverFullCompositionConfig = DiscoverFullCompositionConfig(),
): DiscoverVisualSlots {
    val background = discoverBackgroundVisualSlots(
        inputs = discoverFullBackgroundInputs(config),
        isAmoled = config.background.isAmoled,
        isPaused = config.background.isPaused,
        reduceMotion = config.reduceMotion,
        wantsHighFrameRate = config.background.wantsHighFrameRate,
        posterAccent = config.background.posterAccent,
        atlas = config.background.atlas,
        hazeState = config.background.hazeState,
        atlasOverlay = config.background.atlasOverlay,
    )
    val glass = discoverGlassVisualSlots(
        callbacks = config.callbacks,
        pickCallbacks = config.pickCallbacks,
        moodCallbacks = config.glass.moodCallbacks,
        season = config.season,
        totalPicks = discoverFullTotalPicks(config),
        isBookmarked = config.glass.isBookmarked,
        metaProvider = config.glass.metaProvider,
        isCompactHeight = config.glass.isCompactHeight,
        reduceMotion = config.reduceMotion,
        artwork = config.glass.pickArtwork,
        base = background,
    )
    val sheets = discoverSeedFiltersVisualSlots(
        seedState = config.sheets.seedState,
        mood = config.sheets.mood,
        totalHistorySignals = discoverFullHistorySignals(config),
        season = config.season,
        reduceMotion = config.reduceMotion,
        seedLabels = config.sheets.seedLabels,
        seedCallbacks = config.sheets.seedCallbacks,
        filtersCallbacks = config.sheets.filtersCallbacks,
        artwork = config.sheets.seedArtwork,
        base = glass,
    )
    return discoverKeySetupVisualSlots(
        state = discoverFullKeySetupState(config),
        season = config.season,
        reduceMotion = config.reduceMotion,
        labels = config.keySetup.labels,
        callbacks = config.keySetup.callbacks,
        entryField = config.keySetup.entryField,
        modelsSection = config.keySetup.modelsSection,
        base = sheets,
    )
}

/**
 * Ek-call slots straight from EY [state]: state-derived fields via
 * [discoverFullConfigFromState], caller seams via [config].
 */
fun discoverFullVisualSlotsFromState(
    state: DiscoverAssemblyState,
    config: DiscoverFullCompositionConfig = DiscoverFullCompositionConfig(),
): DiscoverVisualSlots =
    discoverFullVisualSlots(discoverFullConfigFromState(state, config))

/**
 * Full discover composition assembly: FE composer/canopy/error
 * chrome with every visual slot bound (background + mood pad +
 * hanging cards + focused panel + key-setup/seed/filters sheets).
 * Caller owns all state holding, curation, seed search, pick
 * resolution and the secret-adjacent entry/verify/clear flow;
 * [config] carries only its resolved inputs and no-arg/boolean
 * seams, and key presence reaches the sheet as a boolean only.
 */
@Composable
fun DiscoverFullCompositionAssembly(
    state: DiscoverAssemblyState,
    picks: List<CuratedPick> = emptyList(),
    modifier: Modifier = Modifier,
    config: DiscoverFullCompositionConfig = DiscoverFullCompositionConfig(),
) {
    val effective = discoverFullConfigFromState(state, config)
    DiscoverComposerVisualAssembly(
        state = state,
        picks = picks,
        modifier = modifier,
        callbacks = effective.callbacks,
        pickCallbacks = effective.pickCallbacks,
        slots = discoverFullVisualSlots(effective),
    )
}
