package com.tavro.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class PostAuthProfileScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun routeAfterAuthUsesRestoredInventoryAndSignupMode() {
        assertEquals(PostAuthDestination.SELECT_PROFILE, postAuthDestination(false, setOf("existing")))
        assertEquals(PostAuthDestination.SET_UP_PROFILE, postAuthDestination(true, emptySet()))
        assertEquals(PostAuthDestination.SET_UP_PROFILE, postAuthDestination(false, emptySet()))
        // A failed/unknown pull must not be mistaken for an empty cloud account.
        assertEquals(PostAuthDestination.SELECT_PROFILE, postAuthDestination(false, null))
    }

    @Test fun profileGridShowsNamesAndLockBadgeAndSelectsRequestedProfile() {
        val first = UserProfile(id = "cinema", name = "Cinema")
        val second = UserProfile(id = "locked", name = "Test", isLocked = true, pinHash = hashPin("4321"))
        var selected: String? = null
        compose.setContent { TavroTheme { PostAuthProfileGrid(listOf(first, second), onProfileClick = { selected = it.id }) } }
        compose.onNodeWithText("Who’s watching?").assertIsDisplayed()
        compose.onNodeWithText("Cinema").assertIsDisplayed()
        compose.onNodeWithText("Test").assertIsDisplayed()
        compose.onNodeWithContentDescription("PIN-locked profile", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("post_auth_profile_cinema").performClick()
        compose.runOnIdle { assertEquals("cinema", selected) }
    }
}
