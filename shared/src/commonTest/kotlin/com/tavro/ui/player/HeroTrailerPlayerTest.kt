package com.tavro.ui.player

import com.tavro.player.FakeTavroPlayer
import com.tavro.player.PlaybackMode
import com.tavro.player.PlaybackPhase
import com.tavro.player.PlayerError
import com.tavro.player.PlayerErrorKind
import com.tavro.player.PlayerLoadOutcome
import com.tavro.player.TavroPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// STAGING (player-wiring prep, Slice B AUDIT 2026-12-30). Compile UNVERIFIED.
// Target: shared/src/commonTest/kotlin/com/tavro/ui/player/HeroTrailerPlayerTest.kt
//
// FakeTavroPlayer verified in step2 commonMain (FakeTavroPlayer.kt:23):
// loadRequests, isReleased, simulateReady/simulateFirstFrame/
// simulateError/simulateEnded, advancePlaybackTime. It has no stop/mute
// counters, so sequencing is asserted through CountingPlayer below.
// Tests drive HeroTrailerController directly — commonTest has no Compose
// test harness (step2 commonTest deps: kotlin("test") only), so the
// @Composable HeroTrailerPlayer wiring itself is NOT covered here.
// Event collection pattern copied from FakeTavroPlayerTest (Unconfined).

/** Delegating wrapper that records command order for assertions. */
private class CountingPlayer(val fake: FakeTavroPlayer) : TavroPlayer by fake {
    val calls = mutableListOf<String>()
    override fun play() { calls += "play"; fake.play() }
    override fun pause() { calls += "pause"; fake.pause() }
    override fun setMuted(muted: Boolean) { calls += "setMuted($muted)"; fake.setMuted(muted) }
    override fun stop() { calls += "stop"; fake.stop() }
    override fun release() { calls += "release"; fake.release() }
}

class HeroTrailerPlayerTest {

    private fun hero(): Pair<FakeTavroPlayer, CountingPlayer> {
        val fake = FakeTavroPlayer(mode = PlaybackMode.HERO_DETAILS)
        return fake to CountingPlayer(fake)
    }

    @Test
    fun loadCarriesHeadersAudioMuteAndCap() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        val outcome = controller.onSourceChanged(
            videoUrl = "https://example.invalid/v",
            audioUrl = "https://example.invalid/a",
            headers = mapOf("Referer" to "https://example.invalid/"),
            muted = true,
            previewCapMs = 15_000,
        )
        assertIs<PlayerLoadOutcome.Accepted>(outcome)
        val request = fake.loadRequests.single()
        assertEquals("https://example.invalid/a", request.audioUrl)
        assertEquals(mapOf("Referer" to "https://example.invalid/"), request.headers)
        assertTrue(request.startMuted)
        assertTrue(request.autoPlay)
        assertEquals(15_000L, request.previewCapMs)
    }

    @Test
    fun sourceChangeAndNullAndDisposeStopAtMostOnce() {
        // Regression: old staging stopped on url-change dispose AND on
        // release dispose. New load replaces; stop only on -> null.
        val (_, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onSourceChanged("https://example.invalid/1", null, emptyMap(), true, null)
        controller.onSourceChanged("https://example.invalid/2", null, emptyMap(), true, null)
        assertEquals(0, player.calls.count { it == "stop" })
        controller.onSourceChanged(null, null, emptyMap(), true, null)
        assertEquals(1, player.calls.count { it == "stop" })
        controller.onDispose()
        assertEquals(1, player.calls.count { it == "stop" })
    }

    @Test
    fun disposeReMutesBeforeStoppingOnce() {
        // Regression: old muted DisposableEffect had an empty dispose.
        val (_, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), false, null)
        controller.onMutedChanged(false)
        player.calls.clear()
        controller.onDispose()
        controller.onDispose()
        assertEquals(listOf("setMuted(true)", "stop"), player.calls)
    }

    @Test
    fun mutedFlipAppliesToPlayer() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, null)
        assertTrue(fake.state.value.muted)
        controller.onMutedChanged(false)
        assertEquals(false, fake.state.value.muted)
        controller.onMutedChanged(true)
        assertTrue(fake.state.value.muted)
    }

    @Test
    fun visibilityPauseAndResume() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, null)
        fake.simulateReady(durationMs = 60_000)
        assertEquals(PlaybackPhase.PLAYING, fake.state.value.phase)
        controller.onVisibilityChanged(false)
        assertEquals(PlaybackPhase.PAUSED, fake.state.value.phase)
        controller.onVisibilityChanged(true)
        assertEquals(PlaybackPhase.PLAYING, fake.state.value.phase)
    }

    @Test
    fun hiddenDuringLoadingStillAutoplaysWhenShown() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onVisibilityChanged(false)
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, null)
        // Loaded while invisible: paused immediately, intent off.
        assertEquals(false, fake.state.value.playWhenReady)
        controller.onVisibilityChanged(true)
        fake.simulateReady(durationMs = 60_000)
        assertEquals(PlaybackPhase.PLAYING, fake.state.value.phase)
    }

    @Test
    fun previewCapCallbackFiresAndVisibilityDoesNotResume() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        var capCallbacks = 0
        CoroutineScope(Dispatchers.Unconfined).launch {
            controller.observe({}, {}, { capCallbacks++ }, {})
        }
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, 5_000)
        fake.simulateReady(durationMs = 60_000)
        fake.advancePlaybackTime(6_000)
        assertEquals(1, capCallbacks)
        assertEquals(PlaybackPhase.PAUSED, fake.state.value.phase)
        player.calls.clear()
        controller.onVisibilityChanged(false)
        controller.onVisibilityChanged(true)
        assertEquals(0, player.calls.count { it == "play" })
        assertEquals(PlaybackPhase.PAUSED, fake.state.value.phase)
    }

    @Test
    fun firstFrameCallbackOncePerLoad() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        var firstFrames = 0
        CoroutineScope(Dispatchers.Unconfined).launch {
            controller.observe({ firstFrames++ }, {}, {}, {})
        }
        controller.onSourceChanged("https://example.invalid/1", null, emptyMap(), true, null)
        fake.simulateFirstFrame()
        fake.simulateFirstFrame()
        assertEquals(1, firstFrames)
        controller.onSourceChanged("https://example.invalid/2", null, emptyMap(), true, null)
        fake.simulateFirstFrame()
        assertEquals(2, firstFrames)
    }

    @Test
    fun errorAndEndedCallbacksFire() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        val errors = mutableListOf<PlayerError>()
        var ended = 0
        CoroutineScope(Dispatchers.Unconfined).launch {
            controller.observe({}, { errors += it }, {}, { ended++ })
        }
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, null)
        fake.simulateError(PlayerError(PlayerErrorKind.NETWORK, "boom"))
        assertEquals(1, errors.size)
        assertEquals(PlayerErrorKind.NETWORK, errors.single().kind)

        controller.onSourceChanged("https://example.invalid/v2", null, emptyMap(), true, null)
        fake.simulateReady(durationMs = 1_000)
        fake.simulateEnded()
        assertEquals(1, ended)
    }

    @Test
    fun rejectedLoadIsReturnedAndDisposeDoesNotStop() {
        // heroTrailer() carries no DRM, so the reachable synchronous
        // rejection in the fake is load-after-release; the composable
        // forwards Rejected to onError the same way for DRM rejections
        // if a future hero shape ever carries them.
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        fake.release()
        val outcome = controller.onSourceChanged(
            "https://example.invalid/v", null, emptyMap(), true, null,
        )
        assertIs<PlayerLoadOutcome.Rejected>(outcome)
        controller.onDispose()
        assertEquals(0, player.calls.count { it == "stop" })
    }

    @Test
    fun errorFromStateFiresOnceEvenIfEventMissed() {
        // AUDIT: load() runs before observe() subscribes; SharedFlow has
        // no replay. State-derived error must fire, and exactly once
        // across state + event delivery.
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, null)
        fake.simulateError(PlayerError(PlayerErrorKind.NETWORK, "boom"))
        val errors = mutableListOf<PlayerError>()
        CoroutineScope(Dispatchers.Unconfined).launch {
            controller.observe({}, { errors += it }, {}, {})
        }
        assertEquals(1, errors.size)
    }

    @Test
    fun endedFromStateFiresOnceEvenIfEventMissed() {
        val (fake, player) = hero()
        val controller = HeroTrailerController(player)
        controller.onSourceChanged("https://example.invalid/v", null, emptyMap(), true, null)
        fake.simulateReady(durationMs = 1_000)
        fake.simulateEnded()
        var ended = 0
        CoroutineScope(Dispatchers.Unconfined).launch {
            controller.observe({}, {}, {}, { ended++ })
        }
        assertEquals(1, ended)
    }
}
