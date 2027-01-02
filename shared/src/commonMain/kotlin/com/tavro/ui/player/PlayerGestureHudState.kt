// Expert BY round19 (sascio): gesture HUD state model — verbatim mirror
// of the HUD registers :app PlayerGestureOverlay keeps as local
// remember state (PlayerGestures.kt L145-167 at ab0f8ce), lifted so the
// common shell can compose the landed HUD leaves
// (VerticalSliderCapsule / SeekRippleOverlay, PlayerGestureHud.kt)
// without inventing state. Nothing here is new state: every field,
// default and derivation below exists in :app today.
//
// Caller-resolved: the platform gesture actual (pointerInput,
// AudioManager, window brightness, haptics, Animatable/coroutine
// sequencing — all still platform work) owns the mutable registers and
// feeds a snapshot of this model in, exactly as it drives the :app HUD
// children today. waveProgress / overlayAlpha / textScale are the
// current values of the app Animatable(0f)/(0f)/(1.0f) registers
// (L157-159); the animation itself stays with the caller. The dismiss
// timer (hudDismissJob, PlayerTokens.HudIdleTimeoutMs) and the
// end-stop haptic decision (PlayerGestureLogic.hudThresholdHaptic,
// already landed) likewise stay caller-side; lastHapticThreshold is
// carried only so the snapshot round-trips the app register (L149).
// Double-tap accumulation registers (internalAccumSeconds/tapCount)
// are already modelled by landed DoubleTapSeekAccumulator and are not
// duplicated; displayFrozenSeconds/currentSign are the frozen HUD
// projection the ripple renders (L153-154).
// No android/media3/LocalContext/getInstance. Compile UNVERIFIED; CI
// is the gate.
package com.tavro.ui.player

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

data class PlayerGestureHudState(
    // Vertical slider HUD (app L145-149).
    val hudVisible: Boolean = false,
    val isVolumeHud: Boolean = false,
    val hudPercentage: Int = 50,
    val lastHapticThreshold: Int = -1,
    // Double-tap seek ripple projection (app L153-159).
    val displayFrozenSeconds: Int = 0,
    val currentSign: Int = 0,
    val rippleAnchor: Offset = Offset.Zero,
    val waveProgress: Float = 0f,
    val overlayAlpha: Float = 0f,
    val textScale: Float = 1.0f,
) {
    /** "+30s" / "-10s" / "" when idle (app L164-167 verbatim). */
    val displayString: String
        get() = if (displayFrozenSeconds == 0) ""
        else "${if (displayFrozenSeconds > 0) "+" else "-"}${abs(displayFrozenSeconds)}s"

    /** Left-half ripple gate (app L667: alpha > 0.001f, sign < 0). */
    val isBackwardRippleVisible: Boolean
        get() = overlayAlpha > 0.001f && currentSign < 0

    /** Right-half ripple gate (app L686: alpha > 0.001f, sign > 0). */
    val isForwardRippleVisible: Boolean
        get() = overlayAlpha > 0.001f && currentSign > 0

    /**
     * App triggerHud (L251-272) minus its platform side effects: the
     * caller still cancels/re-arms the dismiss job and fires the
     * end-stop haptic; this only mirrors the register writes
     * (isVolumeHud, clamped percentage, hudVisible = true).
     */
    fun triggerHud(isVolume: Boolean, percentage: Int): PlayerGestureHudState =
        copy(
            isVolumeHud = isVolume,
            hudPercentage = percentage.coerceIn(0, 100),
            hudVisible = true,
        )

    /** Dismiss-timer expiry write (app L259: hudVisible = false). */
    fun dismissHud(): PlayerGestureHudState = copy(hudVisible = false)
}
