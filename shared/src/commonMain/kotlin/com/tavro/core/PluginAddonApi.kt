// TAVRO canonical API — LOCAL STAGING (sascio, 2026-12-30), compile UNVERIFIED.
// Agent A v1v2-unify: V2 is canonical, V1 deleted (no aliases). See ../../../../REPORT.md
// NO IMPL anywhere. PluginRef/AddonRef placeholders — agentB models replace.
// TavroCore.plugins stays required: blocks createTavroCore actual (see CoreServices).
package com.tavro.core

import kotlinx.coroutines.flow.StateFlow

data class PluginRef(val id: String, val name: String, val enabled: Boolean)
data class AddonRef(val id: String, val name: String, val manifestUrl: String, val enabled: Boolean)

/** Replaces PluginRepositoryService + AddonRepository getInstance (2+2),
 *  settings plugins pages + MediaDetailsScreen. QuickJS engine stays core. */
interface PluginAddonApi {
    val plugins: StateFlow<List<PluginRef>>
    val addons: StateFlow<List<AddonRef>>
    suspend fun installPlugin(source: String): Result<PluginRef> // url or file path
    suspend fun setPluginEnabled(id: String, enabled: Boolean)
    suspend fun removePlugin(id: String)
    suspend fun installAddon(manifestUrl: String): Result<AddonRef>
    suspend fun setAddonEnabled(id: String, enabled: Boolean)
    suspend fun removeAddon(id: String)
    suspend fun resolveStreams(media: MediaRef): Result<List<String>> // stream urls
}
