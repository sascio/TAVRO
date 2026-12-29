package com.tavro.player

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Deterministic in-memory [TavroPlayer] for tests and UI previews.
 *
 * No timers, no threads, no decoding: playback position only moves when a
 * test calls [advancePlaybackTime], and engine happenings (buffering, first
 * frame, errors, track discovery) are driven explicitly through the
 * `simulate*` hooks. It still enforces the real contract where that matters
 * for UI logic — DRM gating via [PlayerDrmSupport], speed/position clamping,
 * preview-cap enforcement, release semantics — so failover and hero-trailer
 * behaviour can be tested on the JVM long before either engine exists
 * behind this API.
 */
class FakeTavroPlayer(
    override val mode: PlaybackMode = PlaybackMode.MAIN,
    override val capabilities: PlayerCapabilities = DEFAULT_CAPABILITIES,
) : TavroPlayer {

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    /** Every request passed to [load], in order — for assertions. */
    val loadRequests: MutableList<PlaybackRequest> = mutableListOf()

    var isReleased: Boolean = false
        private set

    private var currentRequest: PlaybackRequest? = null
    private var previewCapFired: Boolean = false

    override fun load(request: PlaybackRequest): PlayerLoadOutcome {
        if (isReleased) {
            return PlayerLoadOutcome.Rejected(
                PlayerError(PlayerErrorKind.UNKNOWN, "Player already released."),
            )
        }
        loadRequests += request

        when (val decision = PlayerDrmSupport.evaluate(capabilities.drm, request.drm, request.container)) {
            is DrmSupportDecision.Unsupported -> {
                currentRequest = null
                _state.value = PlayerState(
                    phase = PlaybackPhase.ERROR,
                    muted = request.startMuted,
                    isLive = request.isLive,
                    error = decision.error,
                )
                _events.tryEmit(PlayerEvent.ErrorOccurred(decision.error))
                return PlayerLoadOutcome.Rejected(decision.error)
            }
            DrmSupportDecision.Supported -> Unit
        }

        currentRequest = request
        previewCapFired = false
        _state.value = PlayerState(
            phase = PlaybackPhase.LOADING,
            playWhenReady = request.autoPlay,
            positionMs = request.startPositionMs.coerceAtLeast(0L),
            isLive = request.isLive,
            isSeekable = !request.isLive,
            muted = request.startMuted,
            subtitleTracks = request.externalSubtitles.map { sub ->
                PlayerSubtitleTrack(
                    id = sub.id,
                    label = sub.label ?: sub.language ?: sub.id,
                    language = sub.language,
                    origin = SubtitleOrigin.EXTERNAL,
                )
            },
        )
        return PlayerLoadOutcome.Accepted
    }

    override fun play() {
        if (isReleased || currentRequest == null) return
        _state.update { current ->
            if (current.phase == PlaybackPhase.ERROR) current
            else current.copy(phase = PlaybackPhase.PLAYING, playWhenReady = true)
        }
    }

    override fun pause() {
        if (isReleased) return
        _state.update { current ->
            if (current.phase == PlaybackPhase.PLAYING || current.phase == PlaybackPhase.BUFFERING) {
                current.copy(phase = PlaybackPhase.PAUSED, playWhenReady = false)
            } else {
                current.copy(playWhenReady = false)
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        if (isReleased || currentRequest == null) return
        _state.update { current ->
            val max = current.durationMs ?: Long.MAX_VALUE
            current.copy(positionMs = positionMs.coerceIn(0L, max))
        }
        checkPreviewCap()
    }

    override fun seekBy(deltaMs: Long) = seekTo(_state.value.positionMs + deltaMs)

    override fun setSpeed(speed: Float) {
        if (isReleased) return
        _state.update { it.copy(speed = speed.coerceIn(MIN_SPEED, MAX_SPEED)) }
    }

    override fun setMuted(muted: Boolean) {
        if (isReleased) return
        _state.update { it.copy(muted = muted) }
    }

    override fun setVolume(volume: Float, fadeMs: Long) {
        if (isReleased) return
        // Fades are a rendering detail; the fake lands on the target value.
        _state.update { it.copy(volume = volume.coerceIn(0f, 1f)) }
    }

    override fun setAspectRatioMode(mode: PlayerAspectRatioMode) {
        if (isReleased) return
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    override fun selectAudioTrack(id: String) {
        if (isReleased) return
        _state.update { current ->
            current.copy(
                audioTracks = current.audioTracks.map { it.copy(isSelected = it.id == id) },
            )
        }
    }

    override fun selectSubtitleTrack(id: String?) {
        if (isReleased) return
        _state.update { current ->
            current.copy(
                selectedSubtitleId = id,
                subtitleTracks = current.subtitleTracks.map { it.copy(isSelected = it.id == id) },
            )
        }
    }

    override fun addExternalSubtitle(subtitle: ExternalSubtitle, select: Boolean) {
        if (isReleased) return
        val track = PlayerSubtitleTrack(
            id = subtitle.id,
            label = subtitle.label ?: subtitle.language ?: subtitle.id,
            language = subtitle.language,
            origin = SubtitleOrigin.EXTERNAL,
            isSelected = select,
        )
        _state.update { current ->
            val tracks = current.subtitleTracks
                .filterNot { it.id == subtitle.id }
                .map { if (select) it.copy(isSelected = false) else it } + track
            current.copy(
                subtitleTracks = tracks,
                selectedSubtitleId = if (select) subtitle.id else current.selectedSubtitleId,
            )
        }
        _events.tryEmit(PlayerEvent.TracksChanged)
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        if (isReleased) return
        _state.update { it.copy(subtitleDelayMs = delayMs) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        if (isReleased) return
        lastSubtitleStyle = style
    }

    /** Last style passed to [setSubtitleStyle], for assertions. */
    var lastSubtitleStyle: SubtitleStyle? = null
        private set

    override fun selectQuality(id: String) {
        if (isReleased) return
        _state.update { current ->
            current.copy(
                qualities = current.qualities.map { it.copy(isSelected = it.id == id) },
            )
        }
    }

    override fun setDialogueBoost(level: DialogueBoostLevel) {
        if (isReleased || !capabilities.dialogueBoost) return
        dialogueBoostLevel = level
    }

    var dialogueBoostLevel: DialogueBoostLevel = DialogueBoostLevel.OFF
        private set

    override fun setNightModeDrc(enabled: Boolean) {
        if (isReleased || !capabilities.nightModeDrc) return
        nightModeDrcEnabled = enabled
    }

    var nightModeDrcEnabled: Boolean = false
        private set

    override fun setDecoderMode(mode: PlayerDecoderMode) {
        if (isReleased || !capabilities.decoderModeSelection) return
        decoderMode = mode
    }

    var decoderMode: PlayerDecoderMode = PlayerDecoderMode.AUTO
        private set

    override fun requestPictureInPicture(): Boolean {
        if (isReleased || !capabilities.pictureInPicture || currentRequest == null) return false
        _state.update { it.copy(isInPictureInPicture = true) }
        _events.tryEmit(PlayerEvent.PictureInPictureChanged(true))
        return true
    }

    override fun stop() {
        if (isReleased) return
        currentRequest = null
        previewCapFired = false
        _state.value = PlayerState()
    }

    override fun release() {
        if (isReleased) return
        isReleased = true
        currentRequest = null
        _state.value = PlayerState()
    }

    // -- Test hooks: drive the engine side deterministically. -------------

    /** Engine finished loading; duration known, playback follows autoplay. */
    fun simulateReady(durationMs: Long?, videoWidth: Int? = null, videoHeight: Int? = null) {
        _state.update { current ->
            current.copy(
                phase = if (current.playWhenReady) PlaybackPhase.PLAYING else PlaybackPhase.PAUSED,
                durationMs = durationMs,
                isSeekable = durationMs != null && !current.isLive,
                videoWidth = videoWidth ?: current.videoWidth,
                videoHeight = videoHeight ?: current.videoHeight,
            )
        }
    }

    fun simulateBuffering() {
        _state.update { it.copy(phase = PlaybackPhase.BUFFERING) }
    }

    fun simulateFirstFrame() {
        if (_state.value.firstFrameRendered) return
        _state.update { it.copy(firstFrameRendered = true) }
        _events.tryEmit(PlayerEvent.FirstFrameRendered)
    }

    fun simulateTracks(
        audioTracks: List<PlayerAudioTrack> = _state.value.audioTracks,
        subtitleTracks: List<PlayerSubtitleTrack> = _state.value.subtitleTracks,
        qualities: List<PlayerVideoQuality> = _state.value.qualities,
    ) {
        _state.update {
            it.copy(audioTracks = audioTracks, subtitleTracks = subtitleTracks, qualities = qualities)
        }
        _events.tryEmit(PlayerEvent.TracksChanged)
    }

    fun simulateError(error: PlayerError) {
        _state.update { it.copy(phase = PlaybackPhase.ERROR, error = error) }
        _events.tryEmit(PlayerEvent.ErrorOccurred(error))
    }

    fun simulateEnded() {
        _state.update { current ->
            current.copy(
                phase = PlaybackPhase.ENDED,
                playWhenReady = false,
                positionMs = current.durationMs ?: current.positionMs,
            )
        }
        _events.tryEmit(PlayerEvent.Ended)
    }

    /**
     * Advance the playback clock. Only moves while actually playing, scaled
     * by speed; reaching the duration ends playback, reaching the preview
     * cap pauses with [PlayerEvent.PreviewCapReached].
     */
    fun advancePlaybackTime(elapsedMs: Long) {
        val current = _state.value
        if (isReleased || current.phase != PlaybackPhase.PLAYING || elapsedMs <= 0) return
        val advanced = current.positionMs + (elapsedMs * current.speed).toLong()
        val duration = current.durationMs
        if (duration != null && advanced >= duration) {
            _state.update { it.copy(positionMs = duration) }
            simulateEnded()
            return
        }
        _state.update { it.copy(positionMs = advanced) }
        checkPreviewCap()
    }

    private fun checkPreviewCap() {
        val cap = currentRequest?.previewCapMs ?: return
        if (previewCapFired) return
        if (_state.value.positionMs >= cap) {
            previewCapFired = true
            _state.update {
                it.copy(phase = PlaybackPhase.PAUSED, playWhenReady = false, positionMs = cap)
            }
            _events.tryEmit(PlayerEvent.PreviewCapReached)
        }
    }

    companion object {
        const val MIN_SPEED: Float = 0.25f
        const val MAX_SPEED: Float = 3.0f

        /** Full-featured defaults so UI tests opt out, not in. */
        val DEFAULT_CAPABILITIES: PlayerCapabilities = PlayerCapabilities(
            pictureInPicture = true,
            dialogueBoost = true,
            nightModeDrc = true,
            decoderModeSelection = true,
            subtitleStyling = true,
            separateAudioStream = true,
            drm = DrmCapabilities(
                widevine = true,
                playReady = true,
                fairPlay = false,
                clearKeyLocalKeys = true,
                clearKeyLicenseUrl = true,
                clearKeyInHls = true,
            ),
        )
    }
}

/**
 * Player that accepts everything and does nothing — for previews and for
 * surfaces whose engine is not wired yet. State never leaves idle, so UI
 * bound to it renders its artwork/loading state.
 */
class NoOpTavroPlayer(
    override val mode: PlaybackMode = PlaybackMode.MAIN,
) : TavroPlayer {
    override val capabilities: PlayerCapabilities = PlayerCapabilities(
        pictureInPicture = false,
        dialogueBoost = false,
        nightModeDrc = false,
        decoderModeSelection = false,
        subtitleStyling = false,
        separateAudioStream = false,
        drm = DrmCapabilities.NONE,
    )
    override val state: StateFlow<PlayerState> = MutableStateFlow(PlayerState()).asStateFlow()
    override val events: SharedFlow<PlayerEvent> =
        MutableSharedFlow<PlayerEvent>().asSharedFlow()

    override fun load(request: PlaybackRequest): PlayerLoadOutcome = PlayerLoadOutcome.Accepted
    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun seekBy(deltaMs: Long) = Unit
    override fun setSpeed(speed: Float) = Unit
    override fun setMuted(muted: Boolean) = Unit
    override fun setVolume(volume: Float, fadeMs: Long) = Unit
    override fun setAspectRatioMode(mode: PlayerAspectRatioMode) = Unit
    override fun selectAudioTrack(id: String) = Unit
    override fun selectSubtitleTrack(id: String?) = Unit
    override fun addExternalSubtitle(subtitle: ExternalSubtitle, select: Boolean) = Unit
    override fun setSubtitleDelayMs(delayMs: Long) = Unit
    override fun setSubtitleStyle(style: SubtitleStyle) = Unit
    override fun selectQuality(id: String) = Unit
    override fun setDialogueBoost(level: DialogueBoostLevel) = Unit
    override fun setNightModeDrc(enabled: Boolean) = Unit
    override fun setDecoderMode(mode: PlayerDecoderMode) = Unit
    override fun requestPictureInPicture(): Boolean = false
    override fun stop() = Unit
    override fun release() = Unit
}
