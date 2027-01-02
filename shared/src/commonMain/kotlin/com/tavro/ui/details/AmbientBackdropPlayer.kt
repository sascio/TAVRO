package com.tavro.ui.details

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import com.tavro.core.trailer.TrailerPlaybackSource
import com.tavro.player.PlaybackMode
import com.tavro.player.TavroPlayerFactory
import com.tavro.ui.player.HeroTrailerPlayer
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import kotlinx.coroutines.delay

// Hero rebind batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
// AmbientBackdropPlayer rebound from the Android-only ExoPlayer surface
// to the landed HeroTrailerPlayer (PlayerSurface expect/actuals,
// 071e4dc; Android actual = expert G batch G1, staged, not yet landed
// at staging time). Same shape as the landed AutomaticTrailerPreview
// rebind (145100d): caller supplies the factory and the already
// resolved source(s); parameter names/order/defaults otherwise keep
// the original so the HeroCarousel / MediaDetailsScreen call sites
// only gain the factory argument and swap trailerUrls for resolved
// sources when they land.
//
// Landed in this file: both AmbientBackdropPlayer overloads (ordered
// candidate failover, first-candidate start delay, fallbacks start
// immediately), AmbientBackdropPlayerSurface (first-frame crossfade
// timings, canPlay visibility pause/resume, muted autoplay, ended /
// error / dispose callback sequencing).
//
// Held from the original file, exact blockers:
// - TrailerPlaybackResolver.resolveFromYouTubeUrl(maxHeight = 720)
//   candidate extraction (+ cache invalidate on error, prefetch):
//   the resolver and InAppYouTubeExtractor are :core/:app code with
//   no landed common expect/actual or services API yet, so the
//   caller resolves candidates and folds extraction failure into
//   the candidate list it passes. The 720p cap stays resolver-side
//   (expert D/G: no cap field in PlaybackRequest, do not invent).
//   Extraction no longer runs parallel with the start delay; the
//   delay below is a pure mount delay until the resolver lands.
// - Letterbox zoom (LetterboxSampler sampling the TextureView,
//   LetterboxTracker, TrailerLetterboxCache, 1600ms pre-reveal
//   gate): detector/tracker/cache are landed in this package, but
//   there is no common frame-sampler expect/actual to feed them,
//   so scale stays 1f and reveal is not zoom-gated meanwhile.
//   Letterboxed trailers show their bars until the sampler lands.
// - LifecycleEventObserver ON_PAUSE/ON_STOP pause+detach and
//   ON_RESUME re-attach+play, repeatOnLifecycle sampling loop:
//   no landed common lifecycle signal; the caller folds resumed /
//   connectivity / power-saver / reduce-motion into [canPlay]
//   (rememberTrailerPreviewAllowed, itself held from
//   AutomaticTrailerPreview) exactly as both call sites already do.
// - 100ms volume ramp on mute flips: HeroTrailerPlayer exposes
//   muted only, so flips are instant engine setMuted until a fade
//   parameter (TavroPlayer.setVolume(fadeMs) exists below it) is
//   decided. Reduce-motion already snapped, so only the animated
//   case changes.
// - fastStartLoadControl / HeroTrailerTextureContainer: engine and
//   surface internals now (expert G G1 duplicates the fast-start
//   numbers and the centre-crop container in androidMain); the
//   :app copies stay until app AutomaticTrailerPreview /
//   TrailerPlayerSurface stop importing them.
// - onPlaybackActive stall semantics: the original reported
//   isPlaying && firstFrame && canPlay, so a mid-playback stall
//   toggled it false. HeroTrailerPlayer has no playing-changed
//   callback, so this reports firstFrame && canPlay and a stall
//   does not toggle it. Exact semantics need a callback addition
//   on HeroTrailerPlayer; not invented here.
//
// The PR #77 copy of this file must be excluded whole-file at
// combine; held pieces land as edits to this file later.

/**
 * Ambient backdrop trailer over one already-resolved stream pair.
 * YouTube-page candidates are resolved by the caller (see held list
 * above); [source] is the raw video (+ adaptive audio) URL pair.
 */
@Composable
fun AmbientBackdropPlayer(
    source: TrailerPlaybackSource,
    factory: TavroPlayerFactory,
    canPlay: Boolean,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) = AmbientBackdropPlayer(
    sources = listOf(source),
    factory = factory,
    canPlay = canPlay,
    isMuted = isMuted,
    delaySeconds = delaySeconds,
    onPlaybackActive = onPlaybackActive,
    onPlaybackError = onPlaybackError,
    onPlaybackFinished = onPlaybackFinished,
    modifier = modifier
)

/**
 * Hero player over an ordered candidate list: when a candidate
 * errors during playback the next resolved trailer for the title
 * is tried immediately instead of the hero giving up. Only when
 * every candidate fails is [onPlaybackError] reported. Extraction
 * failure is the caller's side of the same policy: a candidate
 * that cannot be resolved never enters this list.
 */
@Composable
fun AmbientBackdropPlayer(
    sources: List<TrailerPlaybackSource>,
    factory: TavroPlayerFactory,
    canPlay: Boolean,
    isMuted: Boolean = true,
    delaySeconds: Int = 0,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val candidates = remember(sources) {
        sources.filter { it.videoUrl.isNotBlank() }.distinctBy { it.videoUrl }
    }
    if (candidates.isEmpty()) return

    val currentOnPlaybackError by rememberUpdatedState(onPlaybackError)
    var candidateIndex by remember(candidates) { mutableStateOf(0) }

    // Hero timing: the player only mounts once the configured start
    // delay (0 = Instant) has elapsed. Fallback candidates start at
    // once, with no second delay, so the delay is keyed to the
    // candidate list, not to the index.
    var delayReady by remember(candidates, delaySeconds) {
        mutableStateOf(delaySeconds == 0)
    }
    LaunchedEffect(candidates, delaySeconds) {
        if (delaySeconds > 0) {
            delay(delaySeconds.coerceIn(0, 10) * 1000L)
            delayReady = true
        }
    }

    val current = candidates.getOrNull(candidateIndex)
    if (current != null && delayReady) {
        key(current.videoUrl) {
            AmbientBackdropPlayerSurface(
                source = current,
                factory = factory,
                canPlay = canPlay,
                isMuted = isMuted,
                instant = delaySeconds == 0,
                onPlaybackActive = onPlaybackActive,
                onPlaybackError = {
                    if (candidateIndex + 1 < candidates.size) {
                        candidateIndex += 1
                    } else {
                        currentOnPlaybackError()
                    }
                },
                onPlaybackFinished = onPlaybackFinished,
                modifier = modifier
            )
        }
    } else {
        Box(modifier = modifier)
    }
}

@Composable
private fun AmbientBackdropPlayerSurface(
    source: TrailerPlaybackSource,
    factory: TavroPlayerFactory,
    canPlay: Boolean,
    isMuted: Boolean,
    instant: Boolean = false,
    onPlaybackActive: (Boolean) -> Unit,
    onPlaybackError: () -> Unit,
    onPlaybackFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestOnPlaybackActive by rememberUpdatedState(onPlaybackActive)
    val latestOnPlaybackError by rememberUpdatedState(onPlaybackError)
    val latestOnPlaybackFinished by rememberUpdatedState(onPlaybackFinished)

    var hasRenderedFirstFrame by remember(source) { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current

    // The hero trailer is revealed over the artwork with a 300ms
    // fade once frames render (120ms in Instant mode); hiding is
    // 150ms. Letterbox zoom applied afterwards in the original is
    // held (see file header), so no scale is applied here.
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

    // Playback-active reporting: first frame + canPlay (stall
    // semantics held, see file header). canPlay flipping false
    // reports inactive immediately, matching the original pause
    // path; dispose reports inactive so artwork state never sticks.
    LaunchedEffect(hasRenderedFirstFrame, canPlay) {
        latestOnPlaybackActive(hasRenderedFirstFrame && canPlay)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnPlaybackActive(false) }
    }

    Box(modifier = modifier) {
        HeroTrailerPlayer(
            factory = factory,
            mode = PlaybackMode.AMBIENT,
            videoUrl = source.videoUrl,
            audioUrl = source.audioUrl?.takeIf { it.isNotBlank() },
            muted = isMuted,
            // canPlay is the visibility/lifecycle gate the callers
            // already compute; HeroTrailerController pauses on
            // false and resumes only a visibility pause on true.
            visible = canPlay,
            onFirstFrame = { hasRenderedFirstFrame = true },
            onError = {
                latestOnPlaybackActive(false)
                latestOnPlaybackError()
            },
            onEnded = {
                // The hero trailer does not loop: playback ends
                // and the artwork comes back.
                latestOnPlaybackActive(false)
                latestOnPlaybackFinished()
            },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer { alpha = playerAlpha },
        )
    }
}
