// Expert CP round23 settings wiring (sascio). Compile UNVERIFIED; CI gate.
// Pins the settings destination census at head e285e93 + round27 DF
// (Integrations page landed, presence-only): routes, landed vs
// slot-only pages, kids visibility, root sections and search filtering.
package com.tavro.ui.settings

import com.tavro.ui.settings.models.SettingsCategory
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.settings.search.getAllSettingsSearchEntries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsNavAssemblyTest {

    @Test
    fun routesAreUniqueAndRoundTrip() {
        val routes = SettingsDestination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
        SettingsDestination.entries.forEach { destination ->
            assertEquals(destination, SettingsDestination.fromRoute(destination.route))
        }
        assertNull(SettingsDestination.fromRoute(null))
        assertNull(SettingsDestination.fromRoute("settings/unknown"))
    }

    @Test
    fun landedPagesMatchHeadCensus() {
        val unlanded = SettingsDestination.entries.filter { !it.landed }.toSet()
        assertEquals(
            setOf(
                SettingsDestination.Gifts,
            ),
            unlanded,
        )
        // Landed pages without a SettingsPage entry carry their own route.
        assertNull(SettingsDestination.CatalogRegions.page)
        assertNull(SettingsDestination.Typography.page)
        assertEquals("settings/catalog_regions", SettingsDestination.CatalogRegions.route)
        assertEquals("settings/typography", SettingsDestination.Typography.route)
        // RepoPlugins: landed sub-page, no SettingsPage, bare route (the
        // manifest URL is never encoded into navigation).
        assertNull(SettingsDestination.RepoPlugins.page)
        assertEquals("settings/plugins/repo", SettingsDestination.RepoPlugins.route)
        assertTrue(SettingsDestination.RepoPlugins.landed)
        assertTrue(SettingsDestination.RepoPlugins.hiddenForKids)
        assertFalse(SettingsDestination.RepoPlugins.rootRow)
        // Integrations: landed presence-only page, still kids-hidden root row.
        assertTrue(SettingsDestination.Integrations.landed)
        assertTrue(SettingsDestination.Integrations.hiddenForKids)
        assertTrue(SettingsDestination.Integrations.rootRow)
    }

    @Test
    fun everySettingsPageHasADestination() {
        SettingsPage.entries.forEach { page ->
            assertEquals(page, SettingsDestination.fromPage(page)?.page)
        }
    }

    @Test
    fun kidsProfileHidesIntegrationsPluginsAndTvCompanion() {
        val kidsRows = SettingsDestination.rootRows(isKids = true)
        assertFalse(SettingsDestination.Integrations in kidsRows)
        assertFalse(SettingsDestination.Plugins in kidsRows)
        assertFalse(SettingsDestination.TvCompanion in kidsRows)
        assertTrue(SettingsDestination.Playback in kidsRows)
        assertTrue(SettingsDestination.Gifts in kidsRows)

        val adultRows = SettingsDestination.rootRows(isKids = false)
        assertTrue(SettingsDestination.Integrations in adultRows)
        assertTrue(SettingsDestination.TvCompanion in adultRows)
        // Sub-pages are reached in-page, never root rows.
        assertFalse(SettingsDestination.LayoutHome in adultRows)
        assertFalse(SettingsDestination.CatalogRegions in adultRows)
        assertFalse(SettingsDestination.Typography in adultRows)
        assertFalse(SettingsDestination.RepoPlugins in adultRows)
        assertFalse(SettingsDestination.RepoPlugins in kidsRows)
    }

    @Test
    fun rootSectionsFollowCategoryOrder() {
        val sections = SettingsDestination.rootSections(isKids = false)
        assertEquals(
            listOf(
                SettingsCategory.Account,
                SettingsCategory.General,
                SettingsCategory.Ecosystem,
                SettingsCategory.Advanced,
                SettingsCategory.About,
            ),
            sections.map { it.first },
        )
        assertEquals(
            listOf(
                SettingsDestination.Playback,
                SettingsDestination.Appearance,
                SettingsDestination.Layout,
            ),
            sections[1].second,
        )
    }

    @Test
    fun searchBlankQueryHasNoResults() {
        val entries = getAllSettingsSearchEntries()
        assertTrue(filterSettingsSearchEntries("", isKids = false, entries).isEmpty())
        assertTrue(filterSettingsSearchEntries("   ", isKids = false, entries).isEmpty())
    }

    @Test
    fun searchMatchesAllTokens() {
        val entries = getAllSettingsSearchEntries()
        val buffer = filterSettingsSearchEntries("buffer", isKids = false, entries)
        assertTrue(buffer.any { it.id == "buffer_size" && it.page == SettingsPage.Playback })
        // Second token narrows: no buffer entry mentions trakt.
        assertTrue(filterSettingsSearchEntries("buffer trakt", isKids = false, entries).isEmpty())
    }

    @Test
    fun searchHidesKidsHiddenPages() {
        val entries = getAllSettingsSearchEntries()
        val adult = filterSettingsSearchEntries("trakt", isKids = false, entries)
        assertTrue(adult.any { it.page == SettingsPage.Integrations })
        val kids = filterSettingsSearchEntries("trakt", isKids = true, entries)
        assertTrue(kids.none { it.page == SettingsPage.Integrations })
        val kidsPlugins = filterSettingsSearchEntries("plugins", isKids = true, entries)
        assertTrue(kidsPlugins.none { it.page == SettingsPage.Plugins })
    }
}
