package com.tavro.ui.settings.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.R
import com.tavro.data.sync.supabase.SupabaseSyncManager
import com.tavro.ui.components.LocalSnackbarController
import com.tavro.ui.profile.SettingsHairlineRow
import com.tavro.core.sync.supabase.SupabaseSession
import com.tavro.ui.onboarding.PostAuthDestination
import com.tavro.ui.onboarding.PostAuthProfileSelector
import com.tavro.ui.onboarding.PostAuthProfileSetup
import com.tavro.ui.onboarding.postAuthDestination
import com.tavro.ui.settings.components.CloudAccountSyncCard
import com.tavro.ui.settings.components.CloudEmailAuthDialog
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.theme.*
import com.tavro.ui.util.findActivity
import kotlinx.coroutines.launch

@Composable
internal fun AccountSettingsEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Account is a root navigation destination, not a single-line value
    // setting. Reuse the theme-aware root row and its two-line subtitle layout.
    SettingsHairlineRow(
        title = stringResource(SettingsPage.Account.titleRes),
        subtitle = stringResource(SettingsPage.Account.subtitleRes),
        icon = SettingsPage.Account.icon,
        modifier = modifier.testTag("account_settings_entry"),
        // Account navigation remains readable at narrow widths and larger text sizes.
        titleMaxLines = 2,
        subtitleMaxLines = Int.MAX_VALUE,
        onClick = onClick,
    )
}

@Composable
fun AccountSettingsPage(onBack: () -> Unit, onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val session by syncManager.sessionFlow.collectAsState()
    // The page's scope survives the signed-in card being removed after the session clears.
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbarController.current
    val signedOut = stringResource(R.string.settings_account_signed_out_message)
    val failure = stringResource(R.string.settings_account_sign_out_failed)
    var signingOut by remember { mutableStateOf(false) }
    AccountSettingsContent(signedIn = session != null, onBack = onBack, onSignIn = onSignIn, modifier = modifier, signInEnabled = !signingOut) {
        CloudAccountSyncCard(onSignOut = {
            if (!signingOut) {
                signingOut = true
                scope.launch {
                    try {
                        val result = syncManager.signOut()
                        snackbar.show(if (result.isSuccess) signedOut else failure)
                    } finally {
                        signingOut = false
                    }
                }
            }
        })
    }
}

/** Navigation alone never clears profiles, local records or the stored auth session. */
@Composable
internal fun AccountSettingsContent(
    signedIn: Boolean,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    signInEnabled: Boolean = true,
    signedInContent: @Composable () -> Unit = {},
) {
    var showConfirmation by remember { mutableStateOf(false) }
    val navLayout = LocalNavigationLayout.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = if (navLayout.hasBottomNav) navLayout.bottomNavClearance + 24.dp else bottomInset + 24.dp
    val padding = rememberCenteredContentPadding(maxContentWidth = Dimens.maxContentWidth, bottom = bottom)
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = modifier.fillMaxSize().background(colors.background),
        contentPadding = padding,
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.settings_account_back), tint = colors.onBackground)
                }
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.settings_page_account_title), style = AppTypography.titleLarge.copy(fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, color = colors.onBackground), modifier = Modifier.semantics { heading() })
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(
                    Modifier.fillMaxWidth().clip(ShapeCard).background(colors.surface)
                        .border(1.dp, colors.onSurface.copy(alpha = 0.10f), ShapeCard).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(stringResource(R.string.settings_page_account_title), style = AppTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold, color = colors.onSurface))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.settings_account_status), color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(stringResource(if (signedIn) R.string.settings_account_signed_in else R.string.settings_account_anonymous), color = colors.onSurface, textAlign = TextAlign.End)
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (!signedIn) {
                    AccountAction(stringResource(R.string.settings_account_sign_in), onClick = { showConfirmation = true }, modifier = Modifier.testTag("account_start_sign_in"), enabled = signInEnabled)
                } else {
                    signedInContent()
                }
            }
        }
    }
    if (showConfirmation && !signedIn) {
        AccountSignInConfirmation(
            onDismiss = { showConfirmation = false },
            onConfirm = { showConfirmation = false; onSignIn() },
        )
    }
}

@Composable
private fun AccountSignInConfirmation(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 12.dp),
            shape = RoundedCornerShape(28.dp),
            color = colors.surface,
            contentColor = colors.onSurface,
            border = BorderStroke(1.dp, colors.onSurface.copy(alpha = 0.14f)),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.settings_account_sign_in_confirm_title), fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.settings_account_sign_in_confirm_message), color = colors.onSurfaceVariant, fontSize = 16.sp, lineHeight = 24.sp)
                AccountAction(stringResource(R.string.settings_account_sign_in), onClick = onConfirm, modifier = Modifier.testTag("account_confirm_sign_in"))
                AccountAction(stringResource(android.R.string.cancel), onClick = onDismiss, primary = false)
            }
        }
    }
}

@Composable
private fun AccountAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val labelColor = if (!enabled) colors.onSurface.copy(alpha = 0.38f) else if (primary) colors.onPrimary else colors.onSurface
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) colors.primary else colors.surfaceVariant,
            contentColor = if (primary) colors.onPrimary else colors.onSurface,
            disabledContainerColor = colors.onSurface.copy(alpha = 0.12f),
            disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        Text(text, color = labelColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** The same full-screen email flow used in onboarding, without restarting onboarding. */
@Composable
fun AccountSignInPage(onBack: () -> Unit, onProfileComplete: () -> Unit = onBack) {
    val context = LocalContext.current
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val scope = rememberCoroutineScope()
    var connecting by remember { mutableStateOf(false) }
    var googleError by remember { mutableStateOf<String?>(null) }
    val unavailable = stringResource(R.string.settings_account_google_unavailable)
    val failed = stringResource(R.string.cloud_email_failed)
    var authenticatedSession by remember { mutableStateOf<SupabaseSession?>(null) }
    var destination by remember { mutableStateOf<PostAuthDestination?>(null) }
    var authRestoredIds by remember { mutableStateOf<Set<String>?>(null) }
    fun afterAuth(session: SupabaseSession, confirmedSignup: Boolean) {
        val ids = syncManager.restoredProfileIdsForAuth(session.userId)
        authenticatedSession = session
        authRestoredIds = ids
        destination = postAuthDestination(confirmedSignup, ids)
    }
    val session = authenticatedSession
    when (destination) {
        PostAuthDestination.SELECT_PROFILE -> {
            PostAuthProfileSelector(restoredIds = authRestoredIds, onSelected = onProfileComplete)
            return
        }
        PostAuthDestination.SET_UP_PROFILE -> {
            PostAuthProfileSetup(email = session?.email, suggestedName = session?.displayName, onComplete = onProfileComplete)
            return
        }
        null -> Unit
    }
    CloudEmailAuthDialog(
        syncManager = syncManager,
        asScreen = true,
        closeOnLoginBack = true,
        onClose = onBack,
        onGuest = onBack,
        onAuthenticated = ::afterAuth,
        externalBusy = connecting,
        externalError = googleError,
        onGoogleSignIn = {
            if (!connecting) {
                val activity = context.findActivity()
                if (activity == null) {
                    googleError = unavailable
                } else {
                    connecting = true
                    googleError = null
                    scope.launch {
                        try {
                            val result = syncManager.signInWithGoogle(activity)
                            if (result.isSuccess) afterAuth(result.getOrThrow(), false) else googleError = result.exceptionOrNull()?.message ?: failed
                        } finally {
                            connecting = false
                        }
                    }
                }
            }
        },
    )
}
