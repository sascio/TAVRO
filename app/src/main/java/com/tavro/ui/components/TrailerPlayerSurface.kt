package com.tavro.ui.components

import android.content.Context
import android.graphics.Matrix
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.HudExitEasing
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeM
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tavro.core.trailer.TrailerPlaybackResolver
import com.tavro.core.trailer.TrailerPlaybackSource
import com.tavro.core.trailer.TrailerPreviewPolicy
import com.tavro.player.BufferingProfile
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.android.ExoPlayerTavroPlayer
import com.tavro.ui.longpress.ImageTopScrim
import com.tavro.ui.theme.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Extracts a clean 11-character YouTube video ID from various URL formats.
 */
fun extractYouTubeVideoId(url: String): String? {
    val clean = url.trim()
    return when {
        clean.contains("v=") -> clean.substringAfter("v=").substringBefore("&")
        clean.contains("youtu.be/") -> clean.substringAfter("youtu.be/").substringBefore("?").substringBefore("&")
        clean.contains("embed/") -> clean.substringAfter("embed/").substringBefore("?").substringBefore("&")
        clean.matches(Regex("^[a-zA-Z0-9_-]{11}$")) -> clean
        else -> null
    }
}

/**
 * Native hardware-accelerated trailer player surface.
 *
 * Uses InnerTube stream extraction to stream raw video and audio directly
 * with zero iframe chrome, zero webview overhead, and instant response.
 * The engine sits behind the common player contract
 * ([ExoPlayerTavroPlayer], slice S1); this composable keeps every policy
 * decision it had before — extraction, mute state, controls, lifecycle and
 * artwork fallback — and only issues commands / reads state.
 */
@Composable
fun TrailerPlayerSurface(
    trailerUrl: String,
    modifier: Modifier = Modifier,
    startMuted: Boolean = true,
    autoPlay: Boolean = true,
    posterUrl: String? = null,
    showBuiltInTopChrome: Boolean = true,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onControlsVisibilityChanged: ((Boolean) -> Unit)? = null,
    onPlaybackFailure: (() -> Unit)? = null,
    onCloseVideo: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val latestOnControlsVisibilityChanged = rememberUpdatedState(onControlsVisibilityChanged)
    val latestOnPlaybackFailure = rememberUpdatedState(onPlaybackFailure)

    val directUrl = remember(trailerUrl) { TrailerPreviewPolicy.directMediaUrl(trailerUrl) }
    var playbackSource by remember(trailerUrl) { mutableStateOf<TrailerPlaybackSource?>(null) }
    var isPlayerReady by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(startMuted) }
    var showPlayPauseIndicator by remember { mutableStateOf(false) }
    var hasRenderedFirstFrame by remember(trailerUrl) { mutableStateOf(false) }
    var playerContainer by remember { mutableStateOf<TrailerTextureContainer?>(null) }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    // Notify controls visibility changes
    LaunchedEffect(controlsVisible, isPlaying) {
        latestOnControlsVisibilityChanged.value?.invoke(controlsVisible || !isPlaying)
    }

    // Auto-hide controls when playing (2600ms inactivity timer)
    LaunchedEffect(controlsVisible, isPlaying, interactionTick) {
        if (!isPlaying) {
            controlsVisible = true
        } else if (controlsVisible) {
            delay(2600L)
            controlsVisible = false
        }
    }

    // Resolve InnerTube stream sources
    LaunchedEffect(trailerUrl) {
        if (trailerUrl.isBlank()) {
            isBuffering = false
            latestOnPlaybackFailure.value?.invoke()
            return@LaunchedEffect
        }
        isBuffering = true
        // A catalog-provided direct video is already a playable source.
        // Do not send it to a platform-specific resolver.
        val resolved = if (directUrl != null) {
            TrailerPlaybackSource(directUrl)
        } else {
            withContext(Dispatchers.IO) {
                TrailerPlaybackResolver.resolveFromYouTubeUrl(trailerUrl)
            }
        }
        if (resolved == null) {
            isBuffering = false
            latestOnPlaybackFailure.value?.invoke()
        } else {
            playbackSource = resolved
        }
    }

    val source = playbackSource

    // Build the player when playbackSource is resolved. The request carries
    // exactly the setup this surface used inline: extracted streams get
    // chunked range transfer, direct media does not; fast-start buffering;
    // muted start and autoplay as before. Repeat stays off in the adapter.
    val tavroPlayer = remember(source, directUrl) {
        if (source == null) null
        else ExoPlayerTavroPlayer(context, PlaybackMode.HERO_DETAILS).apply {
            load(
                PlaybackRequest(
                    url = source.videoUrl,
                    audioUrl = source.audioUrl?.takeIf { it.isNotBlank() },
                    autoPlay = autoPlay,
                    startMuted = isMuted,
                    bufferingProfile = BufferingProfile.FAST_START,
                    preferRangeChunkedTransfer = directUrl == null,
                )
            )
        }
    }

    // Auto-hide play/pause indicator after 700ms (built-in top chrome mode)
    LaunchedEffect(showPlayPauseIndicator) {
        if (showPlayPauseIndicator) {
            delay(700L)
            showPlayPauseIndicator = false
        }
    }

    // Engine state -> the same UI state the inline listener drove. State
    // (not one-shot events) carries first-frame and error, so nothing is
    // lost if the engine reports before this collector subscribes.
    LaunchedEffect(tavroPlayer) {
        val player = tavroPlayer ?: return@LaunchedEffect
        var handledFirstFrame = false
        var handledError = false
        player.state.collect { playerState ->
            when (playerState.phase) {
                PlaybackPhase.BUFFERING, PlaybackPhase.LOADING -> {
                    isBuffering = true
                }
                PlaybackPhase.PLAYING -> {
                    isBuffering = false
                    isPlayerReady = true
                }
                PlaybackPhase.PAUSED -> {
                    isBuffering = false
                    isPlayerReady = true
                }
                PlaybackPhase.ENDED -> {
                    // The popup ends playback instead of looping.
                    isBuffering = false
                    controlsVisible = true
                }
                PlaybackPhase.IDLE, PlaybackPhase.ERROR -> Unit
            }
            isPlaying = playerState.isPlaying
            if (playerState.isPlaying) {
                isBuffering = false
            }
            if (playerState.firstFrameRendered && !handledFirstFrame) {
                handledFirstFrame = true
                hasRenderedFirstFrame = true
                isBuffering = false
                isPlayerReady = true
            }
            val playerError = playerState.error
            if (playerState.phase == PlaybackPhase.ERROR &&
                playerError != null && !handledError
            ) {
                handledError = true
                android.util.Log.w(
                    "TavroTrailer",
                    "Trailer error code=${playerError.platformCode} cause=${playerError.message}"
                )
                playerContainer?.detachPlayer(player)
                if (directUrl == null) TrailerPlaybackResolver.invalidateCache(trailerUrl)
                isBuffering = false
                isPlaying = false
                latestOnPlaybackFailure.value?.invoke()
            }
        }
    }

    // Lifecycle observers and surface binding, as before.
    DisposableEffect(tavroPlayer, lifecycleOwner) {
        fun detachVideoSurface() {
            tavroPlayer?.let { playerContainer?.detachPlayer(it) }
        }

        tavroPlayer?.onVideoSizeChanged = { width, height, pixelRatio ->
            playerContainer?.setVideoSize(width, height, pixelRatio)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    tavroPlayer?.pause()
                    detachVideoSurface()
                }
                Lifecycle.Event.ON_RESUME -> {
                    tavroPlayer?.let { player ->
                        playerContainer?.attachPlayer(player)
                        if (autoPlay && isPlaying) {
                            player.play()
                        }
                    }
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tavroPlayer?.onVideoSizeChanged = null
            detachVideoSurface()
            tavroPlayer?.stop()
            tavroPlayer?.release()
            playerContainer = null
        }
    }

    // React to mute toggle
    LaunchedEffect(tavroPlayer, isMuted) {
        tavroPlayer?.setMuted(isMuted)
    }

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val overlayFill = TavroGlassTokens.chromeFill(isAmoled)

    val surfaceAlpha by animateFloatAsState(
        targetValue = if (hasRenderedFirstFrame) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "trailerSurfaceAlpha"
    )

    Box(
        modifier = modifier
            .background(Color.Black)
            .clipToBounds()
    ) {
        // 0. Backdrop / Poster placeholder before first frame
        if (!posterUrl.isNullOrBlank() && !hasRenderedFirstFrame) {
            AppAsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.55f }
            )
        }

        // 1. Native TextureView Video Surface
        if (tavroPlayer != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = surfaceAlpha },
                factory = { viewContext ->
                    TrailerTextureContainer(viewContext).apply {
                        layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                        attachPlayer(tavroPlayer)
                        playerContainer = this
                    }
                },
                update = { container ->
                    playerContainer = container
                    container.attachPlayer(tavroPlayer)
                }
            )
        }

        // 2. Gesture overlay for interaction
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (showBuiltInTopChrome) {
                            tavroPlayer?.let { player ->
                                if (player.state.value.isPlaying) {
                                    player.pause()
                                } else {
                                    player.play()
                                }
                                showPlayPauseIndicator = true
                            }
                        } else {
                            controlsVisible = !controlsVisible
                            interactionTick++
                        }
                    }
                )
        )

        if (showBuiltInTopChrome) {
            // Top gradient scrim so native overlay buttons remain legible
            ImageTopScrim(modifier = Modifier.align(Alignment.TopCenter))

            // Center Loading spinner while initializing/buffering
            AnimatedVisibility(
                visible = isBuffering && !isPlaying,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = HudExitEasing)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .clip(CircleShape)
                        .background(overlayFill),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(Dimens.iconL)
                    )
                }
            }

            // Center Play / Pause momentary flash indicator
            AnimatedVisibility(
                visible = showPlayPauseIndicator,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationSnap, easing = Motion.EaseOutQuint)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = HudExitEasing)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.spacing56)
                        .clip(CircleShape)
                        .background(overlayFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) LucideIcons.Play else LucideIcons.Pause,
                        contentDescription = if (isPlaying) "Playing" else "Paused",
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconXL)
                    )
                }
            }

            // Top-Right Native Controls: Mute toggle & Close button (48dp touch targets)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spacing8),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .clip(ShapeFull)
                        .clickable { isMuted = !isMuted }
                        .tvFocusable(shape = ShapeFull),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(overlayFill)
                            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                    }
                }

                if (onCloseVideo != null) {
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .clip(ShapeFull)
                            .clickable {
                                tavroPlayer?.pause()
                                onCloseVideo()
                            }
                            .tvFocusable(shape = ShapeFull),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(overlayFill)
                                .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LucideIcons.Close,
                                contentDescription = "Close trailer",
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }
                    }
                }
            }
        } else {
            // Clean Cinema mode controls overlay
            AnimatedVisibility(
                visible = controlsVisible || !isPlaying || isBuffering,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = HudExitEasing)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Subtle bottom gradient scrim
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(Dimens.spacing64)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                )
                            )
                    )

                    // Center Play/Pause Glass Pill (56dp circle)
                    Box(
                        modifier = Modifier.align(Alignment.Center),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isBuffering && !hasRenderedFirstFrame) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.spacing56)
                                    .clip(CircleShape)
                                    .background(overlayFill)
                                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(Dimens.iconL)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.spacing56)
                                    .clip(CircleShape)
                                    .background(overlayFill)
                                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, CircleShape)
                                    .pressable(
                                        role = Role.Button,
                                        onClickLabel = if (isPlaying) "Pause" else "Play",
                                        onClick = {
                                            tavroPlayer?.let { player ->
                                                if (player.state.value.isPlaying) {
                                                    player.pause()
                                                } else {
                                                    player.play()
                                                }
                                            }
                                            interactionTick++
                                        }
                                    )
                                    .tvFocusable(shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) LucideIcons.Pause else LucideIcons.Play,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(Dimens.iconL)
                                )
                            }
                        }
                    }

                    // Bottom-Right Control Pill Row (48dp touch targets)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(Dimens.spacing8),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(ShapeM)
                                .pressable(
                                    role = Role.Button,
                                    onClickLabel = if (isMuted) "Unmute" else "Mute",
                                    onClick = {
                                        isMuted = !isMuted
                                        interactionTick++
                                    }
                                )
                                .tvFocusable(shape = ShapeM),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.spacing40)
                                    .clip(ShapeM)
                                    .background(overlayFill)
                                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeM),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isMuted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = Color.White,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                            }
                        }

                        if (onToggleFullscreen != null) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.minTouchTarget)
                                    .clip(ShapeM)
                                    .pressable(
                                        role = Role.Button,
                                        onClickLabel = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                        onClick = {
                                            onToggleFullscreen()
                                            interactionTick++
                                        }
                                    )
                                    .tvFocusable(shape = ShapeM),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(Dimens.spacing40)
                                        .clip(ShapeM)
                                        .background(overlayFill)
                                        .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeM),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFullscreen) LucideIcons.FullscreenExit else LucideIcons.Fullscreen,
                                        contentDescription = if (isFullscreen) "Exit Fullscreen" else "Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconM)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private class TrailerTextureContainer(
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
        if (attachedPlayer === player) return
        attachedPlayer?.detachTextureView(textureView)
        attachedPlayer = player
        player.attachTextureView(textureView)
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
