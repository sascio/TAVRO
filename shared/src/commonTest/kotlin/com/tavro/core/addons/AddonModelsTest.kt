// Expert B guard tests (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Guards AddonModels.kt landed API: defaults, supportsResource alias rules,
// ManagedAddon identity/display, enabledAddons. No DI/repository binding here.
package com.tavro.core.addons

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddonModelsTest {

    private fun manifest(
        resources: List<AddonResource> = emptyList(),
        idPrefixes: List<String> = emptyList(),
    ) = AddonManifest(id = "a1", name = "Addon One", resources = resources, idPrefixes = idPrefixes)

    @Test
    fun manifestDefaults() {
        val m = manifest()
        assertEquals("", m.description)
        assertEquals("1.0.0", m.version)
        assertNull(m.logoUrl)
        assertTrue(m.resources.isEmpty() && m.types.isEmpty() && m.idPrefixes.isEmpty())
        assertTrue(m.catalogs.isEmpty())
        assertEquals("", m.transportUrl)
        assertEquals(AddonBehaviorHints(), m.behaviorHints)
        assertFalse(m.behaviorHints.configurable || m.behaviorHints.configurationRequired)
        assertFalse(m.behaviorHints.adult || m.behaviorHints.p2p)
    }

    @Test
    fun supportsStreamTypeAliases() {
        val series = manifest(listOf(AddonResource("stream", types = listOf("series"), idPrefixes = listOf("tt"))))
        assertTrue(series.supportsStream("series", "tt123"))
        assertTrue(series.supportsStream("tv", "tt123")) // tv <-> series alias
        assertTrue(series.supportsStream("anime", "tt123")) // anime falls back to series
        assertFalse(series.supportsStream("movie", "tt123"))

        val movies = manifest(listOf(AddonResource("stream", types = listOf("movies"))))
        assertTrue(movies.supportsStream("movie", "anything")) // movie <-> movies alias

        val live = manifest(listOf(AddonResource("stream", types = listOf("live_tv"))))
        assertTrue(live.supportsStream("channel", "ch1"))
        assertTrue(live.supportsStream("live", "ch1"))
        assertFalse(live.supportsStream("movie", "ch1"))
    }

    @Test
    fun supportsStreamPrefixRules() {
        val tt = manifest(listOf(AddonResource("stream", types = listOf("series"), idPrefixes = listOf("tt"))))
        assertFalse(tt.supportsStream("series", "xx1")) // prefix mismatch
        assertTrue(tt.supportsStream("series", "12345")) // bare numeric id + tt prefix

        // Resource without prefixes falls back to manifest-level idPrefixes.
        val tmdb = manifest(
            resources = listOf(AddonResource("stream", types = listOf("movie"))),
            idPrefixes = listOf("tmdb:"),
        )
        assertTrue(tmdb.supportsStream("movie", "tmdb:42"))
        assertFalse(tmdb.supportsStream("movie", "tt42"))

        // Catalog resource ignores id prefixes entirely.
        val catalog = manifest(listOf(AddonResource("catalog", types = listOf("movie"), idPrefixes = listOf("tt"))))
        assertTrue(catalog.supportsResource("catalog", "movie", "anything"))
    }

    @Test
    fun supportsResourceNameAliasAndEmptyTypes() {
        val subs = manifest(listOf(AddonResource("subtitle"))) // empty types = any type
        assertTrue(subs.supportsResource("subtitles", "movie", "tt1"))
        assertTrue(subs.supportsResource("subtitle", "series", "tt1"))
        assertFalse(subs.supportsResource("stream", "movie", "tt1"))
        assertFalse(manifest().supportsStream("movie", "tt1")) // no resources at all
    }

    @Test
    fun customStremioAddonIdDetection() {
        assertTrue(isCustomStremioAddonId("com.example.addon"))
        assertTrue(isCustomStremioAddonId("  custom.id "))
        assertFalse(isCustomStremioAddonId(""))
        assertFalse(isCustomStremioAddonId("12345")) // bare numeric = media id
        assertFalse(isCustomStremioAddonId("tt1234567")) // imdb id
        assertFalse(isCustomStremioAddonId("tmdb:42"))
        assertFalse(isCustomStremioAddonId("anilist:42"))
    }

    @Test
    fun managedAddonActiveAndDisplayTitle() {
        val withManifest = ManagedAddon(manifestUrl = "https://x/manifest.json", manifest = manifest())
        assertTrue(withManifest.isActive)
        assertEquals("Addon One", withManifest.displayTitle)
        assertFalse(withManifest.copy(enabled = false).isActive)
        assertFalse(ManagedAddon(manifestUrl = "https://x/manifest.json").isActive) // no manifest yet

        assertEquals("Mine", withManifest.copy(userSetName = "Mine").displayTitle)
        assertEquals("Addon One", withManifest.copy(userSetName = "  ").displayTitle)
        assertEquals("Addon One", withManifest.copy(userSetName = "Addon One").displayTitle)
        assertEquals(
            "manifest.json",
            ManagedAddon(manifestUrl = "https://x/addon/manifest.json?cfg=1").displayTitle,
        )
        assertEquals("Addon", ManagedAddon(manifestUrl = "https://x/").displayTitle)
        assertEquals("addon:a1", withManifest.streamAddonInstanceId("a1"))
    }

    @Test
    fun enabledAddonsAndUiStateDefaults() {
        val active = ManagedAddon(manifestUrl = "u1", manifest = manifest())
        val disabled = active.copy(manifestUrl = "u2", enabled = false)
        val unresolved = ManagedAddon(manifestUrl = "u3")
        assertEquals(listOf(active), listOf(active, disabled, unresolved).enabledAddons())

        val state = AddonsUiState()
        assertTrue(state.addons.isEmpty())
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }
}
