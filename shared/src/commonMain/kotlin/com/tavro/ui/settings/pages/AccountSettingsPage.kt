// Expert CH round21 (sascio): Account settings page, head cadcc6e.
// Source: PR77 68c7dd0 AccountSettingsPage (258L). Entry (63-74) and
// Content/Confirmation/Action (104-196) verbatim below the seam, except:
// platform-qualified Res.string.cancel -> Res.string.cancel (PR77 bug;
// the generated cancel resource was already imported), and the
// signed-in/enabled/confirmation branches read AccountPresencePolicy.
// Caller-resolved presence/state only: signedIn is a Boolean presence
// flag, signInEnabled carries the caller's busy state (originally
// !signingOut), and signedInContent is a caller slot (originally the
// cloud sync card with its sign-out action). Identity, session,
// credentials, sign-in/sign-out execution and persistence stay
// caller-side; the original identity-bound page wrapper (76-102) and
// the full-screen sign-in flow (198-258) are NOT staged.
package com.tavro.ui.settings.pages

import tavro.generated.resources.Res
import tavro.generated.resources.cancel
import tavro.generated.resources.settings_account_anonymous
import tavro.generated.resources.settings_account_back
import tavro.generated.resources.settings_account_sign_in
import tavro.generated.resources.settings_account_sign_in_confirm_message
import tavro.generated.resources.settings_account_sign_in_confirm_title
import tavro.generated.resources.settings_account_signed_in
import tavro.generated.resources.settings_account_status
import tavro.generated.resources.settings_page_account_title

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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.ui.profile.SettingsHairlineRow
import com.tavro.ui.settings.models.AccountPresencePolicy
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.theme.*

@Composable
internal fun AccountSettingsEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    SettingsHairlineRow(
        title = stringResource(SettingsPage.Account.titleRes),
        subtitle = stringResource(SettingsPage.Account.subtitleRes),
        icon = SettingsPage.Account.icon,
        onClick = onClick,
        modifier = modifier.fillMaxWidth().clip(ShapeCard)
            .background(TavroColors.SurfaceLow)
            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeCard),
    )
}

/**
 * Caller-resolved account page: [signedIn] is presence only (no identity
 * or session), [signInEnabled] mirrors the caller's busy state, and
 * [signedInContent] is where the caller binds its account/sync card and
 * sign-out action. Navigation alone never clears profiles, local records
 * or any stored auth state; that stays with the caller.
 */
@Composable
fun AccountSettingsPage(
    signedIn: Boolean,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    signInEnabled: Boolean = true,
    signedInContent: @Composable () -> Unit = {},
) {
    AccountSettingsContent(
        signedIn = signedIn,
        onBack = onBack,
        onSignIn = onSignIn,
        modifier = modifier,
        signInEnabled = signInEnabled,
        signedInContent = signedInContent,
    )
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
    val pageState = AccountPresencePolicy.state(signedIn = signedIn, signInEnabled = signInEnabled)
    val navLayout = LocalNavigationLayout.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = if (navLayout.hasBottomNav) navLayout.bottomNavClearance + 24.dp else bottomInset + 24.dp
    val padding = rememberCenteredContentPadding(maxContentWidth = Dimens.maxContentWidth, bottom = bottom)
    val amoled = LocalAmoledMode.current
    LazyColumn(
        modifier = modifier.fillMaxSize().background(if (amoled) TavroColors.AmoledBackground else TavroColors.Background),
        contentPadding = padding,
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 20.dp, top = 14.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(Res.string.settings_account_back), tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Text(stringResource(Res.string.settings_page_account_title), style = AppTypography.titleLarge.copy(fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, color = Color.White), modifier = Modifier.semantics { heading() })
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(
                    Modifier.fillMaxWidth().clip(ShapeCard).background(TavroColors.SurfaceLow).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(stringResource(Res.string.settings_page_account_title), style = AppTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold, color = Color.White))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(Res.string.settings_account_status), color = TavroColors.TextWhite72, modifier = Modifier.weight(1f))
                        Text(stringResource(if (pageState.signedIn) Res.string.settings_account_signed_in else Res.string.settings_account_anonymous), color = Color.White, textAlign = TextAlign.End)
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (pageState.showSignInAction) {
                    AccountAction(stringResource(Res.string.settings_account_sign_in), onClick = { showConfirmation = true }, modifier = Modifier.testTag("account_start_sign_in"), enabled = pageState.signInEnabled)
                } else {
                    signedInContent()
                }
            }
        }
    }
    if (AccountPresencePolicy.shouldShowConfirmation(showConfirmation, pageState)) {
        AccountSignInConfirmation(
            onDismiss = { showConfirmation = false },
            onConfirm = { showConfirmation = false; onSignIn() },
        )
    }
}

@Composable
private fun AccountSignInConfirmation(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 12.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF1B1B1B),
            contentColor = Color.White,
            border = BorderStroke(1.dp, Color(0xFF373737)),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(Res.string.settings_account_sign_in_confirm_title), fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(Res.string.settings_account_sign_in_confirm_message), color = TavroColors.TextWhite72, fontSize = 16.sp, lineHeight = 24.sp)
                AccountAction(stringResource(Res.string.settings_account_sign_in), onClick = onConfirm, modifier = Modifier.testTag("account_confirm_sign_in"))
                AccountAction(stringResource(Res.string.cancel), onClick = onDismiss, primary = false)
            }
        }
    }
}

@Composable
private fun AccountAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (primary) Color.White else Color(0xFF2A2A2A), contentColor = if (primary) Color.Black else Color.White, disabledContainerColor = Color(0xFF3B383D), disabledContentColor = Color(0xFFB1AFB5)),
    ) {
        Text(text, color = if (!enabled) Color(0xFFB1AFB5) else if (primary) Color.Black else Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
