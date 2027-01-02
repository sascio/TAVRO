// Expert DE round27 (sascio): VM binds slice, hissa 2 — host
// assembly (DA) ke chaaro bundles ek caller-resolved engine port se.
// Base head e285e93 (PR #40 kmp/shared-integration draft).
// Compile/device UNVERIFIED; CI gate lead ke paas. Push/repo/board
// edit nahi.
//
// Census @e285e93: PlayerScreenHostAssembly ko actions (~55) +
// gestureActions + keyActions + sheetsBundle chahiye, lekin unka
// koi builder nahi tha — caller ko har lambda haath se bandhna
// padta, aur DA traps (onUnlocked MUST unlock kare, onShowUnlock
// conscious bind) har caller par dobara. Ye assembly woh ek jagah
// hai: jo bind engine/controller/state se derive hota hai woh yahan
// app-verbatim derive hota hai, jo asal VM policy hai woh
// [PlayerVmPolicyPort] me REQUIRED hai — koi default no-op nahi,
// dead button chup-chaap nahi banta.
//
// Derived binds (app PlayerViewModel line refs @e285e93):
//  - Transport: toggle/play/pause engine + auto-hide reset hook
//    (app L5316-5347), seekRelative clamp duration se (L5397-5407)
//    lekin app ka 300ms debounce + pending target yahan NAHI hai —
//    immediate engine seek hai, guard/scrobble policy hook
//    onSeekRelative me caller rakhe; ye farq jaan-boojh kar flag
//    hai, wiring round me debounce port ke peeche ja sakta hai.
//  - Scrub: start state + timer cancel (L5427-5430), progress
//    state + cue hook (L5432-5435), end seek clamp + isScrubbing
//    false + timer (seekTo L5379-5395).
//  - Panels/episode/lock/controls state transitions app verbatim:
//    openSidePanel controls true + episode band + SOURCES probe
//    hook (L5645-5657), closeSidePanel (L5659-5662),
//    setEpisodeSelectorOpen season sync + panel band (L5729-5743),
//    setScreenLocked unlock par controls true + panel/episode band
//    (L5669-5687 — transport controller wala lock isse ALAG hai,
//    woh unlock par controls nahi kholta; yahan app wala hai),
//    toggle/show/hideControls locked gate + hide par panel/episode
//    band (L5587-5619). Timers caller ke hain: reset/cancel hooks.
//  - Aspect: transport engine+state, indicator toast labels
//    verbatim (L5467-5482), cycle order FIT->ZOOM->FIXED->STRETCH
//    (L5484-5497), persist hook. Pinch badge FIT/FILL mapping
//    verbatim (L5689-5696), triggerPinchAspect sirf indicator
//    (L5698-5700, label app bhi ignore karta hai).
//  - Hold-2x app verbatim (L5499-5516): engine speed 2x, state me
//    sirf flag — playbackSpeed state hold ke dauraan nahi badalta
//    (transport beginFastForward2x isse alag hai, woh speed state
//    bhi 2.0 karta hai; gesture bind app wala hai). Restore wohi
//    speed jo start par thi.
//  - Speed/seek-interval/smart-failover/sleep/dialogue/night:
//    transport/load controller state+engine, persist/toast/schedule
//    hooks port me (app L5709-5715/L5664-5667/L6226+/L6192-6224).
//    Dialogue/night state hamesha update hota hai app ki tarah;
//    engine command capability-gated no-op hai contract se.
//  - Audio/subtitle select: state verbatim (L5038-5052/L5093-5099)
//    + engine select by id; Off = selectSubtitleTrack(null).
//    External subtitle (url wala) port me hai — attach/cue policy
//    VM ki hai. Preference/toast/cue-clear hooks port me.
//  - Caption style setters app verbatim incl. edge->outline aur
//    background->backgroundEnabled sync, size/opacity/offset clamps
//    (L5304-5315/L6275-6285/L6504-6590); persist ek hook
//    onCaptionStyleChanged — caller poora config persist kare,
//    app per-field prefs se farq wiring round me caller sambhale.
//  - Restart seek 0 + state (L5349-5365), resume-guard hook port.
//  - Toast dismissals state-only (L5457-5465/L6910-6913);
//    failover dismiss load controller se. Aspect/quality toast
//    auto-dismiss timers caller ke (hook nahi — dismiss binds hi
//    kaafi hain, timer wiring round ka hai).
//  - onUnlocked derived unlock (DA trap band): pehle app-verbatim
//    setScreenLocked(false), phir port hook. onShowUnlockButton
//    port hook hai, host trigger uske upar wrap karta hai.
//  - Gesture single-tap = toggleControls, double-tap = seekRelative
//    (app L649-657 binds); pinch scale/active host-owned hain isliye
//    yahan conscious no-op — host wrap karke surface scale lagata
//    hai (DA), caller ko dobara nahi bandhna. Locked tap bhi host
//    trigger wrap karta hai, yahan no-op conscious hai.
//  - Key actions show/hide/play/pause wahi derived binds hain jo
//    gesture/center use karte hain, drift nahi.
//
// Port binds (VM policy, derive nahi hote): episode nav/up-next/
// skip (AniSkip timestamps, countdown jobs), exit (progress save/
// scrobble), server/quality select (bandwidth conflict + resume
// position policy), decoder runtime switch (reload + persist +
// toast), external subtitle search/attach, season load, quality
// title resolver (label/cap semantics caller ke paas hi rehte
// hain, yahan kuch nahi), aur upar wale persist/timer/toast hooks.
//
// Sheets bundle caller-resolved passthrough hai (cast state/actions
// + sources seams) — ek hi object host ko jata hai taaki cast aur
// sources behaviour drift na kare (CO precedent).
//
// Wiring example (screen caller):
//   val binds = PlayerVmBindsAssembly(
//       player = player,                 // caller-resolved engine
//       controller = PlayerScreenController(player, initialState),
//       policy = vmPolicyPort,           // sab REQUIRED
//       sheetsBundle = PlayerSheetsBundle(...),
//   )
//   // ticker/event par: binds.syncFromEngine()
//   PlayerScreenHostAssembly(
//       player = player,
//       uiState = uiState,               // controller.uiState collect
//       actions = binds.actions,
//       sheetsBundle = binds.sheetsBundle,
//       gestureActions = binds.gestureActions,
//       keyActions = binds.keyActions,
//       ...                              // baaki DA header se
//   )
//
// No platform imports; sab commonMain, engine implementation
// platform source set me hi rehta hai. Held items untouched.
// PR77: naya file, koi app copy exclude nahi; app PlayerScreen/
// PlayerViewModel wiring round me in binds se replace hoga.
package com.tavro.ui.player

import com.tavro.core.model.EpisodeItem
import com.tavro.player.DialogueBoostLevel
import com.tavro.player.TavroPlayer
import com.tavro.ui.player.subtitles.CaptionBackgroundStyle
import com.tavro.ui.player.subtitles.CaptionEdgeStyle
import com.tavro.ui.player.subtitles.CaptionStyleConfig
import org.jetbrains.compose.resources.DrawableResource

/**
 * Caller-resolved VM policy port, sab REQUIRED — derived binds ke
 * alawa jo kuch app ViewModel karta tha woh yahan explicit hai.
 * Naam app binds ke hisaab se hain (file header me line refs).
 */
interface PlayerVmPolicyPort {
    // Episode / skip / up-next policy (jobs, timestamps, load).
    fun playPreviousEpisode()
    fun playNextEpisode()
    fun playUpNextNow()
    fun cancelUpNext()
    fun skipIntro()
    fun skipOutro()
    fun dismissSkip()
    fun selectEpisode(episode: EpisodeItem)

    /** State sync derived hai; season episodes load caller ka hai. */
    fun onSeasonSelected(season: Int)

    /** Progress save/scrobble + navigation caller ka hai. */
    fun onExit()

    // Server/quality policy: bandwidth conflict + resume position.
    fun selectServer(server: ServerSourceOption)
    fun selectQuality(quality: VideoQualityOption)

    /** CC seam — label/cap semantics caller ke paas (file header). */
    fun resolveQualityTitle(
        quality: VideoQualityOption,
    ): Pair<DrawableResource, String>

    // Decoder runtime switch: reload + persist + toast caller ka.
    fun setVideoDecoderMode(mode: VideoDecoderMode)
    fun setAudioDecoderMode(mode: AudioDecoderMode)

    // External subtitles: search + attach/cue policy caller ki.
    fun searchExternalSubtitles()
    fun selectExternalSubtitle(subtitle: SubtitleOption)

    /** Embedded/Off select ke baad: user-chosen flag, toast, cues. */
    fun onSubtitleSelected(subtitle: SubtitleOption)

    /** Preferred-language memory caller ki hai. */
    fun onAudioTrackSelected(track: AudioTrackOption)

    // Timers caller ke hain (auto-hide job, toast dismiss jobs).
    fun resetAutoHideTimer()
    fun cancelAutoHideTimer()

    /** SOURCES panel khulne par server probe (app L5646-5648). */
    fun onSourcesPanelOpened()

    /** Scrub progress par subtitle cue update (app L5434). */
    fun onScrubProgress(positionMs: Long)

    /** Seek ke baad guard/scrobble policy; debounce note header me. */
    fun onSeekRelative(deltaMs: Long, targetMs: Long)
    fun onSeekTo(targetMs: Long)

    /** Resume-guard restart policy (app L5356). */
    fun onRestartFromBeginning()

    // Persist/toast/schedule hooks, state derived hai.
    fun onAspectRatioSelected(mode: AspectRatioMode)
    fun onSeekIntervalSelected(seconds: Int)
    fun onSmartFailoverToggled(enabled: Boolean)
    fun onSleepTimerSelected(option: SleepTimerOption)
    fun onDialogueBoostChanged(level: DialogueBoostLevel)
    fun onNightModeDrcChanged(enabled: Boolean)

    /** Caption/subtitle style persist; poora config state me hai. */
    fun onCaptionStyleChanged()

    /** Host trigger ke saath chalta hai; conscious no-op ho sakta hai. */
    fun onShowUnlockButton()

    /** Derived unlock ke BAAD chalta hai (unlock khud derived hai). */
    fun onUnlocked()
}

/** App aspect indicator labels verbatim (L5467-5473). */
fun playerAspectIndicatorLabel(mode: AspectRatioMode): String = when (mode) {
    AspectRatioMode.FIT -> "Fit to Screen"
    AspectRatioMode.ZOOM -> "Fill Screen"
    AspectRatioMode.FIXED_16_9 -> "16:9 Widescreen"
    AspectRatioMode.STRETCH -> "Stretch to Fill"
}

/** App pinch badge label mapping verbatim (L5690-5694). */
fun playerPinchBadgeLabel(label: String): String =
    when (label.trim().uppercase()) {
        "FIT" -> "Fit to Screen"
        "FILL" -> "Fill Screen"
        else -> label
    }

/**
 * Host bundles ka ek builder: [actions], [gestureActions],
 * [keyActions], [sheetsBundle] aur engine derivation sync.
 * Dekho file header derived-vs-port split aur wiring example ke liye.
 */
class PlayerVmBindsAssembly(
    private val player: TavroPlayer,
    private val controller: PlayerScreenController,
    private val policy: PlayerVmPolicyPort,
    val sheetsBundle: PlayerSheetsBundle,
) {
    private val transport: PlayerTransportController get() = controller.transport
    private val state: PlayerUiState get() = controller.uiState.value

    private var speedBeforeHold2x: Float? = null

    private fun update(transform: (PlayerUiState) -> PlayerUiState) {
        controller.updateUiState(transform)
    }

    /** Current state par engine derivation, bina state likhe. */
    fun deriveUiState(): PlayerUiState =
        playerUiStateFromEngine(state, player.state.value)

    /**
     * Engine derivation ko shared state flow me likho. Caller ticker/
     * engine-event par chalaye; transport syncFromEngine se superset
     * hai, dono ek saath chalane ki zaroorat nahi.
     */
    fun syncFromEngine() {
        update { current -> playerUiStateFromEngine(current, player.state.value) }
    }

    // -- Derived state transitions, app verbatim (file header) --

    private fun showControls() {
        if (state.isScreenLocked) return
        update { it.copy(controlsVisible = true) }
        policy.resetAutoHideTimer()
    }

    private fun hideControls() {
        update {
            it.copy(
                controlsVisible = false,
                isEpisodeSelectorOpen = false,
                activeSidePanel = PlayerSidePanelType.NONE,
            )
        }
        policy.cancelAutoHideTimer()
    }

    private fun toggleControls() {
        if (state.isScreenLocked) return
        val nextVisible = !state.controlsVisible
        update {
            it.copy(
                controlsVisible = nextVisible,
                isEpisodeSelectorOpen = if (!nextVisible) {
                    false
                } else {
                    it.isEpisodeSelectorOpen
                },
                activeSidePanel = if (!nextVisible) {
                    PlayerSidePanelType.NONE
                } else {
                    it.activeSidePanel
                },
            )
        }
        if (nextVisible) policy.resetAutoHideTimer()
        else policy.cancelAutoHideTimer()
    }

    private fun openSidePanel(panel: PlayerSidePanelType) {
        if (panel == PlayerSidePanelType.SOURCES) {
            policy.onSourcesPanelOpened()
        }
        update {
            it.copy(
                activeSidePanel = panel,
                isEpisodeSelectorOpen = false,
                controlsVisible = true,
            )
        }
        policy.resetAutoHideTimer()
    }

    private fun closeSidePanel() {
        update { it.copy(activeSidePanel = PlayerSidePanelType.NONE) }
        policy.resetAutoHideTimer()
    }

    private fun setEpisodeSelectorOpen(isOpen: Boolean) {
        update {
            it.copy(
                isEpisodeSelectorOpen = isOpen,
                selectedSeasonForSelector = if (isOpen) {
                    it.seasonNumber ?: it.selectedSeasonForSelector
                } else {
                    it.selectedSeasonForSelector
                },
                activeSidePanel = if (isOpen) {
                    PlayerSidePanelType.NONE
                } else {
                    it.activeSidePanel
                },
                controlsVisible = if (isOpen) true else it.controlsVisible,
            )
        }
        policy.resetAutoHideTimer()
    }

    private fun setScreenLocked(locked: Boolean) {
        update {
            it.copy(
                isScreenLocked = locked,
                controlsVisible = if (locked) false else true,
                activeSidePanel = PlayerSidePanelType.NONE,
                isEpisodeSelectorOpen = false,
            )
        }
        if (!locked) policy.resetAutoHideTimer()
        else policy.cancelAutoHideTimer()
    }

    private fun clampedSeekTarget(positionMs: Long): Long {
        val duration = state.durationMs
        return if (duration > 0L) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
    }

    private fun seekTo(positionMs: Long) {
        val clamped = clampedSeekTarget(positionMs)
        player.seekTo(clamped)
        update { it.copy(currentPositionMs = clamped, isScrubbing = false) }
        policy.onSeekTo(clamped)
        policy.resetAutoHideTimer()
    }

    private fun seekRelative(deltaMs: Long) {
        val target = clampedSeekTarget(state.currentPositionMs + deltaMs)
        player.seekTo(target)
        update { it.copy(currentPositionMs = target) }
        policy.onSeekRelative(deltaMs, target)
        policy.resetAutoHideTimer()
    }

    private fun selectAspectRatio(mode: AspectRatioMode) {
        transport.setAspectRatioMode(mode)
        update { it.copy(pinchAspectToast = playerAspectIndicatorLabel(mode)) }
        policy.onAspectRatioSelected(mode)
        policy.resetAutoHideTimer()
    }

    private fun cycleAspectRatio() {
        val next = when (state.aspectRatioMode) {
            AspectRatioMode.FIT -> AspectRatioMode.ZOOM
            AspectRatioMode.ZOOM -> AspectRatioMode.FIXED_16_9
            AspectRatioMode.FIXED_16_9 -> AspectRatioMode.STRETCH
            AspectRatioMode.STRETCH -> AspectRatioMode.FIT
        }
        selectAspectRatio(next)
    }

    private fun captionChanged(transform: (PlayerUiState) -> PlayerUiState) {
        update(transform)
        policy.onCaptionStyleChanged()
    }

    /** Host [PlayerScreenActions], sab binds derived ya port se. */
    val actions: PlayerScreenActions = PlayerScreenActions(
        onPreviousEpisode = { policy.playPreviousEpisode() },
        onNextEpisode = { policy.playNextEpisode() },
        onTogglePlayPause = {
            transport.togglePlayPause()
            policy.resetAutoHideTimer()
        },
        onSeekRelative = { deltaMs -> seekRelative(deltaMs) },
        onSkipIntro = { policy.skipIntro() },
        onSkipOutro = { policy.skipOutro() },
        onDismissSkip = { policy.dismissSkip() },
        onPlayNextEpisode = { policy.playUpNextNow() },
        onCancelUpNext = { policy.cancelUpNext() },
        onDismissFailoverNotice = { controller.load.dismissFailoverNotice() },
        onExit = { policy.onExit() },
        openSidePanel = { panel -> openSidePanel(panel) },
        closeSidePanel = { closeSidePanel() },
        toggleEpisodeSelector = {
            setEpisodeSelectorOpen(!state.isEpisodeSelectorOpen)
        },
        setEpisodeSelectorOpen = { isOpen -> setEpisodeSelectorOpen(isOpen) },
        setScreenLocked = { locked -> setScreenLocked(locked) },
        onShowUnlockButton = { policy.onShowUnlockButton() },
        onUnlocked = {
            // DA trap band: unlock derived hai, hook uske baad.
            setScreenLocked(false)
            policy.onUnlocked()
        },
        onScrubStart = { positionMs ->
            update { it.copy(isScrubbing = true, scrubPositionMs = positionMs) }
            policy.cancelAutoHideTimer()
        },
        onScrubProgress = { positionMs ->
            update { it.copy(scrubPositionMs = positionMs) }
            policy.onScrubProgress(positionMs)
        },
        onScrubEnd = { positionMs -> seekTo(positionMs) },
        selectServer = { server -> policy.selectServer(server) },
        onCycleAspectRatio = { cycleAspectRatio() },
        onSelectAspectRatio = { mode -> selectAspectRatio(mode) },
        onSelectVideoDecoderMode = { mode -> policy.setVideoDecoderMode(mode) },
        onSelectSpeed = { speed ->
            transport.setPlaybackSpeed(speed)
            policy.resetAutoHideTimer()
        },
        dismissQualityIndicator = {
            update { it.copy(qualityIndicatorToast = null) }
        },
        dismissAspectToast = {
            update { it.copy(pinchAspectToast = null) }
        },
        restartFromBeginning = {
            player.seekTo(0L)
            update { it.copy(currentPositionMs = 0L, isScrubbing = false) }
            policy.onRestartFromBeginning()
            policy.resetAutoHideTimer()
        },
        dismissResumeNotice = {
            update { it.copy(resumeNotice = null) }
        },
        onSelectAudioTrack = { track ->
            update { current ->
                current.copy(
                    selectedAudioTrack = track,
                    availableAudioTracks = current.availableAudioTracks.map {
                        it.copy(isSelected = it.id == track.id)
                    },
                )
            }
            if (!track.isAuto) player.selectAudioTrack(track.id)
            policy.onAudioTrackSelected(track)
        },
        onSelectDialogueBoost = { level ->
            update { it.copy(dialogueBoostLevel = level) }
            player.setDialogueBoost(level)
            policy.onDialogueBoostChanged(level)
        },
        onToggleNightModeDrc = { enabled ->
            update { it.copy(isNightModeDrcEnabled = enabled) }
            player.setNightModeDrc(enabled)
            policy.onNightModeDrcChanged(enabled)
        },
        onSelectSleepTimer = { option ->
            transport.selectSleepTimer(option)
            policy.onSleepTimerSelected(option)
        },
        onSelectSubtitle = { subtitle ->
            update { it.copy(selectedSubtitle = subtitle) }
            when {
                subtitle.id == PlayerSubtitleOffOption.id ->
                    player.selectSubtitleTrack(null)
                !subtitle.url.isNullOrBlank() ->
                    policy.selectExternalSubtitle(subtitle)
                else -> player.selectSubtitleTrack(subtitle.id)
            }
            policy.onSubtitleSelected(subtitle)
        },
        onAdjustSubtitleOffset = { deltaMs ->
            transport.adjustSubtitleOffsetMs(deltaMs)
        },
        onResetSubtitleOffset = { transport.setSubtitleOffsetMs(0L) },
        onSearchExternalSubtitles = { policy.searchExternalSubtitles() },
        onApplySubtitlePreset = { preset ->
            captionChanged { current ->
                val updated = preset.toConfigPreservingPlacement(
                    current.captionStyle,
                )
                current.copy(
                    captionStyle = updated,
                    subtitleSizeSp = updated.safeFontSizeSp,
                    subtitleColor = updated.color,
                    subtitleBackgroundEnabled = updated.backgroundEnabled,
                    subtitleOutline = updated.outlineEnabled,
                )
            }
        },
        onSubtitleSizeChange = { sizeSp ->
            val clamped = sizeSp.coerceIn(
                CaptionStyleConfig.MIN_FONT_SIZE_SP,
                CaptionStyleConfig.MAX_FONT_SIZE_SP,
            )
            captionChanged {
                it.copy(
                    subtitleSizeSp = clamped,
                    captionStyle = it.captionStyle.copy(fontSizeSp = clamped),
                )
            }
        },
        onSubtitleColorChange = { color ->
            val clean = color.trim().uppercase()
            captionChanged {
                it.copy(
                    subtitleColor = clean,
                    captionStyle = it.captionStyle.copy(color = clean),
                )
            }
        },
        onCaptionFontStyleChange = { style ->
            captionChanged {
                it.copy(captionStyle = it.captionStyle.copy(fontStyle = style))
            }
        },
        onCaptionBoldChange = { bold ->
            captionChanged {
                it.copy(captionStyle = it.captionStyle.copy(isBold = bold))
            }
        },
        onCaptionEdgeStyleChange = { style ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(edgeStyle = style),
                    subtitleOutline = style != CaptionEdgeStyle.NONE,
                )
            }
        },
        onCaptionBackgroundStyleChange = { style ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(
                        backgroundStyle = style,
                    ),
                    subtitleBackgroundEnabled =
                        style != CaptionBackgroundStyle.NONE,
                )
            }
        },
        onCaptionBackgroundOpacityChange = { opacityPercent ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(
                        backgroundOpacityPercent =
                            opacityPercent.coerceIn(0, 100),
                    ),
                )
            }
        },
        onCaptionAnimationStyleChange = { style ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(
                        animationStyle = style,
                    ),
                )
            }
        },
        onCaptionVerticalPositionChange = { position ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(
                        verticalPosition = position,
                    ),
                )
            }
        },
        onCaptionHorizontalAlignChange = { align ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(
                        horizontalAlign = align,
                    ),
                )
            }
        },
        onCaptionVerticalOffsetChange = { offsetPercent ->
            captionChanged {
                it.copy(
                    captionStyle = it.captionStyle.copy(
                        verticalOffsetPercent = offsetPercent.coerceIn(
                            0,
                            CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT,
                        ),
                    ),
                )
            }
        },
        onResetCaptionStyle = {
            val defaults = CaptionStyleConfig()
            captionChanged {
                it.copy(
                    captionStyle = defaults,
                    subtitleSizeSp = defaults.safeFontSizeSp,
                    subtitleColor = defaults.color,
                    subtitleBackgroundEnabled = defaults.backgroundEnabled,
                    subtitleOutline = defaults.outlineEnabled,
                )
            }
        },
        onSelectQuality = { quality -> policy.selectQuality(quality) },
        onSelectAudioDecoderMode = { mode -> policy.setAudioDecoderMode(mode) },
        onSelectSeekInterval = { seconds ->
            transport.setSeekIntervalSeconds(seconds)
            policy.onSeekIntervalSelected(seconds)
        },
        onToggleSmartFailover = { enabled ->
            controller.load.setSmartFailoverEnabled(enabled)
            policy.onSmartFailoverToggled(enabled)
        },
        onInteraction = { policy.resetAutoHideTimer() },
        resolveQualityTitle = { quality -> policy.resolveQualityTitle(quality) },
        onSeasonSelect = { season ->
            update { it.copy(selectedSeasonForSelector = season) }
            policy.resetAutoHideTimer()
            policy.onSeasonSelected(season)
        },
        onEpisodeSelect = { episode -> policy.selectEpisode(episode) },
    )

    /** Host gesture actions, app L649-657 binds (file header). */
    val gestureActions: PlayerGestureActions = PlayerGestureActions(
        onHold2xStart = {
            if (!state.isFastForwarding2x) {
                speedBeforeHold2x = state.playbackSpeed
                player.setSpeed(2.0f)
                update { it.copy(isFastForwarding2x = true) }
            }
        },
        onHold2xEnd = {
            if (state.isFastForwarding2x) {
                player.setSpeed(speedBeforeHold2x ?: state.playbackSpeed)
                speedBeforeHold2x = null
                update { it.copy(isFastForwarding2x = false) }
            }
        },
        onSingleTap = { toggleControls() },
        onDoubleTapSeek = { deltaMs -> seekRelative(deltaMs) },
        onPinchAspect = { mode, _ ->
            update {
                it.copy(pinchAspectToast = playerAspectIndicatorLabel(mode))
            }
        },
        onPinchBadgeLabel = { label ->
            update { it.copy(pinchAspectToast = playerPinchBadgeLabel(label)) }
        },
        // Host-owned surface scale/pinch flag; host wrap lagata hai.
        onPinchScaleChanged = { },
        onPinchGestureActiveChanged = { },
        // Host trigger wrap karta hai; yahan conscious no-op.
        onLockedScreenTap = { },
    )

    /** Host key actions, wahi derived binds (drift nahi). */
    val keyActions: PlayerHostKeyActions = PlayerHostKeyActions(
        showControls = { showControls() },
        hideControls = { hideControls() },
        play = {
            transport.play()
            policy.resetAutoHideTimer()
        },
        pause = {
            transport.pause()
            policy.resetAutoHideTimer()
        },
    )
}
