// TAVRO Android entry assembly PREP (sascio, expert CY round25).
// Compile UNVERIFIED. UNWIRED: no Application/Activity/entry calls this,
// TavroDi.install is not performed, DI S6a and secret migration stay
// held (legacy = null remains inside createAndroidAppContainer; no
// secret is read, passed, or bound here).
package com.tavro.di

import android.content.Context
import com.tavro.core.CorePaths
import com.tavro.core.network.bindDohDnsTelemetry

/**
 * The one composition the future Android wiring slice calls, once its
 * entry-install gate passes (duplicate "tavro_settings" delegate in
 * :app removed/shared): bindDohDnsTelemetry() first, then
 * createAndroidAppContainer, in that order and no other.
 *
 * Caller duties that remain held and are NOT done here: call this
 * before first DohDns.sharedBaseClient/metadataClient access (the lazy
 * client freezes the bound listener), TavroDi.install() the result
 * exactly once, then core.loadPrefsAndProfiles() before UI reads
 * state. Until a caller exists, shared DohDns clients carry no
 * telemetry and no container exists — current behaviour, unchanged.
 */
fun prepareAndroidEntryAssembly(paths: CorePaths, context: Context): AppContainer =
    prepareEntryAssembly(
        plan = EntryAssemblyPlan.android(),
        bindTelemetry = ::bindDohDnsTelemetry,
        assembleAppContainer = { createAndroidAppContainer(paths, context) },
    )
