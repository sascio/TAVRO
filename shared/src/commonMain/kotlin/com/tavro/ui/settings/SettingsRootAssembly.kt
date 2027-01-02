// Expert CP round23 settings wiring (sascio): head 176cfa2, PR77 68c7dd0 census.
// Round27 DF: Integrations defaults to the landed presence-only page; a
// caller owning real integrations state MUST still override
// slots.integrations (default: nothing connected, no-op actions).
// Round26 DB: RepoPlugins defaults to the landed empty-state page (bare
// repositoryId); a caller owning a real repository MUST override
// slots.repoPlugins (and slots.plugins, to pass the opaque id through).
// Round25 CX: Plugins defaults to the landed presence/state page; a caller
// owning real plugin/addon state MUST still override slots.plugins (the
// default renders empty lists, no debrid presence, no-op actions).
// Round24 CT: Storage defaults to the landed caller-resolved page; a caller
// owning real storage state MUST still override slots.storage.
// Settings root + page dispatch assembly with caller-resolved page slots.
// Identity/secret binding is deliberately absent: Account and TvCompanion
// render only through caller slots, unlanded pages (Gifts-held) likewise,
// and every other landed page (Integrations/Plugins/Storage incl.)
// defaults to its landed composable with onBack (+ cross-navigation) wired. Callers that own
// real state MUST override the slot for that page, otherwise the landed
// page's default no-op callbacks apply. Unwired, compile UNVERIFIED.
package com.tavro.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tavro.ui.settings.components.OpenSettingsRow
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.settings.components.OpenSettingsSectionHeader
import com.tavro.ui.settings.components.SettingsScaffold
import com.tavro.ui.settings.pages.AboutSettingsPage
import com.tavro.ui.settings.pages.AppearanceSettingsPage
import com.tavro.ui.settings.pages.CatalogRegionsSettingsPage
import com.tavro.ui.settings.pages.HelpAndFeedbackSettingsPage
import com.tavro.ui.settings.pages.IntegrationsSettingsPage
import com.tavro.ui.settings.pages.LayoutSettingsPage
import com.tavro.ui.settings.pages.PlaybackSettingsPage
import com.tavro.ui.settings.pages.PluginsSettingsPage
import com.tavro.ui.settings.pages.RepoPluginsScreen
import com.tavro.ui.settings.pages.StorageSettingsPage
import com.tavro.ui.settings.pages.TypographySettingsPage
import com.tavro.ui.settings.pages.UpdateSettingsPage
import com.tavro.ui.settings.search.SettingsSearchBar
import com.tavro.ui.settings.search.getAllSettingsSearchEntries
import com.tavro.ui.theme.Dimens
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.error_no_results_title
import tavro.generated.resources.settings_catalog_regions_title
import tavro.generated.resources.settings_title
import tavro.generated.resources.settings_typography_row_subtitle
import tavro.generated.resources.settings_typography_title

/** Caller-resolved page slot; receives the assembly's onBack. */
typealias SettingsPageSlot = @Composable (onBack: () -> Unit) -> Unit

/**
 * Optional per-destination overrides. Null = landed default where one is
 * safe, placeholder where identity/state binding is required (Account,
 * TvCompanion) or the page has not landed (Gifts). Integrations defaults
 * to presence-only empty state, so a caller with real key/token presence
 * must override [SettingsPageSlots.integrations].
 * Storage defaults to its landed page with view-model-initial state, so a
 * caller with real telemetry must override [SettingsPageSlots.storage];
 * Plugins likewise defaults to empty presence/state, so a caller with
 * real plugin/addon state must override [SettingsPageSlots.plugins].
 */
data class SettingsPageSlots(
    val account: SettingsPageSlot? = null,
    val playback: SettingsPageSlot? = null,
    val appearance: SettingsPageSlot? = null,
    val layout: SettingsPageSlot? = null,
    val catalogRegions: SettingsPageSlot? = null,
    val typography: SettingsPageSlot? = null,
    val integrations: SettingsPageSlot? = null,
    val plugins: SettingsPageSlot? = null,
    val repoPlugins: SettingsPageSlot? = null,
    val tvCompanion: SettingsPageSlot? = null,
    val gifts: SettingsPageSlot? = null,
    val storage: SettingsPageSlot? = null,
    val helpFeedback: SettingsPageSlot? = null,
    val updates: SettingsPageSlot? = null,
    val about: SettingsPageSlot? = null,
)

@Composable
private fun SettingsDestination.title(): String = when (this) {
    SettingsDestination.CatalogRegions -> stringResource(Res.string.settings_catalog_regions_title)
    SettingsDestination.Typography -> stringResource(Res.string.settings_typography_title)
    // No SettingsPage entry of its own; placeholder/header reuse Plugins.
    SettingsDestination.RepoPlugins -> stringResource(SettingsPage.Plugins.titleRes)
    else -> stringResource(page!!.titleRes)
}

@Composable
private fun SettingsDestination.subtitle(): String? = when (this) {
    SettingsDestination.CatalogRegions -> null
    SettingsDestination.RepoPlugins -> null
    SettingsDestination.Typography -> stringResource(Res.string.settings_typography_row_subtitle)
    else -> stringResource(page!!.subtitleRes)
}

/**
 * Settings root: search + category sections of root rows (PR77 root order).
 * [headerSlot] is where a caller puts any profile/account header; this
 * assembly never reads identity itself. [isKids] only filters rows/search.
 */
@Composable
fun SettingsRootAssembly(
    isKids: Boolean,
    onNavigate: (SettingsDestination) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    headerSlot: (@Composable () -> Unit)? = null,
    footerSlot: (@Composable () -> Unit)? = null,
) {
    var searchQuery by remember { mutableStateOf("") }
    val allSearchEntries = remember { getAllSettingsSearchEntries() }
    val searchResults = remember(searchQuery, isKids) {
        filterSettingsSearchEntries(searchQuery, isKids, allSearchEntries)
    }

    SettingsScaffold(
        title = stringResource(Res.string.settings_title),
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        headerSlot?.invoke()

        Spacer(modifier = Modifier.height(Dimens.spacing12))
        SettingsSearchBar(query = searchQuery, onQueryChange = { searchQuery = it })

        if (searchQuery.isNotBlank()) {
            if (searchResults.isEmpty()) {
                OpenSettingsRow(title = stringResource(Res.string.error_no_results_title))
            } else {
                searchResults.forEach { entry ->
                    val destination = SettingsDestination.fromPage(entry.page)
                    OpenSettingsRow(
                        title = entry.title,
                        subtitle = entry.description,
                        onClick = destination?.let { { onNavigate(it) } },
                    )
                }
            }
        } else {
            SettingsDestination.rootSections(isKids).forEach { (category, destinations) ->
                OpenSettingsSectionHeader(title = stringResource(category.titleRes))
                destinations.forEach { destination ->
                    OpenSettingsRow(
                        title = destination.title(),
                        subtitle = destination.subtitle(),
                        onClick = { onNavigate(destination) },
                    )
                }
            }
        }

        footerSlot?.invoke()
        Spacer(modifier = Modifier.height(Dimens.spacing24))
    }
}

/**
 * Page dispatch for [destination]. Cross-navigation between landed pages is
 * wired through [onNavigate] (About -> Updates/Help, Appearance ->
 * Typography, Layout -> sub-pages/CatalogRegions).
 */
@Composable
fun SettingsPageAssembly(
    destination: SettingsDestination,
    onBack: () -> Unit,
    onNavigate: (SettingsDestination) -> Unit,
    modifier: Modifier = Modifier,
    slots: SettingsPageSlots = SettingsPageSlots(),
) {
    when (destination) {
        SettingsDestination.Account ->
            slots.account?.invoke(onBack) ?: SettingsSlotPlaceholder(destination, onBack, modifier)
        SettingsDestination.Playback ->
            slots.playback?.invoke(onBack) ?: PlaybackSettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.Appearance ->
            slots.appearance?.invoke(onBack) ?: AppearanceSettingsPage(
                onBack = onBack,
                onOpenTypography = { onNavigate(SettingsDestination.Typography) },
                modifier = modifier,
            )
        SettingsDestination.Layout,
        SettingsDestination.LayoutHome,
        SettingsDestination.LayoutCards,
        SettingsDestination.LayoutDetails ->
            slots.layout?.invoke(onBack) ?: LayoutSettingsPage(
                onBack = onBack,
                page = destination.page!!,
                onOpenPage = { page ->
                    SettingsDestination.fromPage(page)?.let(onNavigate)
                },
                onOpenCatalogRegions = { onNavigate(SettingsDestination.CatalogRegions) },
                modifier = modifier,
            )
        SettingsDestination.CatalogRegions ->
            slots.catalogRegions?.invoke(onBack)
                ?: CatalogRegionsSettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.Typography ->
            slots.typography?.invoke(onBack)
                ?: TypographySettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.Integrations ->
            slots.integrations?.invoke(onBack)
                ?: IntegrationsSettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.Plugins ->
            slots.plugins?.invoke(onBack)
                ?: PluginsSettingsPage(
                    onBack = onBack,
                    // Default assembly has no repository state, so the opaque
                    // id is dropped; real callers override both slots.
                    onNavigateToRepo = { onNavigate(SettingsDestination.RepoPlugins) },
                    modifier = modifier,
                )
        SettingsDestination.RepoPlugins ->
            slots.repoPlugins?.invoke(onBack)
                ?: RepoPluginsScreen(repositoryId = "", onBack = onBack, modifier = modifier)
        SettingsDestination.TvCompanion ->
            slots.tvCompanion?.invoke(onBack) ?: SettingsSlotPlaceholder(destination, onBack, modifier)
        SettingsDestination.Gifts ->
            slots.gifts?.invoke(onBack) ?: SettingsSlotPlaceholder(destination, onBack, modifier)
        SettingsDestination.Storage ->
            slots.storage?.invoke(onBack)
                ?: StorageSettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.HelpFeedback ->
            slots.helpFeedback?.invoke(onBack)
                ?: HelpAndFeedbackSettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.Updates ->
            slots.updates?.invoke(onBack) ?: UpdateSettingsPage(onBack = onBack, modifier = modifier)
        SettingsDestination.About ->
            slots.about?.invoke(onBack) ?: AboutSettingsPage(
                onBack = onBack,
                modifier = modifier,
                onNavigateToUpdates = { onNavigate(SettingsDestination.Updates) },
                onNavigateToHelpFeedback = { onNavigate(SettingsDestination.HelpFeedback) },
            )
    }
}

/**
 * Shown when a destination needs caller binding that was not supplied
 * (identity/state slot or unlanded page). Never binds anything itself.
 */
@Composable
fun SettingsSlotPlaceholder(
    destination: SettingsDestination,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScaffold(
        title = destination.title(),
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        OpenSettingsSectionHeader(title = destination.title())
        Spacer(modifier = Modifier.height(Dimens.spacing12))
        OpenSettingsRow(
            title = destination.title(),
            subtitle = destination.subtitle(),
        )
        Spacer(modifier = Modifier.height(Dimens.spacing24))
    }
}
