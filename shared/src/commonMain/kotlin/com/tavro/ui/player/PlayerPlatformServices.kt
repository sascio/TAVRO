// Expert DI round28 (sascio): player platform seams expect surface —
// brightness/volume/PiP/immersive/clock, jo ab tak har caller ko
// haath se bandhna padta tha (CW gesture seams, DA host params).
// Base head d390a7a (PR #40 kmp/shared-integration draft).
// Compile/device UNVERIFIED; CI gate lead ke paas. Push nahi.
//
// App mirror (plain reading @d390a7a):
//  - Brightness: PlayerBrightnessHelper (TTL 2h sliding, clamp
//    0.01..1.0, system float reading warna OEM int scale normalize)
//    + PlayerGestures window-override-ya-system read / window write
//    + PlayerScreen restore-on-enter / persist-on-exit. Pure policy
//    yahan common hai (PlayerBrightnessPolicy); window/system reads
//    actuals me hain. Constants dobara nahi: landed
//    PlayerGestureBrightness hi range ka owner hai.
//  - Volume: STREAM_MUSIC max/read/apply, flags 0, try/catch fail
//    soft (PlayerGestures). iOS par system volume read-only hai
//    (outputVolume); apply false deta hai, capabilities me
//    volumeWritable=false — caller gesture HUD ko wahan band ya
//    read-only dikhaye, chup-chaap dead drag na rakhe.
//  - PiP: MainActivity enter/update/disable-auto + RemoteActions
//    (rewind/play-pause/forward, 16:9, auto-enter API31+) actual me
//    hai; receiver registration + mode-changed callback abhi bhi
//    host Activity ka kaam hai (PipController wahi feed karta hai).
//    iOS: render surface AVPlayerLayer nahi hai, isliye PiP
//    unsupported (false) — affordance hide karo, dead button nahi.
//  - Immersive: PlayerScreen DisposableEffect verbatim — landscape
//    lock, keep-screen-on, black window bg, cutout short-edges,
//    decor-fits off, system bars hide transient-by-swipe; exit par
//    original orientation/bg/cutout/brightness restore. Capture
//    actual ke andar hai (enter idempotent, pehla capture hi
//    restore hota hai). iOS par bars host view-controller ke
//    overrides se bante hain, yahan sirf idle-timer + orientation
//    hai; capabilities.immersiveHidesSystemBars wahi batata hai.
//  - Clock: gesture matrix ka nowMs seam (wall clock).
//
// Sab calls fail soft (false / default) jab platform side ready
// nahi hai; koi crash nahi. UI-touching calls main thread se karo,
// actuals thread hop nahi karte (PlatformServices precedent).
//
// Held: GiftModels/StreamModels/entry install/DI S6a/secret
// migration/draft_* untouched. Media3 sirf apne source set me.
package com.tavro.ui.player

import kotlin.math.roundToInt

/** Platform farq jo caller ko dikhna chahiye, chhupa nahi. */
data class PlayerPlatformCapabilities(
    /** False = volume sirf padh sakte ho, gesture apply nahi hoga. */
    val volumeWritable: Boolean,
    val pipSupported: Boolean,
    /** False = immersive sirf orientation/idle-timer hai, bars host ke. */
    val immersiveHidesSystemBars: Boolean,
    /** True = brightness window override hai; false = system-wide. */
    val brightnessIsWindowOverride: Boolean,
)

/**
 * Pure brightness policy, app PlayerBrightnessHelper verbatim
 * (platform reads actuals me). Range landed
 * [PlayerGestureBrightness] se, dobara declare nahi.
 */
object PlayerBrightnessPolicy {
    const val BRIGHTNESS_MEMORY_TTL_MS: Long = 2L * 60L * 60L * 1000L

    /**
     * Saved override agar sliding TTL ke andar hai, warna null
     * (= system brightness). Clock rollback par bhi null.
     */
    fun resolveInitialPlayerBrightness(
        savedBrightness: Float,
        savedUpdatedAtMs: Long,
        nowMs: Long,
    ): Float? {
        if (!savedBrightness.isFinite() || savedBrightness < 0f) return null
        if (savedUpdatedAtMs <= 0L) return null
        val ageMs = nowMs - savedUpdatedAtMs
        if (ageMs < 0L || ageMs > BRIGHTNESS_MEMORY_TTL_MS) return null
        return PlayerGestureBrightness.clamp(savedBrightness)
    }

    /**
     * Integer system-brightness reading ko OEM max (255/1023/2047/
     * 4095...) se normalize; max galat mile to raw se scale infer.
     */
    fun normalizeSystemBrightnessInt(rawValue: Int, oemMax: Int): Float {
        if (rawValue < 0) return 0.5f
        val effectiveMax = when {
            oemMax in 100..65_535 && rawValue <= oemMax -> oemMax
            rawValue > 2047 -> 4095
            rawValue > 1023 -> 2047
            rawValue > 255 -> 1023
            else -> 255
        }
        return (rawValue.toFloat() / effectiveMax.toFloat()).coerceIn(0.05f, 1.0f)
    }

    /** Read-only volume fraction (0..1) ko gesture steps me badlo. */
    fun volumeStepsFromFraction(fraction: Float, maxSteps: Int): Int {
        val max = maxSteps.coerceAtLeast(1)
        if (!fraction.isFinite()) return 0
        return (fraction.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
    }
}

expect object PlayerPlatformServices {

    fun capabilities(): PlayerPlatformCapabilities

    /** Wall clock ms (gesture matrix nowMs seam). */
    fun nowMs(): Long

    /**
     * Current effective brightness fraction: window override agar
     * laga hai, warna system fraction. Pehla swipe kabhi achanak
     * dim na kare isliye system reading asal device scale se aati hai.
     */
    fun readBrightnessFraction(): Float

    /** Brightness override lagao (clamp policy range me). */
    fun applyBrightness(fraction: Float): Boolean

    /** Override hatao: system brightness par wapas. */
    fun clearBrightnessOverride(): Boolean

    fun maxVolume(): Int

    fun readVolume(): Int

    /** Volume lagao (0..max clamp); read-only platform par false. */
    fun applyVolume(volume: Int): Boolean

    fun isPipSupported(): Boolean

    fun isInPip(): Boolean

    /** PiP me jao (actions + auto-enter params ke saath). */
    fun enterPip(): Boolean

    /** PiP actions ka play/pause icon refresh karo. */
    fun updatePipActions(isPlaying: Boolean): Boolean

    /** Auto-enter PiP band karo (player exit par). */
    fun disableAutoPip(): Boolean

    /**
     * Immersive landscape session shuru; originals pehli baar
     * capture hote hain, dobara enter capture nahi badalta.
     */
    fun enterImmersive(): Boolean

    /** Immersive session khatm; capture kiye originals restore. */
    fun exitImmersive(): Boolean

    fun isImmersiveActive(): Boolean
}
