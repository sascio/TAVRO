// Expert DJ round28 (sascio): auth dialog seam pins. Presence/state
// only -- no key, token, code, email, password or username anywhere.
// Compile UNVERIFIED.
package com.tavro.ui.settings.models

import com.tavro.ui.settings.AuthDialogHostState
import com.tavro.ui.settings.AuthDialogRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthDialogModelsTest {

    @Test
    fun trackerCallbackIdsResolveAndUnknownIsIgnored() {
        assertEquals(AuthTracker.TRAKT, AuthTracker.fromCallbackId("trakt"))
        assertEquals(AuthTracker.SIMKL, AuthTracker.fromCallbackId("simkl"))
        assertNull(AuthTracker.fromCallbackId("other"))
        assertNull(AuthTracker.fromCallbackId(null))
    }

    @Test
    fun trackerPhasePrecedenceAndLabels() {
        val idle = TrackerConnectDialogState(AuthTracker.TRAKT)
        assertEquals(AuthConnectPhase.IDLE, idle.phase)
        assertEquals("Continue in browser", idle.primaryLabel)
        assertTrue(idle.canRequestConnect)
        assertTrue(idle.canDismiss)

        val awaiting = idle.copy(awaitingCaller = true)
        assertEquals(AuthConnectPhase.AWAITING_CALLER, awaiting.phase)

        val failed = awaiting.copy(errorMessage = "denied")
        assertEquals(AuthConnectPhase.FAILED, failed.phase)
        assertEquals("Try again", failed.primaryLabel)
        assertEquals("denied", failed.statusCopy)

        val validating = failed.copy(validating = true)
        assertEquals(AuthConnectPhase.VALIDATING, validating.phase)
        assertFalse(validating.canDismiss)
        assertFalse(validating.canRequestConnect)

        val connected = validating.copy(connected = true)
        assertEquals(AuthConnectPhase.CONNECTED, connected.phase)
        assertEquals("Done", connected.primaryLabel)
        assertEquals("Account linked", connected.statusCopy)
    }

    @Test
    fun oauthCallbackTransitionMatchesPr77() {
        val state = TrackerConnectDialogState(
            AuthTracker.SIMKL,
            validating = true,
            awaitingCaller = true,
        )
        val other = state.applyOAuthCallback("trakt", success = true)
        assertEquals(state, other)

        val success = state.applyOAuthCallback("simkl", success = true)
        assertTrue(success.connected)
        assertFalse(success.validating)
        assertNull(success.errorMessage)

        val failure = state.applyOAuthCallback("simkl", success = false, failureMessage = "expired")
        assertFalse(failure.connected)
        assertFalse(failure.validating)
        assertEquals("expired", failure.errorMessage)

        val blankFailure = state.applyOAuthCallback("simkl", success = false, failureMessage = " ")
        assertTrue(blankFailure.errorMessage.orEmpty().contains("tap Connect to retry"))
    }

    @Test
    fun keyPresenceFactoriesReadPageStateOnly() {
        val page = IntegrationsPageState(
            hasTorBoxKey = true,
            hasGeminiKey = true,
            geminiModelLabel = "gemini-flash",
        )
        val debrid = debridKeyDialogState(DebridProvider.TOR_BOX, page)
        assertEquals("TorBox API key", debrid.title)
        assertTrue(debrid.hasKey)
        assertEquals("Replace key", debrid.primaryLabel)
        assertEquals("Configured", debrid.statusCopy)
        assertTrue(debrid.canRequestRemove)

        val absent = debridKeyDialogState(DebridProvider.REAL_DEBRID, page)
        assertFalse(absent.hasKey)
        assertEquals("Set key", absent.primaryLabel)
        assertEquals("Not configured", absent.statusCopy)
        assertFalse(absent.canRequestRemove)

        val gemini = geminiKeyDialogState(page)
        assertEquals("Configured \u00b7 gemini-flash", gemini.statusCopy)

        val busy = gemini.copy(busy = true)
        assertFalse(busy.canRequestEdit)
        assertFalse(busy.canRequestRemove)
        assertFalse(busy.canDismiss)
    }

    @Test
    fun cloudEmailModeRulesMirrorPr77() {
        assertTrue(CloudEmailMode.LOGIN.needsPassword)
        assertFalse(CloudEmailMode.LOGIN.needsCode)
        assertTrue(CloudEmailMode.CONFIRM.needsCode)
        assertFalse(CloudEmailMode.CONFIRM.needsPassword)
        assertTrue(CloudEmailMode.RESET.needsPassword)
        assertTrue(CloudEmailMode.RESET.needsCode)
        assertTrue(CloudEmailMode.RESET.isNewPassword)
        assertEquals("Send reset code", CloudEmailMode.RECOVER.actionLabel)
        assertNull(CloudEmailMode.LOGIN.backTarget)
        assertEquals(CloudEmailMode.LOGIN, CloudEmailMode.SIGNUP.backTarget)

        val state = CloudEmailDialogState()
        assertTrue(state.canRequestAuth)
        assertEquals("Sign in with email", state.primaryLabel)
        assertFalse(state.copy(signedIn = true).canRequestAuth)
        assertFalse(state.copy(busy = true).canDismiss)
        assertEquals("Please wait\u2026", state.copy(busy = true).primaryLabel)
    }

    @Test
    fun hostAutoDismissIsPresenceDriven() {
        val page = IntegrationsPageState(traktConnected = true, hasGeminiKey = true)
        val trakt = AuthDialogHostState().show(
            AuthDialogRequest.TrackerConnect(AuthTracker.TRAKT),
        )
        assertTrue(trakt.shouldAutoDismiss(page))
        assertNull(trakt.autoDismissed(page).request)

        val simkl = AuthDialogHostState(
            AuthDialogRequest.TrackerConnect(AuthTracker.SIMKL),
        )
        assertFalse(simkl.shouldAutoDismiss(page))

        // Key dialogs start configured for replace/remove: never auto-close.
        val gemini = AuthDialogHostState(AuthDialogRequest.GeminiKey)
        assertFalse(gemini.shouldAutoDismiss(page))

        val cloud = AuthDialogHostState(AuthDialogRequest.CloudEmail())
        assertFalse(cloud.shouldAutoDismiss(page, cloudSignedIn = false))
        assertTrue(cloud.shouldAutoDismiss(page, cloudSignedIn = true))
        assertFalse(AuthDialogHostState().isShowing)
    }

    @Test
    fun actionDefaultsAreNoOps() {
        TrackerConnectActions().requestConnect(AuthTracker.TRAKT)
        TrackerConnectActions().dismiss()
        KeyPresenceActions().requestEditKey()
        KeyPresenceActions().requestRemoveKey()
        CloudEmailActions().requestEmailAuth(CloudEmailMode.LOGIN)
        CloudEmailActions().selectMode(CloudEmailMode.SIGNUP)
    }
}
