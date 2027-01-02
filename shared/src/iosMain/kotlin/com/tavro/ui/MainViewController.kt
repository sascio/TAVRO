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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.tavro.core.model.StreamSource
import com.tavro.player.IosTavroPlayerFactory
import com.tavro.ui.player.PlayerEntryHost
import com.tavro.ui.player.ServerSourceOption
import platform.UIKit.UIViewController

/**
 * Owner-supplied proof stream for the player caller slice. Empty =
 * no player overlay (mirrors HeroProofConfig discipline; no URL is
 * invented here). Set one clear stream URL for device proof, remove
 * before any release build.
 */
private object PlayerProofConfig {
    const val streamUrl: String = ""
}

fun MainViewController(): UIViewController = ComposeUIViewController {
    var showPlayer by remember { mutableStateOf(PlayerProofConfig.streamUrl.isNotEmpty()) }
    TavroApp(
        playerOverlay = if (showPlayer) {
            {
                PlayerEntryHost(
                    factory = remember { IosTavroPlayerFactory() },
                    server = ServerSourceOption(
                        id = "proof",
                        serverName = "Proof",
                        streamSource = StreamSource(url = PlayerProofConfig.streamUrl),
                    ),
                    onBack = { showPlayer = false },
                )
            }
        } else {
            null
        },
    )
}

/** Swift-facing entry facade; the only entry symbol Swift should call. */
object TavroIosEntry {
    fun mainViewController(): UIViewController = MainViewController()
}
