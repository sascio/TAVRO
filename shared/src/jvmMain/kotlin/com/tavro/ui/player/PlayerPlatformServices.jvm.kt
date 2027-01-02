// Expert DI round28 (sascio): player platform seams, JVM actual.
// Base head d390a7a. Compile UNVERIFIED; CI gate lead ke paas.
// Shared module ka jvm() target hai, isliye har expect ka JVM actual
// chahiye warna compileKotlinJvm fail hoga (PlatformServices.jvm
// precedent). Desktop par brightness/volume/PiP/immersive nahi
// hai: fail soft, capabilities sab false. Brightness/volume
// in-memory registers hain taaki gesture matrix JVM tests me
// bina crash chale; kuch persist nahi hota.
package com.tavro.ui.player

actual object PlayerPlatformServices {

    private var brightness = 0.5f
    private var volume = 50
    private var immersiveActive = false

    actual fun capabilities(): PlayerPlatformCapabilities =
        PlayerPlatformCapabilities(
            volumeWritable = false,
            pipSupported = false,
            immersiveHidesSystemBars = false,
            brightnessIsWindowOverride = false,
        )

    actual fun nowMs(): Long = System.currentTimeMillis()

    actual fun readBrightnessFraction(): Float = brightness

    actual fun applyBrightness(fraction: Float): Boolean {
        brightness = PlayerGestureBrightness.clamp(fraction)
        return true
    }

    actual fun clearBrightnessOverride(): Boolean {
        brightness = 0.5f
        return true
    }

    actual fun maxVolume(): Int = 100

    actual fun readVolume(): Int = volume

    actual fun applyVolume(volume: Int): Boolean {
        this.volume = volume.coerceIn(0, maxVolume())
        return true
    }

    actual fun isPipSupported(): Boolean = false

    actual fun isInPip(): Boolean = false

    actual fun enterPip(): Boolean = false

    actual fun updatePipActions(isPlaying: Boolean): Boolean = false

    actual fun disableAutoPip(): Boolean = false

    actual fun enterImmersive(): Boolean {
        immersiveActive = true
        return true
    }

    actual fun exitImmersive(): Boolean {
        immersiveActive = false
        return true
    }

    actual fun isImmersiveActive(): Boolean = immersiveActive
}
