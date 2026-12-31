// Expert DJ round28 auth lane (sascio): head d390a7a, PR77 68c7dd0.
// Caller-resolved seam for the auth/connect dialogs (settings last).
// Secret entry and OAuth stay caller-side: API keys, access/refresh
// tokens, OAuth codes/verifiers/state, email, password, one-time codes,
// sessions and usernames never enter shared UI -- not typed, shown,
// masked or returned. Common code sees presence/state only (booleans,
// phase, display-only status/error) and fires request* callbacks; the
// caller owns the browser launch, paste/code form, key editor, Gemini
// vault sheet and cloud auth form behind them.
// Held GiftModels/StreamModels/entry/DI S6a/secret migration/draft_*
// untouched. Compile UNVERIFIED.
package com.tavro.ui.settings.models

/** OAuth trackers (PR77 IntegrationConnectDialogs specs, verbatim copy). */
enum class AuthTracker(
    /** OAuthCallbackBus tracker id (PR77 MainActivity publish values). */
    val callbackId: String,
    val label: String,
    val browserHelperCopy: String,
) {
    TRAKT(
        callbackId = "trakt",
        label = "Trakt",
        browserHelperCopy =
            "Sign in on Trakt in your browser to automatically return and authorize TAVRO.",
    ),
    SIMKL(
        callbackId = "simkl",
        label = "Simkl",
        browserHelperCopy =
            "Authorize Simkl in your browser to return automatically with your session.",
    );

    companion object {
        /** Unknown callback ids resolve to null (event ignored, PR77 rule). */
        fun fromCallbackId(id: String?): AuthTracker? =
            entries.firstOrNull { it.callbackId == id }
    }
}

enum class AuthConnectPhase {
    IDLE,
    AWAITING_CALLER,
    VALIDATING,
    CONNECTED,
    FAILED,
}

/**
 * Caller-resolved tracker connect state. [connected] is the caller's
 * presence derivation (token/username present, caller-side);
 * [awaitingCaller] covers the caller-owned browser/paste step;
 * [errorMessage] is display-only and must not embed credentials.
 */
data class TrackerConnectDialogState(
    val tracker: AuthTracker,
    val connected: Boolean = false,
    val validating: Boolean = false,
    val awaitingCaller: Boolean = false,
    val errorMessage: String? = null,
) {
    val phase: AuthConnectPhase
        get() = when {
            connected -> AuthConnectPhase.CONNECTED
            validating -> AuthConnectPhase.VALIDATING
            !errorMessage.isNullOrBlank() -> AuthConnectPhase.FAILED
            awaitingCaller -> AuthConnectPhase.AWAITING_CALLER
            else -> AuthConnectPhase.IDLE
        }

    /** PR77 blocked dismiss while validating; presence closes the flow. */
    val canDismiss: Boolean get() = !validating

    val canRequestConnect: Boolean get() = !connected && !validating

    val primaryLabel: String
        get() = when (phase) {
            AuthConnectPhase.CONNECTED -> "Done"
            AuthConnectPhase.VALIDATING -> "Verifying\u2026"
            AuthConnectPhase.FAILED -> "Try again"
            AuthConnectPhase.AWAITING_CALLER,
            AuthConnectPhase.IDLE -> "Continue in browser"
        }

    val statusCopy: String
        get() = when (phase) {
            AuthConnectPhase.CONNECTED -> "Account linked"
            AuthConnectPhase.VALIDATING -> "Verifying with ${tracker.label}\u2026"
            AuthConnectPhase.FAILED -> errorMessage.orEmpty()
            AuthConnectPhase.AWAITING_CALLER ->
                "Finish signing in with ${tracker.label}, then return to TAVRO."
            AuthConnectPhase.IDLE -> tracker.browserHelperCopy
        }
}

/**
 * PR77 OAuthCallbackBus handling as a pure transition (primitive params
 * keep models free of the components bus type): success links and
 * clears, failure surfaces the credential-free message, an event for
 * the other tracker leaves this state untouched.
 */
fun TrackerConnectDialogState.applyOAuthCallback(
    callbackTrackerId: String?,
    success: Boolean,
    failureMessage: String? = null,
): TrackerConnectDialogState {
    if (AuthTracker.fromCallbackId(callbackTrackerId) != tracker) return this
    return if (success) {
        copy(connected = true, validating = false, awaitingCaller = false, errorMessage = null)
    } else {
        copy(
            validating = false,
            awaitingCaller = false,
            errorMessage = failureMessage?.ifBlank { null }
                ?: "${tracker.label} authorization failed \u2014 tap Connect to retry.",
        )
    }
}

/** Tracker dialog actions; requestConnect opens caller-owned OAuth UI. */
data class TrackerConnectActions(
    val requestConnect: (AuthTracker) -> Unit = {},
    val dismiss: () -> Unit = {},
    val clearError: () -> Unit = {},
)

/**
 * Presence-only key dialog state (debrid providers + Gemini). The key
 * itself -- and any masked form of it -- never crosses; [modelLabel]
 * is the display-only Gemini model label from the DF seam.
 */
data class KeyPresenceDialogState(
    val title: String,
    val hasKey: Boolean = false,
    val busy: Boolean = false,
    val errorMessage: String? = null,
    val modelLabel: String? = null,
) {
    val canRequestEdit: Boolean get() = !busy
    val canRequestRemove: Boolean get() = hasKey && !busy
    val canDismiss: Boolean get() = !busy

    val primaryLabel: String
        get() = when {
            busy -> "Working\u2026"
            hasKey -> "Replace key"
            else -> "Set key"
        }

    val statusCopy: String
        get() = when {
            !errorMessage.isNullOrBlank() -> errorMessage
            hasKey -> listOfNotNull("Configured", modelLabel?.ifBlank { null })
                .joinToString(" \u00b7 ")
            else -> "Not configured"
        }
}

fun debridKeyDialogState(
    provider: DebridProvider,
    pageState: IntegrationsPageState,
    busy: Boolean = false,
    errorMessage: String? = null,
): KeyPresenceDialogState = KeyPresenceDialogState(
    title = "${provider.label} API key",
    hasKey = pageState.hasKeyFor(provider),
    busy = busy,
    errorMessage = errorMessage,
)

fun geminiKeyDialogState(
    pageState: IntegrationsPageState,
    busy: Boolean = false,
    errorMessage: String? = null,
): KeyPresenceDialogState = KeyPresenceDialogState(
    title = "Google AI Studio Key",
    hasKey = pageState.hasGeminiKey,
    busy = busy,
    errorMessage = errorMessage,
    modelLabel = pageState.geminiModelLabel,
)

/** Key dialog actions; the editor/vault/remove flow is caller-owned. */
data class KeyPresenceActions(
    val requestEditKey: () -> Unit = {},
    val requestRemoveKey: () -> Unit = {},
    val dismiss: () -> Unit = {},
)

/**
 * Cloud email modes (PR77 CloudEmailAuthDialog EmailMode + landed
 * strings.xml copy). Field rules mirror PR77, but the fields
 * themselves -- email, password, one-time code -- are caller-side;
 * only the selected mode crosses in the request callback.
 */
enum class CloudEmailMode(val title: String, val actionLabel: String) {
    LOGIN("Sign in with email", "Sign in with email"),
    SIGNUP("Create account", "Create account"),
    CONFIRM("Verify email", "Verify email"),
    RECOVER("Forgot password?", "Send reset code"),
    RESET("Choose a new password", "Update password");

    val needsPassword: Boolean get() = this == LOGIN || this == SIGNUP || this == RESET
    val needsCode: Boolean get() = this == CONFIRM || this == RESET
    val isNewPassword: Boolean get() = this == SIGNUP || this == RESET

    /** PR77 back rule: login closes, every other mode returns to login. */
    val backTarget: CloudEmailMode? get() = if (this == LOGIN) null else LOGIN
}

/** Caller-resolved cloud auth state: presence + mode + display copy. */
data class CloudEmailDialogState(
    val mode: CloudEmailMode = CloudEmailMode.LOGIN,
    val signedIn: Boolean = false,
    val busy: Boolean = false,
    val errorMessage: String? = null,
    val noticeMessage: String? = null,
    val googleAvailable: Boolean = false,
    val guestAvailable: Boolean = false,
) {
    val canRequestAuth: Boolean get() = !signedIn && !busy
    val canDismiss: Boolean get() = !busy
    val primaryLabel: String get() = if (busy) "Please wait\u2026" else mode.actionLabel
}

/** Cloud auth actions; only the mode crosses, never a credential. */
data class CloudEmailActions(
    val requestEmailAuth: (CloudEmailMode) -> Unit = {},
    val requestGoogleSignIn: () -> Unit = {},
    val requestGuest: () -> Unit = {},
    val selectMode: (CloudEmailMode) -> Unit = {},
    val dismiss: () -> Unit = {},
)
