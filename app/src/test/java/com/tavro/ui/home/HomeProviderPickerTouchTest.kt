package com.tavro.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.tavro.core.model.StreamingProvider
import com.tavro.ui.components.GlassOverlayHostLayer
import com.tavro.ui.components.GlassOverlayHostState
import com.tavro.ui.components.LocalGlassOverlayHost
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class HomeProviderPickerTouchTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun logoPickerAcceptsRealTouchesAndDismissesAfterSelection() {
        var selection by mutableStateOf(StreamingProvider.ALL)
        val selected = mutableListOf<StreamingProvider>()
        val host = GlassOverlayHostState()
        val options = listOf(StreamingProvider.ALL, StreamingProvider.NETFLIX, StreamingProvider.PRIME_VIDEO)
        composeRule.setContent {
            TavroTheme(amoled = true) {
                CompositionLocalProvider(
                    LocalGlassOverlayHost provides host,
                    LocalReduceMotion provides true
                ) {
                    Box(Modifier.fillMaxSize()) {
                        HomeProviderButton(
                            providers = options,
                            selectedProvider = selection,
                            isLoading = false,
                            scrollFraction = { 0f },
                            onSelectProvider = {
                                selected.add(it)
                                selection = it
                            },
                            modifier = Modifier.align(Alignment.TopEnd).padding(20.dp)
                        )
                        GlassOverlayHostLayer(hostState = host, hazeState = null)
                    }
                }
            }
        }

        composeRule.onNodeWithContentDescription("All").performTouchInput { click() }
        composeRule.onNodeWithContentDescription("Netflix", useUnmergedTree = true)
            .assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(listOf(StreamingProvider.NETFLIX), selected)
        composeRule.onNodeWithContentDescription("Netflix").performTouchInput { click() }
        composeRule.onNodeWithContentDescription("Prime Video", useUnmergedTree = true)
            .assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(listOf(StreamingProvider.NETFLIX, StreamingProvider.PRIME_VIDEO), selected)
        composeRule.onNodeWithContentDescription("Prime Video").performTouchInput { click() }
        composeRule.onNodeWithContentDescription("All", useUnmergedTree = true)
            .assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(options.drop(1) + StreamingProvider.ALL, selected)
    }
}
