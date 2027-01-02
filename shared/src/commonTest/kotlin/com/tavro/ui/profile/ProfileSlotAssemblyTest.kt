// Expert DN round29 (sascio). Compile UNVERIFIED; CI gate.
// Pins profile-slot back-stack, route and placeholder-coverage logic:
// root back exits to the caller, page back pops (cross-navigation
// returns to the previous page, not the root), duplicate pushes are
// dropped, unknown routes land on the root, and only the identity /
// unlanded destinations need a caller slot.
package com.tavro.ui.profile

import com.tavro.ui.settings.SettingsDestination
import com.tavro.ui.settings.SettingsPageSlots
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileSlotAssemblyTest {

    @Test
    fun rootBackExitsAndPageBackPops() {
        assertEquals(
            ProfileBackAction.EXIT_PROFILE,
            profileBackAction(emptyList()),
        )
        assertEquals(
            ProfileBackAction.POP_DESTINATION,
            profileBackAction(listOf(SettingsDestination.Appearance)),
        )
    }

    @Test
    fun crossNavigationBackReturnsToPreviousPage() {
        var stack = profilePushDestination(
            emptyList(),
            SettingsDestination.Appearance,
        )
        stack = profilePushDestination(stack, SettingsDestination.Typography)
        assertEquals(
            listOf(
                SettingsDestination.Appearance,
                SettingsDestination.Typography,
            ),
            stack,
        )
        stack = profilePopDestination(stack)
        assertEquals(listOf(SettingsDestination.Appearance), stack)
        stack = profilePopDestination(stack)
        assertTrue(stack.isEmpty())
        // Popping the root is a no-op; exiting is the caller's job.
        assertTrue(profilePopDestination(stack).isEmpty())
    }

    @Test
    fun duplicateTopPushIsDropped() {
        val stack = listOf(SettingsDestination.Plugins)
        assertEquals(
            stack,
            profilePushDestination(stack, SettingsDestination.Plugins),
        )
        assertEquals(
            listOf(
                SettingsDestination.Plugins,
                SettingsDestination.RepoPlugins,
            ),
            profilePushDestination(stack, SettingsDestination.RepoPlugins),
        )
    }

    @Test
    fun routesResolveRootOrKnownDestinationOnly() {
        assertNull(profileDestinationForRoute(null))
        assertNull(profileDestinationForRoute(""))
        assertNull(profileDestinationForRoute("profile"))
        assertNull(profileDestinationForRoute("/settings/"))
        assertNull(profileDestinationForRoute("settings/no-such-page"))
        assertEquals(
            SettingsDestination.CatalogRegions,
            profileDestinationForRoute("settings/catalog_regions"),
        )
        assertEquals(
            SettingsDestination.RepoPlugins,
            profileDestinationForRoute("settings/plugins/repo"),
        )
    }

    @Test
    fun onlyIdentityAndUnlandedDestinationsNeedCallerSlot() {
        val placeholders = profilePlaceholderDestinations(SettingsPageSlots())
        assertEquals(
            listOf(
                SettingsDestination.Account,
                SettingsDestination.TvCompanion,
                SettingsDestination.Gifts,
            ),
            placeholders,
        )
        assertFalse(
            profileDestinationNeedsCallerSlot(
                SettingsDestination.Storage,
                SettingsPageSlots(),
            ),
        )
        val withAccount = SettingsPageSlots(account = { })
        assertFalse(
            profileDestinationNeedsCallerSlot(
                SettingsDestination.Account,
                withAccount,
            ),
        )
    }
}
