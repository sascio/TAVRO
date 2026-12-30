// TAVRO canonical core API surface (sascio). V2 is canonical; V1 deleted, no aliases.
// Trimmed from v1v2-unify agentA CoreServices.kt for the core-API-surface slice:
// ONLY the TavroCore interface lands here. CorePaths already landed separately
// (core/CorePaths.kt, S2); expect createTavroCore stays HELD until S7 (no honest
// actual until Plugin/Services impls exist; pushing the expect early = P0 compile
// fail on every target). Compile UNVERIFIED at staging time.
package com.tavro.core

/**
 * Composition root replacing every `X.getInstance(context)` in UI.
 * Built once per platform; Android actual captures Context internally,
 * iOS actual uses Foundation dirs/Keychain. UI/VMs see only interfaces.
 *
 * Canonical binding: preferences -> PreferencesImpl, profiles -> ProfileImpl
 * (both landed); library/playlists/downloads/sync impls HOLD (draft_* /
 * invented stores, S6a API-shape ruling pending); plugins/services NO IMPL.
 * plugins/services stay REQUIRED (not nullable, not removed): nullable would
 * push null-checks into every VM; removal breaks the VM deps plan.
 * Factory contract (S7): actual must call load() on preferences/profiles/
 * library/playlists/downloads/sync before returning.
 */
interface TavroCore {
    val preferences: PreferencesApi
    val profiles: ProfileApi
    val library: LibraryApi
    val playlists: PlaylistApi
    val downloads: DownloadApi
    val sync: SyncApi
    val plugins: PluginAddonApi
    val services: ServicesApi
}
