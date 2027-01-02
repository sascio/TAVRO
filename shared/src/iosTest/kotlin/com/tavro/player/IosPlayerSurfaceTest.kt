package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * File 9 (iOS half) — generation gate + hero bridge P1 contract
 * (Slice C audit findings 4, 5, 7, 8). Compile/device UNVERIFIED
 * (staged 2026-12-30, no push). Runs on the iOS simulator in CI like
 * IosTavroPlayerTest; no network, no window: the gate and
 * HeroBridgeLogic are pure, and bridge tests only exercise paths
 * that never reach the engine (deferred load, mute guard pre-load).
 */
class IosPlayerSurfaceTest {

    @Test
    fun staleDetachIsNoOp() {
        val gate = SurfaceGenerationGate()
        assertTrue(gate.attach(1L))
        assertTrue(gate.detach(1L))
        assertTrue(gate.attach(2L))
        // Recycled view quoting the old token must not kill generation 2.
        assertFalse(gate.detach(1L))
        assertTrue(gate.isAttached)
        assertEquals(2L, gate.currentGeneration)
    }

    @Test
    fun renderingStartsDisabledAndStaleGateCallsAreIgnored() {
        val gate = SurfaceGenerationGate()
        assertTrue(gate.attach(1L))
        assertFalse(gate.isRenderingEnabled)
        assertEquals(true, gate.setRenderingEnabled(true, 1L))
        // Repeated gate-on for the live generation still reports the
        // effective value (bridge flush/resume decision runs again);
        // the surface layer suppresses the redundant engine call.
        assertEquals(true, gate.setRenderingEnabled(true, 1L))
        assertTrue(gate.detach(1L))
        assertTrue(gate.attach(2L))
        assertNull(gate.setRenderingEnabled(true, 1L))
        assertFalse(gate.isRenderingEnabled)
    }

    @Test
    fun duplicateOrOlderAttachIsRejected() {
        val gate = SurfaceGenerationGate()
        assertTrue(gate.attach(5L))
        assertFalse(gate.attach(5L))
        assertFalse(gate.attach(4L))
        assertTrue(gate.attach(6L))
        // Every new generation starts gate-off: attach alone never
        // renders, loads, or resumes.
        assertFalse(gate.isRenderingEnabled)
    }

    // Finding 4: load deferred until first gate-on, attach alone and
    // gate-off must not flush it (preview cap cannot burn unseen).
    @Test
    fun loadIsDeferredUntilFirstGateOnNotAttach() {
        val logic = HeroBridgeLogic()
        assertEquals(
            "deferred",
            logic.requestLoad("k", 10_000L, attached = false, renderingEnabled = false),
        )
        // Attach happens (gate still off): no flush decision exists
        // for attach; only onGateOn flushes, exactly once.
        assertTrue(logic.hasPendingLoad)
        assertFalse(logic.isLoaded)
        assertEquals(HeroGateOnAction.FLUSH_PENDING_LOAD, logic.onGateOn())
        logic.markLoadAccepted()
        assertTrue(logic.isLoaded)
        assertEquals(HeroGateOnAction.NONE, logic.onGateOn())
    }

    @Test
    fun loadWhileAttachedButGateOffIsDeferred() {
        val logic = HeroBridgeLogic()
        assertEquals(
            "deferred",
            logic.requestLoad("k", null, attached = true, renderingEnabled = false),
        )
        assertEquals(HeroGateOnAction.FLUSH_PENDING_LOAD, logic.onGateOn())
    }

    @Test
    fun loadWhileGateOnLoadsImmediatelyAndSameLoadDoesNotReload() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        // onAppear re-request: no reload/restart of the live hero.
        assertEquals(
            "already-loaded",
            logic.requestLoad("k", null, attached = true, renderingEnabled = true),
        )
        assertTrue(logic.isLoaded)
    }

    // Finding 5: gate-off/detach pause arms gate-on resume without
    // reload; pauseHero arms explicit resume only.
    @Test
    fun gateOffThenGateOnResumesWithoutReload() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.onGateOffOrDetach(wasPlaying = true)
        assertTrue(logic.canResume)
        assertEquals(HeroGateOnAction.RESUME, logic.onGateOn())
        assertFalse(logic.canResume)
        assertTrue(logic.isLoaded)
    }

    @Test
    fun pauseHeroResumesOnlyViaExplicitResume() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        assertTrue(logic.toggleMute() == false)
        logic.onPauseHero(wasPlaying = true)
        // Re-muted on pause; gate cycle must not undo coordinator pause.
        assertTrue(logic.muted)
        assertEquals(HeroGateOnAction.NONE, logic.onGateOn())
        assertTrue(logic.canResume)
        assertTrue(logic.consumeResume())
        assertFalse(logic.consumeResume())
    }

    @Test
    fun gateOffWhileNotPlayingDoesNotArmResume() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.onGateOffOrDetach(wasPlaying = false)
        assertFalse(logic.canResume)
        assertEquals(HeroGateOnAction.NONE, logic.onGateOn())
    }

    // Finding 7: muted starts true; toggle/setMuted no-op before
    // load and after error/cap/ended.
    @Test
    fun muteGuardBeforeLoadAndAfterTerminal() {
        val logic = HeroBridgeLogic()
        assertTrue(logic.muted)
        assertNull(logic.toggleMute())
        assertFalse(logic.setMuted(false))
        assertTrue(logic.muted)

        assertEquals(
            "deferred",
            logic.requestLoad("k", 5_000L, attached = false, renderingEnabled = false),
        )
        assertNull(logic.toggleMute())
        assertEquals(HeroGateOnAction.FLUSH_PENDING_LOAD, logic.onGateOn())
        logic.markLoadAccepted()
        assertTrue(logic.muted)
        assertEquals(false, logic.toggleMute())
        assertEquals(true, logic.toggleMute())

        // Preview cap: terminal, re-muted, toggle/resume dead, and
        // the same load may be retried afterwards.
        assertFalse(logic.previewCapReached)
        assertEquals(false, logic.toggleMute())
        logic.observe(PlaybackPhase.PAUSED, positionMs = 5_000L, hasError = false)
        assertEquals(HeroTerminal.PREVIEW_CAP, logic.terminal)
        // Latched for the Swift adapter (bridge.previewCapReached):
        // later observations do not clear it.
        assertTrue(logic.previewCapReached)
        logic.observe(PlaybackPhase.PLAYING, positionMs = 6_000L, hasError = false)
        assertTrue(logic.previewCapReached)
        assertTrue(logic.muted)
        assertNull(logic.toggleMute())
        assertFalse(logic.setMuted(false))
        assertFalse(logic.canResume)
        // Retry of the capped load clears the latch.
        assertNull(logic.requestLoad("k", 5_000L, attached = true, renderingEnabled = true))
        assertEquals(HeroTerminal.NONE, logic.terminal)
        assertFalse(logic.previewCapReached)
        assertTrue(logic.muted)
    }

    @Test
    fun errorAndEndedAreTerminalAndClearResume() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.onGateOffOrDetach(wasPlaying = true)
        logic.observe(PlaybackPhase.ERROR, positionMs = 0L, hasError = true)
        assertEquals(HeroTerminal.ERROR, logic.terminal)
        assertFalse(logic.canResume)
        assertEquals(HeroGateOnAction.NONE, logic.onGateOn())

        logic.reset()
        assertTrue(logic.muted)
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.observe(PlaybackPhase.ENDED, positionMs = 60_000L, hasError = false)
        assertEquals(HeroTerminal.ENDED, logic.terminal)
        assertNull(logic.toggleMute())
    }

    // Swift seam (PlayerEngineAdapter.refreshFromBridge): the cap
    // latch also clears on stop/release (reset) and on a new load
    // key, and stays false for error/ended terminals.
    @Test
    fun previewCapLatchClearsOnResetAndNewLoadOnly() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", 5_000L, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.observe(PlaybackPhase.PAUSED, positionMs = 5_000L, hasError = false)
        assertTrue(logic.previewCapReached)
        logic.reset()
        assertFalse(logic.previewCapReached)

        assertNull(logic.requestLoad("k", 5_000L, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.observe(PlaybackPhase.PAUSED, positionMs = 5_000L, hasError = false)
        assertTrue(logic.previewCapReached)
        assertEquals(
            "deferred",
            logic.requestLoad("other", null, attached = false, renderingEnabled = false),
        )
        assertFalse(logic.previewCapReached)

        logic.reset()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadAccepted()
        logic.observe(PlaybackPhase.ERROR, positionMs = 0L, hasError = true)
        assertFalse(logic.previewCapReached)
    }

    @Test
    fun rejectedLoadIsTerminalError() {
        val logic = HeroBridgeLogic()
        assertNull(logic.requestLoad("k", null, attached = true, renderingEnabled = true))
        logic.markLoadRejected()
        assertEquals(HeroTerminal.ERROR, logic.terminal)
        assertFalse(logic.isLoaded)
        assertTrue(logic.muted)
        assertNull(logic.toggleMute())
    }

    // Bridge level, engine never reached: initial mute, deferred
    // load, tap-before-load cannot unmute (explicitMute trap).
    @Test
    fun bridgeStartsMutedAndLoadBeforeGateOnIsDeferred() {
        val bridge = IosHeroPlayerBridge()
        assertTrue(bridge.isMuted)
        assertEquals("idle", bridge.status)
        // Swift seam: uppercase PlaybackPhase name, no cap pre-load.
        assertEquals("IDLE", bridge.phaseName)
        assertFalse(bridge.previewCapReached)
        assertTrue(bridge.toggleMuted())
        bridge.setMuted(false)
        assertTrue(bridge.isMuted)
        assertFalse(bridge.resumeHero())

        val outcome = bridge.loadHero(
            url = "https://example.invalid/trailer.mp4",
            audioUrl = null,
            previewCapMs = null,
        )
        assertEquals("deferred", outcome)
        assertEquals("deferred-pending-load", bridge.status)
        // Deferred load never reached the engine: still IDLE, no cap.
        assertEquals("IDLE", bridge.phaseName)
        assertFalse(bridge.previewCapReached)
        assertFalse(bridge.isFirstFrameRendered)
        assertTrue(bridge.isMuted)
        // Still guarded while deferred, and re-request does not reload.
        assertTrue(bridge.toggleMuted())
        assertEquals(
            "deferred",
            bridge.loadHero(
                url = "https://example.invalid/trailer.mp4",
                audioUrl = null,
                previewCapMs = null,
            ),
        )
        bridge.stop()
        assertEquals("idle", bridge.status)
        assertEquals("IDLE", bridge.phaseName)
        assertFalse(bridge.previewCapReached)
        assertTrue(bridge.isMuted)
        bridge.release()
    }
}
