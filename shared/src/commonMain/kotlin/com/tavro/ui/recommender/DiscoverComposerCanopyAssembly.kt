// Expert EY round37 recommender composer lane (sascio, 2026-12-31).
// Head 6c88be1 (PR #40 kmp/shared-integration, draft); board +
// expert-dz-discover/REPORT.md + expert-ep-rec/REPORT.md plain-read,
// shipped RecommenderScreen plain-read. Compile UNVERIFIED (local
// tree predates the Big29 landing of DZ/EP; destinations absent
// there). UNWIRED: no caller, screen, ViewModel, repository, DI
// (S6a held) or entry install (held) binds this yet;
// GiftModels/StreamModels/draft_* untouched.
//
// Safest assembly on top of the landed DZ slots + EP models: the
// pure composer/canopy derivation the shipped 2711L screen performs
// inline, with every visual surface (mood pad, glass, organic
// background/atlas, hanging-card simulation, sheets) left a caller
// seam. No Compose, no pick model (CuratedPick stays unlanded --
// counts/indices only), no string resource invented (actions are
// enums the caller labels from landed recommender_* strings).
//
// SECRET BOUNDARY: key presence crosses ONLY as the EP
// [RecommenderKeyPresence] boolean. No key, vault, catalog, client
// or repository is bound or referenced; opening key setup is a
// caller dispatch, never performed here.
package com.tavro.ui.recommender

/** EP stage -> DZ slot stage (identical shipped semantics). */
fun RecommenderStage.toDiscoverStage(): DiscoverStage = when (this) {
    RecommenderStage.COMPOSER -> DiscoverStage.COMPOSER
    RecommenderStage.LOADING -> DiscoverStage.LOADING
    RecommenderStage.RESULTS -> DiscoverStage.RESULTS
    RecommenderStage.ERROR -> DiscoverStage.ERROR
}

/** Composer primary-button label kind; caller maps to landed strings. */
enum class DiscoverPrimaryAction {
    CONNECT_KEY,
    FIND_MOVIES,
    FIND_SERIES,
    FIND_ANIME,
    FIND_SOMETHING,
}

/** What pressing the composer primary button should dispatch. */
enum class DiscoverPrimaryDispatch {
    /** Key present: caller starts curation (repository stays caller-side). */
    CURATE,

    /** No key: open key setup, then curate once connected. */
    OPEN_KEY_SETUP_THEN_CURATE,
}

/** Why key setup is being opened (shipped findAfterKeyConnected). */
enum class DiscoverKeySetupIntent {
    /** Header key tile: settings only, no pending curation. */
    SETTINGS_ONLY,

    /** Primary/error path: curate automatically after connecting. */
    CURATE_AFTER_CONNECT,
}

/** Error-pane actions; shipped shows retry always, key setup if needed. */
enum class DiscoverErrorAction { RETRY, OPEN_KEY_SETUP, BACK_TO_COMPOSER }

/** Header key-tile dot state; caller owns the actual colours. */
enum class DiscoverKeyDot { PRESENT, ABSENT }

/**
 * Derived composer surface state from EP models only. [mood] and
 * [season] pass through verbatim for the caller's visual slots;
 * the counts/flags are the shipped derivations.
 */
data class DiscoverComposerState(
    val season: RecommenderSeason,
    val mood: RecommenderMoodState,
    val keyPresence: RecommenderKeyPresence,
    val primaryAction: DiscoverPrimaryAction,
    val primaryDispatch: DiscoverPrimaryDispatch,
    val activeFilterCount: Int,
    val seedCount: Int,
    val whisperPresent: Boolean,
) {
    val canCurate: Boolean get() = keyPresence.canCurate
}

/** Shipped ComposerStage primary-label derivation, verbatim order. */
fun discoverComposerState(
    season: RecommenderSeason,
    mood: RecommenderMoodState,
    keyPresence: RecommenderKeyPresence,
): DiscoverComposerState = DiscoverComposerState(
    season = season,
    mood = mood,
    keyPresence = keyPresence,
    primaryAction = when {
        !keyPresence.hasGeminiKey -> DiscoverPrimaryAction.CONNECT_KEY
        mood.format == MediaFormatFilter.MOVIES -> DiscoverPrimaryAction.FIND_MOVIES
        mood.format == MediaFormatFilter.SERIES -> DiscoverPrimaryAction.FIND_SERIES
        mood.format == MediaFormatFilter.ANIME -> DiscoverPrimaryAction.FIND_ANIME
        else -> DiscoverPrimaryAction.FIND_SOMETHING
    },
    primaryDispatch = if (keyPresence.canCurate) {
        DiscoverPrimaryDispatch.CURATE
    } else {
        DiscoverPrimaryDispatch.OPEN_KEY_SETUP_THEN_CURATE
    },
    activeFilterCount = mood.activeFilterCount,
    seedCount = mood.seeds.size,
    whisperPresent = mood.whisperPrompt.isNotEmpty(),
)

/** Shipped season toggle: re-selecting the active season is a no-op. */
fun discoverSeasonChange(
    active: RecommenderSeason,
    selected: RecommenderSeason,
): RecommenderSeason? = selected.takeIf { it != active }

/**
 * Derived canopy surface state. Picks themselves stay caller-side
 * (CuratedPick unlanded); only the shipped count/index/chrome
 * derivations cross. [activeIndex] mirrors the shipped coercion
 * against the uncapped pick count; [focusedIndex] is -1 while
 * fetching or off-canopy (shipped focusedPickIndex).
 */
data class DiscoverCanopyState(
    val pane: DiscoverPane,
    val isFetching: Boolean,
    val pickCount: Int,
    val visiblePickCount: Int,
    val hangingCount: Int,
    val activeIndex: Int,
    val focusedIndex: Int,
    val showAdjustMood: Boolean,
    val showPreviousWave: Boolean,
    val showKeyTile: Boolean,
    val refinementShifts: List<RefinementShift>,
    val refinementRefreshing: Boolean,
)

fun discoverCanopyState(
    stage: DiscoverStage,
    isFetching: Boolean,
    pickCount: Int,
    activeCardIndex: Int,
    canGoToPreviousWave: Boolean,
): DiscoverCanopyState {
    val pane = discoverPaneFor(stage, isFetching, pickCount)
    val canopyIdle = pane == DiscoverPane.CANOPY && !isFetching
    val activeIndex = activeCardIndex.coerceIn(0, (pickCount - 1).coerceAtLeast(0))
    return DiscoverCanopyState(
        pane = pane,
        isFetching = isFetching,
        pickCount = pickCount,
        visiblePickCount = pickCount.coerceIn(0, 6),
        hangingCount = discoverHangingCount(pane, isFetching, pickCount),
        activeIndex = activeIndex,
        focusedIndex = if (canopyIdle) activeIndex else -1,
        // Shipped header chrome: adjust/previous-wave replace the
        // key tile only on an idle canopy.
        showAdjustMood = canopyIdle,
        showPreviousWave = canopyIdle && canGoToPreviousWave,
        showKeyTile = !canopyIdle,
        refinementShifts = RefinementShift.entries,
        refinementRefreshing = isFetching,
    )
}

/** Shipped refinement gust direction: warmer sweeps +, else -. */
fun discoverRefinementDirectionSign(shift: RefinementShift): Float =
    if (shift == RefinementShift.WARMER) 1f else -1f

/** Shipped ErrorStage actions: retry + back always, key setup gated. */
fun discoverErrorActions(needsKeySetup: Boolean): List<DiscoverErrorAction> =
    buildList {
        if (needsKeySetup) add(DiscoverErrorAction.OPEN_KEY_SETUP)
        add(DiscoverErrorAction.RETRY)
        add(DiscoverErrorAction.BACK_TO_COMPOSER)
    }

/**
 * Modal-open request with shipped side-effect flags. The caller
 * performs them (clear seed search, clear key feedback, remember
 * curate-after-connect) and owns the sheet surfaces via DZ
 * [DiscoverSlots]; nothing opens here.
 */
data class DiscoverModalRequest(
    val modal: DiscoverModal,
    val clearSeedSearch: Boolean = false,
    val clearKeyFeedback: Boolean = false,
    val keySetupIntent: DiscoverKeySetupIntent? = null,
)

fun discoverOpenSeedsRequest(): DiscoverModalRequest =
    DiscoverModalRequest(DiscoverModal.SEED_PICKER, clearSeedSearch = true)

fun discoverOpenFiltersRequest(): DiscoverModalRequest =
    DiscoverModalRequest(DiscoverModal.FILTERS)

fun discoverOpenKeySetupRequest(intent: DiscoverKeySetupIntent): DiscoverModalRequest =
    DiscoverModalRequest(
        DiscoverModal.KEY_SETUP,
        clearKeyFeedback = true,
        keySetupIntent = intent,
    )

/**
 * Whole-slot assembly state: everything a caller needs to feed the
 * landed DZ [DiscoverSlotAssembly] (stage/isFetching/pickCount/
 * openModal) plus the composer/canopy derivations for its slots.
 * Caller owns all state holding and every callback; see
 * [DiscoverAssemblyCallbacks].
 */
data class DiscoverAssemblyState(
    val stage: DiscoverStage,
    val isFetching: Boolean,
    val pickCount: Int,
    val openModal: DiscoverModal?,
    val pane: DiscoverPane,
    val backAction: DiscoverBackAction,
    val composer: DiscoverComposerState,
    val canopy: DiscoverCanopyState,
    val errorActions: List<DiscoverErrorAction>,
    val keyDot: DiscoverKeyDot,
)

fun discoverAssemblyState(
    stage: RecommenderStage,
    isFetching: Boolean,
    pickCount: Int,
    season: RecommenderSeason,
    mood: RecommenderMoodState,
    keyPresence: RecommenderKeyPresence,
    activeCardIndex: Int = 0,
    canGoToPreviousWave: Boolean = false,
    errorNeedsKeySetup: Boolean = false,
    openModal: DiscoverModal? = null,
): DiscoverAssemblyState {
    val discoverStage = stage.toDiscoverStage()
    val canopy = discoverCanopyState(
        stage = discoverStage,
        isFetching = isFetching,
        pickCount = pickCount,
        activeCardIndex = activeCardIndex,
        canGoToPreviousWave = canGoToPreviousWave,
    )
    return DiscoverAssemblyState(
        stage = discoverStage,
        isFetching = isFetching,
        pickCount = pickCount,
        openModal = openModal,
        pane = canopy.pane,
        backAction = discoverBackAction(
            stage = discoverStage,
            isFetching = isFetching,
            modalOpen = openModal != null,
        ),
        composer = discoverComposerState(season, mood, keyPresence),
        canopy = canopy,
        errorActions = discoverErrorActions(errorNeedsKeySetup),
        keyDot = if (keyPresence.hasGeminiKey) {
            DiscoverKeyDot.PRESENT
        } else {
            DiscoverKeyDot.ABSENT
        },
    )
}

/**
 * Caller seams, all defaulting to no-ops so an unwired caller
 * compiles and renders placeholders. Curation, key setup, seed
 * search, bookmark/dismiss and pick opening stay entirely
 * caller-side; indices/shifts only cross here.
 */
data class DiscoverAssemblyCallbacks(
    val onPrimary: (DiscoverPrimaryDispatch) -> Unit = {},
    val onSeasonSelected: (RecommenderSeason) -> Unit = {},
    val onMoodChanged: (warmth: Float, pace: Float) -> Unit = { _, _ -> },
    val onWhisperChanged: (String) -> Unit = {},
    val onModalRequest: (DiscoverModalRequest) -> Unit = {},
    val onRefine: (RefinementShift) -> Unit = {},
    val onSelectPick: (Int) -> Unit = {},
    val onOpenPick: (Int) -> Unit = {},
    val onPreviousWave: () -> Unit = {},
    val onErrorAction: (DiscoverErrorAction) -> Unit = {},
    val onCancelFetch: () -> Unit = {},
    val onReturnToComposer: () -> Unit = {},
    val onExitDiscover: () -> Unit = {},
)
