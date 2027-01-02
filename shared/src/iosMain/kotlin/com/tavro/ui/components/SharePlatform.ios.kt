package com.tavro.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.setValue
import platform.UIKit.UIActivityViewController
import platform.UIKit.popoverPresentationController
import platform.UIKit.UIApplication

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberPlatformShareText(): (subject: String, text: String) -> Unit = remember {
    { subject, text ->
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (root != null) {
            val controller = UIActivityViewController(
                activityItems = listOf(text),
                applicationActivities = null,
            )
            controller.setValue(subject, forKey = "subject")
            controller.popoverPresentationController?.sourceView = root.view
            root.presentViewController(controller, animated = true, completion = null)
        }
    }
}
