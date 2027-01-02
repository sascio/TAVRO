// TAVRO LiquidGlass slice C (sascio, 2026-12-31): iOS actual per ComponentsPlatform
// design: swipe-back is owned by the iOS shell; nothing to intercept.
package com.tavro.ui.components

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
