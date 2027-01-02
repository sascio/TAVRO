package com.tavro.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.tavro.player.IosPlayerSurface
import com.tavro.player.IosTavroPlayer
import com.tavro.player.TavroPlayer
import platform.UIKit.UIColor
import platform.UIKit.UIView

// Playback next batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
// Binds the LANDED IosPlayerSurface API at head 07988d6
// (attach(view, generation) / detach(generation) /
// setRenderingEnabled(enabled, generation) / syncFrame(view)) — NOT the
// superseded Slice-A owned-view interface. Audit fixes kept: key(player)
// so a swapped player re-attaches, remembered surface + generation,
// rendering gate off before detach on release, black surface (never
// crash) on downcast failure.
//
// ASSUMPTIONS (first CI/device run decides):
// - UIKitView(factory, modifier, update, onRelease) CMP signature.
// - Interop factory runs during composition apply, before
//   HeroTrailerPlayer's DisposableEffect load: attach-before-load
//   (wid pre-init rule). Device must confirm non-black first frame.
// - update{} syncFrame runs on recomposition, not UIKit layout;
//   landed surface sets layer autoresizingMask, rotation still
//   device-verify.
// - Composition on main thread: generation counter needs no sync.

private var nextSurfaceGeneration = 0L

@Composable
actual fun PlayerSurface(player: TavroPlayer, modifier: Modifier) {
    val iosPlayer = player as? IosTavroPlayer
    if (iosPlayer == null) {
        remember(player) {
            println(
                "TAVRO PlayerSurface.ios: expected IosTavroPlayer, got " +
                    "${player::class.simpleName}; rendering black surface"
            )
        }
        UIKitView(
            factory = { UIView().apply { backgroundColor = UIColor.blackColor } },
            modifier = modifier,
        )
        return
    }

    val surface = remember(iosPlayer) { IosPlayerSurface(iosPlayer) }
    val generation = remember(iosPlayer) { ++nextSurfaceGeneration }

    key(iosPlayer) {
        UIKitView(
            factory = {
                UIView().also { view ->
                    surface.attach(view, generation)
                    surface.setRenderingEnabled(true, generation)
                    surface.syncFrame(view)
                }
            },
            modifier = modifier,
            update = { view -> surface.syncFrame(view) },
            onRelease = {
                surface.setRenderingEnabled(false, generation)
                surface.detach(generation)
            },
        )
    }
}
