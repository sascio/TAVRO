// TAVRO CMP entry (the owner, 2027-01-02): thin wrapper over the real
// TavroAppShell. Wiring slice 1: Library slot mounted with hoisted
// section state (honest empty states until a data producer is wired);
// other slots stay null and render the shell's not-wired placeholder.
// No entry install, no DI binding (S6a held), no secret access.
package com.tavro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tavro.ui.library.LibrarySection
import com.tavro.ui.library.libraryShellSlot
import com.tavro.ui.navigation.NavTab

@Composable
fun TavroApp(
    playerOverlay: (@Composable () -> Unit)? = null,
) {
    var selectedTab by remember { mutableStateOf(NavTab.HOME) }
    var librarySection by remember { mutableStateOf(LibrarySection.DOWNLOADS) }
    TavroAppShell(
        selectedTab = selectedTab,
        onTabSelected = { selectedTab = it },
        slots = TavroAppShellSlots(
            library = libraryShellSlot(
                selectedSection = librarySection,
                onSectionSelected = { librarySection = it },
            ),
            overlay = playerOverlay,
        ),
    )
}
