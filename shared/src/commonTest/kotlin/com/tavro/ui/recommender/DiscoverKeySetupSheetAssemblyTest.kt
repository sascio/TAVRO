// Expert FS round43 (sascio, 2026-12-31). Compile UNVERIFIED.
// kotlin-test only; pure derivations + FE slot binding. Presence
// boolean only -- no key value, masked form or model id anywhere.
package com.tavro.ui.recommender

import androidx.compose.runtime.Composable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DiscoverKeySetupSheetAssemblyTest {

    @Test
    fun subtitleKindFollowsPresenceBooleanOnly() {
        assertEquals(
            DiscoverKeySetupSubtitleKind.FREE,
            discoverKeySetupSubtitleKind(RecommenderKeyPresence()),
        )
        assertEquals(
            DiscoverKeySetupSubtitleKind.SAVED,
            discoverKeySetupSubtitleKind(
                RecommenderKeyPresence(hasGeminiKey = true),
            ),
        )
        // Saved copy carries no masked form (shipped line minus it).
        assertEquals(
            "Key saved on this phone",
            DiscoverKeySetupLabels().savedSubtitle,
        )
    }

    @Test
    fun formVisibilityShippedInitialAndToggle() {
        // Initial: open without a key, closed with one.
        assertTrue(discoverKeySetupInitialFormVisible(hasKey = false))
        assertFalse(discoverKeySetupInitialFormVisible(hasKey = true))
        // Without a key the form cannot be hidden.
        assertTrue(
            discoverKeySetupFormVisible(hasKey = false, showKeyForm = false),
        )
        assertTrue(
            discoverKeySetupFormVisible(hasKey = false, showKeyForm = true),
        )
        // With a key it follows the change toggle.
        assertFalse(
            discoverKeySetupFormVisible(hasKey = true, showKeyForm = false),
        )
        assertTrue(
            discoverKeySetupFormVisible(hasKey = true, showKeyForm = true),
        )
    }

    @Test
    fun connectGateCallerBooleansOnly() {
        assertFalse(
            discoverKeySetupCanConnect(entryReady = false, isVerifying = false),
        )
        assertTrue(
            discoverKeySetupCanConnect(entryReady = true, isVerifying = false),
        )
        // Verifying blocks re-submit even with a ready entry.
        assertFalse(
            discoverKeySetupCanConnect(entryReady = true, isVerifying = true),
        )
        assertEquals(
            DiscoverKeySetupConnectKind.CONNECT,
            discoverKeySetupConnectKind(isVerifying = false),
        )
        assertEquals(
            DiscoverKeySetupConnectKind.VERIFYING,
            discoverKeySetupConnectKind(isVerifying = true),
        )
    }

    @Test
    fun bannerGateBlankCallerTextHidden() {
        assertFalse(discoverKeySetupBannerVisible(null))
        assertFalse(discoverKeySetupBannerVisible(""))
        assertFalse(discoverKeySetupBannerVisible("   "))
        assertTrue(discoverKeySetupBannerVisible("Connected"))
    }

    @Test
    fun changeAndRemoveKindsShippedTwoStep() {
        assertEquals(
            DiscoverKeySetupChangeKind.CHANGE,
            discoverKeySetupChangeKind(showKeyForm = false),
        )
        assertEquals(
            DiscoverKeySetupChangeKind.HIDE_FORM,
            discoverKeySetupChangeKind(showKeyForm = true),
        )
        assertEquals(
            DiscoverKeySetupRemoveKind.REMOVE,
            discoverKeySetupRemoveKind(confirmRemove = false),
        )
        assertEquals(
            DiscoverKeySetupRemoveKind.CONFIRM,
            discoverKeySetupRemoveKind(confirmRemove = true),
        )
        // First tap arms, second tap requests caller-side clear.
        assertEquals(
            DiscoverKeySetupRemoveAction.ARM_CONFIRM,
            discoverKeySetupRemoveAction(confirmRemove = false),
        )
        assertEquals(
            DiscoverKeySetupRemoveAction.REQUEST_CLEAR,
            discoverKeySetupRemoveAction(confirmRemove = true),
        )
    }

    @Test
    fun sectionsAbsentKeyEntryFormOnly() {
        assertEquals(
            listOf(
                DiscoverKeySetupSection.HEADER,
                DiscoverKeySetupSection.ENTRY_FORM,
                DiscoverKeySetupSection.PRIVACY,
            ),
            discoverKeySetupSections(
                state = DiscoverKeySetupState(),
                showKeyForm = false,
                hasModelsSection = true,
            ),
        )
    }

    @Test
    fun sectionsPresentKeyModelsManageBannersStack() {
        val state = DiscoverKeySetupState(
            keyPresence = RecommenderKeyPresence(hasGeminiKey = true),
            statusBanner = "Connected",
            errorMessage = "Scan failed",
        )
        // Shipped order: status banner above error, models above
        // manage row, form hidden until Change is tapped.
        assertEquals(
            listOf(
                DiscoverKeySetupSection.HEADER,
                DiscoverKeySetupSection.STATUS_BANNER,
                DiscoverKeySetupSection.ERROR_BANNER,
                DiscoverKeySetupSection.MODELS,
                DiscoverKeySetupSection.MANAGE_ROW,
                DiscoverKeySetupSection.PRIVACY,
            ),
            discoverKeySetupSections(
                state = state,
                showKeyForm = false,
                hasModelsSection = true,
            ),
        )
        // Unbound models slot drops only that section; opening the
        // form adds it after the manage row.
        assertEquals(
            listOf(
                DiscoverKeySetupSection.HEADER,
                DiscoverKeySetupSection.STATUS_BANNER,
                DiscoverKeySetupSection.ERROR_BANNER,
                DiscoverKeySetupSection.MANAGE_ROW,
                DiscoverKeySetupSection.ENTRY_FORM,
                DiscoverKeySetupSection.PRIVACY,
            ),
            discoverKeySetupSections(
                state = state,
                showKeyForm = true,
                hasModelsSection = false,
            ),
        )
        // Blank banners drop out entirely.
        assertEquals(
            listOf(
                DiscoverKeySetupSection.HEADER,
                DiscoverKeySetupSection.MANAGE_ROW,
                DiscoverKeySetupSection.PRIVACY,
            ),
            discoverKeySetupSections(
                state = state.copy(statusBanner = " ", errorMessage = null),
                showKeyForm = false,
                hasModelsSection = false,
            ),
        )
    }

    @Test
    fun binderBindsKeySetupPreservingEveryBaseSlot() {
        val background: @Composable () -> Unit = {}
        val moodPad: @Composable (DiscoverComposerState) -> Unit = {}
        val hanging: @Composable (DiscoverPickRow) -> Unit = {}
        val focused: @Composable (DiscoverPickRow) -> Unit = {}
        val seedPicker: @Composable () -> Unit = {}
        val filters: @Composable () -> Unit = {}
        val base = DiscoverVisualSlots(
            background = background,
            moodPad = moodPad,
            hangingCard = hanging,
            focusedPanel = focused,
            seedPicker = seedPicker,
            filters = filters,
        )
        val bound = discoverKeySetupVisualSlots(base = base)
        assertNotNull(bound.keySetup)
        // FP background + FH/FL glass + FO sheets untouched.
        assertSame(background, bound.background)
        assertSame(moodPad, bound.moodPad)
        assertSame(hanging, bound.hangingCard)
        assertSame(focused, bound.focusedPanel)
        assertSame(seedPicker, bound.seedPicker)
        assertSame(filters, bound.filters)
        // Default base binds keySetup only.
        val solo = discoverKeySetupVisualSlots()
        assertNotNull(solo.keySetup)
        assertNull(solo.background)
        assertNull(solo.seedPicker)
        assertNull(solo.filters)
    }

    @Test
    fun defaultsAreSafeAndBooleanOnly() {
        val state = DiscoverKeySetupState()
        assertFalse(state.keyPresence.hasGeminiKey)
        assertFalse(state.keyPresence.canCurate)
        assertFalse(state.isVerifying)
        assertFalse(state.entryReady)
        assertNull(state.statusBanner)
        assertNull(state.errorMessage)
        // No-op request callbacks: invoking them is harmless.
        val callbacks = DiscoverKeySetupCallbacks()
        callbacks.onOpenKeyPageRequest()
        callbacks.onConnectRequest()
        callbacks.onClearRequest()
        callbacks.onDismiss()
    }
}
