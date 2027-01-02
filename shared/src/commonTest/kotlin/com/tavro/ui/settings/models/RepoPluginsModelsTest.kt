// Expert DB round26 settings lane (sascio). Compile UNVERIFIED; CI gate.
// Pins the RepoPlugins seam derivations: category filter, version label,
// row defaults (presence/state only, no URL fields) and no-op actions.
package com.tavro.ui.settings.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepoPluginsModelsTest {

    private fun row(id: String, types: List<String>) =
        RepoPluginRow(id = id, name = id, supportedTypes = types)

    private val rows = listOf(
        row("a", listOf("MOVIE", "SERIES")),
        row("b", listOf("ANIME")),
        row("c", listOf("Asian Drama")),
        row("d", listOf("TV")),
        row("e", emptyList()),
    )

    @Test
    fun categoryFiltersMatchPr77Semantics() {
        assertEquals(rows, filterRepoPlugins(rows, "All"))
        assertEquals(listOf("a"), filterRepoPlugins(rows, "Movies").map { it.id })
        assertEquals(listOf("a", "d"), filterRepoPlugins(rows, "TV Series").map { it.id })
        assertEquals(listOf("b"), filterRepoPlugins(rows, "Anime").map { it.id })
        assertEquals(listOf("c"), filterRepoPlugins(rows, "Asian Dramas").map { it.id })
        // Unknown category falls through to the full list (PR77 else branch).
        assertEquals(rows, filterRepoPlugins(rows, "Unknown"))
    }

    @Test
    fun categoryFilterListIsPr77Verbatim() {
        assertEquals(
            listOf("All", "Movies", "TV Series", "Anime", "Asian Dramas"),
            REPO_PLUGIN_CATEGORY_FILTERS,
        )
    }

    @Test
    fun versionLabelPrefersVersionName() {
        assertEquals(
            "1.2.3",
            repoPluginVersionLabel(RepoPluginRow(id = "x", name = "X", version = 7, versionName = "1.2.3")),
        )
        assertEquals(
            "7",
            repoPluginVersionLabel(RepoPluginRow(id = "x", name = "X", version = 7)),
        )
    }

    @Test
    fun rowDefaultsAreUninstalledAndUnprobed() {
        val row = RepoPluginRow(id = "opaque-1", name = "Scraper")
        assertFalse(row.isInstalled)
        assertFalse(row.isInstalling)
        assertFalse(row.isTesting)
        assertNull(row.health)
        assertTrue(row.supportedTypes.isEmpty())
    }

    @Test
    fun defaultActionsAreNoOps() {
        val actions = RepoPluginsPageActions()
        var fired = false
        actions.requestLoad("repo-1")
        actions.installAll("repo-1") { fired = true }
        actions.updateAll("repo-1") { fired = true }
        actions.installPlugin("p1") { fired = true }
        actions.uninstallPlugin("p1") { fired = true }
        actions.testPlugin("p1")
        assertFalse(fired)
    }

    @Test
    fun healthStateRidesTheRow() {
        val row = RepoPluginRow(
            id = "p1",
            name = "P",
            isInstalled = true,
            health = PluginHealthState(isWorking = true, message = "120ms"),
        )
        assertTrue(row.isInstalled)
        assertEquals("120ms", row.health?.message)
    }
}
