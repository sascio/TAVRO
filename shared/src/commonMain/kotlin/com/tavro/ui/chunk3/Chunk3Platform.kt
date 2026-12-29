// TAVRO UI conversion chunk 3 — expect/actual surface (navigation/splash/onboarding).
// Android actuals wrap original APIs; iOS actuals noted. UI/UX unchanged.
package com.tavro.ui.chunk3

import androidx.compose.runtime.Composable

/** URL form encode/decode (Android: java.net.URLEncoder, iOS: NSString percent-encoding). */
expect fun platformUrlEncode(value: String): String
expect fun platformUrlDecode(value: String): String

/** Portal shader availability (Android: RuntimeShader API33+, iOS: Skia RuntimeEffect port or fallback). */
expect fun platformSupportsPortalShader(): Boolean

/** Image picker (Android: ActivityResultContracts, iOS: PHPickerViewController). Returns launch lambda. */
@Composable
expect fun rememberPlatformImagePicker(onPicked: (String?) -> Unit): () -> Unit

/** Google sign-in (Android: Credential Manager, iOS: GoogleSignIn/ASWebAuthenticationSession). */
@Composable
expect fun rememberPlatformGoogleSignIn(onResult: (Boolean) -> Unit): () -> Unit
