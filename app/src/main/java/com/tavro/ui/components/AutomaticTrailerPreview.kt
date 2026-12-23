package com.tavro.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.tavro.ui.details.HeroTrailerTextureContainer
import com.tavro.ui.icons.LucideIcons
import android.util.Log
import android.view.View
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.tavro.R
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.repository.ProviderRepository
import com.tavro.core.model.MediaDetail
import com.tavro.core.trailer.TrailerPreviewSource
import com.tavro.core.trailer.TrailerPreviewCandidate
import com.tavro.core.trailer.TrailerPreviewPolicy
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.util.ConnectivityObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull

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

/** Use the same exact metadata service as Details; no title-only guesses or stream extraction. */
internal fun resolveArtworkTrailer(detail: MediaDetail): TrailerPreviewSource? =
    TrailerPreviewPolicy.select(
        detail.trailers.map { TrailerPreviewCandidate(it.url, it.type, it.title) } +
            listOf(TrailerPreviewCandidate(detail.trailerUrl, "Trailer"))
    )

@Composable
internal fun rememberHomeTrailerSource(item: MediaItem?, enabled: Boolean): TrailerPreviewSource? {
    val cache = remember { linkedMapOf<String, TrailerPreviewSource?>() }
    val identity = item?.let { "${it.provider}:${it.type}:${it.id}" }
    var trailer by remember(identity) { mutableStateOf(identity?.let { cache[it] }) }
    LaunchedEffect(identity, enabled) {
        if (!enabled || item == null || identity == null || item.type == MediaType.LIVE_TV || item.id.isBlank()) return@LaunchedEffect
        if (cache.containsKey(identity)) {
            trailer = cache[identity]
            return@LaunchedEffect
        }
        val metadata = try {
            withTimeoutOrNull(9000) {
                ProviderRepository.Default.getDetails(item, providerName = item.provider)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        coroutineContext.ensureActive()
        val found = metadata?.let(::resolveArtworkTrailer)
        if (metadata != null) {
            if (cache.size >= 24) cache.remove(cache.keys.first())
            cache[identity] = found
        }
        trailer = found
        Log.d("TavroHeroTrailer", if (found != null) "Home metadata trailer ready" else "Home metadata has no supported trailer")
    }
    return trailer
}

/**
 * A single full-width artwork plane. The fallback image is exactly the
 * player bounds, not an additional poster surrounding the video. Neither
 * app chrome nor scrims obscure the official embed.
 */
@Composable
internal fun OfficialTrailerArtwork(
    source: TrailerPreviewSource.YouTube,
    posterUrl: String?,
    eligible: Boolean,
    startWithSound: Boolean,
    delaySeconds: Int,
    modifier: Modifier,
    onBusyChanged: (Boolean) -> Unit,
    onFinished: () -> Unit,
    onFailure: () -> Unit
) {
    Box(modifier.background(Color.Black)) {
        AsyncImage(model = posterUrl, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        AutomaticTrailerPreview(
            source = source, eligible = eligible, startWithSound = startWithSound,
            delaySeconds = delaySeconds, modifier = Modifier.fillMaxSize(),
            onBusyChanged = onBusyChanged, onFinished = onFinished, onFailure = onFailure
        )
    }
}

/**
 * Renders directly inside the existing artwork. The caller places a direct
 * native texture behind static title/action overlays, or an unobscured
 * official embed in the artwork's non-overlay region. Static artwork remains
 * under both, and no separate poster panel or frame is added.
 */
@Composable
internal fun AutomaticTrailerPreview(
    source: TrailerPreviewSource,
    eligible: Boolean,
    startWithSound: Boolean = false,
    nativeMuted: Boolean = !startWithSound,
    delaySeconds: Int = 0,
    modifier: Modifier = Modifier,
    onBusyChanged: (Boolean) -> Unit = {},
    onFinished: () -> Unit = {},
    onFailure: () -> Unit = {},
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var visible by remember { mutableStateOf(false) }
    var finished by remember(source) { mutableStateOf(false) }
    val token = remember(source) { Any() }
    val owner by PreviewLease.owner.collectAsState()
    val canMount = TrailerPreviewPolicy.canMount(eligible, !finished, visible, size.width, size.height)
    var delayReady by remember(source, delaySeconds) { mutableStateOf(false) }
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
            // More than half of the player must be visible, and layouts
            // reserve all app overlays outside the embedded player.
            visible = coordinates.isAttached && total > 0f &&
                bounds.width * bounds.height / total >= 0.55f
        }
    ) {
        if (mayMount && owner === token) {
            key(source) {
                val done = { finished = true; latestFinished() }
                val failed = { finished = true; latestFailure() }
                when (source) {
                    is TrailerPreviewSource.Direct -> NativeArtworkPreview(
                        url = source.url,
                        muted = nativeMuted,
                        modifier = Modifier.fillMaxSize(),
                        onBusyChanged = latestBusy,
                        onFinished = done,
                        onFailure = failed
                    )
                    is TrailerPreviewSource.YouTube -> EmbeddedPreviewPlayer(
                        videoId = source.videoId,
                        startWithSound = startWithSound,
                        modifier = Modifier.fillMaxSize(),
                        onBusyChanged = latestBusy,
                        onFinished = done,
                        onFailure = failed
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun NativeArtworkPreview(
    url: String,
    muted: Boolean,
    modifier: Modifier,
    onBusyChanged: (Boolean) -> Unit,
    onFinished: () -> Unit,
    onFailure: () -> Unit,
) {
    val context = LocalContext.current
    val player = remember(url) { ExoPlayer.Builder(context).build() }
    var rendered by remember(url) { mutableStateOf(false) }
    var container by remember(url) { mutableStateOf<HeroTrailerTextureContainer?>(null) }
    val previewAlpha by animateFloatAsState(if (rendered) 1f else 0f, tween(250), label = "nativeArtworkReveal")
    val busy by rememberUpdatedState(onBusyChanged)
    val finish by rememberUpdatedState(onFinished)
    val fail by rememberUpdatedState(onFailure)
    DisposableEffect(player, url) {
        busy(true)
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { container?.setVideoSize(videoSize) }
            override fun onRenderedFirstFrame() {
                rendered = true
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

@Composable
internal fun NativeTrailerMuteButton(muted: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onToggle,
        modifier = modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
    ) {
        Icon(
            imageVector = if (muted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
            contentDescription = stringResource(if (muted) R.string.details_unmute_trailer_desc else R.string.details_mute_trailer_desc),
            tint = Color.White
        )
    }
}

@Composable
private fun EmbeddedPreviewPlayer(
    videoId: String,
    startWithSound: Boolean,
    modifier: Modifier,
    onBusyChanged: (Boolean) -> Unit,
    onFinished: () -> Unit,
    onFailure: () -> Unit
) {
    val context = LocalContext.current
    val view = remember(videoId) {
        runCatching { YouTubePlayerView(context).apply { enableAutomaticInitialization = false } }.getOrNull()
    }
    if (view == null) {
        LaunchedEffect(videoId) { onFailure() }
        return
    }
    var started by remember(videoId) { mutableStateOf(false) }
    val busy by rememberUpdatedState(onBusyChanged)
    val finish by rememberUpdatedState(onFinished)
    val fail by rememberUpdatedState(onFailure)
    DisposableEffect(view, videoId) {
        var released = false
        var player: YouTubePlayer? = null
        busy(true)
        val listener = object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                if (released) return
                player = youTubePlayer
                Log.d("TavroHeroTrailer", "Official embed ready")
                if (startWithSound) youTubePlayer.unMute() else youTubePlayer.mute()
                youTubePlayer.loadVideo(videoId, 0f)
            }
            override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                if (released) return
                if (state == PlayerConstants.PlayerState.PLAYING) {
                    started = true
                    Log.d("TavroHeroTrailer", "Official embed playing")
                }
                if (state == PlayerConstants.PlayerState.ENDED) finish()
            }
            override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                if (!released) {
                    Log.w("TavroHeroTrailer", "Official embed error: $error")
                    fail()
                }
            }
        }
        // Leave native branding, controls and advertisements intact.
        var initialized = false
        fun initializePlayer() {
            if (initialized || released) return
            initialized = true
            runCatching {
                view.initialize(listener, IFramePlayerOptions.Builder(context)
                    .origin("https://${context.packageName}")
                    .autoplay(0).mute(if (startWithSound) 0 else 1).controls(1).fullscreen(0).build())
            }.onFailure { fail() }
        }
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = initializePlayer()
            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        view.addOnAttachStateChangeListener(attachListener)
        if (view.isAttachedToWindow) initializePlayer()
        onDispose {
            released = true
            view.removeOnAttachStateChangeListener(attachListener)
            player?.pause()
            view.release()
            busy(false)
        }
    }
    LaunchedEffect(started) {
        if (!started) {
            delay(15000)
            if (!started) {
                Log.w("TavroHeroTrailer", "Official embed playback timeout")
                fail()
            }
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
