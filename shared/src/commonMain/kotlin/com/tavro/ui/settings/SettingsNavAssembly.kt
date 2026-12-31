// Expert CP round23 settings wiring (sascio): head 176cfa2, PR77 68c7dd0 census.
// Round24 CT: Storage page landed (caller-resolved seam), landed flag flipped.
// Round25 CX: Plugins page landed (presence/state seam), landed flag flipped.
// Round26 DB: RepoPlugins sub-page landed (opaque repositoryId seam; route
// carries no encoded manifest URL), rootRow=false, kids-hidden like Plugins.
// Round27 DF: Integrations page landed (presence-only seam; key/token
// presence booleans, secret/identity caller-side), landed flag flipped.
// Pure navigation model for the settings root. No identity, profile, secret,
// GiftModels/StreamModels, entry or DI binding: callers pass only isKids and
// resolve every page through slots (see SettingsRootAssembly.kt).
// Compile UNVERIFIED; CI at pushed head is the gate.
package com.tavro.ui.settings

import com.tavro.ui.settings.models.SettingsCategory
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.settings.models.SettingsSearchEntry

/**
 * Every destination the settings root can navigate to.
 *
 * [page] reuses the landed [SettingsPage] (route/title/subtitle/category/icon)
 * where one exists. CatalogRegions and Typography have landed pages but no
 * [SettingsPage] entry, so they carry their own route and resolve their
 * title/subtitle in the root assembly.
 *
 * [landed] means a page composable exists in shared commonMain at head
 * e285e93 + round27 DF Integrations. Unlanded destinations (Gifts)
 * render only through a caller-supplied slot; Gifts additionally stays held
 * (GiftModels) and must never be bound here.
 */
enum class SettingsDestination(
    val route: String,
    val page: SettingsPage?,
    val category: SettingsCategory,
    val landed: Boolean,
    val hiddenForKids: Boolean = false,
    /** Shown as a row on the settings root (sub-pages are reached in-page). */
    val rootRow: Boolean = true,
) {
    Account(SettingsPage.Account.route, SettingsPage.Account, SettingsCategory.Account, landed = true),
    Playback(SettingsPage.Playback.route, SettingsPage.Playback, SettingsCategory.General, landed = true),
    Appearance(SettingsPage.Appearance.route, SettingsPage.Appearance, SettingsCategory.General, landed = true),
    Layout(SettingsPage.Layout.route, SettingsPage.Layout, SettingsCategory.General, landed = true),
    LayoutHome(SettingsPage.LayoutHome.route, SettingsPage.LayoutHome, SettingsCategory.General, landed = true, rootRow = false),
    LayoutCards(SettingsPage.LayoutCards.route, SettingsPage.LayoutCards, SettingsCategory.General, landed = true, rootRow = false),
    LayoutDetails(SettingsPage.LayoutDetails.route, SettingsPage.LayoutDetails, SettingsCategory.General, landed = true, rootRow = false),
    CatalogRegions("settings/catalog_regions", null, SettingsCategory.General, landed = true, rootRow = false),
    Typography("settings/typography", null, SettingsCategory.General, landed = true, rootRow = false),
    Integrations(SettingsPage.Integrations.route, SettingsPage.Integrations, SettingsCategory.Ecosystem, landed = true, hiddenForKids = true),
    Plugins(SettingsPage.Plugins.route, SettingsPage.Plugins, SettingsCategory.Ecosystem, landed = true, hiddenForKids = true),
    // Sub-page of Plugins, reached via onNavigateToRepo(opaqueId); the route
    // is a bare constant -- the manifest URL is never encoded into navigation.
    RepoPlugins("settings/plugins/repo", null, SettingsCategory.Ecosystem, landed = true, hiddenForKids = true, rootRow = false),
    TvCompanion(SettingsPage.TvCompanion.route, SettingsPage.TvCompanion, SettingsCategory.Ecosystem, landed = true, hiddenForKids = true),
    Gifts(SettingsPage.Gifts.route, SettingsPage.Gifts, SettingsCategory.Ecosystem, landed = false),
    Storage(SettingsPage.Storage.route, SettingsPage.Storage, SettingsCategory.Advanced, landed = true),
    HelpFeedback(SettingsPage.HelpFeedback.route, SettingsPage.HelpFeedback, SettingsCategory.About, landed = true),
    Updates(SettingsPage.Updates.route, SettingsPage.Updates, SettingsCategory.About, landed = true),
    About(SettingsPage.About.route, SettingsPage.About, SettingsCategory.About, landed = true);

    /** Mirrors SettingsPage.isVisibleFor without taking a UserProfile. */
    fun isVisibleForKidsProfile(isKids: Boolean): Boolean = !(isKids && hiddenForKids)

    companion object {
        fun fromRoute(route: String?): SettingsDestination? =
            entries.firstOrNull { it.route == route }

        fun fromPage(page: SettingsPage): SettingsDestination? =
            entries.firstOrNull { it.page == page }

        /** Root rows in declaration order, kids-filtered. */
        fun rootRows(isKids: Boolean): List<SettingsDestination> =
            entries.filter { it.rootRow && it.isVisibleForKidsProfile(isKids) }

        /** Root rows grouped by category, category order = first appearance. */
        fun rootSections(isKids: Boolean): List<Pair<SettingsCategory, List<SettingsDestination>>> =
            rootRows(isKids)
                .groupBy { it.category }
                .entries
                .map { it.key to it.value }
    }
}

/**
 * Settings search filter (PR77 root semantics, minus Android string lookup):
 * blank query -> no results; otherwise every whitespace token must appear in
 * the entry's searchable text, and kids-hidden pages are excluded.
 * Localized title matching stays caller-side if ever needed.
 */
fun filterSettingsSearchEntries(
    query: String,
    isKids: Boolean,
    entries: List<SettingsSearchEntry>,
): List<SettingsSearchEntry> {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    return entries.filter { entry ->
        val destination = SettingsDestination.fromPage(entry.page)
        (destination == null || destination.isVisibleForKidsProfile(isKids)) &&
            tokens.all { token -> entry.searchableText.contains(token) }
    }
}
