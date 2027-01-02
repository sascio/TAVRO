// TAVRO (sascio): share-sheet expect extracted from ComponentsPlatform surface.
package com.tavro.ui.components

import androidx.compose.runtime.Composable

/** Share sheet (Android: ACTION_SEND chooser, iOS: UIActivityViewController, JVM: no-op). */
@Composable
expect fun rememberPlatformShareText(): (subject: String, text: String) -> Unit
