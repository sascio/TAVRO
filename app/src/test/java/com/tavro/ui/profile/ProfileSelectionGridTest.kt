package com.tavro.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import com.tavro.data.profile.UserProfile
import com.tavro.data.profile.hashPin
import com.tavro.ui.theme.TavroTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class ProfileSelectionGridTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun normalProfileTapsSelectAndManageModeShowsEditBadgesAndAdd() {
        val profiles = listOf(
            UserProfile(id = "open", name = "Open"),
            UserProfile(id = "protected", name = "Protected", pinHash = hashPin("1234"), isLocked = true),
        )
        var managing by mutableStateOf(false)
        val selected = mutableListOf<String>()
        val edited = mutableListOf<String>()
        compose.setContent {
            TavroTheme(amoled = true) {
                ProfileSelectionGrid(
                    profiles = profiles,
                    activeProfileId = "open",
                    managing = managing,
                    onProfileClick = { if (managing) edited.add(it.id) else selected.add(it.id) },
                    onToggleManage = { managing = !managing },
                    onBack = {},
                    onAddProfile = {},
                )
            }
        }
        compose.onNodeWithText("Open", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Protected", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("PIN-locked profile", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Manage Profiles", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Edit profile", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("profile_grid_add").assertDoesNotExist()
        compose.onNodeWithTag("profile_grid_open").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("open"), selected) }

        compose.onNodeWithTag("profile_grid_manage_toggle").performTouchInput { click() }
        compose.waitForIdle()
        compose.onNodeWithText("Done", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(2, compose.onAllNodesWithContentDescription("Edit profile", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithTag("profile_grid_add").assertIsDisplayed()
        compose.onNodeWithTag("profile_grid_protected").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("open"), selected)
            assertEquals(listOf("protected"), edited)
        }
        compose.onNodeWithTag("profile_grid_manage_toggle").performTouchInput { click() }
        compose.onNodeWithText("Manage Profiles", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("profile_grid_add").assertDoesNotExist()
    }

    @Test
    fun lockedProfilesRequirePinForBothSelectionAndEditing() {
        assertEquals(ProfileGridAction.SELECT, profileGridAction(false, false, false))
        assertEquals(ProfileGridAction.EDIT, profileGridAction(true, false, false))
        assertEquals(ProfileGridAction.PIN_FOR_SELECT, profileGridAction(false, true, false))
        assertEquals(ProfileGridAction.PIN_FOR_EDIT, profileGridAction(true, true, false))
        assertEquals(ProfileGridAction.SELECT, profileGridAction(false, true, true))
        assertEquals(ProfileGridAction.EDIT, profileGridAction(true, true, true))
    }

}
