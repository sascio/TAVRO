package com.tavro.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberPlatformShareText(): (subject: String, text: String) -> Unit = remember {
    { _, _ -> }
}
