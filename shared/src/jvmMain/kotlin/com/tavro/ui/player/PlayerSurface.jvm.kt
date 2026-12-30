package com.tavro.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.tavro.player.TavroPlayer

// Playback next batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
// JVM is a compile/test target only (no playback engine, no factory);
// black placeholder actual so the common expect links, same shape as
// the landed SharePlatform.jvm no-op precedent.

@Composable
actual fun PlayerSurface(player: TavroPlayer, modifier: Modifier) {
    remember(player) {
        println("TAVRO PlayerSurface.jvm: no JVM player; black placeholder surface")
    }
    Box(modifier = modifier.background(Color.Black))
}
