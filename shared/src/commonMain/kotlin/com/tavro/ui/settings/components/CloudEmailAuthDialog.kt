package com.tavro.ui.settings.components

import org.jetbrains.compose.resources.StringResource

import tavro.generated.resources.Res
import tavro.generated.resources.app_logo
import tavro.generated.resources.app_name
import tavro.generated.resources.cancel
import tavro.generated.resources.cloud_email_address
import tavro.generated.resources.cloud_email_back
import tavro.generated.resources.cloud_email_brand_caption
import tavro.generated.resources.cloud_email_code
import tavro.generated.resources.cloud_email_confirm_caption
import tavro.generated.resources.cloud_email_create_caption
import tavro.generated.resources.cloud_email_create_title
import tavro.generated.resources.cloud_email_existing_account
import tavro.generated.resources.cloud_email_failed
import tavro.generated.resources.cloud_email_guest_action
import tavro.generated.resources.cloud_email_guest_caption
import tavro.generated.resources.cloud_email_have_code
import tavro.generated.resources.cloud_email_hide_password
import tavro.generated.resources.cloud_email_login
import tavro.generated.resources.cloud_email_new_password
import tavro.generated.resources.cloud_email_no_account
import tavro.generated.resources.cloud_email_or
import tavro.generated.resources.cloud_email_password
import tavro.generated.resources.cloud_email_password_hint
import tavro.generated.resources.cloud_email_password_updated
import tavro.generated.resources.cloud_email_recover
import tavro.generated.resources.cloud_email_recover_caption
import tavro.generated.resources.cloud_email_reset_caption
import tavro.generated.resources.cloud_email_reset_sent
import tavro.generated.resources.cloud_email_send_code
import tavro.generated.resources.cloud_email_show_password
import tavro.generated.resources.cloud_email_sign_in_action
import tavro.generated.resources.cloud_email_sign_up_action
import tavro.generated.resources.cloud_email_signup
import tavro.generated.resources.cloud_email_signup_sent
import tavro.generated.resources.cloud_email_update_password
import tavro.generated.resources.cloud_email_verify
import tavro.generated.resources.cloud_email_welcome_caption
import tavro.generated.resources.cloud_email_welcome_title
import tavro.generated.resources.cloud_email_working
import tavro.generated.resources.ic_google_logo
import tavro.generated.resources.onboarding_google_sign_in
import tavro.generated.resources.settings_account_back

import com.tavro.ui.components.PlatformBackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tavro.core.sync.supabase.SupabaseSession
import com.tavro.data.sync.supabase.SupabaseSyncManager
import kotlinx.coroutines.launch

private enum class EmailMode(val title: StringResource, val action: StringResource) {
    LOGIN(Res.string.cloud_email_login, Res.string.cloud_email_login),
    SIGNUP(Res.string.cloud_email_signup, Res.string.cloud_email_signup),
    CONFIRM(Res.string.cloud_email_verify, Res.string.cloud_email_verify),
    RECOVER(Res.string.cloud_email_recover, Res.string.cloud_email_send_code),
    RESET(Res.string.cloud_email_new_password, Res.string.cloud_email_update_password)
}

@Composable
internal fun CloudEmailAuthDialog(
    syncManager: SupabaseSyncManager,
    onClose: () -> Unit,
    onAuthenticated: ((SupabaseSession, Boolean) -> Unit)? = null,
    asScreen: Boolean = false,
    closeOnLoginBack: Boolean = false,
    externalBusy: Boolean = false,
    externalError: String? = null,
    onGoogleSignIn: (() -> Unit)? = null,
    onGuest: (() -> Unit)? = null,
    languageLabel: String? = null,
    onLanguageClick: (() -> Unit)? = null,
) {
    // Never save passwords or one-time codes across app/process recreation.
    var mode by remember { mutableStateOf(EmailMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    val busy = submitting || externalBusy
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val fallback = stringResource(Res.string.cloud_email_failed)
    val needsPassword = mode in setOf(EmailMode.LOGIN, EmailMode.SIGNUP, EmailMode.RESET)
    val needsCode = mode == EmailMode.CONFIRM || mode == EmailMode.RESET
    val newPassword = mode == EmailMode.SIGNUP || mode == EmailMode.RESET
    val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val canSubmit = !busy && validEmail &&
        (!needsPassword || if (newPassword) password.length >= 8 else password.isNotEmpty()) &&
        (!needsCode || code.length in 6..10)

    fun changeMode(next: EmailMode, message: StringResource? = null) {
        password = ""
        showPassword = false
        code = ""
        error = null
        notice = message
        mode = next
    }

    // Android back mirrors the explicit cancel/back action without dropping an in-flight request.
    PlatformBackHandler(enabled = asScreen && (closeOnLoginBack || mode != EmailMode.LOGIN || busy)) {
        if (!busy) {
            if (mode == EmailMode.LOGIN) onClose() else changeMode(EmailMode.LOGIN)
        }
    }

    val fieldShape = RoundedCornerShape(16.dp)
    val fieldColors = if (asScreen) OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        disabledTextColor = Color(0xFF9CA0A7),
        focusedContainerColor = Color(0xFF19171A),
        unfocusedContainerColor = Color(0xFF151417),
        disabledContainerColor = Color(0xFF151417),
        focusedBorderColor = Color(0xFFE7E7E7),
        unfocusedBorderColor = Color(0xFF343036),
        disabledBorderColor = Color(0xFF343036),
        focusedLabelColor = Color.White,
        unfocusedLabelColor = Color(0xFFB1AFB5),
        disabledLabelColor = Color(0xFF9CA0A7),
        focusedLeadingIconColor = Color(0xFFB1AFB5),
        unfocusedLeadingIconColor = Color(0xFFB1AFB5),
        focusedTrailingIconColor = Color(0xFFB1AFB5),
        unfocusedTrailingIconColor = Color(0xFFB1AFB5),
        cursorColor = Color.White,
    ) else OutlinedTextFieldDefaults.colors()
    val form: @Composable () -> Unit = {
        Column(
            if (asScreen) Modifier else Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (asScreen) 14.dp else 8.dp)
        ) {
            notice?.let { Text(stringResource(it)) }
            OutlinedTextField(
                value = email,
                onValueChange = { if (it.length <= 254) email = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && !needsCode,
                label = { Text(stringResource(Res.string.cloud_email_address)) },
                shape = fieldShape,
                colors = fieldColors,
                leadingIcon = if (asScreen) { { Icon(Icons.Outlined.Email, contentDescription = null) } } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
            if (needsCode) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c in '0'..'9' }.take(10); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text(stringResource(Res.string.cloud_email_code)) },
                    shape = fieldShape,
                    colors = fieldColors,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
            }
            if (needsPassword) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { if (it.length <= 256) password = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text(stringResource(Res.string.cloud_email_password)) },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    leadingIcon = if (asScreen) { { Icon(Icons.Outlined.Lock, contentDescription = null) } } else null,
                    trailingIcon = {
                        IconButton(enabled = !busy, onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(if (showPassword) Res.string.cloud_email_hide_password else Res.string.cloud_email_show_password),
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = if (newPassword) {
                        { Text(stringResource(Res.string.cloud_email_password_hint)) }
                    } else null
                )
            }
            error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            if (!asScreen) when (mode) {
                EmailMode.LOGIN -> {
                    TextButton(onClick = { changeMode(EmailMode.SIGNUP) }, enabled = !busy) {
                        Text(stringResource(Res.string.cloud_email_signup))
                    }
                    TextButton(onClick = { changeMode(EmailMode.RECOVER) }, enabled = !busy) {
                        Text(stringResource(Res.string.cloud_email_recover))
                    }
                    TextButton(onClick = { changeMode(EmailMode.CONFIRM) }, enabled = !busy && validEmail) {
                        Text(stringResource(Res.string.cloud_email_have_code))
                    }
                }
                EmailMode.RECOVER -> TextButton(
                    onClick = { changeMode(EmailMode.RESET) },
                    enabled = !busy && validEmail
                ) { Text(stringResource(Res.string.cloud_email_have_code)) }
                else -> Unit
            }
        }
    }

    val submit: () -> Unit = submit@{
        if (submitting || externalBusy || !canSubmit) return@submit
        submitting = true
        error = null
        val submittedMode = mode
        val address = email.trim()
        val submittedPassword = password
        val submittedCode = code
        scope.launch {
            try {
                var authenticatedSession: SupabaseSession? = null
                val outcome = when (submittedMode) {
                    EmailMode.LOGIN -> syncManager.signInWithEmail(address, submittedPassword).map { authenticatedSession = it }
                    EmailMode.SIGNUP -> syncManager.authClient.signUpWithPassword(address, submittedPassword)
                    EmailMode.CONFIRM -> syncManager.verifyCloudSignup(address, submittedCode).map { authenticatedSession = it }
                    EmailMode.RECOVER -> syncManager.authClient.requestPasswordReset(address)
                    EmailMode.RESET -> syncManager.authClient.resetPasswordWithCode(address, submittedCode, submittedPassword)
                }
                outcome.fold(onSuccess = {
                    when (submittedMode) {
                        EmailMode.LOGIN, EmailMode.CONFIRM -> {
                            password = ""
                            code = ""
                            val session = authenticatedSession
                            if (onAuthenticated != null && session != null) {
                                onAuthenticated(session, submittedMode == EmailMode.CONFIRM)
                            } else onClose()
                        }
                        EmailMode.SIGNUP -> changeMode(EmailMode.CONFIRM, Res.string.cloud_email_signup_sent)
                        EmailMode.RECOVER -> changeMode(EmailMode.RESET, Res.string.cloud_email_reset_sent)
                        EmailMode.RESET -> changeMode(EmailMode.LOGIN, Res.string.cloud_email_password_updated)
                    }
                }, onFailure = { error = it.message ?: fallback })
            } finally {
                submitting = false
            }
        }
    }

    val confirmAction: @Composable () -> Unit = {
        TextButton(enabled = canSubmit, onClick = submit) {
            Text(stringResource(if (busy) Res.string.cloud_email_working else mode.action))
        }
    }

    val dismissAction: @Composable () -> Unit = {
        TextButton(
            enabled = !busy,
            onClick = { if (mode == EmailMode.LOGIN) onClose() else changeMode(EmailMode.LOGIN) }
        ) { Text(stringResource(if (mode == EmailMode.LOGIN) android.Res.string.cancel else Res.string.cloud_email_back)) }
    }

    if (asScreen) {
        val muted = Color(0xFFB1AFB5)
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF25151B), Color(0xFF100C10), Color.Black)))
                    .statusBarsPadding().navigationBarsPadding().imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (closeOnLoginBack) {
                        IconButton(
                            enabled = !busy,
                            modifier = Modifier.align(Alignment.Start),
                            onClick = { if (mode == EmailMode.LOGIN) onClose() else changeMode(EmailMode.LOGIN) },
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(Res.string.settings_account_back), tint = Color.White)
                        }
                    }
                    if (languageLabel != null && onLanguageClick != null) {
                        TextButton(onClick = onLanguageClick, enabled = !busy, modifier = Modifier.align(Alignment.End)) {
                            Text(languageLabel, color = muted)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(Res.drawable.app_logo), contentDescription = null, modifier = Modifier.size(52.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(Res.string.app_name), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(stringResource(Res.string.cloud_email_brand_caption), color = muted, fontSize = 14.sp)
                    Spacer(Modifier.height(36.dp))
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(when (mode) {
                                EmailMode.LOGIN -> Res.string.cloud_email_welcome_title
                                EmailMode.SIGNUP -> Res.string.cloud_email_create_title
                                else -> mode.title
                            }),
                            fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(when (mode) {
                            EmailMode.LOGIN -> Res.string.cloud_email_welcome_caption
                            EmailMode.SIGNUP -> Res.string.cloud_email_create_caption
                            EmailMode.CONFIRM -> Res.string.cloud_email_confirm_caption
                            EmailMode.RECOVER -> Res.string.cloud_email_recover_caption
                            EmailMode.RESET -> Res.string.cloud_email_reset_caption
                        }), color = muted, fontSize = 16.sp, lineHeight = 23.sp)
                    }
                    Spacer(Modifier.height(24.dp))
                    form()
                    if (mode == EmailMode.LOGIN) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(enabled = !busy, onClick = { changeMode(EmailMode.RECOVER) }) {
                                Text(stringResource(Res.string.cloud_email_recover), color = Color.White)
                            }
                            TextButton(enabled = !busy && validEmail, onClick = { changeMode(EmailMode.CONFIRM) }) {
                                Text(stringResource(Res.string.cloud_email_have_code), color = if (validEmail && !busy) Color.White else muted)
                            }
                        }
                    } else Spacer(Modifier.height(20.dp))
                    Button(
                        enabled = canSubmit,
                        onClick = submit,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
                        shape = fieldShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White, contentColor = Color.Black,
                            disabledContainerColor = Color(0xFF3B383D), disabledContentColor = Color(0xFFB1AFB5),
                        ),
                    ) {
                        Text(stringResource(if (busy) Res.string.cloud_email_working else when (mode) {
                            EmailMode.LOGIN -> Res.string.cloud_email_sign_in_action
                            EmailMode.SIGNUP -> Res.string.cloud_email_create_title
                            else -> mode.action
                        }), color = if (canSubmit) Color.Black else Color(0xFFB1AFB5), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (mode == EmailMode.LOGIN || mode == EmailMode.SIGNUP) {
                        val login = mode == EmailMode.LOGIN
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(if (login) Res.string.cloud_email_no_account else Res.string.cloud_email_existing_account), color = muted, modifier = Modifier.weight(1f, fill = false))
                            TextButton(enabled = !busy, onClick = { changeMode(if (login) EmailMode.SIGNUP else EmailMode.LOGIN) }) {
                                Text(stringResource(if (login) Res.string.cloud_email_sign_up_action else Res.string.cloud_email_sign_in_action), color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (onGoogleSignIn != null || onGuest != null) {
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                HorizontalDivider(Modifier.weight(1f), color = Color(0xFF343036))
                                Text(stringResource(Res.string.cloud_email_or), color = muted)
                                HorizontalDivider(Modifier.weight(1f), color = Color(0xFF343036))
                            }
                            Spacer(Modifier.height(18.dp))
                            if (onGoogleSignIn != null) {
                                AuthSecondaryButton(stringResource(Res.string.onboarding_google_sign_in), !busy, { if (!submitting && !externalBusy) onGoogleSignIn() }, google = true)
                                externalError?.let { Text(it, color = Color(0xFFFF9A9A), modifier = Modifier.padding(top = 8.dp)) }
                                Spacer(Modifier.height(12.dp))
                            }
                            if (onGuest != null) {
                                AuthSecondaryButton(stringResource(Res.string.cloud_email_guest_action), !busy, { if (!submitting && !externalBusy) onGuest() })
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(Res.string.cloud_email_guest_caption), color = muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                            }
                        }
                    } else {
                        if (mode == EmailMode.RECOVER) {
                            TextButton(enabled = !busy && validEmail, onClick = { changeMode(EmailMode.RESET) }) {
                                Text(stringResource(Res.string.cloud_email_have_code), color = Color.White)
                            }
                        }
                        TextButton(enabled = !busy, onClick = { changeMode(EmailMode.LOGIN) }) {
                            Text(stringResource(Res.string.cloud_email_back), color = Color.White)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = { if (!busy) onClose() },
            title = { Text(stringResource(mode.title)) },
            text = form,
            confirmButton = confirmAction,
            dismissButton = dismissAction,
        )
    }
}

@Composable
private fun AuthSecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit, google: Boolean = false) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF343036)),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF151417), contentColor = Color.White, disabledContentColor = Color(0xFF9CA0A7)),
    ) {
        if (google) {
            Image(painterResource(Res.drawable.ic_google_logo), contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text, color = if (enabled) Color.White else Color(0xFF9CA0A7), fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}
