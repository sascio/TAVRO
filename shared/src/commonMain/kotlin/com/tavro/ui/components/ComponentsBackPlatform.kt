// TAVRO LiquidGlass slice C (sascio, 2026-12-31): single expect split out of
// ComponentsPlatform.kt (PR #77 copy :12-14 verbatim) so AppBottomSheet/GlassOverlayHost
// land without the share/screen/power-save expects. DUPLICATE-DECL WARNING: when
// ComponentsPlatform.kt lands, exclude its PlatformBackHandler expect (or delete this
// file + 3 actuals same push). Compile UNVERIFIED; CI at exact head is the gate.
package com.tavro.ui.components

import androidx.compose.runtime.Composable

/** System back handling (Android: BackHandler, iOS: no-op / swipe-back owned by shell). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
