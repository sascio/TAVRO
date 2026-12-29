package com.tavro.player.android

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.tavro.player.BufferingProfile
import com.tavro.player.DialogueBoostLevel
import com.tavro.player.DrmCapabilities
import com.tavro.player.DrmScheme
import com.tavro.player.ExternalSubtitle
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerAspectRatioMode
import com.tavro.player.PlayerAudioTrack
import com.tavro.player.PlayerCapabilities
import com.tavro.player.PlayerContainer
import com.tavro.player.PlayerDecoderMode
import com.tavro.player.PlayerDrm
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorKind
import com.tavro.player.PlayerEvent
import com.tavro.player.PlayerLoadGenerationGuard
import com.tavro.player.PlayerLoadHandler
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.PlayerState
import com.tavro.player.PlayerSubtitleTrack
import com.tavro.player.PlayerVideoQuality
import com.tavro.player.SubtitleOrigin
import com.tavro.player.SubtitleStyle
import com.tavro.player.TavroPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Slice S3a: the fullscreen (MAIN) player behind the common [TavroPlayer]
 * contract — first safe slice only.
 *
 * Why this shape: the main engine is not the hero engine. `PlayerViewModel`
 * builds it with a custom renderers factory (decoder modes, FFmpeg audio
 * fallback), a track selector, preference/RAM-sized load control, a media
 * source factory with seekable extractors and overriding data sources, wake
 * mode and an audio-DSP session; it rebuilds the whole engine on decoder
 * switches. Its load path (`buildMediaSource`) handles sequential streams,
 * loopback P2P, disguised HLS, masqueraded MIME, response-header overrides,
 * sanitized DASH and subtitle merging, and its listener carries failover,
 * resume-guard, bogus-clip and track-extraction policy. Replacing that with
 * the hero adapter in one slice would change behaviour everywhere, so S3a
 * wraps the ViewModel-owned engine instead of owning one:
 *
 *  - Ownership stays with the ViewModel. It creates one adapter per engine
 *    instance (decoder switches rebuild both) and [release] here only
 *    detaches this adapter's listener/ticker — it never releases the engine.
 *  - Wired in S3a: surface binding ([attachPlayerView]), play/pause, speed
 *    (cycle, sheet, hold-for-2x, decoder-switch restore), aspect-mode state
 *    mirror, and the [state]/[events] snapshot (phase, position ticker,
 *    duration, buffered, video size, first frame, typed error).
 *  - Wired in S3b (seek dispatch only): the ViewModel routes the final
 *    engine seek — immediate [seekTo], the debounced relative seek and
 *    restart-from-beginning — through this adapter. The policy around it
 *    stays in the ViewModel unchanged: 300 ms debounce, pending-target
 *    accumulation, resume guard, ready-settle, progress save and UI state.
 *    The clamp now carries the ViewModel's duration fallback (progress/UI
 *    duration when the engine reports none, e.g. sequential/live sources)
 *    via [durationFallbackMs], so routing cannot move the target.
 *  - Wired in S3c (tracks/qualities dispatch only): the ViewModel still
 *    owns extraction, labels, preference auto-select, the unified quality
 *    list (server-switch tiers, bandwidth-conflict notice, indicator) and
 *    toasts; it mirrors its computed audio/quality options here via
 *    [syncMainTracks] and routes the final track-selector dispatch —
 *    override, clear, height constraint, preferred language — through
 *    this adapter. Server-switch entries stay ViewModel entries and are
 *    excluded from [PlayerState.qualities], per the contract scope note.
 *    There is no tracks/qualities capability flag to flip; honesty here
 *    is that the state lists and selection actually work, nothing more.
 *  - Wired in S3d (subtitle dispatch only): the ViewModel still owns
 *    extraction and labels, the subtitle-mode resolver (off / preferred /
 *    original / first available), the user-chosen latch, previous-selection
 *    restore, provider sidecar lists, external search and the external cue
 *    engine (fetch, charset, ASS/SRT parse, cue timing), toasts and every
 *    style/preset/preference setter. It mirrors its computed options here
 *    via [syncMainSubtitles] and routes the final text-track dispatch —
 *    disable (off and external), embedded override, preferred-language
 *    fallback, unsupported-format refusal — through this adapter. The
 *    subtitle delay is a state mirror of the ViewModel offset, verbatim
 *    (see [mainSubtitleDelayMirrorMs] for the pinned sign quirk).
 *  - Wired in S3b-load (load dispatch only): the ViewModel routes its
 *    final load funnel (`playStreamSourceInternal` — every form: direct,
 *    async-prep completion, decoder-switch rebuild) through
 *    [dispatchMainLoad] with an injected [PlayerLoadHandler] that runs
 *    that funnel verbatim. Sequential/loopback-P2P/disguised-HLS/
 *    masqueraded-MIME/header-override/sanitized-DASH preparation and
 *    subtitle merge + auto-select therefore stay exactly as shipped,
 *    inside the handler; the handler owns no state (`PlayerUiState`
 *    remains the UI source, this adapter remains a mirror, track state
 *    stays in common [PlayerState]). The generation guard supersedes a
 *    stale load's outcome; the deferred-seek dispatch branch is a pure
 *    plan pinned branch-for-branch.
 *  - Wired in the load-binding slice: a handler may be bound at
 *    construction ([loadHandler]) so bare [load] reaches the ViewModel's
 *    load entry (`playStreamSource`) verbatim — prep, classification and
 *    failover pre-checks included — for exactly the request forms that
 *    reconstruct losslessly into a platform source
 *    ([mainBoundLoadPlan] pins the accept/reject boundary: plain
 *    http/https/local sources with headers, container, live flag,
 *    sidecar subtitles and resume position accept; DRM, separate audio,
 *    P2P/magnet, inline manifest, muted/paused/capped/fast-start shapes
 *    the funnel cannot honour reject untouched, before any entry side
 *    effect). An unbound instance still rejects every bare load, as
 *    before. Generation decision, pinned: the authoritative generation
 *    begins at funnel dispatch ([dispatchMainLoad]), not at load entry —
 *    entry cancellation stays job-based exactly as shipped, so an async
 *    prep completion still loads after a decoder-switch rebuild
 *    dispatched meanwhile (last dispatch wins on the current engine).
 *    The bound handler receives an entry ticket, but its outcome is
 *    entry acceptance and is never stale-substituted by the funnel
 *    dispatch the same load performs. There is still no load capability
 *    flag; DRM stays NONE because bare load rejects DRM (the ViewModel
 *    path playing DRM sources does not make this instance claim it).
 *  - Wired in the state-ownership slice (first step only): the
 *    ViewModel republishes this adapter's [state] as its own
 *    `playerState` flow, following the current adapter instance across
 *    decoder-switch rebuilds, and the screen reads its video size from
 *    [PlayerState] and mounts the surface on the instance-version gate
 *    ([mainSurfaceGateOpen], [mainVideoSizeUpdate] pin the shipped
 *    keep-last-size and stays-mounted quirks). The screen no longer
 *    holds the engine: `getPlayer()` is gone. `PlayerUiState` still
 *    owns every other playback field the UI renders (playing,
 *    buffering, position, speed, aspect, tracks, subtitles, decoder
 *    names) — moving those readers onto [PlayerState] is the next
 *    step, gated on the Designer conversion of the player screen so
 *    the two do not rewrite the same composables twice. No capability
 *    flag changes: state exposure implements no new feature.
 *  - Wired in S3e (DSP dispatch only): [setDialogueBoost] and
 *    [setNightModeDrc] dispatch through the construction-bound
 *    [MainDspHandler] into the ViewModel's existing AudioDspManager path
 *    verbatim — session attach, DynamicsProcessing/legacy fallback,
 *    re-apply on ready/playing and release on exit all stay where they
 *    shipped. The two capability flags flip true only on an instance
 *    with a handler bound ([mainCapabilities]); an unbound instance
 *    keeps them false and its commands stay honest no-ops. There is no
 *    dialogue/night field in [PlayerState] yet — the ViewModel UI state
 *    remains the rendered source until the Designer conversion — so
 *    this slice moves dispatch, not state ownership. Volume boost is
 *    not part of the contract and no shipped caller sets it (the
 *    manager's volume-boost input stays at its shipped zero).
 *  - Wired in the PiP activity-result slice: [requestPictureInPicture]
 *    dispatches through the construction-bound [MainPipHandler] to the
 *    activity, which returns the platform's own
 *    enterPictureInPictureMode result verbatim — no return value is
 *    invented here, and a refused request leaves playback inline.
 *    The handler is bound only where the system PiP feature exists
 *    (the feature gate in the ViewModel), so the capability flag is
 *    true exactly on a bound instance and false elsewhere. Actual
 *    entry/exit is mirrored into [PlayerState.isInPictureInPicture]
 *    with [PlayerEvent.PictureInPictureChanged] via
 *    [syncMainPictureInPicture], fed by the activity's
 *    onPictureInPictureModeChanged through the existing controller
 *    flow; a successful request alone never sets the state, because
 *    the platform transition is asynchronous. Auto-enter on
 *    user-leave, remote actions and the dismissed policy stay
 *    activity/ViewModel policy exactly as shipped.
 *  - Implemented but not yet wired: mute/volume (main volume is the system
 *    volume plus the sleep-timer fade, both engine-direct today).
 *  - Not implemented, capabilities say so: external
 *    subtitle attach (the cue engine above
 *    is not an engine merge), subtitle styling and decoder mode.
 *    Those features exist in the app through the ViewModel /
 *    activity today; [capabilities] describes only what this contract
 *    instance implements, so no UI may gate an existing ViewModel feature
 *    on it until the slice that moves that feature flips the flag with the
 *    implementation. A false flag here must never become a dead button or
 *    a hidden working control.
 *
 * Threading: like the engine it wraps, commands must be called from the
 * main thread. [state] and [events] are safe to collect anywhere.
 */
class MainTavroPlayer(
    private val engine: ExoPlayer,
    /**
     * Duration the ViewModel knows from progress/UI state when the engine
     * reports none (sequential/live sources). Consulted only for the seek
     * clamp, with the same precedence the ViewModel seek always had:
     * engine duration first, this fallback second, floor-at-zero last.
     */
    private val durationFallbackMs: () -> Long? = { null },
    /**
     * Load-binding slice: handler bound at construction for bare
     * [load], or null for an instance that rejects every bare load
     * untouched (the pre-binding behaviour, kept for unbound
     * instances). The ViewModel binds a handler that validates the
     * request form ([mainBoundLoadPlan]) and, only for accepted forms,
     * runs its load entry verbatim. The handler owns no state, exactly
     * like the dispatch handler.
     */
    private val loadHandler: PlayerLoadHandler? = null,
    /**
     * S3e DSP slice: handler bound at construction for dialogue boost /
     * night DRC dispatch, or null for an instance whose DSP commands
     * stay honest no-ops with both capability flags false. The
     * ViewModel binds a handler that runs its shipped AudioDspManager
     * apply path verbatim. The handler owns no state of its own; the
     * ViewModel UI state remains the rendered source.
     */
    private val dspHandler: MainDspHandler? = null,
    /**
     * PiP slice: handler bound at construction for the activity
     * request seam, or null where the system PiP feature is absent —
     * then the capability stays false and the command returns false.
     * The handler owns no state; in-PiP truth stays with the activity
     * and is mirrored via [syncMainPictureInPicture].
     */
    private val pipHandler: MainPipHandler? = null,
) : TavroPlayer {

    override val mode: PlaybackMode = PlaybackMode.MAIN

    override val capabilities: PlayerCapabilities =
        mainCapabilities(dspBound = dspHandler != null, pipBound = pipHandler != null)

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    private var released: Boolean = false

    // S3b-load: one generation per dispatched load; stop/release
    // invalidate so an in-flight handler outcome can never publish
    // over a newer load or a torn-down adapter.
    private val loadGuard = PlayerLoadGenerationGuard()

    // S3c descriptors mirrored from the ViewModel's computed options; the
    // contract state lists are derived from these, selection resolves
    // against them. Empty until the ViewModel first syncs.
    private var audioDescriptors: List<MainAudioTrackDescriptor> = emptyList()
    private var qualityDescriptors: List<MainQualityDescriptor> = emptyList()
    private var subtitleDescriptors: List<MainSubtitleDescriptor> = emptyList()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null
    private var volumeFadeJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _state.update {
                it.copy(
                    videoWidth = videoSize.width.takeIf { width -> width > 0 },
                    videoHeight = videoSize.height.takeIf { height -> height > 0 },
                )
            }
        }

        override fun onRenderedFirstFrame() {
            val first = !_state.value.firstFrameRendered
            _state.update { it.copy(firstFrameRendered = true) }
            if (first) _events.tryEmit(PlayerEvent.FirstFrameRendered)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val phase = mapPhase(playbackState, engine.playWhenReady, engine.isPlaying)
            _state.update {
                it.copy(
                    phase = phase,
                    playWhenReady = engine.playWhenReady,
                    positionMs = engine.currentPosition.coerceAtLeast(0L),
                    durationMs = engine.durationMsOrNull() ?: it.durationMs,
                    bufferedPositionMs = engine.bufferedPosition.coerceAtLeast(0L),
                    isSeekable = engine.isCurrentMediaItemSeekable,
                    // Failover/retry loads happen above this adapter; once
                    // the engine is buffering or ready again the previous
                    // error is history, not current state.
                    error = if (phase == PlaybackPhase.ERROR) it.error else null,
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                _events.tryEmit(PlayerEvent.Ended)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    phase = mapPhase(engine.playbackState, engine.playWhenReady, isPlaying),
                    playWhenReady = engine.playWhenReady,
                    positionMs = engine.currentPosition.coerceAtLeast(0L),
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val mapped = mapPlaybackError(error)
            _state.update {
                it.copy(
                    phase = PlaybackPhase.ERROR,
                    playWhenReady = false,
                    error = mapped,
                )
            }
            _events.tryEmit(PlayerEvent.ErrorOccurred(mapped))
        }
    }

    init {
        engine.addListener(listener)
        startTicker()
    }

    /**
     * Bare-contract load, load-binding slice. With a handler bound at
     * construction, the request goes to it: accepted forms (see
     * [mainBoundLoadPlan]) run the ViewModel load entry verbatim,
     * rejected forms return untouched — no entry side effect, no prep
     * cancellation, engine and state unmodified. Without a bound
     * handler every bare load rejects untouched, exactly as before
     * binding existed, and never suggests failover. The ViewModel's own
     * loads still go through [dispatchMainLoad].
     */
    override fun load(request: PlaybackRequest): PlayerLoadOutcome {
        if (released) {
            return PlayerLoadOutcome.Rejected(
                PlayerError(PlayerErrorKind.UNKNOWN, "Player already released."),
            )
        }
        val handler = loadHandler
            ?: return PlayerLoadOutcome.Rejected(mainLoadNotYetBehindContract())
        return executeMainBoundLoad(loadGuard, request, handler)
    }

    /**
     * S3b-load: dispatch one ViewModel load through the generation
     * guard. [handler] runs the ViewModel's load funnel verbatim
     * (source preparation, subtitle merge + auto-select, deferred-seek
     * branch, prepare/playWhenReady) and owns no state; [request] is
     * the common description of the same load. A handler outcome that
     * a newer load (or stop/release) superseded mid-dispatch is
     * replaced by the stale rejection, never published. Handler
     * exceptions propagate untouched, exactly as the direct funnel
     * call propagated them.
     */
    internal fun dispatchMainLoad(
        request: PlaybackRequest,
        handler: PlayerLoadHandler,
    ): PlayerLoadOutcome {
        if (released) {
            return PlayerLoadOutcome.Rejected(
                PlayerError(PlayerErrorKind.UNKNOWN, "Player already released."),
            )
        }
        return executeMainLoadDispatch(loadGuard, request, handler)
    }

    override fun play() {
        if (released) return
        engine.play()
    }

    override fun pause() {
        if (released) return
        engine.pause()
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        val target = clampMainSeekTarget(
            positionMs,
            effectiveMainSeekDurationMs(engine.durationMsOrNull(), durationFallbackMs()),
        )
        engine.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    override fun seekBy(deltaMs: Long) {
        if (released) return
        seekTo(engine.currentPosition + deltaMs)
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        // Every current caller offers 0.5x–2x, so the contract clamp
        // (0.25x–3x, same as the hero adapter) never bites today; it only
        // guards a future caller from an engine-hostile value.
        val clamped = speed.coerceIn(ExoPlayerTavroPlayer.MIN_SPEED, ExoPlayerTavroPlayer.MAX_SPEED)
        engine.setPlaybackSpeed(clamped)
        _state.update { it.copy(speed = clamped) }
    }

    override fun setMuted(muted: Boolean) {
        if (released) return
        _state.update { it.copy(muted = muted) }
        applyVolume()
    }

    override fun setVolume(volume: Float, fadeMs: Long) {
        if (released) return
        val target = volume.coerceIn(0f, 1f)
        volumeFadeJob?.cancel()
        if (fadeMs <= 0L) {
            _state.update { it.copy(volume = target) }
            applyVolume()
            return
        }
        val start = _state.value.volume
        volumeFadeJob = scope.launch {
            val steps = (fadeMs / VOLUME_FADE_STEP_MS).coerceAtLeast(1L)
            for (step in 1..steps) {
                delay(VOLUME_FADE_STEP_MS)
                val fraction = easeOutQuint(step.toFloat() / steps.toFloat())
                val value = start + (target - start) * fraction
                _state.update { it.copy(volume = value) }
                applyVolume()
            }
        }
    }

    override fun setAspectRatioMode(mode: PlayerAspectRatioMode) {
        if (released) return
        // State mirror only in S3a: the surface transform (resize mode,
        // pinch scale) stays in the player screen exactly as before.
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    /**
     * S3c: select by mirrored descriptor id. Unknown ids are an honest
     * no-op (state untouched). The language-fallback plan executes here
     * directly; when the ViewModel routes a user tap it keeps its own
     * toast/preference side effects around [dispatchAudioTrack] instead.
     */
    override fun selectAudioTrack(id: String) {
        if (released) return
        val descriptor = audioDescriptors.firstOrNull { it.id == id } ?: return
        executeMainAudioPlan(engine, mainAudioTrackPlan(descriptor, engine.mainTrackGroupShapes()))
        markAudioSelected(id)
    }

    /**
     * S3c: select an in-stream quality (or auto) by mirrored descriptor
     * id. Unknown and server-switch ids are honest no-ops here —
     * server-switch entries are ViewModel entries, never engine state.
     */
    override fun selectQuality(id: String) {
        if (released) return
        val descriptor = qualityDescriptors.firstOrNull { it.id == id } ?: return
        dispatchQuality(descriptor)
    }

    /**
     * Mirror the ViewModel's computed options into contract state. The
     * ViewModel remains the source (extraction, labels, preference
     * auto-select, unified server tiers); this only republishes the
     * in-stream part so a contract consumer sees the same lists, with
     * the same ids and labels, the sheets show today. Server-switch
     * quality entries are kept as descriptors (so [dispatchQuality] can
     * refuse them explicitly) but excluded from state.
     */
    internal fun syncMainTracks(
        audio: List<MainAudioTrackDescriptor>,
        qualities: List<MainQualityDescriptor>,
        selectedQualityId: String?,
    ) {
        if (released) return
        audioDescriptors = audio
        qualityDescriptors = qualities
        val audioTracks = audio.map { descriptor ->
            PlayerAudioTrack(
                id = descriptor.id,
                label = descriptor.label,
                language = descriptor.language,
                isSelected = descriptor.isSelected,
            )
        }
        val stateQualities = qualities.filter { !it.isServerSwitch }.map { descriptor ->
            PlayerVideoQuality(
                id = descriptor.id,
                label = descriptor.label,
                height = descriptor.height,
                bitrate = descriptor.bitrate,
                isAuto = descriptor.isAuto,
                isSelected = descriptor.id == selectedQualityId,
            )
        }
        val changed = _state.value.audioTracks != audioTracks ||
            _state.value.qualities != stateQualities
        if (changed) {
            _state.update { it.copy(audioTracks = audioTracks, qualities = stateQualities) }
            _events.tryEmit(PlayerEvent.TracksChanged)
        }
    }

    /**
     * Final quality dispatch for a ViewModel option. Returns false only
     * for a server-switch entry, which the ViewModel must handle itself;
     * every in-stream branch (auto clear, override, stale-index clear,
     * height constraint, and the historical no-branch shape) executes
     * exactly as the ViewModel executed it before S3c.
     */
    internal fun dispatchQuality(descriptor: MainQualityDescriptor): Boolean {
        if (released) return false
        val plan = mainQualityPlan(descriptor, engine.mainTrackGroupShapes())
        if (plan == MainQualityPlan.ServerSwitch) return false
        executeMainQualityPlan(engine, plan)
        if (plan != MainQualityPlan.NoOp) markQualitySelected(descriptor.id)
        return true
    }

    /**
     * Final audio dispatch for a ViewModel option. [MainAudioPlan.PreferredLanguage]
     * is reported back instead of executed so the ViewModel keeps its
     * historical `selectAudioLanguage` side effects (list remap, toast,
     * persisted preference) around the same engine operation, which it
     * then routes through [dispatchAudioLanguage].
     */
    internal fun dispatchAudioTrack(descriptor: MainAudioTrackDescriptor): MainAudioPlan {
        if (released) return MainAudioPlan.NoOp
        val plan = mainAudioTrackPlan(descriptor, engine.mainTrackGroupShapes())
        if (plan !is MainAudioPlan.PreferredLanguage) {
            executeMainAudioPlan(engine, plan)
            markAudioSelected(descriptor.id)
        }
        return plan
    }

    /** Engine half of the ViewModel's `selectAudioLanguage`, verbatim. */
    internal fun dispatchAudioLanguage(isoCode: String) {
        if (released) return
        executeMainAudioPlan(engine, mainAudioLanguagePlan(isoCode))
    }

    /**
     * S3d: select by mirrored descriptor id, or null for off. Unknown ids
     * are an honest no-op (state untouched). This is the final text-track
     * dispatch only: for an external option the engine half is disabling
     * the internal text type, exactly as the ViewModel does today — cue
     * fetching/parsing/timing stays with the ViewModel's cue engine, so
     * selecting an external track through the contract alone does not
     * attach cues. [addExternalSubtitle] therefore stays a no-op below.
     */
    override fun selectSubtitleTrack(id: String?) {
        if (released) return
        if (id == null) {
            dispatchSubtitle(MainSubtitleDescriptor(id = "off", label = "Off", isOff = true))
            return
        }
        val descriptor = subtitleDescriptors.firstOrNull { it.id == id } ?: return
        dispatchSubtitle(descriptor)
    }

    /**
     * Mirror the ViewModel's computed subtitle options into contract
     * state. The ViewModel remains the source (extraction, mode resolver,
     * restore, external search); this only republishes the same ids and
     * labels the sheet shows. The Off entry is excluded from
     * [PlayerState.subtitleTracks] and surfaces as a null
     * [PlayerState.selectedSubtitleId]; a selected id that is not in the
     * list (previous-selection restore can keep such an option) is
     * mirrored as-is rather than silently corrected.
     */
    internal fun syncMainSubtitles(
        subtitles: List<MainSubtitleDescriptor>,
        selectedSubtitleId: String?,
        subtitleDelayMs: Long,
    ) {
        if (released) return
        subtitleDescriptors = subtitles
        val tracks = mainSubtitleStateTracks(subtitles, selectedSubtitleId)
        val selectedId = mainSelectedSubtitleId(selectedSubtitleId)
        val changed = _state.value.subtitleTracks != tracks ||
            _state.value.selectedSubtitleId != selectedId
        _state.update {
            it.copy(
                subtitleTracks = tracks,
                selectedSubtitleId = selectedId,
                subtitleDelayMs = subtitleDelayMs,
            )
        }
        if (changed) _events.tryEmit(PlayerEvent.TracksChanged)
    }

    /**
     * Final subtitle dispatch for a ViewModel option. The outcome tells
     * the ViewModel which historical branch ran so its toasts stay exact:
     * unsupported embedded formats leave the engine parameters untouched
     * (the selected option in UI state still changes — pinned shipped
     * behaviour), and an override that throws falls back to the
     * preferred-language dispatch, as the inline code always did.
     */
    internal fun dispatchSubtitle(descriptor: MainSubtitleDescriptor): MainSubtitleOutcome {
        if (released) return MainSubtitleOutcome.NoOp
        val outcome = executeMainSubtitlePlan(
            engine,
            mainSubtitlePlan(descriptor, engine.mainTrackGroupShapes()),
        )
        markSubtitleSelected(descriptor.id)
        return outcome
    }

    private fun markSubtitleSelected(id: String) {
        val selectedId = mainSelectedSubtitleId(id)
        _state.update { state ->
            state.copy(
                subtitleTracks = state.subtitleTracks.map {
                    it.copy(isSelected = it.id == selectedId)
                },
                selectedSubtitleId = selectedId,
            )
        }
    }

    private fun markAudioSelected(id: String) {
        _state.update { state ->
            state.copy(
                audioTracks = state.audioTracks.map { it.copy(isSelected = it.id == id) },
            )
        }
    }

    private fun markQualitySelected(id: String) {
        _state.update { state ->
            state.copy(
                qualities = state.qualities.map { it.copy(isSelected = it.id == id) },
            )
        }
    }

    // Later S3 slices: capabilities declare these absent on this instance,
    // so the commands are honest no-ops until their implementation lands
    // together with the capability flip.

    // External attach is not an engine merge today: the ViewModel cue
    // engine fetches and parses sidecar subtitles itself. Pretending to
    // attach here would either double-render or silently drop cues, so
    // this stays an honest no-op until the load-handler slice decides
    // merge-versus-cue for good.
    override fun addExternalSubtitle(subtitle: ExternalSubtitle, select: Boolean) = Unit

    override fun setSubtitleDelayMs(delayMs: Long) {
        if (released) return
        // State mirror only: cue timing (external engine) and the native
        // text renderer both stay where they are. The ViewModel mirrors
        // its offset verbatim; see mainSubtitleDelayMirrorMs.
        _state.update { it.copy(subtitleDelayMs = delayMs) }
    }

    // Subtitle styling stays false and unwired: the app's caption style
    // (font, bold, edge, background opacity, animation, placement) is
    // richer than the contract SubtitleStyle, so mapping it across now
    // would silently drop fields. The flag flips only when the real
    // styling feature moves behind the contract whole.
    override fun setSubtitleStyle(style: SubtitleStyle) = Unit

    override fun setDialogueBoost(level: DialogueBoostLevel) {
        dispatchMainDialogueBoost(released, dspHandler, level)
    }

    override fun setNightModeDrc(enabled: Boolean) {
        dispatchMainNightModeDrc(released, dspHandler, enabled)
    }

    override fun setDecoderMode(mode: PlayerDecoderMode) = Unit

    override fun requestPictureInPicture(): Boolean =
        dispatchMainPictureInPicture(released, pipHandler)

    /**
     * Mirror the activity's actual PiP mode into contract state.
     * Fed by the ViewModel from the controller flow the activity
     * updates in onPictureInPictureModeChanged, plus once at adapter
     * construction so a decoder-switch rebuild while already in PiP
     * starts from the truth. Publishes state and
     * [PlayerEvent.PictureInPictureChanged] only on a real change;
     * a released adapter publishes nothing.
     */
    internal fun syncMainPictureInPicture(inPictureInPicture: Boolean) {
        if (released) return
        if (!mainPictureInPictureMirror(_state.value.isInPictureInPicture, inPictureInPicture)) {
            return
        }
        _state.update { it.copy(isInPictureInPicture = inPictureInPicture) }
        _events.tryEmit(PlayerEvent.PictureInPictureChanged(inPictureInPicture))
    }

    override fun stop() {
        if (released) return
        loadGuard.invalidate()
        engine.stop()
        engine.clearMediaItems()
        audioDescriptors = emptyList()
        qualityDescriptors = emptyList()
        subtitleDescriptors = emptyList()
        _state.value = PlayerState(
            muted = _state.value.muted,
            volume = _state.value.volume,
            speed = _state.value.speed,
            aspectRatioMode = _state.value.aspectRatioMode,
            // PiP mode is activity truth, not load state: stopping the
            // source does not exit PiP, so the mirror survives stop.
            isInPictureInPicture = _state.value.isInPictureInPicture,
        )
    }

    /**
     * Detach this adapter only. The engine is ViewModel-owned (it is
     * rebuilt on decoder switches and released on exit there), so
     * releasing it here would kill playback the ViewModel still owns.
     */
    override fun release() {
        if (released) return
        released = true
        loadGuard.invalidate()
        tickerJob?.cancel()
        volumeFadeJob?.cancel()
        engine.removeListener(listener)
        audioDescriptors = emptyList()
        qualityDescriptors = emptyList()
        subtitleDescriptors = emptyList()
        _state.value = PlayerState()
        scope.cancel()
    }

    /**
     * Android-only surface binding; common UI never sees the engine.
     * Identity-checked so the Compose `update` pass can call it on every
     * recomposition without rebinding the surface.
     */
    fun attachPlayerView(playerView: PlayerView) {
        if (released) return
        if (playerView.player !== engine) {
            playerView.player = engine
        }
    }

    /**
     * True when this adapter wraps [candidate]. The ViewModel checks this
     * before routing a seek here: a debounced seek captured the engine at
     * tap time, and if a decoder switch rebuilt the engine meanwhile the
     * seek must still land on the captured engine, exactly as it did when
     * the ViewModel called the engine directly.
     */
    internal fun isForEngine(candidate: ExoPlayer): Boolean = engine === candidate

    fun detachPlayerView(playerView: PlayerView) {
        if (playerView.player === engine) {
            playerView.player = null
        }
    }

    private fun applyVolume() {
        val current = _state.value
        engine.volume = if (current.muted) 0f else current.volume
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && !released) {
                delay(POSITION_TICK_MS)
                _state.update {
                    it.copy(
                        positionMs = engine.currentPosition.coerceAtLeast(0L),
                        durationMs = engine.durationMsOrNull() ?: it.durationMs,
                        bufferedPositionMs = engine.bufferedPosition.coerceAtLeast(0L),
                    )
                }
            }
        }
    }

    private fun ExoPlayer.durationMsOrNull(): Long? =
        duration.takeIf { it != C.TIME_UNSET && it >= 0L }

    companion object {
        private const val POSITION_TICK_MS: Long = 500L
        private const val VOLUME_FADE_STEP_MS: Long = 16L

        /**
         * The unbound instance's capabilities: what an adapter with no
         * DSP handler actually implements behind the contract — nothing
         * else. S3b wired seek dispatch, S3c/S3d wired
         * tracks/qualities/subtitle dispatch, S3b-load wired load
         * dispatch through an injected handler and the binding slice
         * wired bare [load] for the reconstructable non-DRM forms,
         * none of which has a capability flag. S3e wired DSP dispatch
         * through a construction-bound handler, so a bound instance
         * flips dialogueBoost/nightModeDrc in [mainCapabilities] and
         * only there; this unbound value keeps both false. DRM stays
         * NONE because bare [load] rejects DRM sources (separate-audio
         * stays false for the same reason: a bare request with a
         * separate audio stream rejects). In particular
         * subtitleStyling stays false: dispatch and delay mirror are
         * behind the contract, styling is not. PiP flips true only on
         * an instance with a handler bound behind the system-feature
         * gate; decoder mode exists in the app via the ViewModel, but
         * until its contract decision lands the flag stays false;
         * flipping one without its implementation would be a false
         * capability.
         */
        val MAIN_CAPABILITIES: PlayerCapabilities =
            mainCapabilities(dspBound = false, pipBound = false)
    }
}

/**
 * State-ownership slice, as pure data for tests: whether the screen
 * mounts the video surface. This replaces the screen's old
 * `getPlayer() != null` gate, where the engine was remembered by
 * [playerInstanceVersion]: before the first engine exists the version
 * is 0 and no surface mounts; once an engine has existed the version
 * stays positive, so the surface stays mounted across decoder-switch
 * rebuilds and even after release until the screen itself leaves —
 * exactly what the remembered non-null engine did. Pinned as a quirk,
 * not fixed: unmounting on release is a behaviour change for a later
 * slice, not this refactor.
 */
internal fun mainSurfaceGateOpen(playerInstanceVersion: Int): Boolean =
    playerInstanceVersion > 0

/**
 * S3e DSP dispatch seam. The ViewModel binds this at adapter
 * construction; each call runs its shipped AudioDspManager apply path
 * verbatim (session attach plus parameter update, the other DSP
 * dimension read from current UI state). Android-main specific on
 * purpose: the common contract stays [TavroPlayer.setDialogueBoost] /
 * [TavroPlayer.setNightModeDrc], and no engine or AudioFX type crosses
 * it.
 */
interface MainDspHandler {
    fun setDialogueBoost(level: DialogueBoostLevel)
    fun setNightModeDrc(enabled: Boolean)
}

/**
 * PiP activity-result seam. The ViewModel binds this at adapter
 * construction only where the system PiP feature exists; each call
 * runs the activity's shipped entry path and returns the platform
 * result verbatim. Android-main specific on purpose: the common
 * contract stays [TavroPlayer.requestPictureInPicture], and no
 * activity type crosses it.
 */
interface MainPipHandler {
    fun requestPictureInPicture(): Boolean
}

/**
 * Feature gate for binding a [MainPipHandler], as pure data for
 * tests: bind exactly where the system feature exists. The activity
 * reports the feature in onCreate, before any player ViewModel is
 * created, so the controller's default-true quirk never decides
 * this in the shipped app.
 */
internal fun mainPipFeatureGate(systemFeatureSupported: Boolean): Boolean =
    systemFeatureSupported

/**
 * PiP dispatch, as pure data for tests: a released adapter or an
 * unbound instance (no system feature) returns false and dispatches
 * nothing; a bound live instance forwards exactly once and returns
 * the activity/platform result verbatim — accepted or refused is
 * the platform's answer, never invented here.
 */
internal fun dispatchMainPictureInPicture(
    released: Boolean,
    handler: MainPipHandler?,
): Boolean {
    if (released || handler == null) return false
    return handler.requestPictureInPicture()
}

/**
 * PiP state-mirror plan, as pure data for tests: publish state and
 * [PlayerEvent.PictureInPictureChanged] exactly when the activity's
 * reported mode differs from the mirrored state. A successful
 * request does not publish — only the activity's mode change does.
 */
internal fun mainPictureInPictureMirror(current: Boolean, reported: Boolean): Boolean =
    current != reported

/**
 * Capability honesty, as pure data for tests: dialogue boost and
 * night DRC are true exactly when a DSP handler is bound, and PiP
 * is true exactly when a PiP handler is bound behind the
 * system-feature gate, because those bindings are the
 * implementations. Every other flag stays false and DRM stays NONE
 * in every shape — decoder mode and subtitle styling are not
 * behind this instance yet, and bare load still rejects DRM and
 * separate-audio forms.
 */
internal fun mainCapabilities(
    dspBound: Boolean,
    pipBound: Boolean = false,
): PlayerCapabilities = PlayerCapabilities(
    pictureInPicture = pipBound,
    dialogueBoost = dspBound,
    nightModeDrc = dspBound,
    decoderModeSelection = false,
    subtitleStyling = false,
    separateAudioStream = false,
    drm = DrmCapabilities.NONE,
)

/**
 * Dialogue-boost dispatch, as pure data for tests: a released adapter
 * or an unbound instance dispatches nothing (the honest no-op its
 * false capability declares); a bound live instance forwards the
 * level verbatim, exactly once. Returns whether it dispatched.
 */
internal fun dispatchMainDialogueBoost(
    released: Boolean,
    handler: MainDspHandler?,
    level: DialogueBoostLevel,
): Boolean {
    if (released || handler == null) return false
    handler.setDialogueBoost(level)
    return true
}

/** Night-DRC dispatch; same released/unbound honesty as dialogue boost. */
internal fun dispatchMainNightModeDrc(
    released: Boolean,
    handler: MainDspHandler?,
    enabled: Boolean,
): Boolean {
    if (released || handler == null) return false
    handler.setNightModeDrc(enabled)
    return true
}

/**
 * State-ownership slice, as pure data for tests: the screen's video
 * size, now read from [PlayerState] instead of an engine listener.
 * The shipped listener only ever set the size when both dimensions
 * were positive and never cleared it, so the last known size survived
 * a decoder-switch rebuild (fresh engine, size unknown again) until
 * the new engine reported one. Keep-last preserves that exactly: a
 * null or non-positive dimension in contract state (unknown, or the
 * adapter's zero-size mapping) leaves the current size untouched.
 */
internal fun mainVideoSizeUpdate(
    currentWidth: Int,
    currentHeight: Int,
    stateWidth: Int?,
    stateHeight: Int?,
): Pair<Int, Int> =
    if (stateWidth != null && stateWidth > 0 && stateHeight != null && stateHeight > 0) {
        stateWidth to stateHeight
    } else {
        currentWidth to currentHeight
    }

/** Seek clamp as pure data for tests: unknown duration only floors at 0. */
internal fun clampMainSeekTarget(positionMs: Long, durationMs: Long?): Long =
    if (durationMs != null && durationMs > 0L) {
        positionMs.coerceIn(0L, durationMs)
    } else {
        positionMs.coerceAtLeast(0L)
    }

/**
 * Effective seek duration, as pure data for tests. Precedence is the
 * ViewModel seek's historical chain: a positive engine duration wins, then
 * a positive fallback (progress/UI duration), then unknown — in which case
 * the clamp floors at zero and invents no upper bound. Zero/negative
 * values count as unknown at every step, exactly as the old
 * `takeIf { it > 0 }` chain treated them.
 */
internal fun effectiveMainSeekDurationMs(
    engineDurationMs: Long?,
    fallbackDurationMs: Long?,
): Long? =
    engineDurationMs?.takeIf { it > 0L }
        ?: fallbackDurationMs?.takeIf { it > 0L }

/**
 * Relative-seek target, as pure data for tests: accumulate from the
 * pending target when one exists (rapid skip taps), else from the engine
 * position, then clamp. The debounce that delays dispatch stays in the
 * ViewModel; this is only its arithmetic, pinned so it cannot drift.
 */
internal fun mainSeekRelativeTarget(
    basePositionMs: Long,
    deltaMs: Long,
    effectiveDurationMs: Long?,
): Long = clampMainSeekTarget(basePositionMs + deltaMs, effectiveDurationMs)

/**
 * The load rejection, as pure data for tests. UNKNOWN/SHOW_MESSAGE on
 * purpose: this is a programming-boundary rejection, not a source failure,
 * so failover must never burn the next server because of it.
 */
internal fun mainLoadNotYetBehindContract(): PlayerError = PlayerError(
    kind = PlayerErrorKind.UNKNOWN,
    message = "Main player load is not behind the contract yet (S3b load slice); " +
        "the ViewModel owns source building.",
    platformCode = "main_load_not_behind_contract",
)

/**
 * The stale-generation rejection, as pure data for tests. UNKNOWN/
 * SHOW_MESSAGE on purpose, like the bare-load rejection: a superseded
 * load is not a source failure, so failover must never burn the next
 * server because an older load finished late.
 */
internal fun mainStaleLoadGeneration(): PlayerError = PlayerError(
    kind = PlayerErrorKind.UNKNOWN,
    message = "Load superseded by a newer load; its outcome is discarded.",
    platformCode = "stale_load_generation",
)

/**
 * Execute one handler dispatch under [guard], as pure data for tests:
 * begin a generation, run the handler, publish its outcome only while
 * the generation is still current. A handler that (reentrantly) begins
 * a newer load, or is invalidated by stop/release mid-dispatch, gets
 * the stale rejection instead of its own outcome. Handler exceptions
 * propagate untouched and leave the generation current — the next load
 * supersedes it, exactly as the direct funnel call behaved.
 */
internal fun executeMainLoadDispatch(
    guard: PlayerLoadGenerationGuard,
    request: PlaybackRequest,
    handler: PlayerLoadHandler,
): PlayerLoadOutcome {
    val ticket = guard.begin()
    val outcome = handler.load(request, ticket)
    return guard.outcomeIfCurrent(ticket, outcome)
        ?: PlayerLoadOutcome.Rejected(mainStaleLoadGeneration())
}

/**
 * Execute one construction-bound bare load, as pure data for tests.
 *
 * Generation decision, pinned here: the authoritative generation
 * begins at funnel dispatch ([executeMainLoadDispatch]), not at load
 * entry. The bound handler is entry-shaped — it validates the form,
 * then runs the ViewModel load entry, whose async preparation is
 * cancelled job-wise exactly as shipped and whose completion
 * dispatches through the funnel, beginning the generation that counts.
 * The handler still receives an entry ticket (the handler contract
 * requires one, and a handler may check it before committing), but its
 * outcome is *entry acceptance*: it is returned verbatim and never
 * stale-substituted, because the funnel dispatch the same load
 * performs supersedes the entry ticket by design — substituting the
 * stale rejection there would report a successful load as rejected.
 * Consequences kept verbatim, not fixed: an async prep completion
 * still loads even if a decoder-switch rebuild dispatched meanwhile
 * (last dispatch wins on the current engine), and a rejected form
 * begins no funnel generation at all. Handler exceptions propagate
 * untouched, as the entry call propagated them.
 */
internal fun executeMainBoundLoad(
    guard: PlayerLoadGenerationGuard,
    request: PlaybackRequest,
    handler: PlayerLoadHandler,
): PlayerLoadOutcome {
    val ticket = guard.begin()
    return handler.load(request, ticket)
}

/** One sidecar subtitle a bound bare load reconstructs, verbatim. */
internal data class MainBoundLoadSubtitle(
    val url: String,
    val language: String,
    val label: String,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * The platform source a bound bare load reconstructs, as pure data for
 * tests. Every field maps losslessly onto the ViewModel's source shape
 * and load-entry arguments; anything that would not map is rejected by
 * [mainBoundLoadPlan] instead of being silently dropped. [isOffline]
 * is the entry's offline argument: a local file loads through the
 * offline shape, exactly as the shipped offline caller does.
 */
internal data class MainBoundLoadSource(
    val url: String,
    val containerName: String,
    val isM3u8: Boolean,
    val headers: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val isLive: Boolean = false,
    val isOffline: Boolean = false,
    val subtitles: List<MainBoundLoadSubtitle> = emptyList(),
    val startPositionMs: Long = 0L,
)

/** Bound bare-load decision, as pure data for tests. */
internal sealed interface MainBoundLoadPlan {
    data class Accepted(val source: MainBoundLoadSource) : MainBoundLoadPlan
    data class Rejected(val error: PlayerError) : MainBoundLoadPlan
}

private fun mainBoundLoadRejected(
    kind: PlayerErrorKind,
    platformCode: String,
    message: String,
): MainBoundLoadPlan = MainBoundLoadPlan.Rejected(
    PlayerError(kind = kind, message = message, platformCode = platformCode),
)

/**
 * Accept/reject boundary for construction-bound bare load, pinned.
 * Accepted: a plain http/https or local-file source whose whole
 * request reconstructs into the platform source — container (AUTO
 * included; entry classification still runs verbatim), request and
 * response headers, live flag, sidecar subtitles under the
 * ViewModel's own `sub_<index>` ids, and a resume position (negative
 * resets, live ignores it, both as the funnel plan already pins).
 * Rejected untouched, first reason wins, in this order:
 *  - blank url (programming shape, never failover);
 *  - any DRM: this instance declares DRM NONE, so the rejection is
 *    DRM_UNSUPPORTED and failover to a clear source is instant — the
 *    ViewModel path playing DRM does not change this instance's claim,
 *    and the shipped scheme mapping (every non-widevine/playready
 *    scheme reaching the engine as ClearKey, clearKeys unused) is a
 *    pinned quirk this slice does not widen to bare callers;
 *  - separate audio stream, P2P container, magnet/torrent/other
 *    schemes: platform source shapes with no common reconstruction
 *    (info-hash, trackers, file index, addon identity), rejected as
 *    CONTAINER_UNSUPPORTED so another source may serve;
 *  - local-file flag disagreeing with the url shape, live local file,
 *    inline manifest (the funnel never consumes it), and every
 *    request shape the funnel cannot honour — paused start (the funnel
 *    sets playWhenReady unconditionally), muted start, preview cap,
 *    non-standard buffering, range-chunk hint, display metadata —
 *    programming-shape rejections, never failover;
 *  - sidecar subtitles the merge cannot name or type as shipped:
 *    blank url, an id other than `sub_<index>` (options are renamed
 *    to that shape on load, so another id would silently break
 *    selection), or a declared format (the funnel derives the type
 *    from the url and ignores the declaration).
 * Nothing here fixes a shipped quirk; it only refuses to let a bare
 * caller depend on behaviour the main funnel does not have.
 */
internal fun mainBoundLoadPlan(request: PlaybackRequest): MainBoundLoadPlan {
    val url = request.url.trim()
    if (url.isBlank()) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_blank_url",
            "Bound main load rejected: blank url.",
        )
    }
    if (request.drm != null) {
        return mainBoundLoadRejected(
            PlayerErrorKind.DRM_UNSUPPORTED,
            "main_bound_load_drm_unsupported",
            "Bound main load rejected: this instance declares no DRM support.",
        )
    }
    if (request.audioUrl != null) {
        return mainBoundLoadRejected(
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            "main_bound_load_separate_audio_unsupported",
            "Bound main load rejected: separate audio stream has no main-player shape.",
        )
    }
    if (request.container == PlayerContainer.P2P) {
        return mainBoundLoadRejected(
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            "main_bound_load_p2p_unsupported",
            "Bound main load rejected: P2P source shape is platform-owned.",
        )
    }
    val isLocalUrl = url.startsWith("file://", ignoreCase = true) || url.startsWith("/")
    val isHttpUrl = url.startsWith("http://", ignoreCase = true) ||
        url.startsWith("https://", ignoreCase = true)
    if (!isLocalUrl && !isHttpUrl) {
        return mainBoundLoadRejected(
            PlayerErrorKind.CONTAINER_UNSUPPORTED,
            "main_bound_load_scheme_unsupported",
            "Bound main load rejected: only http/https and local-file urls reconstruct.",
        )
    }
    if (request.isLocalFile != isLocalUrl) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_local_flag_mismatch",
            "Bound main load rejected: isLocalFile disagrees with the url shape.",
        )
    }
    if (request.isLive && isLocalUrl) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_live_local_file",
            "Bound main load rejected: a local file cannot be live.",
        )
    }
    if (request.manifestContent != null) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_inline_manifest_unsupported",
            "Bound main load rejected: inline manifest is not consumed by the funnel.",
        )
    }
    if (!request.autoPlay) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_paused_start_unsupported",
            "Bound main load rejected: the funnel always starts playing.",
        )
    }
    if (request.startMuted) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_muted_start_unsupported",
            "Bound main load rejected: muted start is not a main-player shape.",
        )
    }
    if (request.previewCapMs != null) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_preview_cap_unsupported",
            "Bound main load rejected: preview cap is a hero shape.",
        )
    }
    if (request.bufferingProfile != BufferingProfile.STANDARD) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_buffering_profile_unsupported",
            "Bound main load rejected: buffering is preference-owned on main.",
        )
    }
    if (request.preferRangeChunkedTransfer) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_range_chunk_hint_unsupported",
            "Bound main load rejected: range-chunk hint cannot be honoured on main.",
        )
    }
    if (request.metadata != null) {
        return mainBoundLoadRejected(
            PlayerErrorKind.UNKNOWN,
            "main_bound_load_metadata_unsupported",
            "Bound main load rejected: display metadata is ViewModel-owned on main.",
        )
    }
    request.externalSubtitles.forEachIndexed { index, subtitle ->
        if (subtitle.url.isBlank() || subtitle.id != "sub_$index" ||
            subtitle.format != null
        ) {
            return mainBoundLoadRejected(
                PlayerErrorKind.UNKNOWN,
                "main_bound_load_subtitle_shape_unsupported",
                "Bound main load rejected: sidecar subtitle shape cannot be " +
                    "named/typed as shipped (sub_<index> id, url-derived type).",
            )
        }
    }
    return MainBoundLoadPlan.Accepted(
        MainBoundLoadSource(
            url = url,
            containerName = request.container.name,
            isM3u8 = request.container == PlayerContainer.HLS,
            headers = request.headers,
            responseHeaders = request.responseHeaders,
            isLive = request.isLive,
            isOffline = isLocalUrl,
            subtitles = request.externalSubtitles.map { subtitle ->
                MainBoundLoadSubtitle(
                    url = subtitle.url,
                    language = subtitle.language ?: "",
                    label = subtitle.label ?: subtitle.language ?: "",
                    headers = subtitle.headers,
                )
            },
            startPositionMs = if (request.isLive) {
                0L
            } else {
                request.startPositionMs.coerceAtLeast(0L)
            },
        ),
    )
}

/**
 * S3b-load descriptor: one ViewModel load, mirrored verbatim for the
 * common [PlaybackRequest] description. This mirror is descriptive,
 * not reconstructive: the platform source the handler closes over
 * stays authoritative, because fields the preparation path needs
 * (info-hash, addon identity, trackers, sequential/deferred-seek
 * policy, audio-track descriptors) have no common shape yet. [drmScheme]
 * is the raw provider string, carried exactly as received.
 */
internal data class MainLoadDescriptor(
    val url: String,
    val containerName: String = "AUTO",
    val headers: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val manifestContent: String? = null,
    val isLive: Boolean = false,
    val isLocalFile: Boolean = false,
    val drmScheme: String? = null,
    val drmLicenseUrl: String? = null,
    val drmHeaders: Map<String, String> = emptyMap(),
    val drmClearKeys: Map<String, String> = emptyMap(),
    val subtitles: List<MainLoadSubtitleDescriptor> = emptyList(),
    val startPositionMs: Long = 0L,
)

/** One sidecar subtitle in a [MainLoadDescriptor], mirrored verbatim. */
internal data class MainLoadSubtitleDescriptor(
    val url: String,
    val language: String? = null,
    val label: String? = null,
    val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * Common request description of a main load, as pure data for tests.
 * Container maps by name with AUTO for anything unknown; the DRM scheme
 * maps case-insensitively, keeping the raw string for unknown schemes.
 * Pinned shipped quirk, not fixed here: the Android preparation path
 * maps every scheme that is not widevine/playready — clearkey,
 * fairplay and unknown strings alike — to the ClearKey UUID, so a
 * fairplay/unknown source reaches the engine as ClearKey today. The
 * mirror reports the scheme honestly; changing the engine mapping is
 * a product decision, not a contract refactor. Subtitle ids are the
 * ViewModel's own option ids (`sub_<index>` over the merged list), so
 * contract state and the sheet keep naming the same tracks. Autoplay
 * is always true: the funnel unconditionally sets playWhenReady.
 */
internal fun mainLoadRequest(descriptor: MainLoadDescriptor): PlaybackRequest =
    PlaybackRequest(
        url = descriptor.url,
        container = PlayerContainer.entries
            .firstOrNull { it.name == descriptor.containerName }
            ?: PlayerContainer.AUTO,
        headers = descriptor.headers,
        responseHeaders = descriptor.responseHeaders,
        manifestContent = descriptor.manifestContent,
        isLive = descriptor.isLive,
        isLocalFile = descriptor.isLocalFile,
        drm = descriptor.drmScheme?.let { raw ->
            val scheme = when (raw.lowercase()) {
                "widevine" -> DrmScheme.WIDEVINE
                "playready" -> DrmScheme.PLAYREADY
                "clearkey" -> DrmScheme.CLEARKEY
                "fairplay" -> DrmScheme.FAIRPLAY
                else -> DrmScheme.UNKNOWN
            }
            PlayerDrm(
                scheme = scheme,
                licenseUrl = descriptor.drmLicenseUrl,
                headers = descriptor.drmHeaders,
                clearKeys = descriptor.drmClearKeys,
                rawScheme = if (scheme == DrmScheme.UNKNOWN) raw else null,
            )
        },
        externalSubtitles = descriptor.subtitles.mapIndexed { index, sub ->
            ExternalSubtitle(
                id = "sub_$index",
                url = sub.url,
                language = sub.language,
                label = sub.label,
                format = sub.mimeType,
                headers = sub.headers,
            )
        },
        startPositionMs = descriptor.startPositionMs.coerceAtLeast(0L),
        autoPlay = true,
    )

/**
 * Deferred-seek need, as pure data for tests, pinned branch-for-branch
 * against the funnel's historical classification: sequential,
 * torrent/P2P and addon-on-either defer the resume seek until the
 * source can seek — except loopback, which seeks immediately, and
 * live, which never defers. Pinned redundancy, kept verbatim: the
 * addon term is a subset of the sequential/torrent terms, so it never
 * changes the result today; it stays because the classification reads
 * as the policy was written, and removing it is not this slice's call.
 * The inputs themselves are computed by the ViewModel exactly as
 * before — including the shipped divergence that the funnel's
 * sequential check reads the raw source URL/offline flag while source
 * preparation re-checks the cleaned URL/downloaded state.
 */
internal fun mainLoadNeedsDeferredSeek(
    isCurrentLiveStream: Boolean,
    isSequential: Boolean,
    isTorrentOrP2p: Boolean,
    isAddon: Boolean,
    isLoopback: Boolean,
): Boolean {
    val isAddonRequiringDeferredSeek = isAddon && (isTorrentOrP2p || isSequential)
    return !isCurrentLiveStream &&
        (isSequential || isTorrentOrP2p || isAddonRequiringDeferredSeek) &&
        !isLoopback
}

/** Final engine load dispatch, as pure data for tests. */
internal sealed interface MainLoadDispatchPlan {
    /** Park the resume position; load from the start, seek when ready. */
    data class DeferredSeek(val positionMs: Long) : MainLoadDispatchPlan

    /** Load directly at the resume position. */
    data class StartAt(val positionMs: Long) : MainLoadDispatchPlan

    /** Load from the beginning (or live edge), no resume position. */
    data object ResetPosition : MainLoadDispatchPlan
}

/**
 * Load dispatch parity, pinned: a positive resume position on a
 * non-live stream either defers or starts at the position; null, zero
 * and negative positions — and every live load, whatever position was
 * asked for — reset. Prepare and playWhenReady follow every branch,
 * as they always have.
 */
internal fun mainLoadDispatchPlan(
    seekToPosition: Long?,
    isCurrentLiveStream: Boolean,
    needsDeferredSeek: Boolean,
): MainLoadDispatchPlan =
    if (seekToPosition != null && seekToPosition > 0L && !isCurrentLiveStream) {
        if (needsDeferredSeek) {
            MainLoadDispatchPlan.DeferredSeek(seekToPosition)
        } else {
            MainLoadDispatchPlan.StartAt(seekToPosition)
        }
    } else {
        MainLoadDispatchPlan.ResetPosition
    }

/**
 * S3c descriptor: one ViewModel audio option, mirrored verbatim (id,
 * label, language, iso code, indices, auto/selected flags). [isoCode] is
 * carried exactly as the ViewModel option holds it — including the
 * historical default where the Auto option's iso code is "en", which is
 * why selecting Auto has always routed to the preferred-language path.
 * S3c pins that behaviour; changing it is a product decision, not a
 * contract refactor.
 */
internal data class MainAudioTrackDescriptor(
    val id: String,
    val label: String,
    val language: String? = null,
    val isoCode: String = "und",
    val isSelected: Boolean = false,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isAuto: Boolean = false,
)

/** S3c descriptor: one ViewModel quality option, mirrored verbatim. */
internal data class MainQualityDescriptor(
    val id: String,
    val label: String,
    val height: Int? = null,
    val bitrate: Int? = null,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isAuto: Boolean = false,
    val isServerSwitch: Boolean = false,
)

/** Track-group shape the pure plans validate indices against. */
internal data class MainTrackGroupShape(
    val isAudio: Boolean,
    val isVideo: Boolean,
    val length: Int,
    val isText: Boolean = false,
    /** Per-track renderer support, for the subtitle unsupported check. */
    val trackSupported: List<Boolean> = emptyList(),
    /** Per-track sample MIME type, for the subtitle format check. */
    val trackMimeTypes: List<String?> = emptyList(),
)

internal fun ExoPlayer.mainTrackGroupShapes(): List<MainTrackGroupShape> =
    currentTracks.groups.map { group ->
        MainTrackGroupShape(
            isAudio = group.type == C.TRACK_TYPE_AUDIO,
            isVideo = group.type == C.TRACK_TYPE_VIDEO,
            length = group.length,
            isText = group.type == C.TRACK_TYPE_TEXT,
            trackSupported = (0 until group.length).map { group.isTrackSupported(it) },
            trackMimeTypes = (0 until group.length).map {
                group.getTrackFormat(it).sampleMimeType
            },
        )
    }

/** Final audio engine operation, as pure data for tests. */
internal sealed interface MainAudioPlan {
    /** Override to one track; [preferredLanguage] set only when non-null. */
    data class Override(
        val groupIndex: Int,
        val trackIndex: Int,
        val preferredLanguage: String?,
    ) : MainAudioPlan

    /** Clear overrides, prefer [isoCode], re-enable the audio type. */
    data class PreferredLanguage(val isoCode: String) : MainAudioPlan

    /** Clear overrides and the preferred language (auto/reset). */
    data object ClearAuto : MainAudioPlan

    data object NoOp : MainAudioPlan
}

/**
 * Audio selection parity, pinned: a valid in-stream index wins (audio
 * type checked, as the ViewModel always checked it); otherwise a usable
 * iso code falls back to preferred-language; otherwise auto clear. The
 * Auto option reaches the language branch today because its iso code
 * defaults to "en" — see [MainAudioTrackDescriptor].
 */
internal fun mainAudioTrackPlan(
    descriptor: MainAudioTrackDescriptor,
    groups: List<MainTrackGroupShape>,
): MainAudioPlan {
    if (!descriptor.isAuto && descriptor.groupIndex >= 0 && descriptor.trackIndex >= 0) {
        val group = groups.getOrNull(descriptor.groupIndex)
        if (group != null && group.isAudio && descriptor.trackIndex < group.length) {
            return MainAudioPlan.Override(
                descriptor.groupIndex,
                descriptor.trackIndex,
                descriptor.language,
            )
        }
    }
    val iso = descriptor.isoCode
    if (iso.isNotBlank() && iso != "und" && iso != "auto") {
        return MainAudioPlan.PreferredLanguage(iso)
    }
    return MainAudioPlan.ClearAuto
}

/** `selectAudioLanguage` engine parity: auto/blank clears, else prefer. */
internal fun mainAudioLanguagePlan(isoCode: String): MainAudioPlan =
    if (isoCode.equals("auto", ignoreCase = true) || isoCode.isBlank()) {
        MainAudioPlan.ClearAuto
    } else {
        MainAudioPlan.PreferredLanguage(isoCode)
    }

/** Final quality engine operation, as pure data for tests. */
internal sealed interface MainQualityPlan {
    /** ViewModel entry: switch servers; never an engine operation. */
    data object ServerSwitch : MainQualityPlan

    /** Clear video size constraints and video overrides (auto/stale). */
    data object ClearVideo : MainQualityPlan

    data class Override(val groupIndex: Int, val trackIndex: Int) : MainQualityPlan

    /** Height window: max [height], min height-100 floored at 0. */
    data class HeightConstraint(val height: Int, val minHeight: Int) : MainQualityPlan

    /** Historical shape with no branch (one index set, no height). */
    data object NoOp : MainQualityPlan
}

/**
 * Quality selection parity, pinned branch for branch against the
 * ViewModel's historical `applyQuality`: server-switch first, then
 * auto (or index-less height-less) clear, then index override with a
 * stale index degrading to clear — note the historical code did not
 * type-check the group here, unlike audio, and S3c keeps that — then
 * the height window, else no engine operation at all.
 */
internal fun mainQualityPlan(
    descriptor: MainQualityDescriptor,
    groups: List<MainTrackGroupShape>,
): MainQualityPlan {
    if (descriptor.isServerSwitch) return MainQualityPlan.ServerSwitch
    if (descriptor.isAuto ||
        (descriptor.groupIndex < 0 && descriptor.trackIndex < 0 && descriptor.height == null)
    ) {
        return MainQualityPlan.ClearVideo
    }
    if (descriptor.groupIndex >= 0 && descriptor.trackIndex >= 0) {
        val group = groups.getOrNull(descriptor.groupIndex)
        return if (group != null && descriptor.trackIndex < group.length) {
            MainQualityPlan.Override(descriptor.groupIndex, descriptor.trackIndex)
        } else {
            MainQualityPlan.ClearVideo
        }
    }
    val height = descriptor.height
    if (height != null) {
        return MainQualityPlan.HeightConstraint(height, (height - 100).coerceAtLeast(0))
    }
    return MainQualityPlan.NoOp
}

/** Execute an audio plan on [engine]; the single dispatch site. */
internal fun executeMainAudioPlan(engine: ExoPlayer, plan: MainAudioPlan) {
    when (plan) {
        is MainAudioPlan.Override -> {
            val group = engine.currentTracks.groups.getOrNull(plan.groupIndex) ?: return
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setOverrideForType(
                    TrackSelectionOverride(group.mediaTrackGroup, listOf(plan.trackIndex)),
                )
                .apply {
                    plan.preferredLanguage?.let { setPreferredAudioLanguage(it) }
                }
                .build()
        }
        is MainAudioPlan.PreferredLanguage -> {
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setPreferredAudioLanguage(plan.isoCode)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .build()
        }
        MainAudioPlan.ClearAuto -> {
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .setPreferredAudioLanguage(null)
                .build()
        }
        MainAudioPlan.NoOp -> Unit
    }
}

/** Execute a quality plan on [engine]; the single dispatch site. */
internal fun executeMainQualityPlan(engine: ExoPlayer, plan: MainQualityPlan) {
    when (plan) {
        MainQualityPlan.ServerSwitch, MainQualityPlan.NoOp -> Unit
        MainQualityPlan.ClearVideo -> {
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearVideoSizeConstraints()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .build()
        }
        is MainQualityPlan.Override -> {
            val group = engine.currentTracks.groups.getOrNull(plan.groupIndex)
            engine.trackSelectionParameters = if (group != null) {
                engine.trackSelectionParameters
                    .buildUpon()
                    .clearVideoSizeConstraints()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setOverrideForType(
                        TrackSelectionOverride(group.mediaTrackGroup, listOf(plan.trackIndex)),
                    )
                    .build()
            } else {
                // Group vanished between plan and execute: same stale
                // degradation the historical code had, clear to auto.
                engine.trackSelectionParameters
                    .buildUpon()
                    .clearVideoSizeConstraints()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .build()
            }
        }
        is MainQualityPlan.HeightConstraint -> {
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setMaxVideoSize(Int.MAX_VALUE, plan.height)
                .setMinVideoSize(0, plan.minHeight)
                .build()
        }
    }
}

/**
 * S3d descriptor: one ViewModel subtitle option, mirrored verbatim (id,
 * label, language, off/url shape, embedded indices parsed from the id
 * exactly as the ViewModel always parsed them). Headers are deliberately
 * not carried: cue fetching is ViewModel policy, and contract state has
 * no use for them.
 */
internal data class MainSubtitleDescriptor(
    val id: String,
    val label: String,
    val language: String? = null,
    val isOff: Boolean = false,
    /** True for provider/external sidecar options (non-blank url). */
    val hasUrl: Boolean = false,
    val groupIndex: Int? = null,
    val trackIndex: Int? = null,
)

/**
 * Embedded index parsing parity, pinned: the historical code split the
 * option id on "_" and read parts 1 and 2, so "embedded_2_1" is group 2
 * track 1, a non-embedded id like "en_1" yields group 1 and no track,
 * and "embedded_-1_0" yields group -1 (generated embedded ids never do
 * this; the plan models the historical crash path for it). S3d keeps
 * the parse, quirks included.
 */
internal fun parseMainEmbeddedSubtitleIndices(id: String): Pair<Int?, Int?> {
    val parts = id.split("_")
    return parts.getOrNull(1)?.toIntOrNull() to parts.getOrNull(2)?.toIntOrNull()
}

/** Contract subtitle list from mirrored descriptors, as pure data. */
internal fun mainSubtitleStateTracks(
    descriptors: List<MainSubtitleDescriptor>,
    selectedSubtitleId: String?,
): List<PlayerSubtitleTrack> = descriptors
    .filter { !it.isOff }
    .map { descriptor ->
        PlayerSubtitleTrack(
            id = descriptor.id,
            label = descriptor.label,
            language = descriptor.language,
            origin = if (descriptor.hasUrl) {
                SubtitleOrigin.EXTERNAL
            } else {
                SubtitleOrigin.EMBEDDED
            },
            isSelected = descriptor.id == selectedSubtitleId,
        )
    }

/**
 * Selected id for contract state: Off (and no selection) is null; any
 * other id is mirrored even when it is absent from the option list,
 * which previous-selection restore can legitimately produce.
 */
internal fun mainSelectedSubtitleId(selectedSubtitleId: String?): String? =
    selectedSubtitleId?.takeIf { it != "off" }

/**
 * Delay mirror, pinned shipped quirk: the ViewModel offset is added to
 * the playback position before cue lookup, so a positive "+250 ms" UI
 * offset shows cues earlier — the opposite sign of this contract's
 * "positive delays subtitles" reading, and it only ever applied to the
 * external cue engine, never to embedded native cues. S3d mirrors the
 * offset verbatim so state matches the sheet the user sees; flipping
 * the sign (or applying it to embedded tracks) is a product decision
 * for the owner, not a contract refactor.
 */
internal fun mainSubtitleDelayMirrorMs(viewModelOffsetMs: Long): Long = viewModelOffsetMs

/** Final subtitle engine operation, as pure data for tests. */
internal sealed interface MainSubtitlePlan {
    /** Clear text overrides and disable the text type (off / external). */
    data object DisableText : MainSubtitlePlan

    /**
     * Override to one embedded track. [fallbackLanguage] is used only
     * if applying the override throws, as the historical code fell
     * through to the preferred-language dispatch in that case.
     */
    data class Override(
        val groupIndex: Int,
        val trackIndex: Int,
        val fallbackLanguage: String?,
    ) : MainSubtitlePlan

    /**
     * Clear overrides, enable the text type and prefer [language]. A
     * null language sets no preference, leaving any previous preferred
     * text language in place — historical behaviour, kept.
     */
    data class PreferredLanguage(val language: String?) : MainSubtitlePlan

    /**
     * Embedded format the player cannot render (unsupported track, PGS
     * or VobSub): no engine operation at all. The ViewModel still marks
     * the option selected and toasts; the previous text parameters stay
     * exactly as they were.
     */
    data class Unsupported(val mimeType: String) : MainSubtitlePlan

    /**
     * Negative index reaching the historical unchecked access
     * (`groups[gIdx]` / `getTrackFormat(tIdx)` threw, the ViewModel
     * caught it and toasted failure). Modelled as data so the contract
     * dispatch does not throw; no engine operation, same end state.
     */
    data class InvalidIndex(val groupIndex: Int, val trackIndex: Int) : MainSubtitlePlan
}

/** What a subtitle dispatch actually did, for the ViewModel's toasts. */
internal sealed interface MainSubtitleOutcome {
    data object Disabled : MainSubtitleOutcome
    data object OverrideApplied : MainSubtitleOutcome
    data object PreferredApplied : MainSubtitleOutcome
    data class Unsupported(val mimeType: String) : MainSubtitleOutcome

    /** Override threw; the preferred-language fallback ran instead. */
    data class OverrideFailedFallback(val cause: Throwable) : MainSubtitleOutcome

    /** Negative index; historically an exception and a failure toast. */
    data class InvalidIndex(val groupIndex: Int, val trackIndex: Int) : MainSubtitleOutcome
    data object NoOp : MainSubtitleOutcome
}

/**
 * Subtitle selection parity, pinned branch for branch against the
 * ViewModel's historical `selectSubtitle`: off and external sidecar
 * options disable the internal text type (external cues render through
 * the ViewModel cue engine); a url-less option is embedded, resolved
 * by parsed indices with type and bounds checks, refused untouched
 * when unsupported/PGS/VobSub, and otherwise overridden; every other
 * embedded shape (unparseable or stale indices, wrong group type)
 * falls back to preferred-language. The historical bounds check was
 * only `groupIndex < groups.size` / `trackIndex < group.length`, so a
 * negative index reached an unchecked access and threw; that shape is
 * [MainSubtitlePlan.InvalidIndex] here, in the same branch order
 * (stale group or wrong group type still falls back first).
 */
internal fun mainSubtitlePlan(
    descriptor: MainSubtitleDescriptor,
    groups: List<MainTrackGroupShape>,
): MainSubtitlePlan {
    if (descriptor.isOff || descriptor.hasUrl) return MainSubtitlePlan.DisableText
    val groupIndex = descriptor.groupIndex
    val trackIndex = descriptor.trackIndex
    if (groupIndex != null && trackIndex != null && groupIndex < groups.size) {
        if (groupIndex < 0) {
            return MainSubtitlePlan.InvalidIndex(groupIndex, trackIndex)
        }
        val group = groups[groupIndex]
        if (group.isText && trackIndex < group.length) {
            if (trackIndex < 0) {
                return MainSubtitlePlan.InvalidIndex(groupIndex, trackIndex)
            }
            val mime = group.trackMimeTypes.getOrNull(trackIndex) ?: ""
            val supported = group.trackSupported.getOrElse(trackIndex) { true }
            if (!supported ||
                mime.contains("pgs", ignoreCase = true) ||
                mime.contains("vobsub", ignoreCase = true)
            ) {
                return MainSubtitlePlan.Unsupported(mime)
            }
            return MainSubtitlePlan.Override(groupIndex, trackIndex, descriptor.language)
        }
    }
    return MainSubtitlePlan.PreferredLanguage(descriptor.language)
}

/**
 * Execute a subtitle plan on [engine]; the single dispatch site. The
 * historical failure shape is kept: disable and preferred-language
 * failures are swallowed (the toast still shows), and an override
 * failure falls through to the preferred-language dispatch.
 */
internal fun executeMainSubtitlePlan(
    engine: ExoPlayer,
    plan: MainSubtitlePlan,
): MainSubtitleOutcome = when (plan) {
    MainSubtitlePlan.DisableText -> {
        try {
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        } catch (_: Throwable) {
        }
        MainSubtitleOutcome.Disabled
    }
    is MainSubtitlePlan.Override -> {
        try {
            val group = engine.currentTracks.groups.getOrNull(plan.groupIndex)
                ?: throw IllegalStateException("Subtitle group vanished before dispatch.")
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(
                    TrackSelectionOverride(group.mediaTrackGroup, listOf(plan.trackIndex)),
                )
                .build()
            MainSubtitleOutcome.OverrideApplied
        } catch (t: Throwable) {
            executeMainSubtitlePlan(
                engine,
                MainSubtitlePlan.PreferredLanguage(plan.fallbackLanguage),
            )
            MainSubtitleOutcome.OverrideFailedFallback(t)
        }
    }
    is MainSubtitlePlan.PreferredLanguage -> {
        try {
            engine.trackSelectionParameters = engine.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .apply {
                    plan.language?.let { setPreferredTextLanguage(it) }
                }
                .build()
        } catch (_: Throwable) {
        }
        MainSubtitleOutcome.PreferredApplied
    }
    is MainSubtitlePlan.Unsupported -> MainSubtitleOutcome.Unsupported(plan.mimeType)
    is MainSubtitlePlan.InvalidIndex ->
        MainSubtitleOutcome.InvalidIndex(plan.groupIndex, plan.trackIndex)
}
