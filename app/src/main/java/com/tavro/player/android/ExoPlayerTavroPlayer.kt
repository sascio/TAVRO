package com.tavro.player.android

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import com.tavro.player.BufferingProfile
import com.tavro.player.DialogueBoostLevel
import com.tavro.player.DrmCapabilities
import com.tavro.player.DrmSupportDecision
import com.tavro.player.ExternalSubtitle
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerAspectRatioMode
import com.tavro.player.PlayerCapabilities
import com.tavro.player.PlayerDecoderMode
import com.tavro.player.PlayerDrmSupport
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorKind
import com.tavro.player.PlayerEvent
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.PlayerState
import com.tavro.player.SubtitleStyle
import com.tavro.player.TavroPlayer
import com.tavro.player.TavroPlayerFactory
import com.tavro.ui.details.YoutubeChunkedDataSourceFactory
import com.tavro.ui.details.fastStartLoadControl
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
 * Slices S1+S2: the Media3 ExoPlayer engine behind the common [TavroPlayer]
 * contract, wired behind the details hero trailer surface (S1), the home
 * hero preview and the ambient backdrop (S2).
 *
 * Behaviour contract for these slices: the engine setup is exactly what
 * the surfaces built inline before — chunked range transfer for extracted
 * trailer streams, plain data source for direct media, separate audio
 * merged with [MergingMediaSource], fast-start load control (instant
 * variant when the hero delay is zero), repeat off, muted start as volume
 * 0, autoplay as playWhenReady. The composables keep every policy decision
 * (extraction, mute state, controls, lifecycle, artwork fallback); this
 * class only executes commands and reports state.
 *
 * Scope honesty: capabilities declare only what this slice implements.
 * Tracks/qualities/subtitles/dialogue-boost/night-DRC/decoder-mode/PiP are
 * the main-player slice (S3); their commands are no-ops here and the
 * capability flags say so, so no UI can offer a dead control on this
 * instance. Aspect mode is recorded in state; the hero surface container
 * owns the actual crop transform, as it did before.
 *
 * Threading: like the inline player it replaces, commands must be called
 * from the main thread (ExoPlayer's application thread). [state] and
 * [events] are safe to collect from any dispatcher.
 *
 * One instance serves one surface and, in this slice, one load shape: the
 * media-source factory and load control are fixed at first [load] from the
 * request's chunked-transfer hint and buffering profile. The details
 * surface already creates a fresh player per resolved source, so this
 * changes nothing there; a later slice that reuses an instance across
 * shapes must rebuild the engine when the shape changes.
 */
@OptIn(UnstableApi::class)
class ExoPlayerTavroPlayer(
    context: Context,
    override val mode: PlaybackMode = PlaybackMode.HERO_DETAILS,
) : TavroPlayer {

    private val appContext: Context = context.applicationContext

    override val capabilities: PlayerCapabilities = CAPABILITIES

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    /**
     * Android-only surface callback: the hero container needs the raw video
     * size (with pixel aspect) to compute its crop transform. Common UI
     * reads [PlayerState.videoWidth]/[PlayerState.videoHeight] instead.
     */
    var onVideoSizeChanged: ((width: Int, height: Int, pixelWidthHeightRatio: Float) -> Unit)? = null
        set(value) {
            field = value
            // Replay the last known size: a container that binds after the
            // engine already reported its size must not sit on the default
            // aspect ratio until the next size change (which may never come).
            val size = lastVideoSize
            if (value != null && size != null) {
                value(size.width, size.height, size.pixelWidthHeightRatio)
            }
        }

    private var lastVideoSize: VideoSize? = null

    /**
     * Surface bound before the engine exists (bind-then-load order). Applied
     * when the engine is built so attach order cannot lose the surface.
     */
    private var pendingTextureView: TextureView? = null

    private var engine: ExoPlayer? = null
    private var currentRequest: PlaybackRequest? = null
    private var previewCapFired: Boolean = false
    private var released: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null
    private var volumeFadeJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            lastVideoSize = videoSize
            _state.update {
                it.copy(
                    videoWidth = videoSize.width.takeIf { width -> width > 0 },
                    videoHeight = videoSize.height.takeIf { height -> height > 0 },
                )
            }
            onVideoSizeChanged?.invoke(
                videoSize.width,
                videoSize.height,
                videoSize.pixelWidthHeightRatio,
            )
        }

        override fun onRenderedFirstFrame() {
            val first = !_state.value.firstFrameRendered
            _state.update {
                it.copy(
                    firstFrameRendered = true,
                    phase = if (it.phase == PlaybackPhase.LOADING) {
                        PlaybackPhase.BUFFERING
                    } else {
                        it.phase
                    },
                )
            }
            if (first) _events.tryEmit(PlayerEvent.FirstFrameRendered)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = engine ?: return
            val phase = mapPhase(playbackState, player.playWhenReady, player.isPlaying)
            _state.update {
                it.copy(
                    phase = phase,
                    playWhenReady = player.playWhenReady,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.durationMsOrNull(),
                    bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                    isSeekable = player.isCurrentMediaItemSeekable,
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                _events.tryEmit(PlayerEvent.Ended)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val player = engine ?: return
            _state.update {
                it.copy(
                    phase = mapPhase(player.playbackState, player.playWhenReady, isPlaying),
                    playWhenReady = player.playWhenReady,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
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

    override fun load(request: PlaybackRequest): PlayerLoadOutcome {
        if (released) {
            return PlayerLoadOutcome.Rejected(
                PlayerError(PlayerErrorKind.UNKNOWN, "Player already released."),
            )
        }

        // DRM gate before any engine or network work, so failover is instant.
        when (val decision = PlayerDrmSupport.evaluate(capabilities.drm, request.drm, request.container)) {
            is DrmSupportDecision.Unsupported -> {
                currentRequest = null
                _state.value = PlayerState(
                    phase = PlaybackPhase.ERROR,
                    muted = request.startMuted,
                    volume = _state.value.volume,
                    isLive = request.isLive,
                    error = decision.error,
                )
                _events.tryEmit(PlayerEvent.ErrorOccurred(decision.error))
                return PlayerLoadOutcome.Rejected(decision.error)
            }
            DrmSupportDecision.Supported -> Unit
        }

        val plan = planLoad(request)
        val player = engine ?: buildEngine(plan, request.headers).also { engine = it }
        currentRequest = request
        previewCapFired = false

        val mediaSourceFactory = mediaSourceFactory(plan, request.headers)
        if (plan.mergeSeparateAudio) {
            val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(request.url))
            val audioSource =
                mediaSourceFactory.createMediaSource(MediaItem.fromUri(request.audioUrl.orEmpty()))
            player.setMediaSource(MergingMediaSource(videoSource, audioSource))
        } else {
            player.setMediaItem(MediaItem.fromUri(request.url))
        }
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.volume = plan.initialVolume
        player.playWhenReady = request.autoPlay
        if (request.startPositionMs > 0L) {
            player.seekTo(request.startPositionMs)
        }
        player.prepare()

        _state.value = PlayerState(
            phase = PlaybackPhase.LOADING,
            playWhenReady = request.autoPlay,
            positionMs = request.startPositionMs.coerceAtLeast(0L),
            isLive = request.isLive,
            muted = request.startMuted,
            // Load resets engine volume to the plan value (0 muted, else 1),
            // exactly as the inline surface set it; state mirrors that.
            volume = 1f,
            speed = _state.value.speed,
            aspectRatioMode = _state.value.aspectRatioMode,
        )
        startTicker()
        return PlayerLoadOutcome.Accepted
    }

    override fun play() {
        if (released) return
        engine?.play()
    }

    override fun pause() {
        if (released) return
        engine?.pause()
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        val player = engine ?: return
        val duration = player.durationMsOrNull()
        val target = if (duration != null) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
        checkPreviewCap(target)
    }

    override fun seekBy(deltaMs: Long) {
        val player = engine ?: return
        seekTo(player.currentPosition + deltaMs)
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        engine?.setPlaybackSpeed(clamped)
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
                // Ease-out shape: the ambient backdrop ramped with an
                // ease-out curve inline; a linear ramp would feel
                // different on the same 100ms fade.
                val fraction = easeOutQuint(step.toFloat() / steps.toFloat())
                val value = start + (target - start) * fraction
                _state.update { it.copy(volume = value) }
                applyVolume()
            }
        }
    }

    override fun setAspectRatioMode(mode: PlayerAspectRatioMode) {
        if (released) return
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    // Main-player slice (S3): capabilities declare these absent on this
    // instance, so the commands are honest no-ops until then.
    override fun selectAudioTrack(id: String) = Unit

    override fun selectSubtitleTrack(id: String?) = Unit

    override fun addExternalSubtitle(subtitle: ExternalSubtitle, select: Boolean) = Unit

    override fun setSubtitleDelayMs(delayMs: Long) {
        if (released) return
        _state.update { it.copy(subtitleDelayMs = delayMs) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) = Unit

    override fun selectQuality(id: String) = Unit

    override fun setDialogueBoost(level: DialogueBoostLevel) = Unit

    override fun setNightModeDrc(enabled: Boolean) = Unit

    override fun setDecoderMode(mode: PlayerDecoderMode) = Unit

    override fun requestPictureInPicture(): Boolean = false

    override fun stop() {
        if (released) return
        currentRequest = null
        previewCapFired = false
        engine?.stop()
        engine?.clearMediaItems()
        _state.value = PlayerState(
            muted = _state.value.muted,
            volume = _state.value.volume,
            speed = _state.value.speed,
            aspectRatioMode = _state.value.aspectRatioMode,
        )
    }

    override fun release() {
        if (released) return
        released = true
        currentRequest = null
        tickerJob?.cancel()
        volumeFadeJob?.cancel()
        engine?.removeListener(listener)
        engine?.stop()
        engine?.release()
        engine = null
        pendingTextureView = null
        lastVideoSize = null
        onVideoSizeChanged = null
        _state.value = PlayerState()
        scope.cancel()
    }

    /** Android-only surface binding; common UI never sees the engine. */
    fun attachTextureView(textureView: TextureView) {
        pendingTextureView = textureView
        engine?.setVideoTextureView(textureView)
    }

    fun detachTextureView(textureView: TextureView) {
        if (pendingTextureView === textureView) pendingTextureView = null
        engine?.clearVideoTextureView(textureView)
    }

    private fun buildEngine(plan: HeroLoadPlan, headers: Map<String, String>): ExoPlayer {
        val builder = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory(plan, headers))
        if (plan.fastStart) {
            // Same load control the surfaces used inline; the instant
            // variant is the zero-delay hero buffer, FAST_START the
            // delayed/details one. Neither value may drift.
            builder.setLoadControl(fastStartLoadControl(plan.instantFastStart))
        }
        return builder.build().also { player ->
            player.addListener(listener)
            pendingTextureView?.let { player.setVideoTextureView(it) }
        }
    }

    private fun mediaSourceFactory(
        plan: HeroLoadPlan,
        headers: Map<String, String>,
    ): DefaultMediaSourceFactory =
        if (plan.chunkedTransfer) {
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(
                    appContext,
                    YoutubeChunkedDataSourceFactory(defaultRequestHeaders = headers),
                ),
            )
        } else if (headers.isEmpty()) {
            // Exactly the factory the details surface built for direct media.
            DefaultMediaSourceFactory(appContext)
        } else {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(headers)
            DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, httpFactory))
        }

    private fun applyVolume() {
        val current = _state.value
        engine?.volume = if (current.muted) 0f else current.volume
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && !released) {
                delay(POSITION_TICK_MS)
                val player = engine ?: continue
                if (currentRequest == null) continue
                val position = player.currentPosition.coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        positionMs = position,
                        durationMs = player.durationMsOrNull() ?: it.durationMs,
                        bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                    )
                }
                checkPreviewCap(position)
            }
        }
    }

    private fun checkPreviewCap(positionMs: Long) {
        val cap = currentRequest?.previewCapMs ?: return
        if (previewCapFired || positionMs < cap) return
        previewCapFired = true
        engine?.pause()
        _state.update {
            it.copy(phase = PlaybackPhase.PAUSED, playWhenReady = false, positionMs = cap)
        }
        _events.tryEmit(PlayerEvent.PreviewCapReached)
    }

    private fun ExoPlayer.durationMsOrNull(): Long? =
        duration.takeIf { it != C.TIME_UNSET && it >= 0L }

    companion object {
        const val MIN_SPEED: Float = 0.25f
        const val MAX_SPEED: Float = 3.0f
        private const val POSITION_TICK_MS: Long = 500L
        private const val VOLUME_FADE_STEP_MS: Long = 16L

        /** What this slice actually implements; the rest is S3. */
        val CAPABILITIES: PlayerCapabilities = PlayerCapabilities(
            pictureInPicture = false,
            dialogueBoost = false,
            nightModeDrc = false,
            decoderModeSelection = false,
            subtitleStyling = false,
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

/** Android factory: common UI creates players without seeing ExoPlayer. */
class ExoPlayerTavroPlayerFactory(
    private val context: Context,
) : TavroPlayerFactory {
    override fun create(mode: PlaybackMode): TavroPlayer =
        ExoPlayerTavroPlayer(context, mode)
}

/**
 * The load decisions the details surface used to make inline, as pure data
 * so contract tests can pin them without an engine: chunked transfer only
 * when the request asks for it, separate audio merged only when present,
 * muted start as volume 0, fast-start buffering only for the hero profile.
 */
internal data class HeroLoadPlan(
    val chunkedTransfer: Boolean,
    val mergeSeparateAudio: Boolean,
    val fastStart: Boolean,
    /** Zero-delay hero buffer; only meaningful when [fastStart] is true. */
    val instantFastStart: Boolean,
    val initialVolume: Float,
)

internal fun planLoad(request: PlaybackRequest): HeroLoadPlan = HeroLoadPlan(
    chunkedTransfer = request.preferRangeChunkedTransfer,
    mergeSeparateAudio = !request.audioUrl.isNullOrBlank(),
    fastStart = request.bufferingProfile == BufferingProfile.FAST_START ||
        request.bufferingProfile == BufferingProfile.FAST_START_INSTANT,
    instantFastStart = request.bufferingProfile == BufferingProfile.FAST_START_INSTANT,
    initialVolume = if (request.startMuted) 0f else 1f,
)

/** Ease-out quint approximation for volume fades; pure data for tests. */
internal fun easeOutQuint(fraction: Float): Float {
    val clamped = fraction.coerceIn(0f, 1f)
    val inverse = 1f - clamped
    return 1f - inverse * inverse * inverse * inverse * inverse
}

/** ExoPlayer playback state -> common phase, as pure data for tests. */
internal fun mapPhase(
    playbackState: Int,
    playWhenReady: Boolean,
    isPlaying: Boolean,
): PlaybackPhase = when (playbackState) {
    Player.STATE_IDLE -> PlaybackPhase.IDLE
    Player.STATE_BUFFERING -> PlaybackPhase.BUFFERING
    Player.STATE_READY -> if (isPlaying) PlaybackPhase.PLAYING else PlaybackPhase.PAUSED
    Player.STATE_ENDED -> PlaybackPhase.ENDED
    else -> if (playWhenReady) PlaybackPhase.BUFFERING else PlaybackPhase.PAUSED
}

/** ExoPlayer error code -> common error kind, as pure data for tests. */
internal fun mapErrorKind(errorCode: Int): PlayerErrorKind = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
    -> PlayerErrorKind.NETWORK

    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> PlayerErrorKind.HTTP

    PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
    PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
    PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
    PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
    -> PlayerErrorKind.DRM_LICENSE_FAILED

    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    -> PlayerErrorKind.CONTAINER_UNSUPPORTED

    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    -> PlayerErrorKind.CODEC_UNSUPPORTED

    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
    -> PlayerErrorKind.DECODER_FAILED

    else -> PlayerErrorKind.UNKNOWN
}

internal fun mapPlaybackError(error: PlaybackException): PlayerError {
    val httpStatus = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
    return PlayerError(
        kind = mapErrorKind(error.errorCode),
        message = error.message ?: "Playback failed.",
        httpStatusCode = httpStatus,
        platformCode = PlaybackException.getErrorCodeName(error.errorCode),
    )
}
