package com.tavro.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.tavro.player.TavroPlayer

// Playback next batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
//
// HONEST PLACEHOLDER, not playback: AndroidTavroPlayer does not exist
// yet and there is no Android TavroPlayerFactory, so no caller can
// obtain a player to pass here on Android. This actual exists only so
// the common expect links on the Android target while iOS hero wiring
// lands; it renders black and logs once. Replace with the Media3
// PlayerView/TextureView actual (Haze capture contract in
// player-wiring-prep slice-b) in the Android player slice — do not
// ship a caller against this.

@Composable
actual fun PlayerSurface(player: TavroPlayer, modifier: Modifier) {
    remember(player) {
        println(
            "TAVRO PlayerSurface.android: AndroidTavroPlayer not landed; " +
                "rendering black placeholder surface"
        )
    }
    Box(modifier = modifier.background(Color.Black))
}
