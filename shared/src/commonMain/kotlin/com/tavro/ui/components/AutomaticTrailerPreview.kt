package com.tavro.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import com.tavro.core.model.MediaDetail
import com.tavro.core.trailer.TrailerPreviewCandidate
import com.tavro.core.trailer.TrailerPreviewPolicy
import com.tavro.core.trailer.TrailerPreviewSource
import com.tavro.core.trailer.orderedHeroTrailerIds
import com.tavro.player.PlaybackMode
import com.tavro.player.TavroPlayerFactory
import com.tavro.ui.player.HeroTrailerPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

// Hero next batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
// AutomaticTrailerPreview rebound from the Android-only player surface to
// the landed HeroTrailerPlayer (PlayerSurface expect/actuals, 071e4dc).
// Landed in this file: PreviewLease, resolveArtworkTrailer,
// AutomaticTrailerPreview. Held from the original file, exact blockers:
// - rememberTrailerPreviewAllowed: lifecycle/connectivity/power-saver are
//   platform signals with no landed common expect/actual or services API
//   yet; the caller folds that decision into [eligible] meanwhile.
// - rememberHomeTrailerSource: core/repository is absent at head and the
//   trailer extraction prefetch it calls has not landed either.
// - NativeTrailerMuteButton: its glass mute orb has not landed in
//   ui/details yet. Those three land as edits to this file later; the
//   PR #77 copy of this file must be excluded whole-file at combine.

/** Only the foreground, visible destination may own an autoplay player. */
private object PreviewLease {
    val owner = MutableStateFlow<Any?>(null)
    fun acquire(token: Any) { owner.value = token }
    fun release(token: Any) { owner.compareAndSet(token, null) }
}

/**
 * Hero selection: the YouTube trailer resolved through the in-app
 * extraction backend is the primary source. Explicit direct-media URLs
 * from catalog metadata are only a fallback — tried when no YouTube
 * trailer exists, or when every YouTube candidate fails to extract/play.
 * Preferring direct URLs first left heroes blank whenever a catalog CDN
 * link was dead, geo-blocked or hotlink-protected, even though a playable
 * YouTube trailer was available.
 */
internal fun resolveArtworkTrailer(detail: MediaDetail): TrailerPreviewSource? {
    val candidates = detail.trailers.map { TrailerPreviewCandidate(it.url, it.type, it.title) } +
        listOf(TrailerPreviewCandidate(detail.trailerUrl, "Trailer"))
    val direct = TrailerPreviewPolicy.select(candidates.filter { TrailerPreviewPolicy.directMediaUrl(it.url) != null })
        as? TrailerPreviewSource.Direct
    val youtubeIds = orderedHeroTrailerIds(detail.trailers, detail.trailerUrl)
    if (youtubeIds.isNotEmpty()) {
        return TrailerPreviewSource.YouTube(
            videoId = youtubeIds.first(),
            fallbackVideoIds = youtubeIds.drop(1),
            fallbackDirectUrls = direct?.let { listOf(it.url) + it.fallbackUrls }.orEmpty(),
        )
    }
    return direct
}

/**
 * Direct-media trailer video fills the existing artwork behind static
 * title/action overlays. YouTube sources autoplay through the ambient
 * backdrop player (extraction backend) instead.
 *
 * [factory] is caller-supplied until the player-factory provider decision
 * lands (no Android/JVM factory exists yet, so no caller can reach
 * playback on those targets through this composable; the iOS entry can
 * pass its factory directly). [mode] defaults to the home hero; the
 * details hero passes [PlaybackMode.HERO_DETAILS]. Every other parameter
 * keeps the original name, order and default so the home/details call
 * sites only gain the factory (and mode) argument when they land.
 */
@Composable
internal fun AutomaticTrailerPreview(
    source: TrailerPreviewSource.Direct,
    factory: TavroPlayerFactory,
    eligible: Boolean,
    startWithSound: Boolean = false,
    nativeMuted: Boolean = !startWithSound,
    delaySeconds: Int = 0,
    modifier: Modifier = Modifier,
    onBusyChanged: (Boolean) -> Unit = {},
    onFinished: () -> Unit = {},
    onFailure: () -> Unit = {},
    onFirstFrame: () -> Unit = {},
    mode: PlaybackMode = PlaybackMode.HERO_HOME,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var visible by remember { mutableStateOf(false) }
    var finished by remember(source) { mutableStateOf(false) }
    var activeSource by remember(source) { mutableStateOf(source) }
    val token = remember(source) { Any() }
    val owner by PreviewLease.owner.collectAsState()
    val canMount = TrailerPreviewPolicy.canMount(eligible, !finished, visible, size.width, size.height)
    var delayReady by remember(source, delaySeconds) { mutableStateOf(delaySeconds == 0) }
    LaunchedEffect(canMount, source, delaySeconds) {
        delayReady = false
        if (canMount) {
            delay(delaySeconds.coerceIn(0, 10) * 1000L)
            delayReady = true
        }
    }
    val mayMount = canMount && delayReady
    DisposableEffect(mayMount, token) {
        if (mayMount) PreviewLease.acquire(token)
        onDispose { PreviewLease.release(token) }
    }
    val latestBusy by rememberUpdatedState(onBusyChanged)
    val latestFinished by rememberUpdatedState(onFinished)
    val latestFailure by rememberUpdatedState(onFailure)
    Box(
        modifier = modifier.onGloballyPositioned { coordinates ->
            size = coordinates.size
            val bounds = coordinates.boundsInWindow()
            val total = size.width.toFloat() * size.height.toFloat()
            // Only autoplay a native artwork preview when most of it is visible.
            visible = coordinates.isAttached && total > 0f &&
                bounds.width * bounds.height / total >= 0.55f
        }
    ) {
        if (mayMount && owner === token) {
            val attempt = activeSource
            key(attempt.url) {
                val done: () -> Unit = {
                    if (!finished && activeSource == attempt) {
                        finished = true
                        latestFinished()
                    }
                }
                val failed: () -> Unit = {
                    if (!finished && activeSource == attempt) {
                        val next = attempt.next()
                        if (next != null) {
                            activeSource = next
                        } else {
                            finished = true
                            latestFailure()
                        }
                    }
                }
                NativeArtworkPreview(
                    url = attempt.url,
                    factory = factory,
                    mode = mode,
                    muted = nativeMuted,
                    instant = delaySeconds == 0,
                    modifier = Modifier.fillMaxSize(),
                    onBusyChanged = latestBusy,
                    onFinished = done,
                    onFailure = failed,
                    onFirstFrame = { if (!finished && activeSource == attempt) onFirstFrame() }
                )
            }
        }
    }
}

@Composable
private fun NativeArtworkPreview(
    url: String,
    factory: TavroPlayerFactory,
    mode: PlaybackMode,
    muted: Boolean,
    instant: Boolean = false,
    modifier: Modifier,
    onBusyChanged: (Boolean) -> Unit,
    onFinished: () -> Unit,
    onFailure: () -> Unit,
    onFirstFrame: () -> Unit,
) {
    var rendered by remember(url) { mutableStateOf(false) }
    val previewAlpha by animateFloatAsState(
        if (rendered) 1f else 0f,
        tween(if (instant) 100 else 250),
        label = "nativeArtworkReveal",
    )
    val busy by rememberUpdatedState(onBusyChanged)
    val finish by rememberUpdatedState(onFinished)
    val fail by rememberUpdatedState(onFailure)
    val firstFrame by rememberUpdatedState(onFirstFrame)
    DisposableEffect(url) {
        busy(true)
        onDispose { busy(false) }
    }
    LaunchedEffect(url, rendered) {
        if (!rendered) {
            delay(15000)
            if (!rendered) fail()
        }
    }
    Box(modifier) {
        HeroTrailerPlayer(
            factory = factory,
            mode = mode,
            videoUrl = url,
            muted = muted,
            // Mounting is already visibility-gated by canMount + the lease
            // above; unmount (not a visibility pause) is the stop path.
            visible = true,
            onFirstFrame = {
                rendered = true
                firstFrame()
            },
            onError = { fail() },
            onEnded = { finish() },
            modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = previewAlpha },
        )
    }
}
