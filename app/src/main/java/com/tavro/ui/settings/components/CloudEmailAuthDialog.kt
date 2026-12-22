package com.tavro.ui.settings.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.tavro.R
import com.tavro.core.sync.supabase.SupabaseSession
import com.tavro.data.sync.supabase.SupabaseSyncManager
import kotlinx.coroutines.launch

private enum class EmailMode(val title: Int, val action: Int) {
    LOGIN(R.string.cloud_email_login, R.string.cloud_email_login),
    SIGNUP(R.string.cloud_email_signup, R.string.cloud_email_signup),
    CONFIRM(R.string.cloud_email_verify, R.string.cloud_email_verify),
    RECOVER(R.string.cloud_email_recover, R.string.cloud_email_send_code),
    RESET(R.string.cloud_email_new_password, R.string.cloud_email_update_password)
}

@Composable
internal fun CloudEmailAuthDialog(
    syncManager: SupabaseSyncManager,
    onClose: () -> Unit,
    onAuthenticated: (SupabaseSession) -> Unit = {},
    asScreen: Boolean = false,
) {
    // Never save passwords or one-time codes across app/process recreation.
    var mode by remember { mutableStateOf(EmailMode.LOGIN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val fallback = stringResource(R.string.cloud_email_failed)
    val needsPassword = mode in setOf(EmailMode.LOGIN, EmailMode.SIGNUP, EmailMode.RESET)
    val needsCode = mode == EmailMode.CONFIRM || mode == EmailMode.RESET
    val newPassword = mode == EmailMode.SIGNUP || mode == EmailMode.RESET
    val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val canSubmit = !busy && validEmail &&
        (!needsPassword || if (newPassword) password.length >= 8 else password.isNotEmpty()) &&
        (!needsCode || code.length in 6..10)

    fun changeMode(next: EmailMode, message: Int? = null) {
        password = ""
        code = ""
        error = null
        notice = message
        mode = next
    }

    // Android back mirrors the explicit cancel/back action without dropping an in-flight request.
    BackHandler(enabled = asScreen) {
        if (!busy) {
            if (mode == EmailMode.LOGIN) onClose() else changeMode(EmailMode.LOGIN)
        }
    }

    val form: @Composable () -> Unit = {
        Column(
            if (asScreen) Modifier else Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            notice?.let { Text(stringResource(it)) }
            OutlinedTextField(
                value = email,
                onValueChange = { if (it.length <= 254) email = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && !needsCode,
                label = { Text(stringResource(R.string.cloud_email_address)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
            if (needsCode) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c in '0'..'9' }.take(10); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text(stringResource(R.string.cloud_email_code)) },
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
                    label = { Text(stringResource(R.string.cloud_email_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = if (newPassword) {
                        { Text(stringResource(R.string.cloud_email_password_hint)) }
                    } else null
                )
            }
            error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            when (mode) {
                EmailMode.LOGIN -> {
                    TextButton(onClick = { changeMode(EmailMode.SIGNUP) }, enabled = !busy) {
                        Text(stringResource(R.string.cloud_email_signup))
                    }
                    TextButton(onClick = { changeMode(EmailMode.RECOVER) }, enabled = !busy) {
                        Text(stringResource(R.string.cloud_email_recover))
                    }
                    TextButton(onClick = { changeMode(EmailMode.CONFIRM) }, enabled = !busy && validEmail) {
                        Text(stringResource(R.string.cloud_email_have_code))
                    }
                }
                EmailMode.RECOVER -> TextButton(
                    onClick = { changeMode(EmailMode.RESET) },
                    enabled = !busy && validEmail
                ) { Text(stringResource(R.string.cloud_email_have_code)) }
                else -> Unit
            }
        }
    }

    val confirmAction: @Composable () -> Unit = {
        TextButton(
            enabled = canSubmit,
            onClick = {
                if (busy) return@TextButton
                busy = true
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
                                    onClose()
                                    authenticatedSession?.let(onAuthenticated)
                                }
                                EmailMode.SIGNUP -> changeMode(EmailMode.CONFIRM, R.string.cloud_email_signup_sent)
                                EmailMode.RECOVER -> changeMode(EmailMode.RESET, R.string.cloud_email_reset_sent)
                                EmailMode.RESET -> changeMode(EmailMode.LOGIN, R.string.cloud_email_password_updated)
                            }
                        }, onFailure = { error = it.message ?: fallback })
                    } finally {
                        busy = false
                    }
                }
            }
        ) { Text(stringResource(if (busy) R.string.cloud_email_working else mode.action)) }
    }

    val dismissAction: @Composable () -> Unit = {
        TextButton(
            enabled = !busy,
            onClick = { if (mode == EmailMode.LOGIN) onClose() else changeMode(EmailMode.LOGIN) }
        ) { Text(stringResource(if (mode == EmailMode.LOGIN) android.R.string.cancel else R.string.cloud_email_back)) }
    }

    if (asScreen) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(24.dp),
                ) {
                    Text("TAVRO", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(mode.title), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(20.dp))
                    form()
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        dismissAction()
                        confirmAction()
                    }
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
