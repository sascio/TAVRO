// Expert DJ round28 auth lane (sascio): head d390a7a, PR77 68c7dd0.
// Which auth dialog is up, as a pure host state the caller drives from
// the DF IntegrationsPageActions request* callbacks (and the account
// sign-in request). Presence/state only: showing a dialog carries the
// tracker/provider/mode, never a key, token, code or identity.
// Held GiftModels/StreamModels/entry/DI S6a/secret migration/draft_*
// untouched. Compile UNVERIFIED.
package com.tavro.ui.settings

import com.tavro.ui.settings.models.AuthTracker
import com.tavro.ui.settings.models.CloudEmailMode
import com.tavro.ui.settings.models.DebridProvider
import com.tavro.ui.settings.models.IntegrationsPageState

/** The one auth dialog the caller may present; null means none. */
sealed interface AuthDialogRequest {
    data class TrackerConnect(val tracker: AuthTracker) : AuthDialogRequest
    data class DebridKey(val provider: DebridProvider) : AuthDialogRequest
    data object GeminiKey : AuthDialogRequest
    data class CloudEmail(val mode: CloudEmailMode = CloudEmailMode.LOGIN) :
        AuthDialogRequest
}

data class AuthDialogHostState(val request: AuthDialogRequest? = null) {
    val isShowing: Boolean get() = request != null

    fun show(next: AuthDialogRequest): AuthDialogHostState = copy(request = next)

    fun dismiss(): AuthDialogHostState = copy(request = null)

    /**
     * PR77 closed the connect dialog on OAuth success; the same rule
     * here is presence-driven. Key dialogs deliberately do NOT
     * auto-dismiss on presence (replace/remove start configured), and
     * cloud email closes once the caller reports signed-in presence.
     */
    fun shouldAutoDismiss(
        pageState: IntegrationsPageState,
        cloudSignedIn: Boolean = false,
    ): Boolean = when (val current = request) {
        is AuthDialogRequest.TrackerConnect -> when (current.tracker) {
            AuthTracker.TRAKT -> pageState.traktConnected
            AuthTracker.SIMKL -> pageState.simklConnected
        }
        is AuthDialogRequest.CloudEmail -> cloudSignedIn
        is AuthDialogRequest.DebridKey,
        AuthDialogRequest.GeminiKey,
        null -> false
    }

    fun autoDismissed(
        pageState: IntegrationsPageState,
        cloudSignedIn: Boolean = false,
    ): AuthDialogHostState =
        if (shouldAutoDismiss(pageState, cloudSignedIn)) dismiss() else this
}
