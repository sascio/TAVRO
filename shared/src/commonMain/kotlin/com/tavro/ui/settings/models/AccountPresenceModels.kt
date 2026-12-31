// Expert CH round21 (sascio): Account presence/state types, head cadcc6e.
// Pure extraction of the branch rules PR77 68c7dd0 AccountSettingsPage
// applied inline (status label, sign-in action vs signed-in content,
// confirmation only while signed out, busy state disabling sign-in).
// Presence only: no identity, session, credential or profile data here;
// the caller resolves signedIn/signInEnabled and owns every auth action.
package com.tavro.ui.settings.models

/** Whether an account is present, without saying whose it is. */
enum class AccountPresence {
    ANONYMOUS,
    SIGNED_IN,
}

/** Caller-resolved account page state: presence plus sign-in availability. */
data class AccountPageState(
    val presence: AccountPresence,
    val signInEnabled: Boolean = true,
) {
    val signedIn: Boolean get() = presence == AccountPresence.SIGNED_IN

    /** Signed out shows the sign-in action; signed in shows caller content. */
    val showSignInAction: Boolean get() = !signedIn
    val showSignedInContent: Boolean get() = signedIn

    /** A sign-in request can start only while signed out and not busy. */
    val canRequestSignIn: Boolean get() = showSignInAction && signInEnabled
}

object AccountPresencePolicy {

    fun state(signedIn: Boolean, signInEnabled: Boolean = true): AccountPageState =
        AccountPageState(
            presence = if (signedIn) AccountPresence.SIGNED_IN else AccountPresence.ANONYMOUS,
            signInEnabled = signInEnabled,
        )

    /**
     * The sign-in confirmation shows only for a pending request while
     * still signed out, so a presence change dismisses it implicitly
     * (original: `showConfirmation && !signedIn`).
     */
    fun shouldShowConfirmation(requested: Boolean, state: AccountPageState): Boolean =
        requested && state.showSignInAction
}
