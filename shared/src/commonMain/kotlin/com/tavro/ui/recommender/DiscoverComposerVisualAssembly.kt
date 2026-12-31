// Expert FE round39 discover composer visual lane (sascio, 2026-12-31).
// Head c0535db (PR #40 kmp/shared-integration, draft; Big33 FB landed,
// EY landed Big32) per task/board; board + expert-ey-rec2/REPORT.md +
// expert-fb-pick/REPORT.md plain-read, shipped RecommenderScreen
// plain-read (composer/canopy chrome order + landed recommender_*
// strings), local tree plain-read only (no fetch/checkout/build;
// destination absent there). Compile UNVERIFIED. UNWIRED: no caller,
// screen, ViewModel, repository, DI (S6a held) or entry install
// (held) binds this yet; GiftModels/StreamModels/draft_* untouched.
//
// Safest visual assembly on top of EY + FB (FB next-slice): the
// shipped screen's structure/chrome with landed strings and EY/FB
// derivations, while every heavy visual surface (organic background/
// atlas, glass mood pad, hanging-card simulation, focused glass
// panel, sheets) stays a caller slot in [DiscoverVisualSlots].
// Defaults are honest plain chrome (headline, whisper, seeds/filters
// bar, primary button, pick rows, refinement dock, error actions),
// never fabricated artwork: pick artwork/open/bookmark need the full
// item, which the caller resolves via FB CuratedPickMediaResolver
// inside its own slots/callbacks.
//
// SECRET BOUNDARY: key crosses ONLY as boolean -- EY
// DiscoverComposerState.canCurate / DiscoverAssemblyState.keyDot
// (EP RecommenderKeyPresence.hasGeminiKey underneath). No key,
// masked form, vault, catalog, client or repository is bound,
// referenced or accepted as a parameter; key setup is the EY
// DiscoverModalRequest / primary dispatch caller seam only.
package com.tavro.ui.recommender

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.action_clear
import tavro.generated.resources.action_retry
import tavro.generated.resources.onboarding_back
import tavro.generated.resources.recommender_adjust
import tavro.generated.resources.recommender_api_key_desc
import tavro.generated.resources.recommender_composer_headline
import tavro.generated.resources.recommender_connect_google_key
import tavro.generated.resources.recommender_error_title
import tavro.generated.resources.recommender_filters
import tavro.generated.resources.recommender_filters_count
import tavro.generated.resources.recommender_find_anime
import tavro.generated.resources.recommender_find_movies
import tavro.generated.resources.recommender_find_series
import tavro.generated.resources.recommender_find_something
import tavro.generated.resources.recommender_generic_error
import tavro.generated.resources.recommender_key_cue
import tavro.generated.resources.recommender_pad_dark
import tavro.generated.resources.recommender_pad_fast
import tavro.generated.resources.recommender_pad_light
import tavro.generated.resources.recommender_pad_slow
import tavro.generated.resources.recommender_previous_picks
import tavro.generated.resources.recommender_season_sakura
import tavro.generated.resources.recommender_season_winter
import tavro.generated.resources.recommender_seeds_count
import tavro.generated.resources.recommender_similar_to
import tavro.generated.resources.recommender_watch
import tavro.generated.resources.recommender_whisper_placeholder

/** Header chrome element, in shipped order (EY canopy flags drive it). */
enum class DiscoverHeaderChrome { SEASON, PREVIOUS_WAVE, ADJUST_MOOD, KEY_TILE }

/**
 * Shipped header: season toggle always; on an idle canopy the
 * previous-wave/adjust actions replace the key tile (EY
 * showPreviousWave/showAdjustMood/showKeyTile), else key tile only.
 */
fun discoverHeaderChrome(state: DiscoverAssemblyState): List<DiscoverHeaderChrome> =
    buildList {
        add(DiscoverHeaderChrome.SEASON)
        if (state.canopy.showPreviousWave) add(DiscoverHeaderChrome.PREVIOUS_WAVE)
        if (state.canopy.showAdjustMood) add(DiscoverHeaderChrome.ADJUST_MOOD)
        if (state.canopy.showKeyTile) add(DiscoverHeaderChrome.KEY_TILE)
    }

/** One visible canopy row: FB pick + EY index/chrome derivations. */
data class DiscoverPickRow(
    val index: Int,
    val pick: CuratedPick,
    val isActive: Boolean,
    val isFocused: Boolean,
    /** FB-sanitised accent, or null; colour parsing stays caller-side. */
    val accentHex: String?,
)

/**
 * Visible canopy rows: FB distinct+cap-6 first, then EY
 * visiblePickCount; focused only where EY focusedIndex lands (-1
 * while fetching/off-canopy focuses nothing). Fetching shows no
 * rows -- shipped placeholder slots are the caller's hanging slot.
 */
fun discoverPickRows(
    state: DiscoverAssemblyState,
    picks: List<CuratedPick>,
): List<DiscoverPickRow> {
    if (state.pane != DiscoverPane.CANOPY || state.isFetching) return emptyList()
    return picks.distinctPicksCapped()
        .take(state.canopy.visiblePickCount)
        .mapIndexed { index, pick ->
            DiscoverPickRow(
                index = index,
                pick = pick,
                isActive = index == state.canopy.activeIndex,
                isFocused = index == state.canopy.focusedIndex,
                accentHex = sanitizedAccentHex(pick.accentHex),
            )
        }
}

/** Focused row for the panel slot, or null (fetching/off-canopy). */
fun discoverFocusedRow(
    state: DiscoverAssemblyState,
    picks: List<CuratedPick>,
): DiscoverPickRow? = discoverPickRows(state, picks).firstOrNull { it.isFocused }

/**
 * Caller visual seams; null = honest default chrome below (panes)
 * or nothing (modals, DZ parity). Heavy surfaces bind here:
 * [background] organic/atlas, [moodPad] glass pad (warmth/pace via
 * EY callbacks), [hangingCard] per-row hanging simulation (artwork
 * via FB resolver), [focusedPanel] glass panel, sheets for modals.
 */
data class DiscoverVisualSlots(
    val background: (@Composable () -> Unit)? = null,
    val moodPad: (@Composable (DiscoverComposerState) -> Unit)? = null,
    val hangingCard: (@Composable (DiscoverPickRow) -> Unit)? = null,
    val focusedPanel: (@Composable (DiscoverPickRow) -> Unit)? = null,
    val keySetup: (@Composable () -> Unit)? = null,
    val seedPicker: (@Composable () -> Unit)? = null,
    val filters: (@Composable () -> Unit)? = null,
)

/** Slot backing [modal], or null when the caller has not bound it. */
fun discoverVisualModalSlot(
    modal: DiscoverModal,
    slots: DiscoverVisualSlots,
): (@Composable () -> Unit)? = when (modal) {
    DiscoverModal.KEY_SETUP -> slots.keySetup
    DiscoverModal.SEED_PICKER -> slots.seedPicker
    DiscoverModal.FILTERS -> slots.filters
}

/**
 * Discover composer visual assembly over EY state + FB picks.
 * Caller owns all state holding, curation, key setup, seed search
 * and pick resolution; [callbacks]/[pickCallbacks] are the EY/FB
 * seams (all no-op defaults, so unwired renders safely). Key
 * presence is read only as the EY boolean derivations in [state].
 */
@Composable
fun DiscoverComposerVisualAssembly(
    state: DiscoverAssemblyState,
    picks: List<CuratedPick> = emptyList(),
    modifier: Modifier = Modifier,
    callbacks: DiscoverAssemblyCallbacks = DiscoverAssemblyCallbacks(),
    pickCallbacks: CuratedPickCallbacks = CuratedPickCallbacks(),
    slots: DiscoverVisualSlots = DiscoverVisualSlots(),
) {
    Box(modifier.fillMaxSize()) {
        slots.background?.invoke()
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            DiscoverHeaderChromeRow(state, callbacks)
            when (state.pane) {
                DiscoverPane.COMPOSER ->
                    DiscoverComposerPane(state, callbacks, slots)
                DiscoverPane.CANOPY ->
                    DiscoverCanopyPane(state, picks, callbacks, pickCallbacks, slots)
                DiscoverPane.ERROR ->
                    DiscoverErrorPane(state, callbacks)
            }
        }
        // Unbound requested modal renders nothing (DZ parity); the
        // caller audits coverage via discoverVisualModalSlot.
        state.openModal?.let { discoverVisualModalSlot(it, slots)?.invoke() }
    }
}

@Composable
private fun DiscoverHeaderChromeRow(
    state: DiscoverAssemblyState,
    callbacks: DiscoverAssemblyCallbacks,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        discoverHeaderChrome(state).forEach { chrome ->
            when (chrome) {
                DiscoverHeaderChrome.SEASON -> TextButton(
                    onClick = {
                        // Shipped toggle: other season, reselect no-op
                        // is EY discoverSeasonChange caller-side.
                        val other = RecommenderSeason.entries
                            .first { it != state.composer.season }
                        discoverSeasonChange(state.composer.season, other)
                            ?.let(callbacks.onSeasonSelected)
                    },
                ) {
                    Text(
                        stringResource(
                            when (state.composer.season) {
                                RecommenderSeason.SAKURA ->
                                    Res.string.recommender_season_sakura
                                RecommenderSeason.WINTER ->
                                    Res.string.recommender_season_winter
                            },
                        ),
                    )
                }
                DiscoverHeaderChrome.PREVIOUS_WAVE -> TextButton(
                    onClick = callbacks.onPreviousWave,
                ) { Text(stringResource(Res.string.recommender_previous_picks)) }
                DiscoverHeaderChrome.ADJUST_MOOD -> TextButton(
                    onClick = callbacks.onReturnToComposer,
                ) { Text(stringResource(Res.string.recommender_adjust)) }
                DiscoverHeaderChrome.KEY_TILE -> TextButton(
                    onClick = {
                        callbacks.onModalRequest(
                            discoverOpenKeySetupRequest(
                                DiscoverKeySetupIntent.SETTINGS_ONLY,
                            ),
                        )
                    },
                ) {
                    // Boolean dot only: present/absent, never the key.
                    val dot = if (state.keyDot == DiscoverKeyDot.PRESENT) "●" else "○"
                    Text("$dot ${stringResource(Res.string.recommender_api_key_desc)}")
                }
            }
        }
    }
}

@Composable
private fun DiscoverComposerPane(
    state: DiscoverAssemblyState,
    callbacks: DiscoverAssemblyCallbacks,
    slots: DiscoverVisualSlots,
) {
    val composer = state.composer
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(Res.string.recommender_composer_headline),
            style = MaterialTheme.typography.headlineMedium,
        )
        if (slots.moodPad != null) {
            slots.moodPad.invoke(composer)
        } else {
            // Honest pad placeholder: shipped axis labels only; the
            // glass pad + drag handling bind via the moodPad slot.
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(stringResource(Res.string.recommender_pad_dark))
                Text(stringResource(Res.string.recommender_pad_light))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(stringResource(Res.string.recommender_pad_slow))
                Text(stringResource(Res.string.recommender_pad_fast))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (composer.whisperPresent) {
                    composer.mood.whisperPrompt
                } else {
                    stringResource(Res.string.recommender_whisper_placeholder)
                },
                modifier = Modifier.weight(1f),
            )
            if (composer.whisperPresent) {
                TextButton(onClick = { callbacks.onWhisperChanged("") }) {
                    Text(stringResource(Res.string.action_clear))
                }
            }
        }
        // Shipped split bar: Similar to… | Filters (counts from EY).
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            TextButton(
                onClick = { callbacks.onModalRequest(discoverOpenSeedsRequest()) },
            ) {
                Text(
                    if (composer.seedCount == 0) {
                        stringResource(Res.string.recommender_similar_to)
                    } else {
                        stringResource(
                            Res.string.recommender_seeds_count,
                            composer.seedCount,
                        )
                    },
                )
            }
            TextButton(
                onClick = { callbacks.onModalRequest(discoverOpenFiltersRequest()) },
            ) {
                Text(
                    if (composer.activeFilterCount > 0) {
                        stringResource(
                            Res.string.recommender_filters_count,
                            composer.activeFilterCount,
                        )
                    } else {
                        stringResource(Res.string.recommender_filters)
                    },
                )
            }
        }
        Button(
            onClick = { callbacks.onPrimary(composer.primaryDispatch) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(
                    when (composer.primaryAction) {
                        DiscoverPrimaryAction.CONNECT_KEY ->
                            Res.string.recommender_connect_google_key
                        DiscoverPrimaryAction.FIND_MOVIES ->
                            Res.string.recommender_find_movies
                        DiscoverPrimaryAction.FIND_SERIES ->
                            Res.string.recommender_find_series
                        DiscoverPrimaryAction.FIND_ANIME ->
                            Res.string.recommender_find_anime
                        DiscoverPrimaryAction.FIND_SOMETHING ->
                            Res.string.recommender_find_something
                    },
                ),
            )
        }
        if (!composer.canCurate) {
            Text(
                text = stringResource(Res.string.recommender_key_cue),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun DiscoverCanopyPane(
    state: DiscoverAssemblyState,
    picks: List<CuratedPick>,
    callbacks: DiscoverAssemblyCallbacks,
    pickCallbacks: CuratedPickCallbacks,
    slots: DiscoverVisualSlots,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isFetching) {
            // Shipped hanging placeholders are caller simulation;
            // default is progress over the EY hanging count only.
            CircularProgressIndicator()
            Text("${state.canopy.hangingCount}")
        } else {
            discoverPickRows(state, picks).forEach { row ->
                if (slots.hangingCard != null) {
                    slots.hangingCard.invoke(row)
                } else {
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button) {
                                callbacks.onSelectPick(row.index)
                            }
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = row.pick.identity.title,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = row.pick.reason,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            discoverFocusedRow(state, picks)?.let { row ->
                if (slots.focusedPanel != null) {
                    slots.focusedPanel.invoke(row)
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = row.pick.identity.title,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { pickCallbacks.onOpenPick(row.pick) }) {
                            Text(stringResource(Res.string.recommender_watch))
                        }
                    }
                }
            }
        }
        // Refinement dock: EP shift labels, EY refreshing flag.
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            state.canopy.refinementShifts.forEach { shift ->
                TextButton(
                    onClick = { callbacks.onRefine(shift) },
                    enabled = !state.canopy.refinementRefreshing,
                ) { Text(shift.label) }
            }
        }
    }
}

@Composable
private fun DiscoverErrorPane(
    state: DiscoverAssemblyState,
    callbacks: DiscoverAssemblyCallbacks,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(Res.string.recommender_error_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(stringResource(Res.string.recommender_generic_error))
        // EY error actions verbatim order; labels are landed strings.
        state.errorActions.forEach { action ->
            Button(
                onClick = { callbacks.onErrorAction(action) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        when (action) {
                            DiscoverErrorAction.OPEN_KEY_SETUP ->
                                Res.string.recommender_connect_google_key
                            DiscoverErrorAction.RETRY -> Res.string.action_retry
                            DiscoverErrorAction.BACK_TO_COMPOSER ->
                                Res.string.onboarding_back
                        },
                    ),
                )
            }
        }
    }
}
