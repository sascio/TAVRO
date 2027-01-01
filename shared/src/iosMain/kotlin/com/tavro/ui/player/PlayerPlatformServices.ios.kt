// Expert DI round28 (sascio): player platform seams, iOS actual.
// Base head d390a7a. Compile/device UNVERIFIED; CI gate lead ke paas.
// Sab UIKit calls main thread maangte hain (PlatformServices precedent).
//
// Farq jo chhupaye nahi gaye (capabilities me bhi hain):
//  - Brightness UIScreen ki hai: system-wide, window override nahi.
//    Pehle apply/enter par asal value capture hoti hai, clear/exit
//    wahi restore karta hai — warna user ki system brightness
//    player ke baad bhi badli reh jati.
//  - Volume read-only hai (AVAudioSession.outputVolume); system
//    volume badalne ka public API nahi hai. maxVolume 100 steps
//    hai taaki gesture HUD asal fraction dikhaye, applyVolume
//    false deta hai. Caller volume drag band/read-only rakhe.
//  - PiP unsupported: render surface AVPlayerLayer nahi hai
//    (iosApp README), isliye sab false — affordance hide karo.
//  - Immersive partial: idle-timer band + landscape orientation
//    request (landed PlatformServices se). Status/home-indicator
//    host view-controller ke overrides se bante hain, yahan se
//    nahi; immersiveHidesSystemBars=false wahi kehta hai.
package com.tavro.ui.player

import com.tavro.ui.platform.PlatformOrientation
import com.tavro.ui.platform.PlatformServices
import platform.AVFAudio.AVAudioSession
import platform.Foundation.NSDate
import platform.Foundation.NSNumber
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.valueForKey
import platform.UIKit.UIApplication
import platform.UIKit.UIScreen

actual object PlayerPlatformServices {

    private const val VOLUME_STEPS = 100

    private var capturedBrightness: Double? = null
    private var immersiveActive = false
    private var originalIdleTimerDisabled = false

    actual fun capabilities(): PlayerPlatformCapabilities =
        PlayerPlatformCapabilities(
            volumeWritable = false,
            pipSupported = false,
            immersiveHidesSystemBars = false,
            brightnessIsWindowOverride = false,
        )

    actual fun nowMs(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

    // --- Brightness (system-wide; header note) ----------------------

    actual fun readBrightnessFraction(): Float =
        PlayerGestureBrightness.clamp(UIScreen.mainScreen.brightness.toFloat())

    actual fun applyBrightness(fraction: Float): Boolean {
        if (capturedBrightness == null) {
            capturedBrightness = UIScreen.mainScreen.brightness
        }
        UIScreen.mainScreen.brightness =
            PlayerGestureBrightness.clamp(fraction).toDouble()
        return true
    }

    actual fun clearBrightnessOverride(): Boolean {
        val captured = capturedBrightness ?: return true
        UIScreen.mainScreen.brightness = captured
        capturedBrightness = null
        return true
    }

    // --- Volume (read-only; header note) ----------------------------

    actual fun maxVolume(): Int = VOLUME_STEPS

    actual fun readVolume(): Int = PlayerBrightnessPolicy.volumeStepsFromFraction(
        // outputVolume property binding unresolved hai is toolchain me;
        // KVC se wahi value NSNumber me milti hai.
        (AVAudioSession.sharedInstance().valueForKey("outputVolume") as? NSNumber)
            ?.floatValue ?: 0f,
        VOLUME_STEPS,
    )

    actual fun applyVolume(volume: Int): Boolean = false

    // --- PiP (unsupported; header note) -----------------------------

    actual fun isPipSupported(): Boolean = false

    actual fun isInPip(): Boolean = false

    actual fun enterPip(): Boolean = false

    actual fun updatePipActions(isPlaying: Boolean): Boolean = false

    actual fun disableAutoPip(): Boolean = false

    // --- Immersive (partial; header note) ---------------------------

    actual fun enterImmersive(): Boolean {
        if (!immersiveActive) {
            originalIdleTimerDisabled =
                UIApplication.sharedApplication.idleTimerDisabled
            immersiveActive = true
        }
        UIApplication.sharedApplication.idleTimerDisabled = true
        PlatformServices.setOrientation(PlatformOrientation.Landscape)
        return true
    }

    actual fun exitImmersive(): Boolean {
        clearBrightnessOverride()
        UIApplication.sharedApplication.idleTimerDisabled =
            originalIdleTimerDisabled
        PlatformServices.setOrientation(PlatformOrientation.Unspecified)
        immersiveActive = false
        return true
    }

    actual fun isImmersiveActive(): Boolean = immersiveActive
}
