package com.tavro.player

import com.tavro.player.mpv.MPV_EVENT_END_FILE
import com.tavro.player.mpv.MPV_EVENT_FILE_LOADED
import com.tavro.player.mpv.MPV_EVENT_PLAYBACK_RESTART
import com.tavro.player.mpv.MPV_FORMAT_DOUBLE
import com.tavro.player.mpv.MPV_FORMAT_FLAG
import com.tavro.player.mpv.MPV_FORMAT_INT64
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.toLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import platform.QuartzCore.CAMetalLayer
import kotlin.concurrent.Volatile

/**
 * iOS [TavroPlayer] backed by libmpv (MPVKit LGPL product only), Phase 2
 * skeleton: load/play/pause/stop/release, DRM gate, state/events, surface
 * attach/detach. Hero-trailer tuning, track/quality lists and error mapping
 * detail land in later phases per the engine plan.
 *
 * Capabilities are declared honestly up front: no PiP, dialogue boost, night
 * mode or subtitle styling in v1, no DRM of any scheme (Widevine/PlayReady/
 * FairPlay/ClearKey sources are rejected synchronously in [load] so failover
 * is instant), separate audio stream supported via mpv `audio-file`.
 */
@OptIn(ExperimentalForeignApi::class)
class IosTavroPlayer(
    override val mode: PlaybackMode,
) : TavroPlayer {

    override val capabilities: PlayerCapabilities = CAPABILITIES

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlayerEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<PlayerEvent> = _events.asSharedFlow()

    @Volatile
    private var released: Boolean = false
    @Volatile
    private var currentRequest: PlaybackRequest? = null
    @Volatile
    private var previewCapFired: Boolean = false
    @Volatile
    private var firstFrameFired: Boolean = false
    @Volatile
    private var surfaceLayer: CAMetalLayer? = null
    @Volatile
    private var fadeJob: Job? = null
    @Volatile
    private var loadMark: TimeSource.Monotonic.ValueTimeMark? = null
    @Volatile
    private var pendingSubtitles: List<ExternalSubtitle> = emptyList()
    @Volatile
    private var pendingAudioUrl: String? = null
    @Volatile
    private var subtitleMpvIds: Map<String, String> = emptyMap()
    @Volatile
    private var declaredSubtitles: List<ExternalSubtitle> = emptyList()
    @Volatile
    private var qualityAuto: Boolean = true
    @Volatile
    private var fadeTarget: Float? = null
    @Volatile
    private var pendingSpeed: Float? = null
    @Volatile
    private var pendingVolume: Float? = null
    @Volatile
    private var explicitMute: Boolean = false
    @Volatile
    private var lastHttpLogLine: String? = null

    // Last mute value we asked mpv for. The observer's initial event
    // (mute=false at engine creation) is delivered asynchronously and can
    // land after load() set muted=true, clobbering state; stale values
    // that disagree with what we requested are ignored.
    @Volatile
    private var desiredMuted: Boolean? = null

    /** Measured load -> first-frame time of the latest load (Phase 3 metric). */
    @Volatile
    var lastFirstFrameMs: Long? = null
        private set

    // Recent mpv log lines: HTTP status / failure cause live only here.
    @Volatile
    private var recentLogs: List<String> = emptyList()

    private val bridge = MpvBridge(
        onProperty = { name, d, f, l -> onMpvProperty(name, d, f, l) },
        onEvent = { eventId, endReason, endError -> onMpvEvent(eventId, endReason, endError) },
        onLog = { line ->
            if (line.contains("HTTP")) lastHttpLogLine = line
            recentLogs = (recentLogs + line).takeLast(30)
        },
    )

    /**
     * Surface binding (iosMain-only, not part of the common contract): the
     * host hands over a Metal layer; mpv renders into it via `wid`.
     * Device behaviour is unverified until the owner confirms on phone.
     */
    fun attachSurface(layer: CAMetalLayer) {
        surfaceLayer = layer
        if (bridge.isCreated) applySurface()
    }

    fun detachSurface() {
        surfaceLayer = null
        if (bridge.isCreated) bridge.setPropertyString("vo", "null")
    }

    override fun load(request: PlaybackRequest): PlayerLoadOutcome {
        if (released) {
            return PlayerLoadOutcome.Rejected(
                PlayerError(PlayerErrorKind.UNKNOWN, "Player already released."),
            )
        }
        when (val decision = PlayerDrmSupport.evaluate(capabilities.drm, request.drm, request.container)) {
            is DrmSupportDecision.Unsupported -> {
                currentRequest = null
                pendingSubtitles = emptyList()
                pendingAudioUrl = null
                if (bridge.isCreated) bridge.command("stop")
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
        if (!explicitMute) desiredMuted = request.startMuted

        if (!ensureEngine(request)) {
            val error = PlayerError(
                PlayerErrorKind.DECODER_FAILED,
                "libmpv failed to initialize.",
                platformCode = "mpv_initialize_failed",
            )
            _state.value = PlayerState(phase = PlaybackPhase.ERROR, error = error)
            _events.tryEmit(PlayerEvent.ErrorOccurred(error))
            return PlayerLoadOutcome.Rejected(error)
        }

        currentRequest = request
        recentLogs = emptyList()
        lastHttpLogLine = null
        qualityAuto = true
        subtitleMpvIds = emptyMap()
        fadeJob?.cancel(); fadeJob = null; fadeTarget = null
        previewCapFired = false
        firstFrameFired = false
        loadMark = TimeSource.Monotonic.markNow()

        // Request mapping (skeleton): headers, separate audio, fast start,
        // muted autoplay. Response-header / range-chunk hints are ignored on
        // iOS, as the API allows.
        // Always set (empty clears): stale Referer/auth headers must never
        // leak to the next source's host.
        bridge.setPropertyString(
            "http-header-fields",
            request.headers.entries.joinToString(",") { (k, v) -> "$k: $v" },
        )
        val fastStart = request.bufferingProfile == BufferingProfile.FAST_START
        bridge.setPropertyString("demuxer-max-bytes", if (fastStart) "8MiB" else "64MiB")
        // Phase 3 hero fast start: tiny forward cache + no hr-seek so the
        // first frame is not gated on precise seeking / deep buffering.
        bridge.setPropertyString("cache-secs", if (fastStart) "2" else "30")
        bridge.setPropertyString("hr-seek", if (mode != PlaybackMode.MAIN) "no" else "default")
        val startMuted = if (explicitMute) (desiredMuted ?: request.startMuted) else request.startMuted
        desiredMuted = startMuted
        explicitMute = false
        bridge.setPropertyFlag("mute", startMuted)
        pendingSpeed?.let { bridge.setPropertyDouble("speed", it.toDouble()) }
        pendingVolume?.let { bridge.setPropertyDouble("volume", it * 100.0) }
        bridge.setPropertyFlag("pause", !request.autoPlay)
        if (request.startPositionMs > 0) {
            bridge.setPropertyString("start", (request.startPositionMs / 1000.0).toString())
        } else {
            bridge.setPropertyString("start", "none")
        }
        // Separate-audio pairing via audio-add on FILE_LOADED (below):
        // --audio-file is a list option (alias of --audio-files-append),
        // so mpv_set_property_string("audio-file", ...) does not attach
        // anything. audio-add is the runtime API for external audio and
        // the previous file's external track dies with that file.

        _state.value = PlayerState(
            phase = PlaybackPhase.LOADING,
            playWhenReady = request.autoPlay,
            positionMs = request.startPositionMs.coerceAtLeast(0L),
            isLive = request.isLive,
            isSeekable = !request.isLive,
            muted = startMuted,
            subtitleTracks = request.externalSubtitles.map { sub ->
                PlayerSubtitleTrack(
                    id = sub.id,
                    label = sub.label ?: sub.language ?: sub.id,
                    language = sub.language,
                    origin = SubtitleOrigin.EXTERNAL,
                )
            },
        )

        val rc = bridge.command("loadfile", request.url, "replace")
        if (rc < 0) {
            val error = MpvMapping.mapError(
                rc, recentLogs + listOfNotNull(lastHttpLogLine),
                request.url, bridge.errorString(rc),
            )
            _state.update { it.copy(phase = PlaybackPhase.ERROR, error = error) }
            _events.tryEmit(PlayerEvent.ErrorOccurred(error))
        }
        // sub-add deferred to FILE_LOADED: issued now it could apply to the
        // previous file or fail silently; on loadfile failure skip entirely.
        pendingSubtitles = if (rc < 0) emptyList() else request.externalSubtitles
        declaredSubtitles = pendingSubtitles
        pendingAudioUrl = if (rc < 0) null else request.audioUrl
        return PlayerLoadOutcome.Accepted
    }

    override fun play() {
        if (released || currentRequest == null) return
        bridge.setPropertyFlag("pause", false)
        _state.update { it.copy(playWhenReady = true) }
    }

    override fun pause() {
        if (released || currentRequest == null) return
        bridge.setPropertyFlag("pause", true)
        _state.update {
            it.copy(
                playWhenReady = false,
                phase = if (it.phase == PlaybackPhase.PLAYING || it.phase == PlaybackPhase.BUFFERING) {
                    PlaybackPhase.PAUSED
                } else {
                    it.phase
                },
            )
        }
    }

    override fun seekTo(positionMs: Long) {
        if (released || currentRequest == null) return
        if (currentRequest?.isLive == true && !_state.value.isSeekable) return
        val max = _state.value.durationMs ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, max)
        bridge.command("seek", (target / 1000.0).toString(), "absolute")
        _state.update { it.copy(positionMs = target) }
    }

    override fun seekBy(deltaMs: Long) = seekTo(_state.value.positionMs + deltaMs)

    override fun setSpeed(speed: Float) {
        if (released) return
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (!bridge.isCreated) pendingSpeed = clamped
        bridge.setPropertyDouble("speed", clamped.toDouble())
        _state.update { it.copy(speed = clamped) }
    }

    override fun setMuted(muted: Boolean) {
        if (released) return
        desiredMuted = muted
        explicitMute = true
        bridge.setPropertyFlag("mute", muted)
        _state.update { it.copy(muted = muted) }
    }

    override fun setVolume(volume: Float, fadeMs: Long) {
        if (released) return
        val clamped = volume.coerceIn(0f, 1f)
        if (!bridge.isCreated) pendingVolume = clamped
        fadeJob?.cancel()
        fadeTarget = if (fadeMs > 0L) clamped else null
        if (fadeMs <= 0L) {
            bridge.setPropertyDouble("volume", clamped * 100.0)
            _state.update { it.copy(volume = clamped) }
            return
        }
        // Ramp in ~16ms steps (tap-to-mute / ambient fades, Phase 3).
        val from = _state.value.volume
        val steps = (fadeMs / 16L).coerceIn(1L, 600L).toInt()
        fadeJob = CoroutineScope(Dispatchers.Default).launch {
            for (step in 1..steps) {
                if (released) return@launch
                val value = from + (clamped - from) * step / steps
                bridge.setPropertyDouble("volume", value * 100.0)
                _state.update { it.copy(volume = value) }
                if (step < steps) delay(fadeMs / steps)
            }
            fadeTarget = null
        }
    }

    override fun setAspectRatioMode(mode: PlayerAspectRatioMode) {
        if (released) return
        when (mode) {
            PlayerAspectRatioMode.FIT -> {
                bridge.setPropertyString("video-aspect-override", "-1")
                bridge.setPropertyDouble("panscan", 0.0)
            }
            PlayerAspectRatioMode.ZOOM -> bridge.setPropertyDouble("panscan", 1.0)
            PlayerAspectRatioMode.FIXED_16_9 -> bridge.setPropertyString("video-aspect-override", "16:9")
            PlayerAspectRatioMode.STRETCH -> bridge.setPropertyString("video-aspect-override", "no")
        }
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    override fun selectAudioTrack(id: String) {
        if (released) return
        bridge.setPropertyString("aid", id)
        _state.update { st ->
            st.copy(audioTracks = st.audioTracks.map { it.copy(isSelected = it.id == id) })
        }
    }

    override fun selectSubtitleTrack(id: String?) {
        if (released) return
        val mpvId = id?.let { subtitleMpvIds[it] ?: it }
        bridge.setPropertyString("sid", mpvId ?: "no")
        _state.update { st ->
            st.copy(
                selectedSubtitleId = id,
                subtitleTracks = st.subtitleTracks.map { it.copy(isSelected = it.id == id) },
            )
        }
    }

    override fun addExternalSubtitle(subtitle: ExternalSubtitle, select: Boolean) {
        if (released) return
        declaredSubtitles = declaredSubtitles.filterNot { it.id == subtitle.id } + subtitle
        bridge.command(
            "sub-add",
            subtitle.url,
            if (select) "select" else "auto",
            subtitle.label ?: subtitle.id,
            subtitle.language ?: "",
        )
        _state.update { st ->
            val track = PlayerSubtitleTrack(
                id = subtitle.id,
                label = subtitle.label ?: subtitle.language ?: subtitle.id,
                language = subtitle.language,
                origin = SubtitleOrigin.EXTERNAL,
                isSelected = select,
            )
            st.copy(
                subtitleTracks = st.subtitleTracks.filterNot { it.id == subtitle.id } + track,
                selectedSubtitleId = if (select) subtitle.id else st.selectedSubtitleId,
            )
        }
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        if (released) return
        bridge.setPropertyDouble("sub-delay", delayMs / 1000.0)
        _state.update { it.copy(subtitleDelayMs = delayMs) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        // Capability declared false in v1: no-op by contract.
    }

    override fun selectQuality(id: String) {
        if (released) return
        qualityAuto = id == PlayerVideoQuality.AUTO_ID
        bridge.setPropertyString("vid", if (id == PlayerVideoQuality.AUTO_ID) "auto" else id)
        _state.update { st ->
            st.copy(qualities = st.qualities.map { it.copy(isSelected = it.id == id) })
        }
    }

    override fun setDialogueBoost(level: DialogueBoostLevel) {
        // Capability declared false in v1: no-op by contract.
    }

    override fun setNightModeDrc(enabled: Boolean) {
        // Capability declared false in v1: no-op by contract.
    }

    override fun setDecoderMode(mode: PlayerDecoderMode) {
        // Capability declared false until hwdec mapping is device-verified.
    }

    override fun requestPictureInPicture(): Boolean = false

    internal fun debugHttpHeaderFields(): String? =
        bridge.getPropertyString("http-header-fields")

    override fun stop() {
        if (released) return
        fadeJob?.cancel(); fadeJob = null; fadeTarget = null
        bridge.command("stop")
        currentRequest = null
        // GZ: pending external tracks belong to the stopped load only;
        // a late FILE_LOADED must never attach them to a later source.
        pendingAudioUrl = null
        pendingSubtitles = emptyList()
        previewCapFired = false
        firstFrameFired = false
        _state.value = PlayerState(muted = _state.value.muted, volume = _state.value.volume)
    }

    override fun release() {
        if (released) return
        released = true
        fadeJob?.cancel(); fadeTarget = null
        currentRequest = null
        pendingAudioUrl = null
        pendingSubtitles = emptyList()
        bridge.destroy()
        _state.value = PlayerState()
    }

    private fun ensureEngine(request: PlaybackRequest): Boolean {
        if (bridge.isCreated) return true
        val created = bridge.create {
            setOption("vo", if (surfaceLayer != null) "gpu-next" else "null")
            // wid is a pre-init option: set it here when the layer is known.
            // Attaching a layer after creation (applySurface) may not take
            // effect until vo reinit — device verification must confirm;
            // if broken, recreate engine or move to mpv render API.
            surfaceLayer?.let { setOption("wid", it.objcPtr().toLong().toString()) }
            // Start muted at engine level too, so the observer's initial
            // mute event already agrees with a muted-autoplay request.
            setOption("mute", if (request.startMuted) "yes" else "no")
            setOption("hwdec", "videotoolbox")
            setOption("cache", "yes")
            setOption(
                "demuxer-max-bytes",
                if (request.bufferingProfile == BufferingProfile.FAST_START) "8MiB" else "64MiB",
            )
            if (mode != PlaybackMode.MAIN) {
                // Hero/ambient surfaces: small cache, never claim now-playing.
                setOption("demuxer-max-back-bytes", "2MiB")
            }
        }
        if (created) {
            listOf(
                "pause" to MPV_FORMAT_FLAG,
                "paused-for-cache" to MPV_FORMAT_FLAG,
                "mute" to MPV_FORMAT_FLAG,
                "seekable" to MPV_FORMAT_FLAG,
                "eof-reached" to MPV_FORMAT_FLAG,
                "time-pos" to MPV_FORMAT_DOUBLE,
                "duration" to MPV_FORMAT_DOUBLE,
                "demuxer-cache-time" to MPV_FORMAT_DOUBLE,
                "speed" to MPV_FORMAT_DOUBLE,
                "volume" to MPV_FORMAT_DOUBLE,
                "width" to MPV_FORMAT_INT64,
                "height" to MPV_FORMAT_INT64,
                "track-list/count" to MPV_FORMAT_INT64,
            ).forEach { (name, format) -> bridge.observe(name, format) }
            applySurface()
        }
        return created
    }

    private fun applySurface() {
        val layer = surfaceLayer ?: return
        // mpv renders into the host Metal layer passed as wid (iOS gpu-next).
        bridge.setPropertyString("vo", "gpu-next")
        bridge.setOptionInt64("wid", layer.objcPtr().toLong())
    }

    private fun onMpvProperty(name: String, doubleValue: Double?, flagValue: Boolean?, longValue: Long?) {
        if (released) return
        // F8: late playback events after stop()/DRM-reject must not resurrect.
        if (currentRequest == null && name in setOf(
                "pause", "paused-for-cache", "time-pos", "duration",
                "demuxer-cache-time", "eof-reached", "track-list/count",
            )
        ) return
        when (name) {
            "pause" -> flagValue?.let { paused ->
                _state.update {
                    it.copy(
                        playWhenReady = !paused,
                        phase = when {
                            it.phase == PlaybackPhase.ERROR || it.phase == PlaybackPhase.ENDED ||
                                it.phase == PlaybackPhase.IDLE -> it.phase
                            paused -> PlaybackPhase.PAUSED
                            it.firstFrameRendered -> PlaybackPhase.PLAYING
                            else -> PlaybackPhase.LOADING
                        },
                    )
                }
            }
            "paused-for-cache" -> flagValue?.let { buffering ->
                _state.update {
                    it.copy(
                        phase = when {
                            it.phase == PlaybackPhase.ERROR || it.phase == PlaybackPhase.ENDED ||
                                it.phase == PlaybackPhase.IDLE -> it.phase
                            buffering -> PlaybackPhase.BUFFERING
                            it.playWhenReady && it.firstFrameRendered -> PlaybackPhase.PLAYING
                            else -> it.phase
                        },
                    )
                }
            }
            "time-pos" -> doubleValue?.let { seconds ->
                val positionMs = (seconds * 1000).toLong().coerceAtLeast(0L)
                _state.update { it.copy(positionMs = positionMs) }
                checkPreviewCap(positionMs)
            }
            "duration" -> doubleValue?.let { seconds ->
                if (seconds > 0) _state.update { it.copy(durationMs = (seconds * 1000).toLong()) }
            }
            "demuxer-cache-time" -> doubleValue?.let { seconds ->
                _state.update { it.copy(bufferedPositionMs = (seconds * 1000).toLong().coerceAtLeast(0L)) }
            }
            "mute" -> flagValue?.let { muted ->
                // Ignore stale initial/change events that predate our
                // latest requested value (see desiredMuted).
                if (desiredMuted == null || desiredMuted == muted) {
                    _state.update { it.copy(muted = muted) }
                }
            }
            "volume" -> doubleValue?.let { v ->
                if (fadeTarget == null) {
                    _state.update { it.copy(volume = (v / 100.0).toFloat().coerceIn(0f, 1f)) }
                }
            }
            "speed" -> doubleValue?.let { s -> _state.update { it.copy(speed = s.toFloat()) } }
            "seekable" -> flagValue?.let { seekable -> _state.update { it.copy(isSeekable = seekable) } }
            "width" -> longValue?.let { w -> if (w > 0) _state.update { it.copy(videoWidth = w.toInt()) } }
            "height" -> longValue?.let { h -> if (h > 0) _state.update { it.copy(videoHeight = h.toInt()) } }
            "eof-reached" -> if (flagValue == true) onEnded()
            "track-list/count" -> refreshTracks()
        }
    }

    private fun onMpvEvent(eventId: Int, endReason: Int, endError: Int) {
        if (released || currentRequest == null) return
        when (eventId) {
            MPV_EVENT_FILE_LOADED.toInt() -> {
                val subs = pendingSubtitles
                pendingSubtitles = emptyList()
                pendingAudioUrl?.let { audio ->
                    pendingAudioUrl = null
                    // GZ: rc was discarded — a failed audio-add looked
                    // exactly like success (silent hero). Log only;
                    // failover semantics unchanged until device proof.
                    val rc = bridge.command("audio-add", audio, "select")
                    if (rc < 0) println("TAVRO IosTavroPlayer: audio-add failed rc=$rc ${bridge.errorString(rc)}")
                }
                subs.forEach { sub ->
                    val rc = bridge.command("sub-add", sub.url, "auto", sub.label ?: sub.id, sub.language ?: "")
                    if (rc < 0) println("TAVRO IosTavroPlayer: sub-add failed rc=$rc ${bridge.errorString(rc)}")
                }
                refreshTracks()
                _state.update {
                    it.copy(
                        phase = when {
                            it.phase == PlaybackPhase.ERROR || it.phase == PlaybackPhase.ENDED ||
                                it.phase == PlaybackPhase.PLAYING -> it.phase
                            it.playWhenReady -> PlaybackPhase.BUFFERING
                            else -> PlaybackPhase.PAUSED
                        },
                    )
                }
            }
            MPV_EVENT_PLAYBACK_RESTART.toInt() -> {
                if (!firstFrameFired && currentRequest != null) {
                    firstFrameFired = true
                    lastFirstFrameMs = loadMark?.elapsedNow()?.inWholeMilliseconds
                    _state.update {
                        it.copy(
                            firstFrameRendered = true,
                            phase = if (it.playWhenReady) PlaybackPhase.PLAYING else PlaybackPhase.PAUSED,
                        )
                    }
                    _events.tryEmit(PlayerEvent.FirstFrameRendered)
                }
            }
            MPV_EVENT_END_FILE.toInt() -> when (endReason) {
                MpvBridge.END_FILE_REASON_EOF -> onEnded()
                MpvBridge.END_FILE_REASON_ERROR -> {
                    val error = MpvMapping.mapError(
                        endError, recentLogs + listOfNotNull(lastHttpLogLine),
                        currentRequest?.url, bridge.errorString(endError),
                    )
                    _state.update { it.copy(phase = PlaybackPhase.ERROR, error = error) }
                    _events.tryEmit(PlayerEvent.ErrorOccurred(error))
                }
                else -> Unit // stop/quit/redirect are our own doing.
            }
        }
    }

    /** Phase 4: read mpv track-list into state (audio/subtitle/quality). */
    private fun refreshTracks() {
        if (released || currentRequest == null) return
        val count = bridge.getPropertyLong("track-list/count")?.toInt() ?: return
        if (count <= 0) {
            _state.update {
                it.copy(audioTracks = emptyList(), qualities = emptyList())
            }
            return
        }
        val entries = (0 until count).mapNotNull { i ->
            val id = bridge.getPropertyLong("track-list/$i/id") ?: return@mapNotNull null
            val type = bridge.getPropertyString("track-list/$i/type") ?: return@mapNotNull null
            MpvTrackEntry(
                id = id,
                type = type,
                title = bridge.getPropertyString("track-list/$i/title"),
                lang = bridge.getPropertyString("track-list/$i/lang"),
                selected = bridge.getPropertyString("track-list/$i/selected") == "yes",
                external = bridge.getPropertyString("track-list/$i/external") == "yes",
                demuxHeight = bridge.getPropertyLong("track-list/$i/demux-h")?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt(),
                demuxBitrate = bridge.getPropertyLong("track-list/$i/demux-bitrate")?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt(),
                externalFilename = bridge.getPropertyString("track-list/$i/external-filename"),
            )
        }
        val mapped = MpvMapping.mapTracks(entries, autoSelected = qualityAuto)
        val before = _state.value
        // F5: resolve app subtitle ids to mpv sids, dedup merged list.
        val resolved = declaredSubtitles.mapNotNull { sub ->
            entries.firstOrNull { e ->
                e.type == "sub" && e.external &&
                    (e.externalFilename == sub.url || e.title == sub.label || e.title == sub.id)
            }?.let { sub.id to it.id.toString() }
        }.toMap()
        if (resolved.isNotEmpty()) subtitleMpvIds = subtitleMpvIds + resolved
        val mappedIds = mapped.subtitleTracks.map { it.id }.toSet()
        val mergedSubs = mapped.subtitleTracks +
            before.subtitleTracks.filter { sub ->
                sub.origin == SubtitleOrigin.EXTERNAL &&
                    sub.id !in mappedIds && subtitleMpvIds[sub.id] !in mappedIds
            }
        _state.update {
            it.copy(
                audioTracks = mapped.audioTracks,
                subtitleTracks = mergedSubs,
                qualities = mapped.qualities,
                selectedSubtitleId = subtitleMpvIds.entries
                    .firstOrNull { e -> e.value == mapped.selectedSubtitleId }?.key
                    ?: mapped.selectedSubtitleId ?: it.selectedSubtitleId,
            )
        }
        if (before.audioTracks != mapped.audioTracks ||
            before.subtitleTracks != mergedSubs ||
            before.qualities != mapped.qualities
        ) {
            _events.tryEmit(PlayerEvent.TracksChanged)
        }
    }

    private fun onEnded() {
        if (_state.value.phase == PlaybackPhase.ENDED) return
        _state.update { it.copy(phase = PlaybackPhase.ENDED, playWhenReady = false) }
        _events.tryEmit(PlayerEvent.Ended)
    }

    private fun checkPreviewCap(positionMs: Long) {
        val cap = currentRequest?.previewCapMs ?: return
        if (!previewCapFired && positionMs >= cap) {
            previewCapFired = true
            pause()
            _events.tryEmit(PlayerEvent.PreviewCapReached)
        }
    }

    companion object {
        private const val MIN_SPEED: Float = 0.25f
        private const val MAX_SPEED: Float = 3.0f

        val CAPABILITIES: PlayerCapabilities = PlayerCapabilities(
            pictureInPicture = false,
            dialogueBoost = false,
            nightModeDrc = false,
            decoderModeSelection = false,
            subtitleStyling = false,
            separateAudioStream = true,
            drm = DrmCapabilities.NONE,
        )
    }
}

/** iOS factory: one libmpv-backed instance per surface. */
class IosTavroPlayerFactory : TavroPlayerFactory {
    override fun create(mode: PlaybackMode): TavroPlayer = IosTavroPlayer(mode)
}
