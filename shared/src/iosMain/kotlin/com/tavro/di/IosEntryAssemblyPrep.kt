// TAVRO iOS entry assembly PREP (sascio, expert CY round25).
// Compile UNVERIFIED. UNWIRED: no Swift shell/entry calls this,
// TavroDi.install is not performed, DI S6a stays held, and no secret
// is read or bound here (Keychain stays inside createIosAppContainer).
package com.tavro.di

import com.tavro.core.CorePaths

/**
 * The one composition the future iOS wiring slice calls, once its
 * entry-install gate passes (Swift shell supplies CorePaths, Security
 * framework linked, keychain-access-groups entitlement verified on
 * device): assemble the container, with no DohDns telemetry bind —
 * DohDns/BandwidthEstimator/VaultCallTelemetry are androidMain only
 * and the plain iOS TavroHttp actual stays.
 *
 * Caller duties that remain held and are NOT done here:
 * TavroDi.install() the result exactly once, then
 * core.loadPrefsAndProfiles() before UI reads state. Until a caller
 * exists, no container exists — current behaviour, unchanged.
 */
fun prepareIosEntryAssembly(paths: CorePaths): AppContainer =
    prepareEntryAssembly(
        plan = EntryAssemblyPlan.ios(),
        assembleAppContainer = { createIosAppContainer(paths) },
    )
