// TAVRO getInstance rewire batch-1 (LOCAL staging, sascio). Compile UNVERIFIED.
// Per-field Flow views over PreferencesApi.state so legacy
// PreferencesRepository.<field>.collect sites rewire mechanically:
//   PreferencesRepository.getInstance(ctx).amoledMode
//     -> TavroDi.require().core.preferences.amoledModeFlow()
// distinctUntilChanged preserves per-field emission semantics (state
// updates to other fields do not re-emit). Initial value = current state,
// matching DataStore Flow first emission after load(); callers keeping
// collectAsState(initial=...) defaults are unaffected pre-load.
package com.tavro.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

fun PreferencesApi.reduceMotionFlow(): Flow<Boolean> =
    state.map { it.reduceMotion }.distinctUntilChanged()
fun PreferencesApi.amoledModeFlow(): Flow<Boolean> =
    state.map { it.amoledMode }.distinctUntilChanged()
fun PreferencesApi.uiBlurEnabledFlow(): Flow<Boolean> =
    state.map { it.uiBlurEnabled }.distinctUntilChanged()
fun PreferencesApi.glassStyleFlow(): Flow<GlassStyle> =
    state.map { it.glassStyle }.distinctUntilChanged()
fun PreferencesApi.hapticFeedbackEnabledFlow(): Flow<Boolean> =
    state.map { it.hapticFeedbackEnabled }.distinctUntilChanged()
fun PreferencesApi.defaultQualityFlow(): Flow<String> =
    state.map { it.defaultQuality }.distinctUntilChanged()
// NOTE: typographyState deliberately NOT adapted: legacy
// TypographyPreferencesState (AppFontManager sync merge, activeSummaryLabel)
// != core TypographyState (6 raw keys). Needs typography slice decision.
