// Expert DZ round31 discover slot (sascio, 2026-12-31). Head 93772d2
// (PR #40 kmp/shared-integration, draft), board + DN report plain-read.
// Compile UNVERIFIED. UNWIRED: feeds TavroAppShellSlots.discover only
// when a caller composes it; entry install NOT bound (held), shell/
// TavroApp/ContentView untouched, no DI (S6a held), no secret access,
// no GiftModels/StreamModels/draft_* reference.
//
// Census basis: Discover = NavTab.DISCOVER (route "recommender").
// Landed commonMain recommender surface is ONLY OrganicNoise (pure
// noise) + nav_discover/recommender_* strings + NavTab entry. The
// Android RecommenderScreen (2711L) / ViewModel / Gemini models /
// key vault / repository / sheets are NOT landed, and the key path
// is secret-adjacent (presence-only boolean may cross, per landed
// IntegrationsSettingsModels; the key itself never does). So the
// safest assembly is this caller-seam stage machine mirroring the
// shipped screen's stage/visual/back semantics exactly, with every
// visual surface (background/composer/canopy/error/modals) a caller
// slot and an honest EmptyState where a slot is unbound. No pick,
// seed, mood or key model is invented or bound here.
package com.tavro.ui.recommender

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tavro.ui.components.EmptyState
import com.tavro.ui.components.PlatformBackHandler
import com.tavro.ui.navigation.NavTab
import org.jetbrains.compose.resources.stringResource

/** Mirrors shipped RecommenderStage (app GeminiModels), unlanded. */
enum class DiscoverStage { COMPOSER, LOADING, RESULTS, ERROR }

/** Visual surface the shipped screen derives from stage+fetch+picks. */
enum class DiscoverPane { COMPOSER, CANOPY, ERROR }

/** Modals the shipped screen owns; each is a caller slot here. */
enum class DiscoverModal { KEY_SETUP, SEED_PICKER, FILTERS }

/** What a back press inside the discover slot should do. */
enum class DiscoverBackAction {
    /** A modal is open: its own handler dismisses it (shipped parity). */
    DISMISS_MODAL,

    /** Fetch in flight: cancel it, stay on the slot. */
    CANCEL_FETCH,

    /** Results/error showing: return to the composer. */
    RETURN_TO_COMPOSER,

    /** Composer idle: hand back to the caller/shell. */
    EXIT_DISCOVER,
}

/**
 * Shipped visualStage derivation, verbatim semantics: error wins;
 * canopy while fetching or when results actually hold picks (an
 * empty RESULTS stage falls back to composer, never a blank canopy);
 * composer otherwise (including LOADING with no fetch flag set).
 */
fun discoverPaneFor(
    stage: DiscoverStage,
    isFetching: Boolean,
    pickCount: Int,
): DiscoverPane = when {
    stage == DiscoverStage.ERROR -> DiscoverPane.ERROR
    isFetching || (stage == DiscoverStage.RESULTS && pickCount > 0) ->
        DiscoverPane.CANOPY
    else -> DiscoverPane.COMPOSER
}

/**
 * Shipped BackHandler semantics: disabled while any modal is open
 * (the sheet dismisses itself), else cancel-fetch, else
 * results/error back to composer, else exit. [modalOpen] is checked
 * first so callers can route one handler through this table.
 */
fun discoverBackAction(
    stage: DiscoverStage,
    isFetching: Boolean,
    modalOpen: Boolean,
): DiscoverBackAction = when {
    modalOpen -> DiscoverBackAction.DISMISS_MODAL
    isFetching -> DiscoverBackAction.CANCEL_FETCH
    stage == DiscoverStage.RESULTS || stage == DiscoverStage.ERROR ->
        DiscoverBackAction.RETURN_TO_COMPOSER
    else -> DiscoverBackAction.EXIT_DISCOVER
}

/**
 * Shipped hanging-canopy count: 0 off-canopy, 6 placeholder slots
 * while fetching, else picks capped at 6 (negative counts clamp).
 */
fun discoverHangingCount(pane: DiscoverPane, isFetching: Boolean, pickCount: Int): Int =
    when {
        pane != DiscoverPane.CANOPY -> 0
        isFetching -> 6
        else -> pickCount.coerceIn(0, 6)
    }

/** True for the discover route and its subpaths (nav normalisation). */
fun isDiscoverRoute(route: String?): Boolean {
    val base = route?.substringBefore('?')?.trim()?.trim('/')?.lowercase()
        .orEmpty()
    return base == NavTab.DISCOVER.route ||
        base.startsWith(NavTab.DISCOVER.route + "/")
}

/** Caller surfaces; null = unbound (honest placeholder / no modal). */
data class DiscoverSlots(
    val background: (@Composable () -> Unit)? = null,
    val composer: (@Composable () -> Unit)? = null,
    val canopy: (@Composable () -> Unit)? = null,
    val error: (@Composable () -> Unit)? = null,
    val keySetup: (@Composable () -> Unit)? = null,
    val seedPicker: (@Composable () -> Unit)? = null,
    val filters: (@Composable () -> Unit)? = null,
    val header: (@Composable () -> Unit)? = null,
    val footer: (@Composable () -> Unit)? = null,
)

/** Slot backing [modal], or null when the caller has not bound it. */
fun discoverModalSlot(
    modal: DiscoverModal,
    slots: DiscoverSlots,
): (@Composable () -> Unit)? = when (modal) {
    DiscoverModal.KEY_SETUP -> slots.keySetup
    DiscoverModal.SEED_PICKER -> slots.seedPicker
    DiscoverModal.FILTERS -> slots.filters
}

/**
 * Surfaces that would show the placeholder (panes) or silently not
 * open (modals) with these [slots], for a caller coverage audit
 * before composing. Background/header/footer are optional chrome
 * and never counted.
 */
fun discoverUnboundSurfaces(slots: DiscoverSlots): List<String> = buildList {
    if (slots.composer == null) add("composer")
    if (slots.canopy == null) add("canopy")
    if (slots.error == null) add("error")
    DiscoverModal.entries.forEach { modal ->
        if (discoverModalSlot(modal, slots) == null) {
            add("modal:" + modal.name.lowercase())
        }
    }
}

/**
 * Discover slot content: stage dispatch over caller surfaces only.
 * The caller owns all state (stage/fetch/pick count/modal), every
 * callback, and key presence as a plain boolean if it wants one --
 * no key, model, repository or DI is read here. [placeholderMessage]
 * is caller-labelled so no string resource is invented; the title
 * reuses the landed NavTab.DISCOVER label exactly as the shell does.
 * An unbound requested modal renders nothing (coverage-auditable via
 * [discoverUnboundSurfaces]) rather than trapping the user.
 */
@Composable
fun DiscoverSlotAssembly(
    stage: DiscoverStage,
    isFetching: Boolean,
    pickCount: Int,
    onExitDiscover: () -> Unit,
    modifier: Modifier = Modifier,
    openModal: DiscoverModal? = null,
    onCancelFetch: () -> Unit = {},
    onReturnToComposer: () -> Unit = {},
    onDismissModal: () -> Unit = {},
    placeholderMessage: String = "Not wired yet",
    placeholderActionLabel: String? = null,
    onPlaceholderAction: (() -> Unit)? = null,
    slots: DiscoverSlots = DiscoverSlots(),
) {
    val pane = discoverPaneFor(stage, isFetching, pickCount)

    // Shipped parity: while a modal is open its own handler owns
    // back, so this handler is disabled then (DISMISS_MODAL is for
    // callers routing a single handler through discoverBackAction).
    PlatformBackHandler(enabled = openModal == null) {
        when (discoverBackAction(stage, isFetching, modalOpen = false)) {
            DiscoverBackAction.CANCEL_FETCH -> onCancelFetch()
            DiscoverBackAction.RETURN_TO_COMPOSER -> onReturnToComposer()
            DiscoverBackAction.EXIT_DISCOVER -> onExitDiscover()
            DiscoverBackAction.DISMISS_MODAL -> onDismissModal()
        }
    }

    Box(modifier.fillMaxSize()) {
        slots.background?.invoke()
        Column(Modifier.fillMaxSize()) {
            slots.header?.invoke()
            Box(Modifier.weight(1f)) {
                val paneSlot = when (pane) {
                    DiscoverPane.COMPOSER -> slots.composer
                    DiscoverPane.CANOPY -> slots.canopy
                    DiscoverPane.ERROR -> slots.error
                }
                if (paneSlot != null) {
                    paneSlot()
                } else {
                    EmptyState(
                        title = stringResource(NavTab.DISCOVER.labelRes),
                        message = placeholderMessage,
                        icon = NavTab.DISCOVER.selectedIcon,
                        actionLabel = placeholderActionLabel,
                        onActionClick = onPlaceholderAction,
                    )
                }
            }
            slots.footer?.invoke()
        }
        if (openModal != null) {
            discoverModalSlot(openModal, slots)?.invoke()
        }
    }
}

/**
 * Feeder for the shell: `TavroAppShellSlots(discover = discoverShellSlot(...))`.
 * Constructing the slots/shell (and any entry install) stays with the
 * caller; this factory binds nothing by itself.
 */
fun discoverShellSlot(
    stage: DiscoverStage,
    isFetching: Boolean,
    pickCount: Int,
    onExitDiscover: () -> Unit,
    modifier: Modifier = Modifier,
    openModal: DiscoverModal? = null,
    onCancelFetch: () -> Unit = {},
    onReturnToComposer: () -> Unit = {},
    onDismissModal: () -> Unit = {},
    placeholderMessage: String = "Not wired yet",
    placeholderActionLabel: String? = null,
    onPlaceholderAction: (() -> Unit)? = null,
    slots: DiscoverSlots = DiscoverSlots(),
): @Composable () -> Unit = {
    DiscoverSlotAssembly(
        stage = stage,
        isFetching = isFetching,
        pickCount = pickCount,
        onExitDiscover = onExitDiscover,
        modifier = modifier,
        openModal = openModal,
        onCancelFetch = onCancelFetch,
        onReturnToComposer = onReturnToComposer,
        onDismissModal = onDismissModal,
        placeholderMessage = placeholderMessage,
        placeholderActionLabel = placeholderActionLabel,
        onPlaceholderAction = onPlaceholderAction,
        slots = slots,
    )
}
