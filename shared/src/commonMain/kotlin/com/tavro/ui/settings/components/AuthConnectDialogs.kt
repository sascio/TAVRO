// Expert DJ round28 auth lane (sascio): head d390a7a, PR77 68c7dd0.
// Auth/connect dialog shells on the landed TavroGlassDialog primitive.
// PR77 IntegrationConnectDialogs / CloudEmailAuthDialog /
// GeminiKeySetupSheet kept their copy, brand marks and phase rules,
// but every secret surface moved caller-side: no OAuth code/token
// paste field, no clipboard, no browser launch, no key editor or
// masked key, no email/password/code fields, no session/username.
// These shells render presence/state and fire request* callbacks; the
// caller presents its own secret-entry/OAuth UI behind them and feeds
// back presence + display-only status/error.
// Held GiftModels/StreamModels/entry/DI S6a/secret migration/draft_*
// untouched. Compile UNVERIFIED.
package com.tavro.ui.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.settings.models.AuthConnectPhase
import com.tavro.ui.settings.models.AuthTracker
import com.tavro.ui.settings.models.CloudEmailActions
import com.tavro.ui.settings.models.CloudEmailDialogState
import com.tavro.ui.settings.models.CloudEmailMode
import com.tavro.ui.settings.models.DebridProvider
import com.tavro.ui.settings.models.KeyPresenceActions
import com.tavro.ui.settings.models.KeyPresenceDialogState
import com.tavro.ui.settings.models.TrackerConnectActions
import com.tavro.ui.settings.models.TrackerConnectDialogState
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import dev.chrisbanes.haze.HazeState

/** PR77 tracker accent colours, verbatim. */
private fun AuthTracker.accentColor(): Color = when (this) {
    AuthTracker.TRAKT -> Color(0xFFED1C24)
    AuthTracker.SIMKL -> Color(0xFF38BDF8)
}

@Composable
fun TraktConnectDialog(
    state: TrackerConnectDialogState,
    actions: TrackerConnectActions,
    hazeState: HazeState? = null,
) = TrackerConnectDialog(state, actions, hazeState)

@Composable
fun SimklConnectDialog(
    state: TrackerConnectDialogState,
    actions: TrackerConnectActions,
    hazeState: HazeState? = null,
) = TrackerConnectDialog(state, actions, hazeState)

/**
 * Tracker connect shell. Confirm fires requestConnect (caller launches
 * the browser / paste form and owns code exchange); while validating,
 * confirm and dismiss are inert, mirroring PR77.
 */
@Composable
fun TrackerConnectDialog(
    state: TrackerConnectDialogState,
    actions: TrackerConnectActions,
    hazeState: HazeState? = null,
) {
    TavroGlassDialog(
        title = "Connect ${state.tracker.label}",
        message = state.statusCopy,
        confirmText = state.primaryLabel,
        dismissText = "Cancel",
        hazeState = hazeState,
        itemPreview = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                when (state.tracker) {
                    AuthTracker.TRAKT ->
                        TraktBrandWordmark(emblemSize = Dimens.iconM)
                    AuthTracker.SIMKL -> SimklGradientWordmark(height = 17.dp)
                }
                Text(
                    text = "OAuth 2.0 PKCE",
                    style = AppGlassTypography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.phase == AuthConnectPhase.FAILED) {
                    SettingsPillButton(
                        text = "Dismiss error",
                        onClick = actions.clearError,
                        hazeState = hazeState,
                    )
                }
                Text(
                    text = "Sign-in opens outside this dialog; " +
                        "no code or token is entered here.",
                    style = AppTypography.labelMedium.copy(
                        color = state.tracker.accentColor(),
                    ),
                )
            }
        },
        onConfirm = {
            when {
                state.connected -> actions.dismiss()
                state.canRequestConnect -> actions.requestConnect(state.tracker)
            }
        },
        onDismiss = { if (state.canDismiss) actions.dismiss() },
        onDismissRequest = { if (state.canDismiss) actions.dismiss() },
    )
}

/** Debrid key shell: presence only, editor/remove caller-owned. */
@Composable
fun DebridKeyDialog(
    provider: DebridProvider,
    state: KeyPresenceDialogState,
    actions: KeyPresenceActions,
    hazeState: HazeState? = null,
) {
    KeyPresenceDialog(
        state = state,
        actions = actions,
        hazeState = hazeState,
        helperCopy = provider.description,
    )
}

/**
 * Gemini key shell: PR77 setup steps kept, but the paste/verify form
 * and vault stay caller-side behind requestEditKey.
 */
@Composable
fun GeminiKeyDialog(
    state: KeyPresenceDialogState,
    actions: KeyPresenceActions,
    hazeState: HazeState? = null,
) {
    KeyPresenceDialog(
        state = state,
        actions = actions,
        hazeState = hazeState,
        helperCopy = "Encrypted on this phone only. Never synced or sent to Tavro.",
        steps = listOf(
            "Open Google AI Studio" to "Sign in with Google to get a free key.",
            "Tap \"Create API key\" and copy it" to "Starts with AIza\u2026",
            "Enter your key" to
                "Automatically tests every live Gemini model available on your key.",
        ),
    )
}

@Composable
private fun KeyPresenceDialog(
    state: KeyPresenceDialogState,
    actions: KeyPresenceActions,
    hazeState: HazeState?,
    helperCopy: String,
    steps: List<Pair<String, String>> = emptyList(),
) {
    TavroGlassDialog(
        title = state.title,
        message = state.statusCopy,
        confirmText = state.primaryLabel,
        dismissText = "Cancel",
        hazeState = hazeState,
        itemPreview = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                steps.forEachIndexed { index, (stepTitle, stepSubtitle) ->
                    Text(
                        text = "${index + 1}. $stepTitle",
                        style = AppTypography.labelMedium.copy(
                            color = TavroColors.TextWhite96,
                        ),
                    )
                    Text(
                        text = stepSubtitle,
                        style = AppGlassTypography.caption,
                    )
                }
                Text(
                    text = helperCopy,
                    style = AppTypography.labelMedium.copy(
                        color = TavroColors.TextWhite72,
                    ),
                )
                if (state.canRequestRemove) {
                    SettingsPillButton(
                        text = "Remove key",
                        onClick = actions.requestRemoveKey,
                        hazeState = hazeState,
                    )
                }
            }
        },
        onConfirm = { if (state.canRequestEdit) actions.requestEditKey() },
        onDismiss = { if (state.canDismiss) actions.dismiss() },
        onDismissRequest = { if (state.canDismiss) actions.dismiss() },
    )
}

/**
 * Cloud email shell: mode selection + request only. The caller owns
 * the email/password/code form and the session; Google/guest are
 * request callbacks shown only when the caller offers them.
 */
@Composable
fun CloudEmailAuthDialog(
    state: CloudEmailDialogState,
    actions: CloudEmailActions,
    hazeState: HazeState? = null,
) {
    TavroGlassDialog(
        title = state.mode.title,
        message = state.errorMessage ?: state.noticeMessage ?: "",
        confirmText = state.primaryLabel,
        dismissText = "Cancel",
        hazeState = hazeState,
        itemPreview = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsPillButton(
                        text = "Create account",
                        onClick = { actions.selectMode(CloudEmailMode.SIGNUP) },
                        enabled = state.canRequestAuth,
                        hazeState = hazeState,
                    )
                    SettingsPillButton(
                        text = "Forgot password?",
                        onClick = { actions.selectMode(CloudEmailMode.RECOVER) },
                        enabled = state.canRequestAuth,
                        hazeState = hazeState,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsPillButton(
                        text = "I have a code",
                        onClick = { actions.selectMode(CloudEmailMode.CONFIRM) },
                        enabled = state.canRequestAuth,
                        hazeState = hazeState,
                    )
                    if (state.mode != CloudEmailMode.LOGIN) {
                        SettingsPillButton(
                            text = "Back to sign in",
                            onClick = {
                                state.mode.backTarget?.let(actions.selectMode)
                            },
                            enabled = state.canRequestAuth,
                            hazeState = hazeState,
                        )
                    }
                }
                if (state.googleAvailable || state.guestAvailable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.googleAvailable) {
                            SettingsPillButton(
                                text = "Continue with Google",
                                onClick = actions.requestGoogleSignIn,
                                enabled = state.canRequestAuth,
                                hazeState = hazeState,
                            )
                        }
                        if (state.guestAvailable) {
                            SettingsPillButton(
                                text = "Continue Without Account",
                                onClick = actions.requestGuest,
                                enabled = state.canRequestAuth,
                                hazeState = hazeState,
                            )
                        }
                    }
                }
                Text(
                    text = "Your email and password are entered in the " +
                        "secure sign-in form, not in this dialog.",
                    style = AppTypography.labelMedium.copy(
                        color = TavroColors.TextWhite72,
                    ),
                )
            }
        },
        onConfirm = {
            if (state.canRequestAuth) actions.requestEmailAuth(state.mode)
        },
        onDismiss = { if (state.canDismiss) actions.dismiss() },
        onDismissRequest = { if (state.canDismiss) actions.dismiss() },
    )
}
