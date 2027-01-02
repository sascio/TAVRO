// TAVRO DI — iOS platform assembly (sascio). Compile/device UNVERIFIED.
// UNWIRED: nothing calls this yet. Entry-install is a separate gate:
// Swift shell must supply CorePaths (filesDir = app Documents), link the
// Security framework and verify the keychain-access-groups entitlement
// on device before install. Secrets go to Keychain only, never
// NSUserDefaults.
package com.tavro.di

import com.tavro.core.CorePaths
import com.tavro.core.KeychainSecretStore
import platform.Foundation.NSUUID

/**
 * Build the single process AppContainer. Caller duties: call exactly
 * once, TavroDi.install() the result once, then
 * core.loadPrefsAndProfiles() before UI reads state. A second container
 * over the same named stores would split StateFlow state.
 *
 * iOS-only parts stay here: Keychain secrets and NSUUID ids
 * (NSUUID().UUIDString spelling follows earlier staging; CI verifies).
 * Shared wiring (distinct named stores, one secrets instance, avatar
 * cycle, loud-TODO slots) is [assembleAppContainer].
 */
fun createIosAppContainer(paths: CorePaths): AppContainer =
    assembleAppContainer(
        paths = paths,
        secrets = KeychainSecretStore(),
        newId = { NSUUID().UUIDString },
    )
