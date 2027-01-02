// TAVRO LiquidGlass slice C (sascio, 2026-12-31): JVM actual per ComponentsPlatform
// design: desktop/test target, shell owns window close/back; nothing to intercept.
package com.tavro.ui.components

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
