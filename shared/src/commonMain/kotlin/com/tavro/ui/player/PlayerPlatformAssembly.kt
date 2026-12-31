// Expert DI round28 (sascio): platform seams caller assembly —
// expect surface ko landed joins se bandhta hai taaki wiring round
// me screen caller ko sirf ye lagana pade. Base head d390a7a
// (PR #40 kmp/shared-integration draft). Compile/device
// UNVERIFIED; CI gate lead ke paas. Push nahi.
//
// Kya bandhta hai:
//  - PlayerGesturePlatformSeams (CW): brightness read/apply,
//    volume max/read/apply, nowMs seedha PlayerPlatformServices
//    se; onBrightnessAdjusted caller ka (persist policy neeche).
//  - Brightness session (PlayerScreen verbatim): enter par saved
//    override TTL policy se restore ya stale clear, gesture par
//    persist, exit par timestamp sliding refresh. Persist landed
//    PreferencesApi savedPlayerBrightness* se hai (keys wahi).
//  - Immersive effect: enter/exit DisposableEffect me, exit par
//    pehle brightness persist phir restore (app order).
//  - PiP binds: PipController callbacks register + actions refresh
//    + dispose par clear aur auto-PiP band (app do DisposableEffect
//    ka jod). onEnterPip resolver: supported ho tabhi enter.
//  - isInPip/isPipSupported state: PipController flows hi source
//    hain (host mode-changed wahi feed karta hai); supported flag
//    effect me actual se sync hota hai taaki host ko alag se na
//    set karna pade.
//
// Port fakeable hai (sab REQUIRED lambdas, koi default no-op nahi;
// default port expect object se banta hai) — tests fake dete hain.
//
// Caller ke paas bacha: lifecycle ON_STOP pause (common lifecycle
// seam landed nahi hai), load/exit VM calls, cast. Volume
// read-only platform par capabilities dekh kar gesture band karna
// caller ka faisla hai (seams phir bhi bante hain, apply false
// deta hai, HUD asal fraction dikhata hai).
//
// Wiring example (screen caller, host assembly ke bahar):
//   val brightness = rememberPlayerBrightnessSession(preferences)
//   PlayerImmersiveEffect(brightness)
//   PlayerPipEffect(isPlaying, seekIntervalSeconds,
//       onTogglePlayPause, onSeekRelative, onPipDismissed)
//   PlayerScreenHostAssembly(
//       ...,
//       gestureSeams = playerGestureSeams(
//           onBrightnessAdjusted = brightness::onBrightnessAdjusted),
//       isInPip = isInPip, isPipSupported = isPipSupported,
//       onEnterPip = { playerEnterPip() },
//   )
//
// Held: GiftModels/StreamModels/entry install/DI S6a/secret
// migration/draft_* untouched.
package com.tavro.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.tavro.core.PreferencesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Fakeable port; sab REQUIRED (dead-seam trap band). */
class PlayerPlatformPort(
    val capabilities: () -> PlayerPlatformCapabilities,
    val nowMs: () -> Long,
    val readBrightnessFraction: () -> Float,
    val applyBrightness: (Float) -> Boolean,
    val clearBrightnessOverride: () -> Boolean,
    val maxVolume: () -> Int,
    val readVolume: () -> Int,
    val applyVolume: (Int) -> Boolean,
    val isPipSupported: () -> Boolean,
    val isInPip: () -> Boolean,
    val enterPip: () -> Boolean,
    val updatePipActions: (Boolean) -> Boolean,
    val disableAutoPip: () -> Boolean,
    val enterImmersive: () -> Boolean,
    val exitImmersive: () -> Boolean,
)

/** Asal platform port, expect object se. */
fun defaultPlayerPlatformPort(): PlayerPlatformPort = PlayerPlatformPort(
    capabilities = { PlayerPlatformServices.capabilities() },
    nowMs = { PlayerPlatformServices.nowMs() },
    readBrightnessFraction = { PlayerPlatformServices.readBrightnessFraction() },
    applyBrightness = { PlayerPlatformServices.applyBrightness(it) },
    clearBrightnessOverride = { PlayerPlatformServices.clearBrightnessOverride() },
    maxVolume = { PlayerPlatformServices.maxVolume() },
    readVolume = { PlayerPlatformServices.readVolume() },
    applyVolume = { PlayerPlatformServices.applyVolume(it) },
    isPipSupported = { PlayerPlatformServices.isPipSupported() },
    isInPip = { PlayerPlatformServices.isInPip() },
    enterPip = { PlayerPlatformServices.enterPip() },
    updatePipActions = { PlayerPlatformServices.updatePipActions(it) },
    disableAutoPip = { PlayerPlatformServices.disableAutoPip() },
    enterImmersive = { PlayerPlatformServices.enterImmersive() },
    exitImmersive = { PlayerPlatformServices.exitImmersive() },
)

/** CW gesture seams, platform actuals se bhare hue. */
fun playerGestureSeams(
    onBrightnessAdjusted: (Float) -> Unit,
    port: PlayerPlatformPort = defaultPlayerPlatformPort(),
): PlayerGesturePlatformSeams = PlayerGesturePlatformSeams(
    readBrightnessFraction = port.readBrightnessFraction,
    applyBrightness = { port.applyBrightness(it) },
    onBrightnessAdjusted = onBrightnessAdjusted,
    maxVolume = port.maxVolume,
    readVolume = port.readVolume,
    applyVolume = { port.applyVolume(it) },
    nowMs = port.nowMs,
)

/** Supported ho tabhi PiP; warna false (dead button trap band). */
fun playerEnterPip(
    port: PlayerPlatformPort = defaultPlayerPlatformPort(),
): Boolean = if (port.isPipSupported()) port.enterPip() else false

/**
 * Brightness restore/persist session (PlayerScreen verbatim):
 * enter restore, gesture persist, exit sliding-TTL refresh.
 * [preferences] null ho to sirf in-memory override track hota hai.
 */
class PlayerBrightnessSession(
    private val preferences: PreferencesApi?,
    private val scope: CoroutineScope,
    private val port: PlayerPlatformPort = defaultPlayerPlatformPort(),
) {
    var activeOverride: Float? = null
        private set

    /** Enter: saved override TTL ke andar ho to lagao, warna stale clear. */
    suspend fun restore() {
        val prefs = preferences ?: return
        val (savedBrightness, savedUpdatedAtMs) =
            runCatching { prefs.savedPlayerBrightness() }.getOrNull() ?: return
        val restored = PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
            savedBrightness = savedBrightness,
            savedUpdatedAtMs = savedUpdatedAtMs,
            nowMs = port.nowMs(),
        )
        if (restored != null) {
            activeOverride = restored
            port.applyBrightness(restored)
        } else {
            activeOverride = null
            if (savedBrightness >= 0f || savedUpdatedAtMs > 0L) {
                runCatching { prefs.clearSavedPlayerBrightness() }
            }
        }
    }

    /** Gesture persist (app onBrightnessAdjusted verbatim). */
    fun onBrightnessAdjusted(level: Float) {
        activeOverride = level
        val prefs = preferences ?: return
        scope.launch {
            runCatching {
                prefs.setSavedPlayerBrightness(
                    brightness = level,
                    updatedAtMs = port.nowMs(),
                )
            }
        }
    }

    /**
     * Exit: timestamp refresh taaki TTL sliding rahe. Composition
     * scope dispose par cancel ho sakta hai, isliye app ki tarah
     * alag supervisor scope (dispatcher common wala hai).
     */
    fun persistOnExit() {
        val lastUsedOverride = activeOverride ?: return
        val prefs = preferences ?: return
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            runCatching {
                prefs.setSavedPlayerBrightness(
                    brightness = lastUsedOverride,
                    updatedAtMs = port.nowMs(),
                )
            }
        }
    }
}

@Composable
fun rememberPlayerBrightnessSession(
    preferences: PreferencesApi?,
    port: PlayerPlatformPort = defaultPlayerPlatformPort(),
): PlayerBrightnessSession {
    val scope = rememberCoroutineScope()
    val session = remember(preferences, port) {
        PlayerBrightnessSession(preferences, scope, port)
    }
    LaunchedEffect(session) { session.restore() }
    return session
}

/**
 * Immersive session effect: enter par immersive, dispose par
 * pehle brightness persist phir immersive exit (app order).
 */
@Composable
fun PlayerImmersiveEffect(
    brightness: PlayerBrightnessSession,
    port: PlayerPlatformPort = defaultPlayerPlatformPort(),
) {
    DisposableEffect(port, brightness) {
        port.enterImmersive()
        onDispose {
            brightness.persistOnExit()
            port.exitImmersive()
        }
    }
}

/**
 * PiP binds effect (app ke do DisposableEffect ka jod): callbacks
 * register, actions refresh, supported flag sync; dispose par
 * callbacks clear + auto-PiP band.
 */
@Composable
fun PlayerPipEffect(
    isPlaying: Boolean,
    seekIntervalSeconds: Int,
    onTogglePlayPause: () -> Unit,
    onSeekRelative: (Long) -> Unit,
    onPipDismissed: () -> Unit,
    port: PlayerPlatformPort = defaultPlayerPlatformPort(),
) {
    DisposableEffect(isPlaying, seekIntervalSeconds, port) {
        PipController.setPipSupported(port.isPipSupported())
        PipController.onTogglePlayPause = onTogglePlayPause
        PipController.onSeekRelative = onSeekRelative
        PipController.onPipDismissed = onPipDismissed
        PipController.seekIntervalMs = seekIntervalSeconds * 1000L
        PipController.isPlaying = { isPlaying }
        port.updatePipActions(isPlaying)
        onDispose {
            PipController.clearCallbacks()
        }
    }
    DisposableEffect(port) {
        onDispose { port.disableAutoPip() }
    }
}

/** Host params ke liye PiP state (PipController flows, app verbatim). */
@Composable
fun rememberPlayerPipState(): Pair<State<Boolean>, State<Boolean>> =
    PipController.isInPipMode.collectAsState() to
        PipController.isPipSupported.collectAsState()
