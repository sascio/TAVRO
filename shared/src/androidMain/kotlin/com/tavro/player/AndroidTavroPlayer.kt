@file:OptIn(UnstableApi::class)

package com.tavro.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// Android player slice 1 (sascio). Compile/device UNVERIFIED — staging draft.
// @file:OptIn(UnstableApi) above: DefaultMediaSourceFactory /
// MergingMediaSource / DefaultLoadControl.Builder are @UnstableApi in
// Media3 1.5.0 (same opt-in :app hero surfaces carry); without it this
// file does not compile.
// Hero modes first (HERO_HOME / HERO_DETAILS / AMBIENT): muted autoplay,
// adaptive video+audio pair, fast start, preview cap, tap-to-mute via
// setMuted/toggleMuted. MAIN mode gets the same engine core, but PiP,
// dialogue boost, night mode, decoder selection, subtitle styling/tracks,
// quality selection and DRM are NOT wired in this slice and capabilities
// say so honestly (all false / DrmCapabilities.NONE) so the DRM gate
// rejects DRM sources synchronously instead of failing mid-load.
// Media3 types never leave androidMain. App-side internals that cannot be
// imported here (YoutubeChunkedDataSourceFactory, sequential stream,
// disguised HLS, ffmpeg decoder) stay in :app; the chunked-transfer hint
// is served only if the caller injects a data-source factory provider.

/**
 * Android factory. [context] should be the application context.
 * [dataSourceFactoryProvider] receives the request headers and may return
 * a custom factory (e.g. :app's chunked YouTube factory once :app can see
 * :shared); null = plain HTTP data source with headers applied here.
 */
class AndroidTavroPlayerFactory(
    private val context: Context,
    private val dataSourceFactoryProvider: ((Map<String, String>) -> DataSource.Factory)? = null,
) : TavroPlayerFactory {
    override fun create(mode: PlaybackMode): TavroPlayer =
        AndroidTavroPlayer(context.applicationContext, mode, dataSourceFactoryProvider)
}

class AndroidTavroPlayer internal constructor(
    private val appContext: Context,
    override val mode: PlaybackMode,
    private val dataSourceFactoryProvider: ((Map<String, String>) -> DataSource.Factory)?,
) : TavroPlayer {

    override val capabilities: PlayerCapabilities = PlayerCapabilities(
        pictureInPicture = false,
        dialogueBoost = false,
        nightModeDrc = false,
        decoderModeSelection = false,
        subtitleStyling = false,
        separateAudioStream = true,
        drm = DrmCapabilities.NONE,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 16)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    // All ExoPlayer access is marshalled to the main thread; fields below
    // are main-thread only except @Volatile release flag.
    private var exo: ExoPlayer? = null
    private var attachedView: TextureView? = null
    private var currentRequest: PlaybackRequest? = null
    private var previewCapFired = false
    private var firstFrameFired = false
    private var explicitMute = false
    private var fadeRunnable: Runnable? = null
    private var lastVideoSize: VideoSize? = null
    @Volatile private var released = false

    private val previewCapPoll = object : Runnable {
        override fun run() {
            val player = exo ?: return
            val cap = currentRequest?.previewCapMs ?: return
            if (!previewCapFired && player.currentPosition >= cap) {
                previewCapFired = true
                player.pause()
                publish()
                _events.tryEmit(PlayerEvent.PreviewCapReached)
                return
            }
            if (!released) mainHandler.postDelayed(this, PREVIEW_CAP_POLL_MS)
        }
    }

    private val listener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            if (!firstFrameFired) {
                firstFrameFired = true
                _state.update { it.copy(firstFrameRendered = true) }
                _events.tryEmit(PlayerEvent.FirstFrameRendered)
            }
            publish()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            lastVideoSize = videoSize
            _state.update {
                it.copy(
                    videoWidth = videoSize.width.takeIf { w -> w > 0 },
                    videoHeight = videoSize.height.takeIf { h -> h > 0 },
                )
            }
            onVideoSizeChangedCallback?.invoke(videoSize)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                publish()
                _events.tryEmit(PlayerEvent.Ended)
            } else {
                publish()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) = publish()

        override fun onPlayerError(error: PlaybackException) {
            val httpStatus = generateSequence<Throwable>(error) { it.cause }
                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull()?.responseCode
            val mapped = mapPlaybackError(
                error.errorCode, error.errorCodeName, error.message, httpStatus,
            )
            _state.update { it.copy(phase = PlaybackPhase.ERROR, error = mapped) }
            _events.tryEmit(PlayerEvent.ErrorOccurred(mapped))
        }
    }

    /** Surface-binding hook for PlayerSurface.android (centre-crop transform). */
    internal var onVideoSizeChangedCallback: ((VideoSize) -> Unit)? = null

    /** Last known video size, for a surface attaching after it was reported. */
    internal fun currentVideoSize(): VideoSize? = lastVideoSize

    internal fun attachTextureView(view: TextureView) {
        runOnMain {
            if (released) return@runOnMain
            attachedView = view
            exo?.setVideoTextureView(view)
        }
    }

    internal fun detachTextureView(view: TextureView) {
        runOnMain {
            if (attachedView === view) attachedView = null
            exo?.clearVideoTextureView(view)
        }
    }

    override fun load(request: PlaybackRequest): PlayerLoadOutcome {
        if (released) {
            return PlayerLoadOutcome.Rejected(
                PlayerError(PlayerErrorKind.UNKNOWN, "Player already released")
            )
        }
        // Synchronous DRM gate, same as iOS engine: capabilities declare no
        // DRM in this slice, so DRM sources fail fast for failover.
        val decision = PlayerDrmSupport.evaluate(capabilities.drm, request.drm, request.container)
        if (decision is DrmSupportDecision.Unsupported) {
            // iOS parity: a rejected load stops the previous source, so the
            // old video/audio never keeps playing behind the error state.
            runOnMain {
                mainHandler.removeCallbacks(previewCapPoll)
                cancelFade()
                currentRequest = null
                previewCapFired = false
                firstFrameFired = false
                exo?.stop()
                exo?.clearMediaItems()
            }
            _state.value = PlayerState(
                phase = PlaybackPhase.ERROR,
                muted = request.startMuted,
                isLive = request.isLive,
                error = decision.error,
            )
            _events.tryEmit(PlayerEvent.ErrorOccurred(decision.error))
            return PlayerLoadOutcome.Rejected(decision.error)
        }
        runOnMain {
            if (released) return@runOnMain
            val player = ensureExo(request.bufferingProfile)
            currentRequest = request
            previewCapFired = false
            firstFrameFired = false
            mainHandler.removeCallbacks(previewCapPoll)
            cancelFade()

            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory(request))
            val audioUrl = request.audioUrl
            if (!audioUrl.isNullOrBlank()) {
                val videoSource = mediaSourceFactory.createMediaSource(mediaItem(request))
                val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(audioUrl))
                player.setMediaSource(MergingMediaSource(videoSource, audioSource))
            } else {
                player.setMediaSource(
                    mediaSourceFactory.createMediaSource(mediaItem(request))
                )
            }
            player.repeatMode = Player.REPEAT_MODE_OFF
            // iOS parity: an explicit setMuted since the last load wins
            // over startMuted once, then is consumed.
            val effectiveMuted = if (explicitMute) _state.value.muted else request.startMuted
            explicitMute = false
            _state.update {
                it.copy(
                    phase = PlaybackPhase.LOADING,
                    muted = effectiveMuted,
                    firstFrameRendered = false,
                    error = null,
                    positionMs = request.startPositionMs,
                    durationMs = null,
                    isLive = request.isLive,
                )
            }
            applyVolume(player)
            player.prepare()
            if (request.startPositionMs > 0) player.seekTo(request.startPositionMs)
            player.playWhenReady = request.autoPlay
            if (request.previewCapMs != null) {
                mainHandler.postDelayed(previewCapPoll, PREVIEW_CAP_POLL_MS)
            }
            publish()
        }
        return PlayerLoadOutcome.Accepted
    }

    override fun play() = runOnMain { exo?.play(); publish() }

    override fun pause() = runOnMain { exo?.pause(); publish() }

    override fun seekTo(positionMs: Long) = runOnMain {
        val player = exo ?: return@runOnMain
        val duration = player.duration
        val clamped = if (duration != C.TIME_UNSET && duration > 0) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        player.seekTo(clamped)
        publish()
    }

    override fun seekBy(deltaMs: Long) = runOnMain {
        val player = exo ?: return@runOnMain
        seekTo(player.currentPosition + deltaMs)
    }

    override fun setSpeed(speed: Float) = runOnMain {
        val clamped = speed.coerceIn(0.25f, 3f)
        exo?.setPlaybackSpeed(clamped)
        _state.update { it.copy(speed = clamped) }
    }

    override fun setMuted(muted: Boolean) = runOnMain {
        explicitMute = true
        _state.update { it.copy(muted = muted) }
        exo?.let { applyVolume(it) }
    }

    override fun setVolume(volume: Float, fadeMs: Long) = runOnMain {
        val target = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = target) }
        val player = exo ?: return@runOnMain
        if (fadeMs <= 0 || _state.value.muted) {
            applyVolume(player)
            return@runOnMain
        }
        // Ambient fade: linear steps on the main handler (mirrors the
        // app AmbientBackdropPlayer fade behaviour, simplified).
        cancelFade()
        val start = player.volume
        val steps = (fadeMs / FADE_STEP_MS).coerceAtLeast(1L).toInt()
        var step = 0
        val fade = object : Runnable {
            override fun run() {
                if (released || _state.value.muted) return
                step++
                val fraction = step.toFloat() / steps
                player.volume = (start + (target - start) * fraction).coerceIn(0f, 1f)
                if (step < steps) mainHandler.postDelayed(this, FADE_STEP_MS)
            }
        }
        fadeRunnable = fade
        mainHandler.post(fade)
    }

    private fun cancelFade() {
        fadeRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeRunnable = null
    }

    override fun setAspectRatioMode(mode: PlayerAspectRatioMode) {
        // Surface transform owns aspect in this slice (centre-crop, hero
        // behaviour); MAIN aspect modes land with the PlayerScreen slice.
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    // Not wired in slice 1; capabilities/UI must not offer these yet.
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

    override fun stop() = runOnMain {
        mainHandler.removeCallbacks(previewCapPoll)
        cancelFade()
        currentRequest = null
        previewCapFired = false
        firstFrameFired = false
        exo?.stop()
        exo?.clearMediaItems()
        _state.update {
            PlayerState(
                muted = it.muted, volume = it.volume, speed = it.speed,
                aspectRatioMode = it.aspectRatioMode,
            )
        }
    }

    override fun release() {
        if (released) return
        released = true
        runOnMain {
            mainHandler.removeCallbacks(previewCapPoll)
            cancelFade()
            exo?.let { player ->
                attachedView?.let { player.clearVideoTextureView(it) }
                player.removeListener(listener)
                player.release()
            }
            exo = null
            attachedView = null
            currentRequest = null
            _state.update { it.copy(phase = PlaybackPhase.IDLE, playWhenReady = false) }
        }
    }

    private fun ensureExo(profile: BufferingProfile): ExoPlayer {
        exo?.let { return it }
        val builder = ExoPlayer.Builder(appContext)
        if (profile == BufferingProfile.FAST_START) {
            // Same numbers as :app fastStartLoadControl(instant = true) in
            // AmbientBackdropPlayer; duplicated because :shared cannot
            // import :app. Keep in sync or move the helper to :shared.
            builder.setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 50_000, 250, 750)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
        }
        return builder.build().also { player ->
            player.addListener(listener)
            attachedView?.let { player.setVideoTextureView(it) }
            exo = player
        }
    }

    /**
     * Explicit container hint -> MIME type, so extension-less HLS/DASH
     * URLs still pick the right media source (DefaultMediaSourceFactory
     * otherwise infers from the URI extension only). AUTO/other keep
     * plain fromUri inference, same as :app hero surfaces. No quality/
     * height cap is applied here — see REPORT 720p gap, not invented.
     */
    private fun mediaItem(request: PlaybackRequest): MediaItem {
        val mimeType = when (request.container) {
            PlayerContainer.HLS -> MimeTypes.APPLICATION_M3U8
            PlayerContainer.DASH -> MimeTypes.APPLICATION_MPD
            else -> null
        } ?: return MediaItem.fromUri(request.url)
        return MediaItem.Builder().setUri(request.url).setMimeType(mimeType).build()
    }

    private fun dataSourceFactory(request: PlaybackRequest): DataSource.Factory {
        dataSourceFactoryProvider?.let { return it(request.headers) }
        if (request.isLocalFile) return DefaultDataSource.Factory(appContext)
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        if (request.headers.isNotEmpty()) {
            http.setDefaultRequestProperties(request.headers)
        }
        return DefaultDataSource.Factory(appContext, http)
    }

    private fun applyVolume(player: ExoPlayer) {
        val s = _state.value
        player.volume = if (s.muted) 0f else s.volume
    }

    private fun publish() {
        val player = exo ?: return
        _state.update { s ->
            s.copy(
                phase = phaseOf(
                    playbackState = player.playbackState,
                    isPlaying = player.isPlaying,
                    playWhenReady = player.playWhenReady,
                    hasError = s.error != null,
                    hasSource = currentRequest != null,
                ),
                playWhenReady = player.playWhenReady,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 },
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                isSeekable = player.isCurrentMediaItemSeekable,
            )
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post { block() }
    }

    private companion object {
        const val PREVIEW_CAP_POLL_MS = 250L
        const val FADE_STEP_MS = 50L
    }
}

/** Pure phase mapping (unit-testable without an ExoPlayer instance). */
internal fun phaseOf(
    playbackState: Int,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    hasError: Boolean,
    hasSource: Boolean,
): PlaybackPhase = when {
    hasError -> PlaybackPhase.ERROR
    !hasSource -> PlaybackPhase.IDLE
    // Source set but engine still IDLE (pre-prepare): that is loading,
    // not idle — publish() right after load() must not flicker to IDLE.
    playbackState == Player.STATE_IDLE -> PlaybackPhase.LOADING
    playbackState == Player.STATE_ENDED -> PlaybackPhase.ENDED
    isPlaying -> PlaybackPhase.PLAYING
    playbackState == Player.STATE_BUFFERING ->
        if (playWhenReady) PlaybackPhase.BUFFERING else PlaybackPhase.PAUSED
    playbackState == Player.STATE_READY -> PlaybackPhase.PAUSED
    else -> PlaybackPhase.LOADING
}

/** Pure Media3 error-code mapping (unit-testable; codes are Ints). */
internal fun mapPlaybackError(
    errorCode: Int,
    errorCodeName: String,
    message: String?,
    httpStatusCode: Int? = null,
): PlayerError {
    val kind = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        -> PlayerErrorKind.NETWORK

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        -> PlayerErrorKind.HTTP

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        -> PlayerErrorKind.CONTAINER_UNSUPPORTED

        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        -> PlayerErrorKind.DECODER_FAILED

        PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
        PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
        PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
        -> PlayerErrorKind.DRM_LICENSE_FAILED

        PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
        -> PlayerErrorKind.DRM_UNSUPPORTED

        else -> PlayerErrorKind.UNKNOWN
    }
    return PlayerError(
        kind = kind,
        message = message ?: errorCodeName,
        httpStatusCode = httpStatusCode,
        platformCode = errorCodeName,
    )
}
