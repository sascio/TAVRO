// Expert CX round25 (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Pins the plugins presence/state seam: summary counts, scraper filter,
// repository display fallbacks, and that rows/actions carry no URL/secret
// surface (opaque ids + presence booleans only).
package com.tavro.ui.settings.models

import com.tavro.core.model.PluginManifest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PluginsSettingsModelsTest {

    private fun manifest(
        id: String,
        name: String = id,
        description: String = "",
        isEnabled: Boolean = true,
        supportedTypes: List<String> = listOf("MOVIE"),
    ) = PluginManifest(
        id = id,
        name = name,
        version = 1,
        versionName = "1.0",
        author = "a",
        siteUrl = "",
        description = description,
        className = "C",
        isEnabled = isEnabled,
        supportedTypes = supportedTypes,
    )

    @Test
    fun summaryCountsMatchPr77Derivation() {
        val installed = listOf(
            manifest("a"),
            manifest("b", isEnabled = false),
            manifest("c"),
        )
        val repos = listOf(
            PluginRepositoryRow("r1", "R1", "h1", scraperIds = listOf("a", "b", "d", "e")),
            PluginRepositoryRow("r2", "R2", "h2", scraperIds = listOf("e", "f")),
        )
        val counts = pluginsSummaryCounts(installed, repos)
        assertEquals(2, counts.downloaded)
        assertEquals(1, counts.disabled)
        // Union {a,b,c,d,e,f}=6 available, 3 installed -> 3 not downloaded.
        assertEquals(3, counts.notDownloaded)
    }

    @Test
    fun summaryCountsClampWhenInstalledExceedsRepoUnion() {
        val counts = pluginsSummaryCounts(listOf(manifest("x")), emptyList())
        assertEquals(1, counts.downloaded)
        assertEquals(0, counts.notDownloaded)
    }

    @Test
    fun filterBlankQueryDedupesById() {
        val installed = listOf(manifest("a"), manifest("a", name = "dupe"), manifest("b"))
        assertEquals(listOf("a", "b"), filterInstalledScrapers(installed, "  ").map { it.id })
    }

    @Test
    fun filterMatchesNameDescriptionTypeAndId() {
        val installed = listOf(
            manifest("a", name = "Alpha"),
            manifest("b", description = "beta streams"),
            manifest("c", supportedTypes = listOf("ANIME")),
            manifest("delta-id"),
        )
        assertEquals(listOf("a"), filterInstalledScrapers(installed, "ALPH").map { it.id })
        assertEquals(listOf("b"), filterInstalledScrapers(installed, "beta").map { it.id })
        assertEquals(listOf("c"), filterInstalledScrapers(installed, "anime").map { it.id })
        assertEquals(listOf("delta-id"), filterInstalledScrapers(installed, "delta").map { it.id })
        assertTrue(filterInstalledScrapers(installed, "zzz").isEmpty())
    }

    @Test
    fun repositoryDisplayFallbacks() {
        assertEquals(
            "repo",
            pluginRepositoryDisplayName("https://example.com/plugins/repo.json"),
        )
        assertEquals(
            "example.com",
            pluginRepositoryHostLabel("https://example.com/plugins/repo.json"),
        )
        assertEquals("example.com", pluginRepositoryHostLabel("http://example.com/x"))
    }

    @Test
    fun rowsAndDefaultActionsArePresenceOnly() {
        val addon = PluginAddonRow(id = "opaque-1", displayTitle = "Addon")
        assertTrue(addon.enabled)
        assertFalse(addon.configurable)
        val actions = PluginsPageActions()
        assertFalse(actions.isRepositoryInstalled("https://example.com/repo.json"))
        assertFalse(actions.isAddonInstalled("https://example.com/manifest.json"))
        // No-op defaults must be safe to invoke unwired.
        actions.removeRepository("opaque-1")
        actions.toggleAddon("opaque-1", false)
        actions.openAddonConfigure("opaque-1") { }
        actions.setP2pStreamsEnabled(true)
    }
}
