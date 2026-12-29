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
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import com.tavro.core.trailer.TrailerPlaybackResolver
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.android.ExoPlayerTavroPlayer
import com.tavro.core.trailer.TrailerPlaybackSource
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * Ambient backdrop trailer player. The engine sits behind the common
 * player contract ([ExoPlayerTavroPlayer], slice S2, [PlaybackMode.AMBIENT]);
 * this composable keeps the policy it had inline — candidate failover,
 * extraction, letterbox black-bar zoom compensation, volume fade and the
 * crossfade only after the first rendered frame — and only issues
 * commands / reads state.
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

@Composable
private fun AmbientBackdropPlayerSurface(
    source: TrailerPlaybackSource,
    trailerUrl: String,
    canPlay: Boolean,
    isMuted: Boolean,
    instant: Boolean = false,
    onPlaybackActive: (Boolean) -> Unit,
    onPlaybackError: () -> Unit,
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestCanPlay = rememberUpdatedState(canPlay)
    val latestOnPlaybackActive = rememberUpdatedState(onPlaybackActive)
    val latestOnPlaybackError = rememberUpdatedState(onPlaybackError)
    val latestOnPlaybackFinished = rememberUpdatedState(onPlaybackFinished)

    var playerContainer by remember { mutableStateOf<HeroTrailerTextureContainer?>(null) }
    var hasRenderedFirstFrame by remember(source) { mutableStateOf(false) }

    // Exactly the setup this surface built inline: extracted streams get
    // chunked range transfer, separate audio is merged, fast-start
    // buffering with the instant variant on zero hero delay, muted start
    // as volume 0, playWhenReady = canPlay, repeat off in the adapter.
    val player = remember(source) {
        ExoPlayerTavroPlayer(context, PlaybackMode.AMBIENT).apply {
            load(
                PlaybackRequest.heroTrailer(
                    url = source.videoUrl,
                    audioUrl = source.audioUrl?.takeIf { it.isNotBlank() },
                    startMuted = isMuted,
                    instantStart = instant,
                ).copy(autoPlay = canPlay)
            )
        }
    }

    val reduceMotion = com.tavro.ui.theme.LocalReduceMotion.current
    val cachedZoom = remember(trailerUrl) { TrailerLetterboxCache.get(trailerUrl) }
    var isZoomReady by remember(player, trailerUrl) { mutableStateOf(cachedZoom != null) }
    var hasDetectedZoom by remember(player, trailerUrl) { mutableStateOf(cachedZoom != null) }
    val letterboxZoomAnim = remember(player, trailerUrl) { Animatable(cachedZoom ?: 1f) }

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

    // Engine state -> the same callbacks the inline listener drove. State
    // (not one-shot events) carries first-frame/ended/error, so nothing is
    // lost if the engine reports before this collector subscribes; the
    // handled flags stop the position ticker re-firing terminal callbacks
    // (a repeated error would burn through failover candidates).
    LaunchedEffect(player) {
        var handledFirstFrame = false
        var handledEnded = false
        var handledError = false
        var wasPlaying = false
        player.state.collect { playerState ->
            if (playerState.firstFrameRendered && !handledFirstFrame) {
                handledFirstFrame = true
                hasRenderedFirstFrame = true
                if (playerState.isPlaying && latestCanPlay.value) {
                    latestOnPlaybackActive.value(true)
                }
            }
            if (playerState.isPlaying != wasPlaying) {
                wasPlaying = playerState.isPlaying
                latestOnPlaybackActive.value(
                    playerState.isPlaying &&
                        playerState.firstFrameRendered &&
                        latestCanPlay.value
                )
            }
            if (playerState.phase == PlaybackPhase.ENDED && !handledEnded) {
                handledEnded = true
                // The hero trailer does not loop: playback
                // ends and the artwork comes back.
                latestOnPlaybackActive.value(false)
                latestOnPlaybackFinished.value()
            }
            val playerError = playerState.error
            if (playerState.phase == PlaybackPhase.ERROR &&
                playerError != null && !handledError
            ) {
                handledError = true
                Log.w(
                    "TavroHeroTrailer",
                    "Hero trailer error code=${playerError.platformCode} cause=${playerError.message}"
                )
                playerContainer?.detachPlayer(player)
                TrailerPlaybackResolver.invalidateCache(trailerUrl)
                TrailerLetterboxCache.remove(trailerUrl)
                latestOnPlaybackActive.value(false)
                latestOnPlaybackError.value()
            }
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        fun detachVideoSurface() {
            playerContainer?.detachPlayer(player)
        }

        player.onVideoSizeChanged = { width, height, pixelRatio ->
            playerContainer?.setVideoSize(width, height, pixelRatio)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (latestCanPlay.value) {
                        playerContainer?.attachPlayer(player)
                        player.play()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    player.pause()
                    detachVideoSurface()
                    latestOnPlaybackActive.value(false)
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.onVideoSizeChanged = null
            detachVideoSurface()
            latestOnPlaybackActive.value(false)
            player.stop()
            player.release()
            playerContainer = null
        }
    }

    LaunchedEffect(player, canPlay) {
        if (canPlay) {
            playerContainer?.attachPlayer(player)
            player.play()
            if (hasRenderedFirstFrame && isZoomReady) {
                latestOnPlaybackActive.value(true)
            }
        } else {
            player.pause()
            latestOnPlaybackActive.value(false)
        }
    }

    // Volume fade through the contract: mute is a 100ms ramp to 0 and
    // unmute ramps back to 1 (snap under reduce-motion), exactly the
    // inline Animatable ramp. setMuted(false) before the unmute ramp
    // lifts the load-time mute gate so the ramp is audible; the mute
    // ramp itself leaves the gate open at volume 0.
    LaunchedEffect(player, isMuted, reduceMotion) {
        val fadeMs = if (reduceMotion) 0L else 100L
        if (isMuted) {
            player.setVolume(0f, fadeMs)
        } else {
            player.setMuted(false)
            player.setVolume(1f, fadeMs)
        }
    }

    LaunchedEffect(player, hasRenderedFirstFrame, lifecycleOwner, trailerUrl) {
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
                        if (player.state.value.isPlaying && latestCanPlay.value) {
                            latestOnPlaybackActive.value(true)
                        }
                    }
                    if (LetterboxDetector.isSampleWindowOver(
                            player.state.value.positionMs,
                            player.state.value.durationMs ?: 0L,
                        )
                    ) {
                        if (!isZoomReady) {
                            isZoomReady = true
                            if (player.state.value.isPlaying && latestCanPlay.value) {
                                latestOnPlaybackActive.value(true)
                            }
                        }
                        break
                    }
                    if (!player.state.value.isPlaying) continue
                    val textureView = playerContainer?.textureView ?: continue
                    val bar = sampler.sample(textureView) ?: continue
                    val resolvedZoom = tracker.resolveSample(bar) ?: continue
                    TrailerLetterboxCache.put(trailerUrl, resolvedZoom)
                    hasDetectedZoom = true
                    if (!isZoomReady || reduceMotion) {
                        letterboxZoomAnim.snapTo(resolvedZoom)
                        isZoomReady = true
                        if (player.state.value.isPlaying && latestCanPlay.value) {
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
                    attachPlayer(player)
                    playerContainer = this
                }
            },
            update = { container ->
                playerContainer = container
                if (canPlay) {
                    container.attachPlayer(player)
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
    private var attachedPlayer: ExoPlayerTavroPlayer? = null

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

    fun attachPlayer(player: ExoPlayerTavroPlayer) {
        if (attachedPlayer === player) {
            updateTextureTransform()
            return
        }
        attachedPlayer?.detachTextureView(textureView)
        attachedPlayer = player
        player.attachTextureView(textureView)
        updateTextureTransform()
    }

    fun detachPlayer(player: ExoPlayerTavroPlayer) {
        if (attachedPlayer === player) {
            player.detachTextureView(textureView)
            attachedPlayer = null
        }
    }

    fun setVideoSize(width: Int, height: Int, pixelWidthHeightRatio: Float) {
        if (width <= 0 || height <= 0) return
        videoAspectRatio = width * pixelWidthHeightRatio / height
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
