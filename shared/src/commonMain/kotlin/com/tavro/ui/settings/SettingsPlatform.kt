// TAVRO UI conversion chunk 4 — expect/actual surface for settings platform hooks.
// Android actuals wrap the original Android APIs; iOS actuals use UIKit/Foundation.
// UI/UX unchanged per TAVRO rule.
package com.tavro.ui.settings

import androidx.compose.runtime.Composable

/** Open external URL (Android: ACTION_VIEW Intent, iOS: UIApplication.open / SFSafari). */
@Composable
expect fun rememberPlatformOpenUrl(): (url: String) -> Unit

/** OAuth in-app browser (Android: Custom Tabs, iOS: ASWebAuthenticationSession).
 *  Callback returns via OAuthCallbackBus on both platforms. */
@Composable
expect fun rememberPlatformOAuthBrowser(): (url: String) -> Unit

/** App version name (Android: PackageManager, iOS: CFBundleShortVersionString). */
expect fun platformAppVersionName(): String

/** Restart app after restore/import (Android: makeRestartActivityTask, iOS: state reset + root recompose). */
@Composable
expect fun rememberPlatformRestartApp(): () -> Unit

/** Pick a single file, returns platform file reference as opaque string path/URI.
 *  Android: ActivityResultContracts.GetContent/OpenDocument + persistable permission.
 *  iOS: UIDocumentPickerViewController + security-scoped bookmark. */
@Composable
expect fun rememberPlatformFilePicker(
    mimeTypes: List<String>,
    onPicked: (String?) -> Unit,
): () -> Unit

/** Pick a folder (Android: OpenDocumentTree, iOS: UIDocumentPicker folder mode). */
@Composable
expect fun rememberPlatformFolderPicker(onPicked: (String?) -> Unit): () -> Unit

/** Create/export a document with suggested name (Android: CreateDocument, iOS: document export). */
@Composable
expect fun rememberPlatformDocumentCreator(
    mimeType: String,
    onCreated: (String?) -> Unit,
): (suggestedName: String) -> Unit

/** Read text content of a picked file reference (plugin JS import, backup import, font import). */
expect suspend fun platformReadPickedFileText(reference: String): String?

/** Write text content to a created document reference (backup export). */
expect suspend fun platformWritePickedFileText(reference: String, text: String): Boolean

/** Key-value auth prefs (Android: SharedPreferences trakt/simkl_auth_prefs, iOS: NSUserDefaults/Keychain). */
expect fun platformAuthPrefsGet(store: String, key: String): String?
expect fun platformAuthPrefsClear(store: String)

/** Google sign-in for cloud account card (Android: Credential Manager/play-services,
 *  iOS: GoogleSignIn SDK / ASWebAuthenticationSession). Result via callback token. */
@Composable
expect fun rememberPlatformGoogleSignIn(onResult: (idToken: String?) -> Unit): () -> Unit
