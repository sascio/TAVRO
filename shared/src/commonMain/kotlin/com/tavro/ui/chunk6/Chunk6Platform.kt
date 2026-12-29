// TAVRO UI conversion chunk 6 — expect/actual surface for search/home/details hooks.
// Android actuals wrap the original Android APIs; iOS actuals use UIKit/Foundation.
// UI/UX unchanged per TAVRO rule.
package com.tavro.ui.chunk6

import androidx.compose.runtime.Composable

/** Transient toast (Android: Toast, iOS: in-app glass toast overlay). */
@Composable
expect fun rememberPlatformToast(): (message: String) -> Unit

/** Copy text to clipboard (Android: ClipboardManager, iOS: UIPasteboard). */
@Composable
expect fun rememberPlatformCopyText(): (text: String) -> Unit

/** Animator duration scale (Android: Settings.Global.ANIMATOR_DURATION_SCALE,
 *  iOS: UIAccessibility reduce-motion → 0f/1f). Used by DownloadTokens. */
expect fun platformAnimatorDurationScale(): Float

/** Device region country code, uppercase (Android: Locale.getDefault().country,
 *  iOS: Locale.current.region). Used by MediaDetailsViewModel. */
expect fun platformRegionCountry(): String
