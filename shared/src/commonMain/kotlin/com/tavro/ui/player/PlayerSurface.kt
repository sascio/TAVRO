package com.tavro.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlaybackRequest
import com.tavro.player.PlayerError
import com.tavro.player.PlayerEvent
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.TavroPlayer
import com.tavro.player.TavroPlayerFactory
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// Playback next batch (sascio, 2026-12-31). Compile/device UNVERIFIED.
// Canonical CMP hero surface: slice-b-audit common logic (double-stop,
// muted-dispose, headers, error/first-frame/preview-cap/visibility
// handling) on the landed IosPlayerSurface API. CMP is in :shared at
// head 07988d6; android/jvm actuals in this batch are honest black
// placeholders until AndroidTavroPlayer lands (no factory on those
// targets yet, so no caller can reach playback through them).

/**
 * Platform video surface bound to a [TavroPlayer] instance.
 * Android actual: Media3 PlayerView/TextureView (Haze/liquid-glass capture).
 * iOS actual: MPVKit-backed view via UIKit interop. Attach before load.
 *
 * The actual must attach its native surface during composition apply
 * (UIKitView/AndroidView factory), because [HeroTrailerPlayer] issues
 * load() from a DisposableEffect, which runs after apply. ASSUMPTION:
 * that ordering holds in the CMP version eventually added — verify on
 * first CI/device run (wid pre-init risk, see wiring audit).
 * Downcast failure in an actual = black surface + log, never crash.
 */
@Composable
expect fun PlayerSurface(player: TavroPlayer, modifier: Modifier = Modifier)

/** One player per surface; released when the composable leaves composition. */
@Composable
fun rememberTavroPlayer(factory: TavroPlayerFactory, mode: PlaybackMode): TavroPlayer {
    val player = remember(factory, mode) { factory.create(mode) }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}

/**
 * Non-composable hero sequencing logic, extracted so commonTest can drive
 * it with FakeTavroPlayer (no Compose test harness in commonTest deps).
 * Public only for those tests; not a general UI API.
 *
 * Guarantees:
 * - stop() at most once per loaded source: a new load() replaces the old
 *   source (TavroPlayer contract), stop() fires only on source -> null
 *   or on dispose while a source is still active.
 * - dispose re-mutes before stopping, so an unmuted hero never leaks
 *   audio into whatever replaces it (fixes the old empty muted dispose).
 * - a load issued while invisible is paused immediately after load;
 *   becoming visible resumes only a visibility pause, never a
 *   preview-cap / ended / error stop.
 */
class HeroTrailerController(private val player: TavroPlayer) {

    private var sourceActive = false
    private var visible = true
    private var pausedByVisibility = false
    private var previewCapReached = false
    private var firstFrameFired = false
    private var errorFired = false
    private var endedFired = false
    private var disposed = false

    /**
     * Returns the synchronous load outcome (null when [videoUrl] is null),
     * so the caller can surface a DRM-style rejection instantly.
     */
    fun onSourceChanged(
        videoUrl: String?,
        audioUrl: String?,
        headers: Map<String, String>,
        muted: Boolean,
        previewCapMs: Long?,
    ): PlayerLoadOutcome? {
        if (disposed) return null
        if (videoUrl == null) {
            if (sourceActive) {
                sourceActive = false
                player.stop()
            }
            return null
        }
        pausedByVisibility = false
        val outcome = player.load(
            PlaybackRequest.heroTrailer(
                url = videoUrl,
                audioUrl = audioUrl,
                startMuted = muted,
                previewCapMs = previewCapMs,
                headers = headers,
            )
        )
        // Reset per-load flags after load() so the state collector cannot
        // re-fire first-frame from the previous load's stale state.
        previewCapReached = false
        firstFrameFired = false
        endedFired = false
        // Synchronous rejection is forwarded by the composable from the
        // return value; mark fired so observe()'s state-derived error
        // (engine also writes state.error + tryEmit on rejection, which
        // a not-yet-subscribed collector would miss) does not double-fire.
        errorFired = outcome is PlayerLoadOutcome.Rejected
        sourceActive = outcome is PlayerLoadOutcome.Accepted
        if (sourceActive && !visible) {
            pausedByVisibility = true
            player.pause()
        }
        return outcome
    }

    fun onMutedChanged(muted: Boolean) {
        if (!disposed) player.setMuted(muted)
    }

    fun onVisibilityChanged(nowVisible: Boolean) {
        if (disposed) return
        visible = nowVisible
        if (!sourceActive) return
        if (!nowVisible) {
            val phase = player.state.value.phase
            if (phase == PlaybackPhase.PLAYING ||
                phase == PlaybackPhase.BUFFERING ||
                phase == PlaybackPhase.LOADING
            ) {
                pausedByVisibility = true
                player.pause()
            }
        } else if (pausedByVisibility && !previewCapReached) {
            pausedByVisibility = false
            // play() is intent, not just un-pause: a hero hidden during
            // LOADING must still autoplay once visible + ready.
            val phase = player.state.value.phase
            if (phase == PlaybackPhase.PAUSED ||
                phase == PlaybackPhase.LOADING ||
                phase == PlaybackPhase.BUFFERING
            ) {
                player.play()
            }
        }
    }

    fun onDispose() {
        if (disposed) return
        disposed = true
        if (!player.state.value.muted) player.setMuted(true)
        if (sourceActive) {
            sourceActive = false
            player.stop()
        }
    }

    /**
     * Collects state + events until cancelled. First frame is derived
     * from state (durable; PlayerEvent delivery is best-effort per
     * PlayerModels), fired once per load. Error / preview-cap / ended
     * come from events; synchronous load rejection is reported by
     * [onSourceChanged]'s return value, not here.
     */
    suspend fun observe(
        onFirstFrame: () -> Unit,
        onError: (PlayerError) -> Unit,
        onPreviewCapReached: () -> Unit,
        onEnded: () -> Unit,
    ) {
        coroutineScope {
            launch {
                player.state.collect { state ->
                    if (state.firstFrameRendered && !firstFrameFired) {
                        firstFrameFired = true
                        onFirstFrame()
                    }
                    // Durable fallbacks (PlayerModels: state carries what
                    // UI must not miss): events are best-effort SharedFlow
                    // with no replay, and load() runs before this collector
                    // subscribes, so an immediate error/ended event can be
                    // lost. Flags dedupe state vs event, once per load.
                    val error = state.error
                    if (error != null && !errorFired) {
                        errorFired = true
                        onError(error)
                    }
                    if (state.phase == PlaybackPhase.ENDED && !endedFired) {
                        endedFired = true
                        onEnded()
                    }
                }
            }
            launch {
                player.events.collect { event ->
                    when (event) {
                        is PlayerEvent.ErrorOccurred -> {
                            if (!errorFired) {
                                errorFired = true
                                onError(event.error)
                            }
                        }
                        PlayerEvent.PreviewCapReached -> {
                            previewCapReached = true
                            pausedByVisibility = false
                            onPreviewCapReached()
                        }
                        PlayerEvent.Ended -> {
                            if (!endedFired) {
                                endedFired = true
                                onEnded()
                            }
                        }
                        PlayerEvent.FirstFrameRendered,
                        PlayerEvent.TracksChanged,
                        is PlayerEvent.PictureInPictureChanged -> Unit
                    }
                }
            }
        }
    }
}

/**
 * Hero/ambient trailer rebind: replaces ExoPlayer.Builder + MediaItem +
 * MergingMediaSource(video,audio) in TrailerPlayerSurface /
 * AutomaticTrailerPreview / AmbientBackdropPlayer.
 * Adaptive pair = PlaybackRequest.audioUrl; muted autoplay + fast start
 * come from PlaybackRequest.heroTrailer. Tap-to-mute = caller flips
 * [muted] (or calls toggleMuted() on its own player reference).
 *
 * [visible] is caller-supplied (scroll position / pager page); this
 * composable cannot detect visibility itself. Default true keeps old
 * call sites working but gives them no scroll-off pause — callers must
 * pass it for the audit's visibility requirement to hold.
 * Artwork crossfade hook = [onFirstFrame]; failover policy stays with
 * the caller via [onError] (engine only reports typed error + action).
 */
@Composable
fun HeroTrailerPlayer(
    factory: TavroPlayerFactory,
    mode: PlaybackMode,
    videoUrl: String?,
    audioUrl: String? = null,
    headers: Map<String, String> = emptyMap(),
    muted: Boolean = true,
    previewCapMs: Long? = null,
    visible: Boolean = true,
    onFirstFrame: () -> Unit = {},
    onError: (PlayerError) -> Unit = {},
    onPreviewCapReached: () -> Unit = {},
    onEnded: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val player = rememberTavroPlayer(factory, mode)
    val controller = remember(player) { HeroTrailerController(player) }

    val currentOnFirstFrame by rememberUpdatedState(onFirstFrame)
    val currentOnError by rememberUpdatedState(onError)
    val currentOnPreviewCapReached by rememberUpdatedState(onPreviewCapReached)
    val currentOnEnded by rememberUpdatedState(onEnded)
    val currentMuted by rememberUpdatedState(muted)
    val currentPreviewCapMs by rememberUpdatedState(previewCapMs)

    // Surface first in composition: actual attaches in its factory during
    // apply, effects below run after — attach-before-load ordering.
    PlayerSurface(player, modifier)

    DisposableEffect(controller, videoUrl, audioUrl, headers) {
        val outcome = controller.onSourceChanged(
            videoUrl = videoUrl,
            audioUrl = audioUrl,
            headers = headers,
            muted = currentMuted,
            previewCapMs = currentPreviewCapMs,
        )
        if (outcome is PlayerLoadOutcome.Rejected) currentOnError(outcome.error)
        // No stop() here: url change is replaced by the next load, and
        // final teardown is the controller dispose effect below. This is
        // the double-stop fix.
        onDispose { }
    }
    DisposableEffect(controller) { onDispose { controller.onDispose() } }

    // Muted as a plain effect (no empty dispose): initial value already
    // applied via heroTrailer(startMuted), later flips land here, and
    // dispose re-mute lives in HeroTrailerController.onDispose.
    LaunchedEffect(controller, muted) { controller.onMutedChanged(muted) }
    LaunchedEffect(controller, visible) { controller.onVisibilityChanged(visible) }
    LaunchedEffect(controller) {
        controller.observe(
            onFirstFrame = { currentOnFirstFrame() },
            onError = { currentOnError(it) },
            onPreviewCapReached = { currentOnPreviewCapReached() },
            onEnded = { currentOnEnded() },
        )
    }
}
