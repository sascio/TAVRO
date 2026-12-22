package com.tavro.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assertIsNotEnabled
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

        composeTestRule.onNodeWithText("Welcome Back").assertIsDisplayed()
        composeTestRule.onNodeWithText("Email address").assertIsDisplayed()
        composeTestRule.onNodeWithText("Password").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign In").assertIsDisplayed().assertIsNotEnabled()
        composeTestRule.onNodeWithText("Sign In", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<TextLayoutResult>()
                action(layouts)
                assertEquals(Color(0xFFB1AFB5), layouts.single().layoutInput.style.color)
            }
        // Enter synthetic credentials only; do not call the live auth service.
        composeTestRule.onAllNodes(hasSetTextAction())[0].performTextInput("tester@example.test")
        composeTestRule.onAllNodes(hasSetTextAction())[1].performTextInput("testPassword123")
        composeTestRule.onNodeWithText("Sign In").performScrollTo().assertIsEnabled()
        composeTestRule.onNodeWithText("Sign In", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<TextLayoutResult>()
                action(layouts)
                assertEquals(Color.Black, layouts.single().layoutInput.style.color)
            }
        composeTestRule.onNodeWithContentDescription("Show password").performClick()
        composeTestRule.onNodeWithContentDescription("Hide password").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Sign in with Google").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue Without Account").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign Up").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Sign up to sync your data across devices.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Use at least 8 characters.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign In").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Forgot password?").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Send reset code").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Back to sign in").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Welcome Back").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun testOnboardingPagingButtonVisibility() {
        var completed = false
        composeTestRule.setContent {
            TavroTheme {
                OnboardingScreen(onComplete = { completed = true })
            }
        }

        // Page 0: Continue Without Account should be displayed
        composeTestRule.onNodeWithText("Continue Without Account").performScrollTo().assertIsDisplayed()

        // Click Continue Without Account to go to Page 1
        composeTestRule.onNodeWithText("Continue Without Account").performScrollTo().performClick()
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
