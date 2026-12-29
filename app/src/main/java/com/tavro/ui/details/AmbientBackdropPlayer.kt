package com.tavro.ui.details

import android.content.Context
import android.graphics.Matrix
import android.os.SystemClock
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import com.tavro.ui.theme.Motion
import kotlin.math.abs
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import com.tavro.core.trailer.TrailerPerfContract
import com.tavro.core.trailer.TrailerPerfLog
import com.tavro.core.trailer.TrailerPlaybackResolver
import com.tavro.core.trailer.TrailerPlaybackSource
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * Native Media3 ExoPlayer TextureView ambient backdrop trailer player.
 *
 * Plays raw YouTube video/audio streams natively extracted via InnerTube with
 * zero YouTube overlays, automatic letterbox black-bar zoom compensation,
 * chunked range anti-throttling, and seamless crossfade only after onRenderedFirstFrame().
 */
@Composable
fun AmbientBackdropPlayer(
    trailerUrl: String,
    canPlay: Boolean,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) = AmbientBackdropPlayer(
    trailerUrls = listOf(trailerUrl),
    canPlay = canPlay,
    isMuted = isMuted,
    delaySeconds = delaySeconds,
    onPlaybackActive = onPlaybackActive,
    onPlaybackError = onPlaybackError,
    onPlaybackFinished = onPlaybackFinished,
    modifier = modifier
)

/**
 * Hero player over an ordered candidate list: when a candidate cannot be
 * extracted (private / age-gated / region-blocked) or the player errors on
 * it, the next trailer for the title is tried immediately instead of the
 * hero giving up. Only when every candidate fails is [onPlaybackError]
 * reported.
 */
@Composable
fun AmbientBackdropPlayer(
    trailerUrls: List<String>,
    canPlay: Boolean,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val candidates = remember(trailerUrls) { trailerUrls.filter { it.isNotBlank() }.distinct() }
    if (candidates.isEmpty()) return

    val currentOnPlaybackError by rememberUpdatedState(onPlaybackError)
    var candidateIndex by remember(candidates) { mutableStateOf(0) }
    var resolved by remember(candidates) {
        mutableStateOf<Pair<String, TrailerPlaybackSource>?>(null)
    }

    // S3 overlap: build the idle player while extraction below is
    // still running, instead of serially after the source resolves.
    // One holder per candidate attempt: advancing a candidate (or
    // leaving composition) discards an unclaimed player; once the
    // surface claims it, the surface owns release exactly as before.
    // `instant` is captured when the candidate attempt starts, so the
    // load control is fixed at mount rather than at resolve time; a
    // delay-setting change mid-extraction applies from the next
    // candidate/hero, not to the player already built.
    val context = LocalContext.current
    val instant = delaySeconds == 0
    val prebuild = remember(candidates, candidateIndex) {
        HeroPlayerPrebuild(
            build = {
                buildHeroPlayer(
                    context = context,
                    instant = instant,
                    candidateDetail = "candidate=${candidateIndex + 1}/${candidates.size}",
                )
            },
            release = { prebuilt ->
                prebuilt.player.stop()
                prebuilt.player.release()
            },
        )
    }
    // Declared before the resolve effect so the build starts first;
    // extraction then runs on IO while the built player sits idle
    // (no media, no prepare, no surface, no network).
    LaunchedEffect(prebuild) { prebuild.prebuild() }
    DisposableEffect(prebuild) {
        onDispose { prebuild.discard() }
    }

    // Hero timing: extraction starts immediately and runs in
    // parallel with the configured start delay (0 = Instant); the player
    // only mounts once both are done. Fallback candidates start at once,
    // with no second delay.
    LaunchedEffect(candidates, delaySeconds, candidateIndex) {
        val trailerUrl = candidates.getOrNull(candidateIndex)
        if (trailerUrl == null) {
            currentOnPlaybackError()
            return@LaunchedEffect
        }
        resolved = null
        val heroStartedMs = TrailerPerfLog.nowMs()
        val source = coroutineScope {
            val resolving = async(Dispatchers.IO) {
                // Hero surface is small: 720p starts visibly faster than
                // 1080p on the same connection and still fills the artwork.
                TrailerPlaybackResolver.resolveFromYouTubeUrl(trailerUrl, maxHeight = 720)
            }
            if (candidateIndex == 0 && delaySeconds > 0) {
                delay(delaySeconds.coerceIn(0, 10) * 1000L)
            }
            resolving.await()
        }
        TrailerPerfLog.log(
            TrailerPerfContract.Event.HERO_RESOLVE_WAIT, TrailerPerfLog.nowMs() - heroStartedMs,
            "candidate=${candidateIndex + 1}/${candidates.size} delaySeconds=$delaySeconds " +
                "outcome=${if (source != null) "ok" else "null"}",
        )
        if (source == null) {
            Log.w(
                "TavroHeroTrailer",
                "Hero candidate ${candidateIndex + 1}/${candidates.size} unplayable, " +
                    if (candidateIndex + 1 < candidates.size) "trying next" else "no candidates left"
            )
            if (candidateIndex + 1 < candidates.size) {
                candidateIndex += 1
            } else {
                currentOnPlaybackError()
            }
        } else {
            resolved = trailerUrl to source
        }
    }

    val current = resolved
    if (current != null) {
        AmbientBackdropPlayerSurface(
            source = current.second,
            trailerUrl = current.first,
            prebuild = prebuild,
            canPlay = canPlay,
            isMuted = isMuted,
            instant = delaySeconds == 0,
            onPlaybackActive = onPlaybackActive,
            onPlaybackError = {
                resolved = null
                if (candidateIndex + 1 < candidates.size) {
                    candidateIndex += 1
                } else {
                    onPlaybackError()
                }
            },
            onPlaybackFinished = onPlaybackFinished,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier)
    }
}

/**
 * Fast-start buffering for trailer surfaces: playback starts after 0.5s
 * buffered (1s after a rebuffer) instead of ExoPlayer's ~2.5s default, so
 * the hero trailer appears instantly while the buffer fills behind it.
 */
@OptIn(UnstableApi::class)
internal fun fastStartLoadControl(instant: Boolean = false): DefaultLoadControl =
    DefaultLoadControl.Builder()
        // Instant (delay = 0 in settings) starts on 250ms buffered so the
        // first frame lands as early as the network allows.
        .setBufferDurationsMs(15_000, 50_000, if (instant) 250 else 500, if (instant) 750 else 1_000)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

/** Idle hero player plus the factory its media sources are built with. */
@OptIn(UnstableApi::class)
private data class PrebuiltHeroPlayer(
    val player: ExoPlayer,
    val mediaSourceFactory: DefaultMediaSourceFactory,
)

/**
 * Build the hero player without media: construction (renderers, load
 * control, data-source factory) is the S3 cost that used to sit
 * serially between extraction and first frame. Nothing is prepared
 * or fetched here; the surface sets the media source and prepares
 * when it claims the player.
 */
@OptIn(UnstableApi::class)
private fun buildHeroPlayer(
    context: Context,
    instant: Boolean,
    candidateDetail: String,
): PrebuiltHeroPlayer {
    val buildStartedMs = TrailerPerfLog.nowMs()
    val dataSourceFactory = DefaultDataSource.Factory(context, YoutubeChunkedDataSourceFactory())
    val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
    val player = ExoPlayer.Builder(context)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(fastStartLoadControl(instant))
        .build()
    TrailerPerfLog.log(
        TrailerPerfContract.Event.PLAYER_PREBUILD,
        TrailerPerfLog.nowMs() - buildStartedMs,
        "instant=$instant $candidateDetail",
    )
    return PrebuiltHeroPlayer(player, mediaSourceFactory)
}

@OptIn(UnstableApi::class)
@Composable
private fun AmbientBackdropPlayerSurface(
    source: TrailerPlaybackSource,
    trailerUrl: String,
    prebuild: HeroPlayerPrebuild<PrebuiltHeroPlayer>,
    canPlay: Boolean,
    isMuted: Boolean,
    instant: Boolean = false,
    onPlaybackActive: (Boolean) -> Unit,
    onPlaybackError: () -> Unit,
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestCanPlay = rememberUpdatedState(canPlay)
    val latestOnPlaybackActive = rememberUpdatedState(onPlaybackActive)
    val latestOnPlaybackError = rememberUpdatedState(onPlaybackError)
    val latestOnPlaybackFinished = rememberUpdatedState(onPlaybackFinished)

    var playerContainer by remember { mutableStateOf<HeroTrailerTextureContainer?>(null) }
    var hasRenderedFirstFrame by remember(source) { mutableStateOf(false) }
    val surfaceStartedMs = remember(source) { TrailerPerfLog.nowMs() }

    // Claim the player pre-built during extraction (S3 overlap). From
    // here this surface owns it and releases it on dispose, exactly as
    // when it built the player itself; only set-media + prepare remain
    // serial after resolve. A remount claims a fresh instance rather
    // than reusing one a previous surface may have released.
    val exoPlayer = remember(source, prebuild) {
        val loadStartedMs = TrailerPerfLog.nowMs()
        val claim = prebuild.claim()
        val mediaSourceFactory = claim.player.mediaSourceFactory
        claim.player.player.apply {
            val audioUrl = source.audioUrl
            if (!audioUrl.isNullOrBlank()) {
                val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(source.videoUrl))
                val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(audioUrl))
                setMediaSource(MergingMediaSource(videoSource, audioSource))
            } else {
                setMediaItem(MediaItem.fromUri(source.videoUrl))
            }
            repeatMode = Player.REPEAT_MODE_OFF
            volume = if (isMuted) 0f else 1f
            playWhenReady = canPlay
            prepare()
        }.also {
            TrailerPerfLog.log(
                TrailerPerfContract.Event.PLAYER_LOAD,
                TrailerPerfLog.nowMs() - loadStartedMs,
                "instant=$instant prebuilt=${claim.wasPrebuilt}",
            )
        }
    }

    val reduceMotion = com.tavro.ui.theme.LocalReduceMotion.current
    val cachedZoom = remember(trailerUrl) { TrailerLetterboxCache.get(trailerUrl) }
    var isZoomReady by remember(exoPlayer, trailerUrl) { mutableStateOf(cachedZoom != null) }
    var hasDetectedZoom by remember(exoPlayer, trailerUrl) { mutableStateOf(cachedZoom != null) }
    val letterboxZoomAnim = remember(exoPlayer, trailerUrl) { Animatable(cachedZoom ?: 1f) }
    val latestIsZoomReady = rememberUpdatedState(isZoomReady)

    // The hero trailer is revealed over the artwork with a 300ms
    // fade once frames render; letterbox zoom is applied afterwards.
    val isPlayerVisible = hasRenderedFirstFrame && canPlay
    val playerAlpha by animateFloatAsState(
        targetValue = if (isPlayerVisible) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            isPlayerVisible -> tween(durationMillis = if (instant) 120 else 300)
            else -> tween(durationMillis = 150, easing = Motion.EaseOutQuint)
        },
        label = "ambientPlayerAlpha",
    )

    DisposableEffect(exoPlayer, lifecycleOwner) {
        fun detachVideoSurface() {
            playerContainer?.detachPlayer(exoPlayer)
        }

        var firstFrameAtMs = 0L
        var readyLogged = false
        var rebufferLogged = false
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                playerContainer?.setVideoSize(videoSize)
            }

            override fun onRenderedFirstFrame() {
                firstFrameAtMs = TrailerPerfLog.nowMs()
                TrailerPerfLog.log(
                    TrailerPerfContract.Event.HERO_FIRST_FRAME, firstFrameAtMs - surfaceStartedMs,
                    "instant=$instant",
                )
                hasRenderedFirstFrame = true
                if (exoPlayer.isPlaying && latestCanPlay.value) {
                    latestOnPlaybackActive.value(true)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                latestOnPlaybackActive.value(
                    isPlaying && hasRenderedFirstFrame && latestCanPlay.value
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && !readyLogged) {
                    readyLogged = true
                    TrailerPerfLog.log(
                        TrailerPerfContract.Event.PLAYER_READY,
                        TrailerPerfLog.nowMs() - surfaceStartedMs,
                        "instant=$instant",
                    )
                }
                // First rebuffer after the first frame only: the initial
                // buffering state is part of start latency, not a stall.
                if (playbackState == Player.STATE_BUFFERING &&
                    firstFrameAtMs > 0L && !rebufferLogged
                ) {
                    rebufferLogged = true
                    TrailerPerfLog.log(
                        TrailerPerfContract.Event.FIRST_REBUFFER,
                        TrailerPerfLog.nowMs() - firstFrameAtMs,
                        "instant=$instant",
                    )
                }
                if (playbackState == Player.STATE_ENDED) {
                    // The hero trailer does not loop: playback
                    // ends and the artwork comes back.
                    latestOnPlaybackActive.value(false)
                    latestOnPlaybackFinished.value()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w("TavroHeroTrailer", "Hero trailer error code=${error.errorCode} cause=${error.cause?.message}")
                detachVideoSurface()
                TrailerPlaybackResolver.invalidateCache(trailerUrl)
                TrailerLetterboxCache.remove(trailerUrl)
                latestOnPlaybackActive.value(false)
                latestOnPlaybackError.value()
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (latestCanPlay.value) {
                        playerContainer?.attachPlayer(exoPlayer)
                        exoPlayer.play()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.pause()
                    detachVideoSurface()
                    latestOnPlaybackActive.value(false)
                }
                else -> Unit
            }
        }

        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            detachVideoSurface()
            latestOnPlaybackActive.value(false)
            exoPlayer.stop()
            exoPlayer.release()
            playerContainer = null
        }
    }

    LaunchedEffect(exoPlayer, canPlay) {
        exoPlayer.playWhenReady = canPlay
        if (canPlay) {
            playerContainer?.attachPlayer(exoPlayer)
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.play()
            if (hasRenderedFirstFrame && isZoomReady) {
                latestOnPlaybackActive.value(true)
            }
        } else {
            exoPlayer.pause()
            latestOnPlaybackActive.value(false)
        }
    }

    LaunchedEffect(exoPlayer, isMuted, reduceMotion) {
        val target = if (isMuted) 0f else 1f
        if (reduceMotion) {
            exoPlayer.volume = target
            return@LaunchedEffect
        }
        val start = exoPlayer.volume.coerceIn(0f, 1f)
        if (abs(start - target) < 0.001f) {
            exoPlayer.volume = target
            return@LaunchedEffect
        }
        val ramp = Animatable(start)
        ramp.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = 100, easing = Motion.EaseOutQuint)
        ) {
            exoPlayer.volume = value.coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(exoPlayer, hasRenderedFirstFrame, lifecycleOwner, trailerUrl) {
        if (!hasRenderedFirstFrame || hasDetectedZoom) return@LaunchedEffect
        val tracker = LetterboxTracker()
        val sampler = LetterboxSampler()
        val preRevealStartMs = SystemClock.elapsedRealtime()
        try {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    val waitMs = if (!isZoomReady) 120L else LetterboxDetector.SAMPLE_INTERVAL_MS
                    delay(waitMs)
                    if (!isZoomReady && SystemClock.elapsedRealtime() - preRevealStartMs >= 1_600L) {
                        isZoomReady = true
                        if (exoPlayer.isPlaying && latestCanPlay.value) {
                            latestOnPlaybackActive.value(true)
                        }
                    }
                    if (LetterboxDetector.isSampleWindowOver(exoPlayer.currentPosition, exoPlayer.duration)) {
                        if (!isZoomReady) {
                            isZoomReady = true
                            if (exoPlayer.isPlaying && latestCanPlay.value) {
                                latestOnPlaybackActive.value(true)
                            }
                        }
                        break
                    }
                    if (!exoPlayer.isPlaying) continue
                    val textureView = playerContainer?.textureView ?: continue
                    val bar = sampler.sample(textureView) ?: continue
                    val resolvedZoom = tracker.resolveSample(bar) ?: continue
                    TrailerLetterboxCache.put(trailerUrl, resolvedZoom)
                    hasDetectedZoom = true
                    if (!isZoomReady || reduceMotion) {
                        letterboxZoomAnim.snapTo(resolvedZoom)
                        isZoomReady = true
                        if (exoPlayer.isPlaying && latestCanPlay.value) {
                            latestOnPlaybackActive.value(true)
                        }
                    } else {
                        letterboxZoomAnim.animateTo(
                            targetValue = resolvedZoom,
                            animationSpec = tween(durationMillis = 260, easing = Motion.EaseOutQuint)
                        )
                    }
                    break
                }
            }
        } finally {
            sampler.release()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    scaleX = letterboxZoomAnim.value
                    scaleY = letterboxZoomAnim.value
                    alpha = playerAlpha
                },
            factory = { viewContext ->
                HeroTrailerTextureContainer(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    attachPlayer(exoPlayer)
                    playerContainer = this
                }
            },
            update = { container ->
                playerContainer = container
                if (canPlay) {
                    container.attachPlayer(exoPlayer)
                }
            }
        )
    }
}

internal class HeroTrailerTextureContainer(
    context: Context,
) : FrameLayout(context) {
    val textureView = TextureView(context)
    private val textureTransform = Matrix()
    private var videoAspectRatio = 16f / 9f
    private var attachedPlayer: ExoPlayer? = null

    init {
        clipChildren = true
        clipToPadding = true
        isFocusable = false
        addView(
            textureView,
            LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        textureView.isFocusable = false
        textureView.isClickable = false
    }

    fun attachPlayer(player: ExoPlayer) {
        if (attachedPlayer === player) {
            updateTextureTransform()
            return
        }
        attachedPlayer?.clearVideoTextureView(textureView)
        attachedPlayer = player
        player.setVideoTextureView(textureView)
        updateTextureTransform()
    }

    fun detachPlayer(player: ExoPlayer) {
        if (attachedPlayer === player) {
            player.clearVideoTextureView(textureView)
            attachedPlayer = null
        }
    }

    fun setVideoSize(videoSize: VideoSize) {
        if (videoSize.width <= 0 || videoSize.height <= 0) return
        videoAspectRatio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        updateTextureTransform()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        updateTextureTransform()
    }

    private fun updateTextureTransform() {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f || videoAspectRatio <= 0f) return

        val viewAspectRatio = viewWidth / viewHeight
        textureTransform.reset()
        if (viewAspectRatio > videoAspectRatio) {
            val scaleY = viewAspectRatio / videoAspectRatio
            textureTransform.setScale(1f, scaleY, viewWidth / 2f, viewHeight / 2f)
        } else {
            val scaleX = videoAspectRatio / viewAspectRatio
            textureTransform.setScale(scaleX, 1f, viewWidth / 2f, viewHeight / 2f)
        }
        textureView.setTransform(textureTransform)
    }
}
