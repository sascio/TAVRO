// Expert CX round25 settings lane (sascio): head 1a1092e, PR77 68c7dd0.
// Caller-resolved presence/state seam for PluginsSettingsPage. No secret or
// identity binding: debrid presence crosses only as [hasActiveDebrid]-style
// booleans (caller derives it from its own keys, which never enter shared
// UI), addon manifest URLs (whose query can carry configure credentials)
// stay caller-side behind opaque row ids, and every install/remove/test/
// configure action is a caller callback. Held GiftModels/StreamModels/
// entry/DI S6a/secret migration/draft_* untouched. Compile UNVERIFIED.
package com.tavro.ui.settings.models

import com.tavro.core.model.PluginManifest

/**
 * One installed repository row. [id] is an opaque caller key (the caller
 * retains the real URL); [name]/[hostLabel] are display-only, so a URL
 * carrying a token is never rendered or navigated with from shared UI.
 */
data class PluginRepositoryRow(
    val id: String,
    val name: String,
    val hostLabel: String,
    val scraperCount: Int = 0,
    /** Ids of scrapers this repo offers, for the summary available count. */
    val scraperIds: List<String> = emptyList(),
)

/**
 * One installed Stremio addon row, flattened from the caller's managed
 * addon. The manifest URL itself (and any configure query on it) is not
 * part of this row: configure/refresh/remove go through
 * [PluginsPageActions] by [id] and the caller resolves the real URL.
 */
data class PluginAddonRow(
    val id: String,
    val displayTitle: String,
    val version: String? = null,
    val description: String? = null,
    val enabled: Boolean = true,
    /** Presence only: whether a configure action exists for this addon. */
    val configurable: Boolean = false,
)

/** Last health-test outcome for one scraper (PR77 PluginHealth fields). */
data class PluginHealthState(
    val isWorking: Boolean,
    val message: String,
)

/** Summary-header counts (PR77 PluginsSettingsPage derivation, verbatim). */
data class PluginsSummaryCounts(
    val downloaded: Int,
    val disabled: Int,
    val notDownloaded: Int,
)

fun pluginsSummaryCounts(
    installedPlugins: List<PluginManifest>,
    repositories: List<PluginRepositoryRow>,
): PluginsSummaryCounts {
    val repoScraperIds = repositories.flatMap { it.scraperIds }.toSet()
    val installedIds = installedPlugins.map { it.id }.toSet()
    val totalAvailable = (repoScraperIds + installedIds).size
    return PluginsSummaryCounts(
        downloaded = installedPlugins.count { it.isEnabled },
        disabled = installedPlugins.count { !it.isEnabled },
        notDownloaded = (totalAvailable - installedPlugins.size).coerceAtLeast(0),
    )
}

/** Scrapers-tab live filter (PR77 semantics: name/description/types/id). */
fun filterInstalledScrapers(
    installedPlugins: List<PluginManifest>,
    query: String,
): List<PluginManifest> {
    val base = installedPlugins.distinctBy { it.id }
    if (query.isBlank()) return base
    val q = query.trim().lowercase()
    return base.filter { p ->
        p.name.lowercase().contains(q) ||
            p.description.lowercase().contains(q) ||
            p.supportedTypes.any { it.lowercase().contains(q) } ||
            p.id.lowercase().contains(q)
    }
}

/**
 * Display fallbacks a caller can use when building [PluginRepositoryRow]s
 * from its retained URLs (PR77 row derivation). Kept here so the page never
 * needs the raw URL; callers with token-bearing URLs should pass their own
 * [PluginRepositoryRow.name]/[PluginRepositoryRow.hostLabel] instead.
 */
fun pluginRepositoryDisplayName(url: String): String =
    url.substringAfterLast("/").substringBefore(".json").ifBlank { url }

fun pluginRepositoryHostLabel(url: String): String =
    url.removePrefix("https://").removePrefix("http://").substringBefore("/")

/**
 * Every caller-owned action behind the plugins page. Defaults are no-ops
 * (result callbacks never fire), matching the landed settings pages'
 * unwired-default pattern; a caller with real plugin/addon state MUST
 * supply these. Result signatures mirror PR77 PluginManagerViewModel.
 */
data class PluginsPageActions(
    /** Duplicate checks stay caller-side so installed URLs never cross. */
    val isRepositoryInstalled: (url: String) -> Boolean = { false },
    val isAddonInstalled: (url: String) -> Boolean = { false },
    val addRepository: (url: String, onResult: (Boolean, String?) -> Unit) -> Unit =
        { _, _ -> },
    val installAddon: (url: String, onResult: (Boolean, String?) -> Unit) -> Unit =
        { _, _ -> },
    val syncCommunityRepository: (onResult: (Boolean, String?) -> Unit) -> Unit = {},
    val updateAllReposAndAddons: (onResult: (Boolean, String) -> Unit) -> Unit = {},
    val updateAllAddons: (onResult: (Boolean, String) -> Unit) -> Unit = {},
    val updateRepository: (repositoryId: String, onResult: (Boolean, String) -> Unit) -> Unit =
        { _, _ -> },
    val removeRepository: (repositoryId: String) -> Unit = {},
    val removeAddon: (addonId: String) -> Unit = {},
    val toggleAddon: (addonId: String, enabled: Boolean) -> Unit = { _, _ -> },
    val refreshAddon: (addonId: String) -> Unit = {},
    /**
     * Caller builds the configure URL from its retained manifest URL
     * (query included) and opens it externally; shared UI only learns
     * success/failure via [onError]. No configure URL crosses the seam.
     */
    val openAddonConfigure: (addonId: String, onError: (String) -> Unit) -> Unit =
        { _, _ -> },
    val togglePluginEnabled: (PluginManifest) -> Unit = {},
    val uninstallPlugin: (PluginManifest, onComplete: (Boolean) -> Unit) -> Unit =
        { _, _ -> },
    val testPlugin: (PluginManifest) -> Unit = {},
    val setP2pStreamsEnabled: (Boolean) -> Unit = {},
    /** Walkthrough/onboarding completion hook (PR77 coordinator call). */
    val onRepositoryInstalled: () -> Unit = {},
)
