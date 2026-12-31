// Expert DB round26 settings lane (sascio): head d8ccd1a, PR77 68c7dd0.
// Caller-resolved opaque-id seam for RepoPluginsScreen + ProviderDetailSheet.
// The repository manifest URL never crosses (its query can carry
// credentials): the caller retains it behind the opaque repositoryId /
// PluginRepositoryRow.id from the CX plugins seam, resolves fetch/cache and
// canonical-id installed matching itself, and passes only display fields
// plus pre-resolved installed/installing/testing/health state. PluginManifest
// itself does not cross either, so its site/download URLs stay caller-side.
// No secret, GiftModels/StreamModels, entry, DI S6a or draft_* binding.
// Compile UNVERIFIED; CI at pushed head is the gate.
package com.tavro.ui.settings.models

/**
 * One scraper offered by a repository, flattened from the caller's
 * PluginManifest + PluginManagerViewModel state. [id] is the caller key
 * every action reports back; [isInstalled]/[isInstalling]/[isTesting]/
 * [health] are caller-resolved (PR77 matched them via canonical repo id
 * derived from the manifest URL, which is exactly what must not cross).
 */
data class RepoPluginRow(
    val id: String,
    val name: String,
    val version: Int = 0,
    val versionName: String = "",
    val author: String = "",
    val description: String = "",
    val supportedTypes: List<String> = emptyList(),
    val isInstalled: Boolean = false,
    val isInstalling: Boolean = false,
    val isTesting: Boolean = false,
    val health: PluginHealthState? = null,
)

/** PR77 version label: versionName, falling back to the numeric version. */
fun repoPluginVersionLabel(row: RepoPluginRow): String =
    row.versionName.ifBlank { row.version.toString() }

/** Category filter pills (PR77 RepoPluginsScreen list, verbatim). */
val REPO_PLUGIN_CATEGORY_FILTERS: List<String> = listOf(
    "All",
    "Movies",
    "TV Series",
    "Anime",
    "Asian Dramas",
)

/** Category filter (PR77 RepoPluginsScreen derivation, verbatim). */
fun filterRepoPlugins(
    plugins: List<RepoPluginRow>,
    selectedCategory: String,
): List<RepoPluginRow> = when (selectedCategory) {
    "All" -> plugins
    "Movies" -> plugins.filter { p ->
        p.supportedTypes.any { it.contains("movie", ignoreCase = true) }
    }
    "TV Series" -> plugins.filter { p ->
        p.supportedTypes.any {
            it.contains("series", ignoreCase = true) || it.contains("tv", ignoreCase = true)
        }
    }
    "Anime" -> plugins.filter { p ->
        p.supportedTypes.any { it.contains("anime", ignoreCase = true) }
    }
    "Asian Dramas" -> plugins.filter { p ->
        p.supportedTypes.any {
            it.contains("drama", ignoreCase = true) || it.contains("asian", ignoreCase = true)
        }
    }
    else -> plugins
}

/**
 * Every caller-owned action behind the repo plugins page. Defaults are
 * no-ops (result callbacks never fire), matching the landed settings
 * pages' unwired-default pattern; a caller with a real repository MUST
 * supply these and feed state back through the page params. Result
 * signatures mirror PR77 PluginManagerViewModel (installAllInRepo count,
 * installPlugin success, uninstallPlugin completion).
 */
data class RepoPluginsPageActions(
    /**
     * Load (or retry) the repository behind [repositoryId]: caller checks
     * its cache / fetches its retained manifest URL, then updates the
     * page's plugins/isLoading/loadError/title/host params. Fired once on
     * entry (LaunchedEffect) and again from the error-state Retry button.
     */
    val requestLoad: (repositoryId: String) -> Unit = {},
    /** Install every uninstalled scraper; result is the installed count. */
    val installAll: (repositoryId: String, onResult: (Int) -> Unit) -> Unit =
        { _, _ -> },
    /**
     * PR77 "Update all" is the same installAllInRepo call with different
     * toast text; kept as its own callback so the caller may alias or
     * diverge. Result is the updated count.
     */
    val updateAll: (repositoryId: String, onResult: (Int) -> Unit) -> Unit =
        { _, _ -> },
    val installPlugin: (pluginId: String, onResult: (Boolean) -> Unit) -> Unit =
        { _, _ -> },
    val uninstallPlugin: (pluginId: String, onComplete: (Boolean) -> Unit) -> Unit =
        { _, _ -> },
    /** Health probe; outcome returns via the row's health/isTesting. */
    val testPlugin: (pluginId: String) -> Unit = {},
)
