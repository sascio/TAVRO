package com.tavro.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.tavro.ui.theme.TavroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class OnboardingScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testEmailAuthReachableFromWelcome() {
        composeTestRule.setContent {
            TavroTheme { OnboardingScreen(onComplete = {}) }
        }

        composeTestRule.onNodeWithText("Sign in with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue as Guest").assertIsDisplayed()
        composeTestRule.onNodeWithText("Email + Password").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Create account").assertIsDisplayed()
        composeTestRule.onNodeWithText("Forgot password?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Create account").performClick()
        composeTestRule.onNodeWithText("Use at least 8 characters.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Back to sign in").performClick()
        composeTestRule.onNodeWithText("Forgot password?").performClick()
        composeTestRule.onNodeWithText("Send reset code").assertIsDisplayed()
        composeTestRule.onNodeWithText("Back to sign in").performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.onNodeWithText("Email + Password").assertIsDisplayed()
    }

    @Test
    fun testOnboardingPagingButtonVisibility() {
        var completed = false
        composeTestRule.setContent {
            TavroTheme {
                OnboardingScreen(onComplete = { completed = true })
            }
        }

        // Page 0: Continue as Guest should be displayed
        composeTestRule.onNodeWithText("Continue as Guest").assertIsDisplayed()

        // Click Continue as Guest to go to Page 1
        composeTestRule.onNodeWithText("Continue as Guest").performClick()
        composeTestRule.waitForIdle()

        // Page 1: Check Back and Continue
        val backNode = composeTestRule.onNodeWithContentDescription("Back")
        backNode.assertIsDisplayed()

        // Enter profile name to satisfy validation
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Alex")
        composeTestRule.waitForIdle()

        val continueNode = composeTestRule.onNodeWithText("Continue")
        continueNode.assertIsDisplayed()

        // Click Continue to go to Page 2 (v1.9.0 5-step flow: Content Regions)
        continueNode.performClick()
        composeTestRule.waitForIdle()

        // Page 2: Content Regions step keeps the pinned Continue button
        val regionsContinue = composeTestRule.onNodeWithText("Continue")
        regionsContinue.assertIsDisplayed()
        regionsContinue.performClick()
        composeTestRule.waitForIdle()

        // Page 3: Look & Feel step keeps the pinned Continue button
        val lookFeelContinue = composeTestRule.onNodeWithText("Continue")
        lookFeelContinue.assertIsDisplayed()
        lookFeelContinue.performClick()
        composeTestRule.waitForIdle()

        // Page 4: Playback & Ready — final pinned button enters the app
        val enterNode = composeTestRule.onNodeWithText("Enter TAVRO")
        enterNode.assertIsDisplayed()
    }
}
