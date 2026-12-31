package com.tavro.ui.components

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tavro.core.trailer.TrailerPlaybackSource
import com.tavro.player.BufferingProfile
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.TavroPlayerFactory
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.longpress.ImageTopScrim
import com.tavro.ui.player.PlayerSurface
import com.tavro.ui.player.rememberTavroPlayer
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.HudExitEasing
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.pressable
import kotlinx.coroutines.delay

// Hero rebind round4 (sascio, 2026-12-31). Compile/device UNVERIFIED.
// TrailerPlayerSurface rebound from the Android-only ExoPlayer surface
// (app ui/components, 708L) onto the landed common player API:
// rememberTavroPlayer + PlayerSurface expect/actuals (071e4dc, Android
// actual landed with expert G batch G1 in big2) and PlayerState, whose
// isPlaying / isBuffering / firstFrameRendered / phase / error carry
// exactly what the two chrome modes render — no HeroTrailerPlayer API
// change needed (expert J's blocker, resolved at member level).
// Both chrome modes below are verbatim from :app except the engine
// calls (togglePlayPause / player.pause) and the surface itself.
// Same shape as AmbientBackdropPlayer / AutomaticTrailerPreview:
// caller supplies the factory and the already-resolved source;
// parameter names/order/defaults otherwise keep the original.
//
// Held from the original file, exact blockers:
// - TrailerPlaybackResolver.resolveFromYouTubeUrl (default maxHeight
//   1080) + InAppYouTubeExtractor + invalidateCache(trailerUrl) on
//   error: :core/:app only, no landed common services API. Caller
//   resolves and owns extraction failure + cache invalidation;
//   source == null here means "not resolved yet" (spinner, no
//   failure callback), so a caller that cannot resolve must not
//   mount this expecting onPlaybackFailure for that case. Playback
//   failure of a resolved source is reported once per source below.
// - YoutubeChunkedDataSourceFactory: G1 seam only
//   (dataSourceFactoryProvider injection); preferRangeChunkedTransfer
//   is set on the request and ignored without injection, so YouTube
//   hero streams may throttle until the factory provider lands.
// - LifecycleEventObserver pause/detach/resume: no landed common
//   lifecycle signal; caller folds resumed/scroll into `visible`.
//   Resume here only undoes a visibility pause — never a user pause,
//   ended, or error (the :app resume keyed off stale isPlaying).
// - fastStartLoadControl + TrailerTextureContainer centre-crop:
//   G1 engine/surface internals duplicate both; crop match vs :app
//   is a device check. :app copies stay until TrailerCardSheet and
//   MediaDetailsScreen stop importing the :app surface.
// - android.util.Log error line dropped; typed PlayerError is in
//   state for the caller/factory layer to log.

/**
 * Extracts a clean 11-character YouTube video ID from various URL formats.
 * Kept verbatim from :app; zero callers today — delete at entry dedup
 * if still callerless, do not silently grow new callers meanwhile.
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
 * Trailer player surface (details popup + cinema modes), rebound on
 * the common [com.tavro.player.TavroPlayer] API. [source] is the
 * caller-resolved stream (adaptive video+audio pair via
 * [TrailerPlaybackSource.audioUrl]); null while resolving.
 */
@Composable
fun TrailerPlayerSurface(
    source: TrailerPlaybackSource?,
    factory: TavroPlayerFactory,
    modifier: Modifier = Modifier,
    startMuted: Boolean = true,
    autoPlay: Boolean = true,
    posterUrl: String? = null,
    showBuiltInTopChrome: Boolean = true,
    isFullscreen: Boolean = false,
    visible: Boolean = true,
    onToggleFullscreen: (() -> Unit)? = null,
    onControlsVisibilityChanged: ((Boolean) -> Unit)? = null,
    onPlaybackFailure: (() -> Unit)? = null,
    onCloseVideo: (() -> Unit)? = null
) {
    val player = rememberTavroPlayer(factory, PlaybackMode.HERO_DETAILS)
    val state by player.state.collectAsState()

    val latestOnControlsVisibilityChanged = rememberUpdatedState(onControlsVisibilityChanged)
    val latestOnPlaybackFailure = rememberUpdatedState(onPlaybackFailure)

    var isMuted by remember { mutableStateOf(startMuted) }
    var showPlayPauseIndicator by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var pausedByVisibility by remember { mutableStateOf(false) }
    var syncLoadFailed by remember(source) { mutableStateOf(false) }
    var failureReported by remember(source) { mutableStateOf(false) }
    val latestMuted = rememberUpdatedState(isMuted)
    val latestAutoPlay = rememberUpdatedState(autoPlay)

    val isPlaying = state.isPlaying
    val hasRenderedFirstFrame = state.firstFrameRendered
    val hasFailed = syncLoadFailed || state.error != null
    val isBuffering = !hasFailed && state.phase != PlaybackPhase.ENDED &&
        (source == null || state.isBuffering || state.phase == PlaybackPhase.IDLE)

    // Load the resolved source; a new source replaces the old in the
    // engine, source -> null unloads. Final teardown (re-mute, stop,
    // release) is rememberTavroPlayer's dispose.
    DisposableEffect(player, source) {
        if (source == null || source.videoUrl.isBlank()) {
            player.stop()
        } else {
            // PlaybackRequest.heroTrailer equivalent with caller
            // autoPlay (heroTrailer hardcodes autoPlay = true):
            // FAST_START + chunked-transfer hint + adaptive pair.
            val outcome = player.load(
                PlaybackRequest(
                    url = source.videoUrl,
                    audioUrl = source.audioUrl?.takeIf { it.isNotBlank() },
                    autoPlay = latestAutoPlay.value,
                    startMuted = latestMuted.value,
                    bufferingProfile = BufferingProfile.FAST_START,
                    preferRangeChunkedTransfer = true,
                )
            )
            if (outcome is PlayerLoadOutcome.Rejected) syncLoadFailed = true
        }
        onDispose { }
    }

    // Playback failure, once per source (sync rejection or state error;
    // state is durable so a late collector cannot miss it).
    LaunchedEffect(hasFailed, source) {
        if (hasFailed && !failureReported) {
            failureReported = true
            latestOnPlaybackFailure.value?.invoke()
        }
    }

    // Caller-folded lifecycle/scroll visibility: pause on hide, resume
    // only a visibility pause on show.
    LaunchedEffect(player, visible) {
        if (!visible) {
            val phase = player.state.value.phase
            if (phase == PlaybackPhase.PLAYING ||
                phase == PlaybackPhase.BUFFERING ||
                phase == PlaybackPhase.LOADING
            ) {
                pausedByVisibility = true
                player.pause()
            }
        } else if (pausedByVisibility) {
            pausedByVisibility = false
            val phase = player.state.value.phase
            if (phase == PlaybackPhase.PAUSED ||
                phase == PlaybackPhase.LOADING ||
                phase == PlaybackPhase.BUFFERING
            ) {
                player.play()
            }
        }
    }

    fun togglePlayPause() {
        if (player.state.value.isPlaying) player.pause() else player.play()
    }

    // Notify controls visibility changes
    LaunchedEffect(controlsVisible, isPlaying) {
        latestOnControlsVisibilityChanged.value?.invoke(controlsVisible || !isPlaying)
    }

    // Auto-hide controls when playing (2600ms inactivity timer);
    // paused/ended/error brings them back (original ENDED behaviour).
    LaunchedEffect(controlsVisible, isPlaying, interactionTick) {
        if (!isPlaying) {
            controlsVisible = true
        } else if (controlsVisible) {
            delay(2600L)
            controlsVisible = false
        }
    }

    // Auto-hide play/pause indicator after 700ms (built-in top chrome mode)
    LaunchedEffect(showPlayPauseIndicator) {
        if (showPlayPauseIndicator) {
            delay(700L)
            showPlayPauseIndicator = false
        }
    }

    // React to mute toggle (initial value also applied via startMuted)
    LaunchedEffect(player, isMuted) {
        player.setMuted(isMuted)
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

        // 1. Native video surface (platform actual: Media3 TextureView
        // on Android via G1, MPVKit view on iOS; centre-crop is the
        // actual's job now, device-check against :app).
        PlayerSurface(
            player = player,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = surfaceAlpha }
        )

        // 2. Gesture overlay for interaction
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (showBuiltInTopChrome) {
                            togglePlayPause()
                            showPlayPauseIndicator = true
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
                                player.pause()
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
                                            togglePlayPause()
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
