package com.tavro.ui.player

import androidx.compose.runtime.Composable

/**
 * Chunk 7 expect surface — player platform hooks (declared, not yet wired).
 * Android actuals keep current behaviour; iOS actuals noted per hook.
 * Engine commands themselves go through TavroPlayer (com.tavro.player),
 * never through these hooks.
 */

/** System brightness fraction 0f..1f (PlayerBrightnessHelper read path). iOS: UIScreen.main.brightness. */
expect fun platformSystemBrightnessFraction(): Float

/** Apply player brightness override; null restores system. iOS: UIScreen.main.brightness (restore on exit). */
expect fun platformSetBrightnessOverride(fraction: Float?)

/** Keep screen awake while playing. iOS: UIApplication.isIdleTimerDisabled. */
expect fun platformSetKeepScreenOn(enabled: Boolean)

/** Force landscape/portrait for player entry/exit. iOS: scene geometry update / orientation mask. */
expect fun platformSetPlayerOrientation(landscape: Boolean)

/** Hide/show system bars for immersive playback. iOS: status-bar/home-indicator visibility state. */
@Composable
expect fun PlatformImmersiveMode(enabled: Boolean)

/** Open source in an external player app (ExternalPlaybackHelper). iOS: URL scheme / share sheet; may be unsupported. */
expect fun platformOpenExternalPlayer(url: String, mimeType: String?): Boolean

/** Cast device discovery/session (CastController). iOS: Google Cast SDK or AirPlay route picker — decision pending. */
expect fun platformCastAvailable(): Boolean
