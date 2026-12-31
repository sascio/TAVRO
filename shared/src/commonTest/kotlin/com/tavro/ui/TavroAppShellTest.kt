// Expert DK round28 (sascio). Compile UNVERIFIED; CI gate.
// Pins shell slot resolution (null = not composed, never fake) and
// the licences catalogue contract DG flagged: MPVKit LGPL present,
// all six required bundled texts covered, unverified stays unverified.
package com.tavro.ui

import com.tavro.ui.licences.REQUIRED_BUNDLED_LICENCE_FILES
import com.tavro.ui.licences.defaultLicenceDocuments
import com.tavro.ui.licences.licenceCatalogueCoversRequiredFiles
import androidx.compose.runtime.Composable
import com.tavro.ui.navigation.NavTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TavroAppShellTest {

    @Test
    fun emptySlotsResolveNullForEveryTab() {
        val slots = TavroAppShellSlots()
        NavTab.entries.forEach { tab ->
            assertNull(shellSlotFor(tab, slots), "tab $tab must stay unwired")
        }
        assertNull(slots.overlay)
    }

    @Test
    fun filledSlotResolvesOnlyItsTab() {
        val home: @Composable () -> Unit = {}
        val slots = TavroAppShellSlots(home = home)
        assertEquals(home, shellSlotFor(NavTab.HOME, slots))
        assertNull(shellSlotFor(NavTab.SEARCH, slots))
        assertNull(shellSlotFor(NavTab.PROFILE, slots))
    }

    @Test
    fun licenceCatalogueCoversAllRequiredBundledTexts() {
        val documents = defaultLicenceDocuments()
        assertTrue(licenceCatalogueCoversRequiredFiles(documents))
        assertEquals(6, REQUIRED_BUNDLED_LICENCE_FILES.size)
        assertEquals(
            documents.size,
            documents.map { it.id }.toSet().size,
            "licence ids must be unique",
        )
    }

    @Test
    fun mpvkitLgplNoticeIsPresentAndNotClaimedVerified() {
        val mpvkit = defaultLicenceDocuments()
            .firstOrNull { it.id == "mpvkit-lgpl" }
        assertNotNull(mpvkit)
        assertEquals("OpenSourceLicences.txt", mpvkit.bundledFileName)
        // Enumeration incomplete + relink decision owed: never verified.
        assertFalse(mpvkit.verified)
        val component = defaultLicenceDocuments()
            .first { it.id == "component-licences" }
        assertFalse(component.verified)
    }

    @Test
    fun catalogueWithoutARequiredFileFailsCoverage() {
        val documents = defaultLicenceDocuments()
            .filterNot { it.bundledFileName == "LGPL-3.0.txt" }
        assertFalse(licenceCatalogueCoversRequiredFiles(documents))
    }
}
