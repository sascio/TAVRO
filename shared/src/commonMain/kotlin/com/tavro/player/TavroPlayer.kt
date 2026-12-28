package com.tavro.player

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * TAVRO's common player contract — one instance per surface
 * ([PlaybackMode]), created by the platform's [TavroPlayerFactory].
 *
 * The video surface itself is NOT part of this interface: each platform
 * binds its native view to the controller in its own UI layer (Android
 * view / iOS view-controller interop). Screens written against this API
 * therefore contain zero engine types, which is the whole point: home,
 * details and the player screen convert to common code once, and only the
 * thin surface binding plus the engine implementation stay platform code.
 *
 * Threading: commands may be called from any thread; implementations
 * marshal onto their engine's thread internally. [state] is safe to
 * collect from any dispatcher.
 *
 * Lifecycle: [load] replaces the current source. [stop] unloads and resets
 * to idle while keeping the instance reusable (hero owner handoff).
 * [release] is terminal and idempotent; commands after release are no-ops.
 */
interface TavroPlayer {

    val mode: PlaybackMode

    val capabilities: PlayerCapabilities

    /** Engine-owned UI snapshot; see [PlayerState]. */
    val state: StateFlow<PlayerState>

    /** One-shot notifications; see [PlayerEvent]. */
    val events: SharedFlow<PlayerEvent>

    /**
     * Load [request], replacing any current source. Synchronous rejection
     * (see [PlayerLoadOutcome]) covers everything knowable up front —
     * above all DRM this engine cannot play — so failover is instant.
     */
    fun load(request: PlaybackRequest): PlayerLoadOutcome

    fun play()

    fun pause()

    /** Seek to an absolute position, clamped to the seekable range. */
    fun seekTo(positionMs: Long)

    /** Seek relative to the current position (skip forward/back buttons). */
    fun seekBy(deltaMs: Long)

    /**
     * Playback speed. Implementations clamp to a sane range (TAVRO uses
     * 0.25x–3x); the speed cycle list and hold-for-2x remain UI behaviour
     * that simply calls this.
     */
    fun setSpeed(speed: Float)

    /**
     * Mute is a first-class command, not volume=0: hero surfaces toggle it
     * constantly (mute orb, tap-anywhere-on-hero) and the shared hero mute
     * state must survive volume changes. Unmuting restores [PlayerState.volume].
     */
    fun setMuted(muted: Boolean)

    /** Convenience for tap-to-mute surfaces. */
    fun toggleMuted() = setMuted(!state.value.muted)

    /**
     * Engine volume 0f..1f. [fadeMs] ramps instead of jumping — the ambient
     * backdrop fades audio in/out; other surfaces pass 0.
     */
    fun setVolume(volume: Float, fadeMs: Long = 0L)

    fun setAspectRatioMode(mode: PlayerAspectRatioMode)

    /** Select an audio track by id from [PlayerState.audioTracks]. */
    fun selectAudioTrack(id: String)

    /** Select a subtitle track by id, or null to turn subtitles off. */
    fun selectSubtitleTrack(id: String?)

    /** Attach an external subtitle resolved after load (subtitle search). */
    fun addExternalSubtitle(subtitle: ExternalSubtitle, select: Boolean = true)

    /** Subtitle timing offset; positive delays subtitles. */
    fun setSubtitleDelayMs(delayMs: Long)

    fun setSubtitleStyle(style: SubtitleStyle)

    /**
     * Select an in-stream rendition by id from [PlayerState.qualities], or
     * [PlayerVideoQuality.AUTO_ID] for adaptive. Server-switch quality
     * entries never reach the engine; the ViewModel turns those into a
     * fresh [load] instead.
     */
    fun selectQuality(id: String)

    /** Capability-gated: no-op when [PlayerCapabilities.dialogueBoost] is false. */
    fun setDialogueBoost(level: DialogueBoostLevel)

    /** Capability-gated: no-op when [PlayerCapabilities.nightModeDrc] is false. */
    fun setNightModeDrc(enabled: Boolean)

    /** Capability-gated: no-op when [PlayerCapabilities.decoderModeSelection] is false. */
    fun setDecoderMode(mode: PlayerDecoderMode)

    /**
     * Ask the platform to enter picture-in-picture. Returns false when
     * unsupported or currently impossible; the UI keeps playing inline.
     * Actual entry/exit is reported via state and [PlayerEvent].
     */
    fun requestPictureInPicture(): Boolean

    /** Unload the current source and reset to idle; instance stays usable. */
    fun stop()

    /** Terminal teardown. Idempotent; later commands are no-ops. */
    fun release()
}

/**
 * Platform entry point. Android provides an ExoPlayer-backed factory, iOS
 * will provide its engine-backed factory; common UI only ever sees this.
 * Surface binding stays with the platform UI layer that created the player.
 */
interface TavroPlayerFactory {
    fun create(mode: PlaybackMode): TavroPlayer
}
