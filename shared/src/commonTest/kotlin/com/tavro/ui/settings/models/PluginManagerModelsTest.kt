// Expert GM round52 (sascio). Compile UNVERIFIED; CI gate.
// Pins the PluginManager opaque-id seam derivations against shipped
// PluginManagerScreen semantics, incl. its case-sensitivity quirks.
package com.tavro.ui.settings.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PluginManagerModelsTest {

    private fun installed(id: String, name: String = id, version: Int = 1) =
        InstalledPluginRow(id = id, name = name, version = version, versionName = "1.0")

    private fun community(id: String, version: Int = 1, versionName: String = "1.0") =
        CommunityPluginRow(id = id, name = id, version = version, versionName = versionName)

    @Test
    fun tabLabelsAreShippedVerbatim() {
        assertEquals("Installed (3)", pluginManagerTabLabel(PluginManagerTab.INSTALLED, 3))
        assertEquals("Community (0)", pluginManagerTabLabel(PluginManagerTab.MARKETPLACE, 0))
        assertEquals("Repositories (2)", pluginManagerTabLabel(PluginManagerTab.REPOSITORIES, 2))
    }

    @Test
    fun versionNewerMatchesShippedCompare() {
        assertTrue(isPluginVersionNewer("1.2.0", "1.1.9"))
        assertTrue(isPluginVersionNewer("v2", "1.9.9"))
        assertTrue(isPluginVersionNewer(" 1.0.1 ", "1.0"))
        assertFalse(isPluginVersionNewer("1.0", "1.0.0"))
        assertFalse(isPluginVersionNewer("1.0", "2.0"))
        assertFalse(isPluginVersionNewer("", "1.0"))
        assertFalse(isPluginVersionNewer("beta", "1.0"))
        // Non-numeric segments are dropped (shipped mapNotNull), so
        // "1.beta.2" compares as [1, 2].
        assertTrue(isPluginVersionNewer("1.beta.2", "1.1"))
    }

    @Test
    fun installedStatesDeriveActiveUpdateAndUninstall() {
        val states = installedPluginCardStates(
            installed = listOf(
                installed("a", name = "Alpha", version = 1),
                installed("b", name = "Beta", version = 5),
                InstalledPluginRow(id = "c", name = "Core", isBuiltIn = true),
                installed("a", name = "Alpha dup", version = 9),
            ),
            community = listOf(community("a", version = 2), community("b", version = 5)),
            installingIds = setOf("b"),
            testingIds = setOf("a"),
            healthById = mapOf("a" to PluginHealthState(isWorking = false, message = "x")),
            activePluginName = "alpha",
        )
        // distinctBy id drops the duplicate.
        assertEquals(listOf("a", "b", "c"), states.map { it.row.id })

        val a = states[0]
        assertTrue(a.isActive) // name match ignore-case
        assertTrue(a.isTesting)
        assertFalse(a.isInstalling)
        assertTrue(a.hasUpdate) // community numeric version 2 > 1
        assertEquals("a", a.updateRow?.id)
        assertEquals(false, a.health?.isWorking)
        assertTrue(a.canUninstall)

        val b = states[1]
        assertFalse(b.hasUpdate) // equal version is not an update
        assertNull(b.updateRow)
        assertTrue(b.isInstalling)

        assertFalse(states[2].canUninstall) // built-in
        assertNull(states[2].health)
    }

    @Test
    fun installedUpdateMatchIsCaseSensitiveLikeShipped() {
        val states = installedPluginCardStates(
            installed = listOf(installed("Alpha", version = 1)),
            community = listOf(community("alpha", version = 9)),
            installingIds = emptySet(),
            testingIds = emptySet(),
            healthById = emptyMap(),
            activePluginName = "",
        )
        assertFalse(states.single().hasUpdate)
    }

    @Test
    fun communityStatesDeriveButtonAndStatus() {
        val states = communityPluginCardStates(
            plugins = listOf(
                community("new", versionName = "1.0"),
                community("same", versionName = "1.0"),
                community("upd", versionName = "2.0"),
                community("new", versionName = "9.9"),
            ),
            installed = listOf(
                InstalledPluginRow(id = "SAME", name = "Same", versionName = "1.0"),
                InstalledPluginRow(id = "upd", name = "Upd", versionName = "1.5"),
            ),
            installingIds = setOf("new"),
        )
        assertEquals(listOf("new", "same", "upd"), states.map { it.row.id })

        val new = states[0]
        assertTrue(new.isInstalling)
        assertFalse(new.isInstalled)
        assertEquals("Get", new.buttonText)
        assertEquals("Version v1.0", new.statusText)
        assertNull(new.typesLabel)

        val same = states[1]
        assertTrue(same.isInstalled) // id match ignore-case here
        assertFalse(same.hasUpdate)
        assertEquals("Reinstall", same.buttonText)
        assertEquals("Installed — v1.0", same.statusText)

        val upd = states[2]
        assertTrue(upd.hasUpdate)
        assertEquals("Update", upd.buttonText)
    }

    @Test
    fun communityTypesLabelCapitalisesLikeShipped() {
        val state = communityPluginCardStates(
            plugins = listOf(
                CommunityPluginRow(
                    id = "x", name = "X", supportedTypes = listOf("movie", "anime")
                )
            ),
            installed = emptyList(),
            installingIds = emptySet(),
        ).single()
        assertEquals("Movie/Anime", state.typesLabel)
    }

    @Test
    fun providerCountsAndFallbacks() {
        val repo = ProviderRepoRow(
            id = "repo-1",
            name = "Box",
            plugins = listOf(community("a"), community("B"), community("c")),
        )
        assertEquals("Git provider repository", providerRepoDescription(repo))
        assertEquals("3 Plugins Available", providerRepoCountLabel(repo))
        // Case-sensitive: installed "b" does not cover plugin "B".
        assertEquals(
            2,
            providerUninstalledCount(repo, listOf(installed("a"), installed("b"))),
        )
        assertEquals(
            0,
            providerUninstalledCount(
                repo,
                listOf(installed("a"), installed("B"), installed("c")),
            ),
        )
    }

    @Test
    fun alreadyInstalledGuardIsIgnoreCase() {
        val rows = listOf(installed("Alpha"))
        assertTrue(isAlreadyInstalled("alpha", rows))
        assertFalse(isAlreadyInstalled("beta", rows))
    }

    @Test
    fun rowAndActionDefaultsAreSafe() {
        assertEquals("EN", InstalledPluginRow(id = "x", name = "X").languageLabel)
        assertTrue(InstalledPluginRow(id = "x", name = "X").isEnabled)
        // No-op defaults must not throw when unwired.
        val actions = PluginManagerActions()
        actions.onBack()
        actions.onSelectTab(PluginManagerTab.MARKETPLACE)
        actions.onSelectProviderRepo(null)
        actions.onInstall("opaque-1")
        actions.onRemoveRepo("opaque-2")
    }
}
