package com.tavro.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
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
import com.tavro.core.network.DohDns
import com.tavro.core.trailer.TrailerPreviewPolicy
import com.tavro.core.util.TmdbBridge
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

/** Resolve only an exact catalog identity using existing metadata; never extract a video stream. */
@Composable
internal fun rememberHomeTrailerId(item: MediaItem?, enabled: Boolean): String? {
    val cache = remember { linkedMapOf<String, String?>() }
    val identity = item?.let { "${it.provider}:${it.type}:${it.id}" }
    var trailer by remember(identity) { mutableStateOf(identity?.let { cache[it] }) }
    LaunchedEffect(identity, enabled) {
        if (!enabled || item == null || identity == null) return@LaunchedEffect
        if (cache.containsKey(identity)) {
            trailer = cache[identity]
            return@LaunchedEffect
        }
        if (item.type == MediaType.LIVE_TV) return@LaunchedEffect
        val id = item.id.trim()
        val known = id.startsWith("tt") || id.startsWith("tmdb:") || id.startsWith("tmdb/") ||
            id.startsWith("anilist:") || id.startsWith("mal:") ||
            (item.provider.equals("tmdb", ignoreCase = true) && id.all(Char::isDigit))
        if (!known || id.isBlank()) return@LaunchedEffect
        // Wait for carousel interaction to settle; canceled on swipes/background.
        // Pager and lifecycle gates already require a settled focused item.
        val isTv = if (item.url == "stremio_type:movie") false else item.type != MediaType.MOVIE
        val metadata = try {
            TmdbBridge.getCachedEnrichedDetails(id, isTv) ?: withTimeoutOrNull(6500) {
                TmdbBridge.fetchEnrichedDetails(DohDns.metadataClient, id, isTv, item.provider ?: "tmdb")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        coroutineContext.ensureActive()
        val found = TrailerPreviewPolicy.youtubeId(metadata?.trailerUrl)
        if (metadata != null) {
            if (cache.size >= 24) cache.remove(cache.keys.first())
            cache[identity] = found
        }
        trailer = found
    }
    return trailer
}

/**
 * An unobscured, inline official embedded player. The caller reserves its own
 * navigation/title/Play controls outside this pane; no raw stream extraction.
 * The pane is kept static until fully visible; leaving the viewport destroys it.
 */
@Composable
internal fun AutomaticTrailerPreview(
    videoId: String,
    eligible: Boolean,
    posterUrl: String?,
    title: String,
    startWithSound: Boolean = false,
    delaySeconds: Int = 0,
    modifier: Modifier = Modifier,
    onBusyChanged: (Boolean) -> Unit = {},
    onFinished: () -> Unit = {},
    onFailure: () -> Unit = {},
) {
    val stableId = TrailerPreviewPolicy.youtubeId(videoId) ?: return
    var size by remember { mutableStateOf(IntSize.Zero) }
    var visible by remember { mutableStateOf(false) }
    var finished by remember(stableId) { mutableStateOf(false) }
    val token = remember(stableId) { Any() }
    val owner by PreviewLease.owner.collectAsState()
    val canMount = TrailerPreviewPolicy.canMount(eligible, !finished, visible, size.width, size.height)
    var delayReady by remember(stableId, delaySeconds) { mutableStateOf(false) }
    LaunchedEffect(canMount, stableId, delaySeconds) {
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
            visible = coordinates.isAttached && size.width > 0 && size.height > 0 &&
                bounds.width >= size.width - 2f && bounds.height >= size.height - 2f
        }
    ) {
        AppAsyncImage(
            model = posterUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (mayMount && owner === token) {
            key(stableId) {
                EmbeddedPreviewPlayer(
                    videoId = stableId,
                    startWithSound = startWithSound,
                    modifier = Modifier.fillMaxSize(),
                    onBusyChanged = latestBusy,
                    onFinished = {
                        finished = true
                        latestFinished()
                    },
                    onFailure = {
                        finished = true
                        latestFailure()
                    }
                )
            }
        }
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
                if (startWithSound) youTubePlayer.unMute() else youTubePlayer.mute()
                youTubePlayer.loadVideo(videoId, 0f)
            }
            override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                if (released) return
                if (state == PlayerConstants.PlayerState.PLAYING) started = true
                if (state == PlayerConstants.PlayerState.ENDED) finish()
            }
            override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                if (!released) fail()
            }
        }
        // Leave native branding, controls and advertisements intact.
        runCatching {
            view.initialize(listener, IFramePlayerOptions.Builder()
                .origin("https://${context.packageName}")
                .autoplay(0).mute(if (startWithSound) 0 else 1).controls(1).fullscreen(0).build())
        }.onFailure { fail() }
        onDispose {
            released = true
            player?.pause()
            view.release()
            busy(false)
        }
    }
    LaunchedEffect(started) {
        if (!started) {
            delay(15000)
            if (!started) fail()
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
}
