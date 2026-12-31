// TAVRO DI — Android platform assembly (sascio). Compile/device UNVERIFIED.
// UNWIRED: nothing calls this yet. Entry-install is a separate gate:
// before any Application/Activity calls this, the duplicate
// "tavro_settings" DataStore delegate in :app (PreferencesRepository)
// must be removed/shared, or two DataStore instances on one file crash.
// Legacy secret migration stays OFF (legacy = null) until its enable
// gates pass; landing this file does not enable migration.
package com.tavro.di

import android.content.Context
import com.tavro.core.CorePaths
import com.tavro.core.KeystoreSecretStore
import com.tavro.core.registerTavroAndroidContext
import java.util.UUID

/**
 * Build the single process AppContainer. Caller duties: call exactly
 * once, TavroDi.install() the result once, then
 * core.loadPrefsAndProfiles() before UI reads state. A second container
 * over the same named stores would split StateFlow state.
 *
 * Android-only parts stay here: Context registration (the named-store
 * actual fails loud without it) and Keystore secrets with legacy
 * migration OFF. Shared wiring (distinct named stores, one secrets
 * instance, avatar cycle, loud-TODO slots) is [assembleAppContainer].
 */
fun createAndroidAppContainer(paths: CorePaths, context: Context): AppContainer {
    registerTavroAndroidContext(context)
    val secrets = KeystoreSecretStore(context.applicationContext, legacy = null)
    return assembleAppContainer(
        paths = paths,
        secrets = secrets,
        newId = { UUID.randomUUID().toString() },
    )
}
