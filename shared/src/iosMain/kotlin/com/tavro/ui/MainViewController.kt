// TAVRO iOS CMP host (sascio) — compile/device UNVERIFIED until the
// exact-head iOS CI + device proof pass.
// Swift side stays a thin host: ContentView wraps TavroIosEntry in a
// UIViewControllerRepresentable and keeps the hero-trailer proof view
// reachable behind a toggle until sascio confirms/retires that proof.
// Object facade (TavroIosEntry.shared, same export shape as the already
// Swift-used TavroShell.shared) instead of relying on the top-level
// MainViewControllerKt name in Swift. No DI install here: entry install
// is HELD (duplicate tavro_settings delegate; Keychain device check),
// so TavroApp must stay DI-free until those gates pass.
package com.tavro.ui

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController { TavroApp() }

/** Swift-facing entry facade; the only entry symbol Swift should call. */
object TavroIosEntry {
    fun mainViewController(): UIViewController = MainViewController()
}
