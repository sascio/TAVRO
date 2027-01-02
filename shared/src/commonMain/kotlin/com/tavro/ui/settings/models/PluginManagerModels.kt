// Expert GM round52 (sascio): head ebddfb2 (task-stated; local checkout
// d390a7a), shipped PluginManagerScreen.kt 1536L visual-assembly safest
// sub-slice. Caller-resolved opaque-id seam: no PluginManagerViewModel, no
// PluginManifest (site/download URLs stay caller-side), no repository URL
// (query can carry credentials; caller retains it behind the opaque id and
// passes a sanitised display label), no PluginRepositoryService constants,
// no file-picker Uri, clipboard, snackbar or secret. Add-source sheet and
// add-catalog dialog are deliberately NOT in this slice: the caller owns
// them behind onAddSource/onAddRepo. Held/secret untouched.
// Compile UNVERIFIED.
package com.tavro.ui.settings.models

/** Shipped PluginManagerViewModel.Tab, mirrored without the ViewModel. */
enum class PluginManagerTab { INSTALLED, MARKETPLACE, REPOSITORIES }

/**
 * One installed source, flattened from the caller's PluginManifest.
 * [id] is the opaque caller key every action reports back.
 * [languageLabel] defaults to the shipped hardcoded "EN" badge.
 */
data class InstalledPluginRow(
    val id: String,
    val name: String,
    val version: Int = 0,
    val versionName: String = "",
    val description: String = "",
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val languageLabel: String = "EN",
)

/** One community/marketplace source, flattened from PluginManifest. */
data class CommunityPluginRow(
    val id: String,
    val name: String,
    val version: Int = 0,
    val versionName: String = "",
    val description: String = "",
    val supportedTypes: List<String> = emptyList(),
)

/**
 * One provider repository box. [id] is opaque: the caller retains the real
 * repository URL (shipped code keyed/navigated by url) and resolves
 * install-all against it. No URL crosses this seam.
 */
data class ProviderRepoRow(
    val id: String,
    val name: String,
    val description: String = "",
    val plugins: List<CommunityPluginRow> = emptyList(),
)

/**
 * One saved repository row (Repositories tab). Shipped code rendered the raw
 * URL; here the caller passes a sanitised [displayLabel] so a token-bearing
 * URL is never rendered from shared UI. Removal reports the opaque [id].
 */
data class SavedRepositoryRow(
    val id: String,
    val displayLabel: String,
)

/** Chip labels, shipped verbatim: "Installed (n)" etc. */
fun pluginManagerTabLabel(tab: PluginManagerTab, count: Int): String = when (tab) {
    PluginManagerTab.INSTALLED -> "Installed ($count)"
    PluginManagerTab.MARKETPLACE -> "Community ($count)"
    PluginManagerTab.REPOSITORIES -> "Repositories ($count)"
}

/** Shipped isVersionNewer, verbatim (numeric dotted compare, "v" prefix). */
fun isPluginVersionNewer(remote: String, installed: String): Boolean {
    val rParts = remote.trim().removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
    val iParts = installed.trim().removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
    if (rParts.isEmpty()) return false
    val maxLen = maxOf(rParts.size, iParts.size)
    for (idx in 0 until maxLen) {
        val r = rParts.getOrElse(idx) { 0 }
        val i = iParts.getOrElse(idx) { 0 }
        if (r > i) return true
        if (r < i) return false
    }
    return false
}

/** Resolved per-card state for the Installed tab (shipped derivation). */
data class InstalledPluginCardState(
    val row: InstalledPluginRow,
    val isActive: Boolean,
    val isTesting: Boolean,
    val isInstalling: Boolean,
    val health: PluginHealthState?,
    val hasUpdate: Boolean,
    /** Community row to install for the update, when [hasUpdate]. */
    val updateRow: CommunityPluginRow?,
    /** Shipped: uninstall hidden for built-in sources. */
    val canUninstall: Boolean,
)

/**
 * Shipped InstalledTabContent derivation, verbatim semantics: distinctBy id,
 * active matched by name ignore-case, community matched by id case-SENSITIVE
 * (shipped `find { it.id == manifest.id }`), update when the community
 * numeric version is greater, installing when either id is in flight.
 */
fun installedPluginCardStates(
    installed: List<InstalledPluginRow>,
    community: List<CommunityPluginRow>,
    installingIds: Set<String>,
    testingIds: Set<String>,
    healthById: Map<String, PluginHealthState>,
    activePluginName: String,
): List<InstalledPluginCardState> =
    installed.distinctBy { it.id }.map { row ->
        val communityRow = community.find { it.id == row.id }
        val hasUpdate = communityRow != null && communityRow.version > row.version
        InstalledPluginCardState(
            row = row,
            isActive = activePluginName.equals(row.name, ignoreCase = true),
            isTesting = row.id in testingIds,
            isInstalling = row.id in installingIds ||
                (communityRow != null && communityRow.id in installingIds),
            health = healthById[row.id],
            hasUpdate = hasUpdate,
            updateRow = if (hasUpdate) communityRow else null,
            canUninstall = !row.isBuiltIn,
        )
    }

/** Resolved per-card state for a provider's plugin list. */
data class CommunityPluginCardState(
    val row: CommunityPluginRow,
    val isInstalling: Boolean,
    val isInstalled: Boolean,
    val hasUpdate: Boolean,
    /** Shipped button text: Update / Reinstall / Get. */
    val buttonText: String,
    /** Shipped status line under the description. */
    val statusText: String,
    /** Shipped supported-types badge, null when empty. */
    val typesLabel: String?,
)

/**
 * Shipped MarketplaceTabContent level-2 derivation, verbatim semantics:
 * distinctBy id, installed matched by id ignore-case, update via
 * [isPluginVersionNewer] on versionName.
 */
fun communityPluginCardStates(
    plugins: List<CommunityPluginRow>,
    installed: List<InstalledPluginRow>,
    installingIds: Set<String>,
): List<CommunityPluginCardState> =
    plugins.distinctBy { it.id }.map { row ->
        val installedRow = installed.find { it.id.equals(row.id, ignoreCase = true) }
        val isInstalled = installedRow != null
        val hasUpdate = isInstalled &&
            isPluginVersionNewer(row.versionName, installedRow?.versionName ?: "")
        CommunityPluginCardState(
            row = row,
            isInstalling = row.id in installingIds,
            isInstalled = isInstalled,
            hasUpdate = hasUpdate,
            buttonText = when {
                hasUpdate -> "Update"
                isInstalled -> "Reinstall"
                else -> "Get"
            },
            statusText = if (isInstalled) {
                "Installed — v${row.versionName}"
            } else {
                "Version v${row.versionName}"
            },
            typesLabel = if (row.supportedTypes.isEmpty()) {
                null
            } else {
                row.supportedTypes.joinToString("/") {
                    it.replaceFirstChar { ch -> ch.uppercase() }
                }
            },
        )
    }

/**
 * Shipped "Install All (n)" count: provider plugins with no installed id
 * match, case-SENSITIVE (shipped `installedPlugins.none { it.id == p.id }`).
 * Zero hides the button.
 */
fun providerUninstalledCount(
    repo: ProviderRepoRow,
    installed: List<InstalledPluginRow>,
): Int = repo.plugins.count { p -> installed.none { it.id == p.id } }

/** Shipped provider description fallback. */
fun providerRepoDescription(repo: ProviderRepoRow): String =
    repo.description.ifBlank { "Git provider repository" }

/** Shipped provider plugin-count badge. */
fun providerRepoCountLabel(repo: ProviderRepoRow): String =
    "${repo.plugins.size} Plugins Available"

/**
 * Shipped already-installed guard before install from the Installed tab
 * (id match ignore-case); the caller shows its own alert when true.
 */
fun isAlreadyInstalled(
    pluginId: String,
    installed: List<InstalledPluginRow>,
): Boolean = installed.any { it.id.equals(pluginId, ignoreCase = true) }

/**
 * Every caller-owned action behind the assembly. Defaults are no-ops,
 * matching the landed settings pages' unwired-default pattern; a caller
 * with real plugin state MUST supply these and feed state back through
 * the assembly params. All ids are the opaque row ids above.
 */
data class PluginManagerActions(
    val onBack: () -> Unit = {},
    /** Shipped header refresh (viewModel.loadPlugins). */
    val onRefresh: () -> Unit = {},
    /** Opens the caller's add-source sheet (not in this slice). */
    val onAddSource: () -> Unit = {},
    val onSelectTab: (PluginManagerTab) -> Unit = {},
    val onSetActive: (pluginId: String) -> Unit = {},
    /** Shipped card receives but never renders this; seam kept for parity. */
    val onToggleEnabled: (pluginId: String) -> Unit = {},
    val onTest: (pluginId: String) -> Unit = {},
    /** Install/update/reinstall a community row by opaque id. */
    val onInstall: (pluginId: String) -> Unit = {},
    val onUninstall: (pluginId: String) -> Unit = {},
    /** Null returns to the provider-box overview (shipped level 1). */
    val onSelectProviderRepo: (repoId: String?) -> Unit = {},
    val onSyncCommunity: () -> Unit = {},
    /** Opens the caller's add-catalog dialog (not in this slice). */
    val onAddRepo: () -> Unit = {},
    val onInstallAllInRepo: (repoId: String) -> Unit = {},
    val onRemoveRepo: (repoId: String) -> Unit = {},
)
