// TAVRO LiquidGlass slice C (sascio, 2026-12-31): verbatim BackHandler actual
// (ComponentsPlatform design, PR #77). Needs activity-compose in shared androidMain
// (staged build.gradle.kts +1 line; catalog alias already exists).
package com.tavro.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
