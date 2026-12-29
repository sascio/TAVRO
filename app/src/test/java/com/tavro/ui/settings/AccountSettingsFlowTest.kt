package com.tavro.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.settings.pages.AccountSettingsContent
import com.tavro.ui.settings.pages.AccountSettingsEntry
import com.tavro.ui.settings.pages.AccountSignInPage
import com.tavro.ui.settings.search.getAllSettingsSearchEntries
import com.tavro.ui.theme.TavroTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AccountSettingsFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun accountIsDiscoverableFromSettingsAndSearch() {
        assertEquals(SettingsPage.Account, SettingsPage.fromRoute("settings/account"))
        assertTrue(getAllSettingsSearchEntries().any { it.page == SettingsPage.Account && "login" in it.keywords })
        val clicked = mutableStateOf(false)
        compose.setContent { TavroTheme { AccountSettingsEntry(onClick = { clicked.value = true }) } }
        compose.onNodeWithText("Account", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("account_settings_entry").performTouchInput { click() }
        compose.runOnIdle { assertTrue(clicked.value) }
    }

    @Test fun guestConfirmationCanCancelAndContinueToAuth() {
        val auth = mutableStateOf(false)
        var primaryLabel = Color.Unspecified
        compose.setContent {
            TavroTheme {
                primaryLabel = MaterialTheme.colorScheme.onPrimary
                if (auth.value) AccountSignInPage(onBack = { auth.value = false })
                else AccountSettingsContent(signedIn = false, onBack = {}, onSignIn = { auth.value = true })
            }
        }
        compose.onNodeWithText("Anonymous").assertIsDisplayed()
        // Inspect the rendered text style, not just its accessibility label.
        compose.onNodeWithText("Sign In with an Account", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<TextLayoutResult>()
                action(layouts)
                assertEquals(primaryLabel, layouts.single().layoutInput.style.color)
            }
        compose.onNodeWithTag("account_start_sign_in").performClick()
        compose.onNodeWithText("Sign In with an Account?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Anonymous").assertIsDisplayed()
        compose.onNodeWithTag("account_start_sign_in").performClick()
        compose.onNodeWithTag("account_confirm_sign_in").performClick()
        compose.onNodeWithText("Welcome Back").assertIsDisplayed()
        compose.onNodeWithText("Email address").assertIsDisplayed()
        compose.onNodeWithText("Password").assertIsDisplayed()
        compose.onNodeWithText("Sign in with Google").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sign Up").performScrollTo().performClick()
        compose.onNodeWithText("Sign up to sync your data across devices.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sign In").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performScrollTo().performClick()
        compose.onNodeWithText("Anonymous").assertIsDisplayed()
    }

    @Test fun signedInAccountShowsStatusAndSyncContentInsteadOfLogin() {
        compose.setContent {
            TavroTheme {
                AccountSettingsContent(signedIn = true, onBack = {}, onSignIn = {}) {
                    androidx.compose.material3.Text("Sync controls")
                }
            }
        }
        compose.onNodeWithText("Signed in").assertIsDisplayed()
        compose.onNodeWithText("Sync controls").assertIsDisplayed()
        compose.onNodeWithTag("account_start_sign_in").assertDoesNotExist()
    }

    // Native text measurement avoids the fake font metrics of legacy Robolectric graphics.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun accountEntryKeepsFullTitleAndSubtitleInBothThemes() {
        val amoled = mutableStateOf(true)
        compose.setContent {
            TavroTheme(amoled = amoled.value) {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                    Box(Modifier.width(280.dp)) {
                        AccountSettingsEntry(onClick = {})
                    }
                }
            }
        }
        for (enabled in listOf(true, false)) {
            compose.runOnIdle { amoled.value = enabled }
            compose.waitForIdle()
            val titleBounds = compose.onNodeWithText("Account", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val subtitleBounds = compose.onNodeWithText("Account and sync status", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertTrue("Account title must be above subtitle", titleBounds.bottom <= subtitleBounds.top)
            assertEquals(titleBounds.left, subtitleBounds.left, 1f)
            for (label in listOf("Account", "Account and sync status")) {
                compose.onNodeWithText(label, useUnmergedTree = true)
                    .assertIsDisplayed()
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                        val layouts = mutableListOf<TextLayoutResult>()
                        action(layouts)
                        val layout = layouts.single()
                        val lines = 0 until layout.lineCount
                        val ellipsized = lines.any { layout.isLineEllipsized(it) }
                        val fullyVisible = layout.lineCount > 0 &&
                            layout.getLineEnd(layout.lineCount - 1, visibleEnd = true) == layout.layoutInput.text.length
                        // didOverflowWidth compares rounded Int size to the Float paragraph width.
                        // Check actual line edges with a one-pixel rounding allowance instead.
                        val boundsFit = lines.all {
                            layout.getLineLeft(it) >= -1f &&
                                layout.getLineRight(it) <= layout.size.width + 1f &&
                                layout.getLineBottom(it) <= layout.size.height + 1f
                        }
                        assertTrue(
                            "No truncation for $label, AMOLED=$enabled: size=${layout.size}, " +
                                "constraints=${layout.layoutInput.constraints}, paragraphWidth=${layout.multiParagraph.width}, " +
                                "fullText=$fullyVisible, boundsFit=$boundsFit, heightOverflow=${layout.didOverflowHeight}, " +
                                "ellipsis=$ellipsized; lines=${lines.map { Triple(layout.getLineLeft(it), layout.getLineRight(it), layout.getLineBottom(it)) }}",
                            fullyVisible && !ellipsized && !layout.didOverflowHeight && boundsFit,
                        )
                    }
            }
        }
    }

}
