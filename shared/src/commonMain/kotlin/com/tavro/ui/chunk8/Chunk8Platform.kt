// TAVRO UI conversion chunk 8 — expect/actual surface for remaining groups.
// Android actuals wrap original APIs; iOS actuals use UIKit/Foundation.
// UI/UX unchanged per TAVRO rule.
package com.tavro.ui.chunk8

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.Flow

/** OAuth browser launch (Android: Custom Tabs, iOS: ASWebAuthenticationSession). */
expect fun platformLaunchOAuthBrowser(url: String): Boolean

/** Connectivity state (Android: ConnectivityManager, iOS: NWPathMonitor). */
expect fun platformConnectivityFlow(): Flow<Boolean>

/** Poster dominant/glow colors (Android: Palette, iOS: CoreImage average + sampling). */
expect suspend fun platformExtractPosterColors(imageUrl: String): Pair<Color, Color>?

/** Keep screen awake / immersive flags (Android: Window flags, iOS: idleTimerDisabled). */
@Composable
expect fun PlatformKeepScreenAwake(enabled: Boolean)

/** Open external URL (Android: VIEW intent, iOS: UIApplication.open). */
expect fun platformOpenExternalUrl(url: String): Boolean

/** Share text (Android: ACTION_SEND, iOS: UIActivityViewController). */
@Composable
expect fun rememberPlatformShareText(): (text: String) -> Unit
