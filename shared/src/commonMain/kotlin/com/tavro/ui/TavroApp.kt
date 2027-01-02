// TAVRO CMP entry (the owner, 2027-01-02): thin wrapper over the real
// TavroAppShell. Wiring slices: Library slot (slice 1), player overlay
// (caller slice), Home/Search/Discover slots mounted with hoisted
// state and honest empty states until data producers are wired.
// No fake data, no entry install, no DI binding (S6a held), no
// secret access.
package com.tavro.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tavro.ui.home.homeShellSlot
import com.tavro.ui.library.LibrarySection
import com.tavro.ui.library.libraryShellSlot
import com.tavro.ui.navigation.NavTab
import com.tavro.ui.profile.profileShellSlot
import com.tavro.ui.recommender.DiscoverStage
import com.tavro.ui.recommender.discoverShellSlot
import com.tavro.ui.search.SearchScreenLabels
import com.tavro.ui.search.searchShellSlot

@Composable
fun TavroApp(
    playerOverlay: (@Composable () -> Unit)? = null,
) {
    var selectedTab by remember { mutableStateOf(NavTab.HOME) }
    var librarySection by remember { mutableStateOf(LibrarySection.DOWNLOADS) }
    var searchQuery by remember { mutableStateOf("") }
    var discoverStage by remember { mutableStateOf(DiscoverStage.COMPOSER) }
    var showLicences by remember { mutableStateOf(false) }
    TavroAppShell(
        selectedTab = selectedTab,
        onTabSelected = { selectedTab = it },
        showLicences = showLicences,
        onDismissLicences = { showLicences = false },
        slots = TavroAppShellSlots(
            home = homeShellSlot(),
            search = searchShellSlot(
                query = searchQuery,
                labels = SearchScreenLabels(
                    recentTitle = "Recent searches",
                    trendingTitle = "Trending",
                    emptyTitle = "No results",
                    emptyMessage = "Search is not wired to a data source yet",
                ),
                onItemClick = {},
                onPlayItem = {},
                onRecentClick = { searchQuery = it },
                onRemoveRecent = {},
                querySlot = {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                },
            ),
            discover = discoverShellSlot(
                stage = discoverStage,
                isFetching = false,
                pickCount = 0,
                onExitDiscover = { selectedTab = NavTab.HOME },
                onReturnToComposer = { discoverStage = DiscoverStage.COMPOSER },
            ),
            library = libraryShellSlot(
                selectedSection = librarySection,
                onSectionSelected = { librarySection = it },
            ),
            profile = profileShellSlot(
                isKids = false,
                onExitProfile = { selectedTab = NavTab.HOME },
                licencesLabel = "Open-source licences",
                onOpenLicences = { showLicences = true },
            ),
            overlay = playerOverlay,
        ),
    )
}
