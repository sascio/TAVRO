package com.tavro.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.tavro.ui.details.HeroTrailerTextureContainer
import com.tavro.ui.details.LiquidMuteOrb
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.repository.ProviderRepository
import com.tavro.core.model.MediaDetail
import com.tavro.core.trailer.TrailerPreviewSource
import com.tavro.core.trailer.orderedHeroTrailerIds
import com.tavro.core.trailer.TrailerPreviewCandidate
import com.tavro.core.trailer.TrailerPerfContract
import com.tavro.core.trailer.TrailerPerfLog
import com.tavro.core.trailer.TrailerPreviewPolicy
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.util.ConnectivityObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
=======
import kotlinx.coroutines.withTimeoutOrNull
>>>>>>> remote
import dev.chrisbanes.haze.HazeState

/** Only the foreground, visible destination may own an autoplay player. */
private object PreviewLease {
    val owner = MutableStateFlow<Any?>(null)
    fun acquire(token: Any) { owner.value = token }
    fun release(token: Any) { owner.compareAndSet(token, null) }
}

@Composable
internal fun rememberTrailerPreviewAllowed(enabled: Boolean): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val online by remember(context) { ConnectivityObserver.getInstance(context).isConnected }.collectAsState(initial = false)
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    var powerSaver by remember(powerManager) { mutableStateOf(powerManager?.isPowerSaveMode == true) }
    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                powerSaver = powerManager?.isPowerSaveMode == true
            }
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess
        onDispose { if (registered) runCatching { context.unregisterReceiver(receiver) } }
    }
    return TrailerPreviewPolicy.mayPreview(enabled, resumed, online, powerSaver, LocalReduceMotion.current)
}

/**
 * Hero selection, StreamBridge-style: the YouTube trailer resolved through
 * the in-app extraction backend (InAppYouTubeExtractor via
 * TrailerPlaybackResolver, token-free InnerTube clients with probe-based
 * fallback) is the primary source. Explicit direct-media URLs from catalog
 * metadata are only a fallback — tried when no YouTube trailer exists, or
 * when every YouTube candidate fails to extract/play. Preferring direct
 * URLs first left heroes blank whenever a catalog CDN link was dead,
 * geo-blocked or hotlink-protected, even though a playable YouTube
 * trailer was available.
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

@Composable
internal fun rememberHomeTrailerSource(
    item: MediaItem?,
    enabled: Boolean,
    nextItem: MediaItem? = null,
    instant: Boolean = false,
): TrailerPreviewSource? {
    val cache = remember { linkedMapOf<String, TrailerPreviewSource?>() }
    // One in-flight metadata load per slide identity, shared by the
    // current-slide and next-slide effects: advancing to a slide whose
    // prefetch is still running joins that load instead of cancelling
    // it and restarting getDetails from zero. Loads run in this scope
    // (not in either effect), so an effect key change does not kill
    // them; failure/timeout still yields null exactly as before.
    val metadataScope = rememberCoroutineScope()
    val metadataJoiner = remember { InFlightJoiner<MediaDetail>(metadataScope) }
    val identity = item?.let { "${it.provider}:${it.type}:${it.id}" }
    var trailer by remember(identity) { mutableStateOf(identity?.let { cache[it] }) }
    LaunchedEffect(identity, enabled, instant) {
        if (!enabled || item == null || identity == null || item.type == MediaType.LIVE_TV || item.id.isBlank()) return@LaunchedEffect
        if (cache.containsKey(identity)) {
            trailer = cache[identity]
            return@LaunchedEffect
        }
        // Overlap slice: extraction cannot start until metadata names
        // the trailer, but its watch-config preparation does not depend
        // on the trailer. In Instant mode warm it concurrently with the
        // metadata fetch instead of serially after it. Best-effort and
        // cache-gated inside the extractor; a swipe away cancels this
        // wait, not the warm fetch itself.
        if (instant) {
            launch {
                com.tavro.core.trailer.TrailerPlaybackResolver.warmExtraction()
            }
        }
        val metadataStartedMs = TrailerPerfLog.nowMs()
        val metadata = metadataJoiner.join(identity) {
            ProviderRepository.Default.getDetails(item, providerName = item.provider)
        }
        coroutineContext.ensureActive()
        TrailerPerfLog.log(
            TrailerPerfContract.Event.HOME_METADATA, TrailerPerfLog.nowMs() - metadataStartedMs,
            "outcome=${if (metadata != null) "ok" else "null_or_timeout"}",
        )
        val found = metadata?.let(::resolveArtworkTrailer)
        if (metadata != null) {
            if (cache.size >= 24) cache.remove(cache.keys.first())
            cache[identity] = found
        }
        trailer = found
        Log.d("TavroHeroTrailer", if (found != null) "Home metadata trailer ready" else "Home metadata has no supported trailer")
    }
    // Instant mode: warm the next carousel slide (metadata + extraction)
    // while the current hero plays, so swiping/auto-advancing to it starts
    // the trailer with no extraction wait.
    val nextIdentity = nextItem?.let { "${it.provider}:${it.type}:${it.id}" }
    LaunchedEffect(nextIdentity, enabled, instant) {
        if (!enabled || !instant || nextItem == null || nextIdentity == null ||
            nextItem.type == MediaType.LIVE_TV || nextItem.id.isBlank() ||
            nextIdentity == identity
        ) return@LaunchedEffect
        val found = if (cache.containsKey(nextIdentity)) {
            cache[nextIdentity]
        } else {
            val metadata = metadataJoiner.join(nextIdentity) {
                ProviderRepository.Default.getDetails(nextItem, providerName = nextItem.provider)
            }
            coroutineContext.ensureActive()
            val resolved = metadata?.let(::resolveArtworkTrailer)
            if (metadata != null) {
                if (cache.size >= 24) cache.remove(cache.keys.first())
                cache[nextIdentity] = resolved
            }
            resolved
        }
        if (found is TrailerPreviewSource.YouTube) {
            com.tavro.core.trailer.TrailerPlaybackResolver.prefetch(
                "https://www.youtube.com/watch?v=${found.videoId}",
                maxHeight = 720,
            )
        }
    }
    return trailer
}

/**
 * Direct-media trailer video fills the existing artwork behind static
 * title/action overlays. YouTube sources autoplay through
 * AmbientBackdropPlayer (extraction backend) instead.
 */
@Composable
internal fun AutomaticTrailerPreview(
    source: TrailerPreviewSource.Direct,
    eligible: Boolean,
    startWithSound: Boolean = false,
    nativeMuted: Boolean = !startWithSound,
    delaySeconds: Int = 0,
    modifier: Modifier = Modifier,
    onBusyChanged: (Boolean) -> Unit = {},
    onFinished: () -> Unit = {},
    onFailure: () -> Unit = {},
    onFirstFrame: () -> Unit = {},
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

@OptIn(UnstableApi::class)
@Composable
private fun NativeArtworkPreview(
    url: String,
    muted: Boolean,
    instant: Boolean = false,
    modifier: Modifier,
    onBusyChanged: (Boolean) -> Unit,
    onFinished: () -> Unit,
    onFailure: () -> Unit,
    onFirstFrame: () -> Unit,
) {
    val context = LocalContext.current
    val player = remember(url) {
            ExoPlayer.Builder(context)
                .setLoadControl(com.tavro.ui.details.fastStartLoadControl(instant))
                .build()
        }
    var rendered by remember(url) { mutableStateOf(false) }
    var container by remember(url) { mutableStateOf<HeroTrailerTextureContainer?>(null) }
    val previewAlpha by animateFloatAsState(if (rendered) 1f else 0f, tween(if (instant) 100 else 250), label = "nativeArtworkReveal")
    val busy by rememberUpdatedState(onBusyChanged)
    val finish by rememberUpdatedState(onFinished)
    val fail by rememberUpdatedState(onFailure)
    val firstFrame by rememberUpdatedState(onFirstFrame)
    DisposableEffect(player, url) {
        busy(true)
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { container?.setVideoSize(videoSize) }
            override fun onRenderedFirstFrame() {
                rendered = true
                firstFrame()
                Log.d("TavroHeroTrailer", "Native preview first frame")
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finish()
            }
            override fun onPlayerError(error: PlaybackException) {
                Log.w("TavroHeroTrailer", "Native preview error code=${error.errorCode}")
                fail()
            }
        }
        player.addListener(listener)
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.volume = if (muted) 0f else 1f
        player.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
        onDispose {
            player.removeListener(listener)
            container?.detachPlayer(player)
            player.release()
            busy(false)
        }
    }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(rendered) {
        if (!rendered) {
            delay(15000)
            if (!rendered) {
                Log.w("TavroHeroTrailer", "Native preview first-frame timeout")
                fail()
            }
        }
    }
    Box(modifier) {
        AndroidView(
            factory = { viewContext ->
                HeroTrailerTextureContainer(viewContext).apply {
                    attachPlayer(player)
                    setVideoSize(player.videoSize)
                    container = this
                }
            },
            modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = previewAlpha }
        )

    }
}

/**
 * Hero trailer mute toggle. Delegates to [LiquidMuteOrb] so the mute button
 * carries the exact same glass surface, 40dp footprint and press feel as the
 * details back orb instead of a plain dark circle.
 */
@Composable
internal fun NativeTrailerMuteButton(
    muted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = true,
    scrollDockFraction: Float? = null
) {
    LiquidMuteOrb(
        isMuted = muted,
        onToggle = onToggle,
        modifier = modifier,
        hazeState = hazeState,
        isOverArtwork = isOverArtwork,
        scrollDockFraction = scrollDockFraction
    )
}

