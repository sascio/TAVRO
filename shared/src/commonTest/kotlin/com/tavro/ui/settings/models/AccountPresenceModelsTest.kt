// Expert CH round21 (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Pins the PR77 account-page branch rules extracted into
// AccountPresencePolicy: presence mapping, sign-in vs signed-in content,
// busy disabling, and confirmation only while signed out.
package com.tavro.ui.settings.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountPresenceModelsTest {

    @Test
    fun signedOutIsAnonymousWithSignInAction() {
        val state = AccountPresencePolicy.state(signedIn = false)
        assertEquals(AccountPresence.ANONYMOUS, state.presence)
        assertFalse(state.signedIn)
        assertTrue(state.showSignInAction)
        assertFalse(state.showSignedInContent)
        assertTrue(state.signInEnabled)
        assertTrue(state.canRequestSignIn)
    }

    @Test
    fun signedInShowsCallerContentNotSignIn() {
        val state = AccountPresencePolicy.state(signedIn = true)
        assertEquals(AccountPresence.SIGNED_IN, state.presence)
        assertTrue(state.signedIn)
        assertFalse(state.showSignInAction)
        assertTrue(state.showSignedInContent)
        assertFalse(state.canRequestSignIn)
    }

    @Test
    fun busyStateDisablesSignInRequestOnly() {
        val busy = AccountPresencePolicy.state(signedIn = false, signInEnabled = false)
        assertTrue(busy.showSignInAction)
        assertFalse(busy.canRequestSignIn)
        val signedInBusy = AccountPresencePolicy.state(signedIn = true, signInEnabled = false)
        assertTrue(signedInBusy.showSignedInContent)
        assertFalse(signedInBusy.canRequestSignIn)
    }

    @Test
    fun confirmationOnlyForPendingRequestWhileSignedOut() {
        val signedOut = AccountPresencePolicy.state(signedIn = false)
        val signedIn = AccountPresencePolicy.state(signedIn = true)
        assertTrue(AccountPresencePolicy.shouldShowConfirmation(requested = true, state = signedOut))
        assertFalse(AccountPresencePolicy.shouldShowConfirmation(requested = false, state = signedOut))
        assertFalse(AccountPresencePolicy.shouldShowConfirmation(requested = true, state = signedIn))
        assertFalse(AccountPresencePolicy.shouldShowConfirmation(requested = false, state = signedIn))
    }

    @Test
    fun defaultsAreAnonymousAndEnabled() {
        val state = AccountPageState(presence = AccountPresence.ANONYMOUS)
        assertTrue(state.signInEnabled)
        assertEquals(state, AccountPresencePolicy.state(signedIn = false))
    }
}
