// TAVRO iOS CMP host (sascio, 2026-12-31) — LOCAL STAGE, compile UNVERIFIED.
// Swift side stays a thin host: ContentView wraps this controller in a
// UIViewControllerRepresentable (snippet in next-batch-entry/REPORT.md).
// Do NOT swap ContentView until the hero-trailer device proof (empty URL
// at fafc4c0) is done or sascio decides to retire it — swapping deletes
// the proof surface. Expected Swift name: MainViewControllerKt
// .MainViewController() (top-level fun, package com.tavro.ui) — verify
// against generated TavroShared header at first iOS compile.
package com.tavro.ui

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController { TavroApp() }
