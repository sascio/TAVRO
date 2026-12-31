// Expert CS round24 (sascio): PlayerScreen caller assembly — landed
// PlayerScreenShell (AK/BQ/BU/BY) + CO sheets bundle + CC side-panel /
// episode-selector, ek caller-resolved state/actions bundle se bandhe
// hue. Base head 24f593e (PR #40 kmp/shared-integration draft).
// Compile/device UNVERIFIED; CI gate lead ke paas.
//
// App mirror (PlayerScreen.kt @24f593e), kuch invent nahi:
//  - Shell ke har defaulted callback yahan asal me wire hota hai (shell
//    header ka dead-button trap band): center/top/bottom/unlock/HUD/
//    resume sab [PlayerScreenActions] se, koi default nahi bundle me.
//    Sirf onServerClick omit hai — :app top bar me bhi wired nahi
//    (shell header), invent nahi kiya. Expert CW round25: gesture
//    matrix common PlayerGestureMatrixAssembly hai, shell ke Layer-2
//    gestureMatrix slot me wire hota hai (controls slot Layer 8 ke
//    upar hai, wahan matrix buttons ke touches swallow karta — shell
//    CW header). Brightness/volume/clock seams aur gesture actions
//    REQUIRED params hain; gestureHudState snapshot caller hoist
//    karke onGestureHudStateChange se wapas leta hai. Generic
//    controls slot compat ke liye khaali rehta hai.
//  - Panel-open callbacks ek hi openSidePanel funnel se derive hote
//    hain, app lines verbatim (PlayerPanelOpenTargets): top
//    audio/subtitles = AUDIO_SUBTITLES (L844) lekin bottom
//    audio/subtitles = AUDIO (L973) — app quirk hai, "fix" nahi kiya;
//    overflow/settings = SETTINGS (L846/L991), sources/try-another =
//    SOURCES (L904/L970), speed = SPEED (L972), audio = AUDIO (L974),
//    subtitles = SUBTITLES (L975), quality = VIDEO_QUALITY (L976),
//    sleep timer = SLEEP_TIMER (L1102). onOpenEpisodes order verbatim:
//    pehle closeSidePanel phir setEpisodeSelectorOpen(true) (L966-969).
//  - selectServer do jagah alag hai app me: bottom dock sirf select
//    (L971), side-panel select + closeSidePanel (L1087-1090). Dono ek
//    hi action se derive, close sirf panel path me. Sources seams
//    CO bundle se aate hain (matchesStreamCategory + badgeSeams
//    REQUIRED, degraded defaults nahi) — sheets aur sidePanel ek hi
//    bundle share karte hain, drift nahi.
//  - Episode selector slot: sirf isMultiEpisode par mount (L1023),
//    isOpen = isEpisodeOverlayActive derivation (L1025, locked par
//    band), baaki args uiState verbatim (L1024-1040), seriesTitle =
//    mediaTitle, fillMaxSize + zIndex 22 (L1039). Side-panel slot
//    zIndex 20 (L1113), args L1044-1113 verbatim uiState se.
//    resolveQualityTitle REQUIRED hai actions me: CC ka label-verbatim
//    default yahan chup-chaap nahi chalega, caller platform resolver
//    ya label-verbatim consciously bind kare (quality label/cap
//    semantics caller ke paas hi rehte hain, yahan kuch nahi).
//  - Cast: top/bottom cast aur external-player teeno
//    showCastPickerSheet = true hain app me (L845/L984-985) — teeno
//    sheetsVisibility.openCastPicker() se derive. Sheets slot CO
//    PlayerSheetsSlotAssembly hi hai, visibility caller state rakhta
//    hai. onPlaybackHandedOffToTv caller MUST pause bind kare (CO
//    trap, app L1290).
//  - Back order handleBackNavigation verbatim (L210-217): TV sheet,
//    cast sheet, episode selector, side panel, locked -> unlock
//    button dikhao, warna exit. Ek farq note karo: app back TV par
//    sirf sheet band karta hai, preselectedTv clear NAHI karta
//    (L212) — CO consumeBack dismissTvCompanion se clear karta hai.
//    Yahan app-verbatim rakha hai (copy(showTvCompanionSheet=false));
//    caller CO consumeBack use kare to behaviour badlega, isliye back
//    ke liye executePlayerBack hi use karo. Top-bar onBack bhi yahi
//    executor hai (L856-858). PlatformBackHandler caller lagayega.
//  - Focus-restore condition (L234-238) aur PiP-close (L240-245:
//    closeSidePanel + setEpisodeSelectorOpen(false)) caller effects
//    hain; condition playerShouldRestorePlayerFocus se padho, actions
//    bundle me dono maujood hain. showRemainingTime (app local, L130,
//    default true) aur showUnlockButton (gesture-raised, L126)
//    caller-resolved REQUIRED hain, shell defaults par bharosa nahi.
//    onUnlocked caller ka hai (app: setScreenLocked(false) +
//    showUnlockButton=false, L1001-1004 — dusra hissa caller local
//    hai). onEnterPip caller-resolved hai; app top-bar unconditional
//    aur bottom isPipSupported-guarded tha (L847-854/L977-983), shell
//    ka ek hi param dono ko jata hai isliye guard caller ke lambda me
//    rakho. isPipSupported platform state caller feed karta hai.
//  - HUD toast dismiss = dismissQualityIndicator + dismissAspectToast
//    is order me (L1015-1018); start-over = restartFromBeginning +
//    dismissResumeNotice (L1145-1148); toggle-lock =
//    setScreenLocked(!isScreenLocked) (L842), lock = true (L990).
//    Up-next play (playUpNextNow, L1131) aur next-episode
//    (playNextEpisode, L901/L992) alag actions hain app me, alag rakhe.
//
// Wiring example (screen caller):
//   var sheetsVisibility by remember { mutableStateOf(PlayerSheetsVisibility()) }
//   var showRemainingTime by remember { mutableStateOf(true) }
//   PlayerScreenCallerAssembly(
//       player = player, uiState = uiState,
//       actions = PlayerScreenActions(...),      // VM binds, sab required
//       sheetsBundle = PlayerSheetsBundle(...),  // CO header example
//       sheetsVisibility = sheetsVisibility,
//       onSheetsVisibilityChange = { sheetsVisibility = it },
//       handoffContext = { buildHandoffContext() },
//       onPlaybackHandedOffToTv = { pause() },
//       tvCompanionSheet = { handoff, preselected, onDismiss -> ... },
//       gestureHudState = gestureHud,
//       onGestureHudStateChange = { gestureHud = it },
//       gestureFillScale = fillScale,
//       gestureSeams = PlayerGesturePlatformSeams(...),   // sab required
//       gestureActions = PlayerGestureActions(...),       // app L649-657
//       showRemainingTime = showRemainingTime,
//       onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
//       showUnlockButton = showUnlockButton,
//       isPipSupported = isPipSupported,
//       onEnterPip = { enterPip() },
//   )
//   PlatformBackHandler { executePlayerBack(sheetsVisibility, uiState,
//       { sheetsVisibility = it }, actions) }
//
// No android/LocalContext/getInstance/Media3 imports; sab commonMain,
// Media3 androidMain me hi rehta hai. 720p: kuch nahi, cap/label
// caller predicate/resolver me. Held: GiftModels/StreamModels/entry
// install/DI S6a/secret migration/draft_* untouched.
// PR77 combine: naya file hai, koi app copy exclude nahi; app
// PlayerScreen wiring round me is assembly se replace hoga.
package com.tavro.ui.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.zIndex
import com.tavro.core.model.EpisodeItem
import com.tavro.data.tv.TvDevice
import com.tavro.data.tv.TvHandoffPayload
import com.tavro.player.DialogueBoostLevel
import com.tavro.player.TavroPlayer
import com.tavro.ui.player.subtitles.CaptionAnimationStyle
import com.tavro.ui.player.subtitles.CaptionBackgroundStyle
import com.tavro.ui.player.subtitles.CaptionEdgeStyle
import com.tavro.ui.player.subtitles.CaptionFontStyle
import com.tavro.ui.player.subtitles.CaptionHorizontalAlign
import com.tavro.ui.player.subtitles.CaptionVerticalPosition
import com.tavro.ui.player.subtitles.SubtitlePreset
import org.jetbrains.compose.resources.DrawableResource

/**
 * App panel-open targets verbatim (dekho file header). Bottom
 * audio/subtitles = AUDIO wala quirk yahan pin hai, top wala
 * AUDIO_SUBTITLES se alag.
 */
object PlayerPanelOpenTargets {
    val topAudioSubtitles: PlayerSidePanelType = PlayerSidePanelType.AUDIO_SUBTITLES
    val bottomAudioSubtitles: PlayerSidePanelType = PlayerSidePanelType.AUDIO
    val overflow: PlayerSidePanelType = PlayerSidePanelType.SETTINGS
    val settings: PlayerSidePanelType = PlayerSidePanelType.SETTINGS
    val sources: PlayerSidePanelType = PlayerSidePanelType.SOURCES
    val tryAnotherSource: PlayerSidePanelType = PlayerSidePanelType.SOURCES
    val speed: PlayerSidePanelType = PlayerSidePanelType.SPEED
    val audio: PlayerSidePanelType = PlayerSidePanelType.AUDIO
    val subtitles: PlayerSidePanelType = PlayerSidePanelType.SUBTITLES
    val quality: PlayerSidePanelType = PlayerSidePanelType.VIDEO_QUALITY
    val sleepTimer: PlayerSidePanelType = PlayerSidePanelType.SLEEP_TIMER
}

/**
 * Caller-resolved actions, sab REQUIRED — shell/panel ke defaulted
 * no-op callbacks yahan dobara nahi diye gaye. Naam app ViewModel
 * binds ke hisaab se hain (file header me line refs).
 */
data class PlayerScreenActions(
    // Transport / center cluster (app L900-905).
    val onPreviousEpisode: () -> Unit,
    val onNextEpisode: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onSeekRelative: (deltaMs: Long) -> Unit,
    // Skip / up-next / failover (app L1131-1132/L1161/L1232-1234).
    // onPlayNextEpisode = playUpNextNow, onNextEpisode se alag hai.
    val onSkipIntro: () -> Unit,
    val onSkipOutro: () -> Unit,
    val onDismissSkip: () -> Unit,
    val onPlayNextEpisode: () -> Unit,
    val onCancelUpNext: () -> Unit,
    val onDismissFailoverNotice: () -> Unit,
    // Navigation / panel funnel / lock (app L210-217/L842-846/L966-991).
    val onExit: () -> Unit,
    val openSidePanel: (PlayerSidePanelType) -> Unit,
    val closeSidePanel: () -> Unit,
    val toggleEpisodeSelector: () -> Unit,
    val setEpisodeSelectorOpen: (Boolean) -> Unit,
    val setScreenLocked: (Boolean) -> Unit,
    val onShowUnlockButton: () -> Unit,
    val onUnlocked: () -> Unit,
    // Bottom controls (app L960-996). selectServer bottom par sirf
    // select hai; panel path me close assembly jodta hai (header).
    val onScrubStart: (positionMs: Long) -> Unit,
    val onScrubProgress: (positionMs: Long) -> Unit,
    val onScrubEnd: (positionMs: Long) -> Unit,
    val selectServer: (ServerSourceOption) -> Unit,
    val onCycleAspectRatio: () -> Unit,
    val onSelectAspectRatio: (AspectRatioMode) -> Unit,
    val onSelectVideoDecoderMode: (VideoDecoderMode) -> Unit,
    val onSelectSpeed: (Float) -> Unit,
    // HUD toast / resume (app L1015-1018/L1145-1148), order header me.
    val dismissQualityIndicator: () -> Unit,
    val dismissAspectToast: () -> Unit,
    val restartFromBeginning: () -> Unit,
    val dismissResumeNotice: () -> Unit,
    // Side panel (app L1044-1113). onInteraction = resetAutoHideTimer,
    // episode selector ke saath shared (L1037/L1112).
    val onSelectAudioTrack: (AudioTrackOption) -> Unit,
    val onSelectDialogueBoost: (DialogueBoostLevel) -> Unit,
    val onToggleNightModeDrc: (Boolean) -> Unit,
    val onSelectSleepTimer: (SleepTimerOption) -> Unit,
    val onSelectSubtitle: (SubtitleOption) -> Unit,
    val onAdjustSubtitleOffset: (deltaMs: Long) -> Unit,
    val onResetSubtitleOffset: () -> Unit,
    val onSearchExternalSubtitles: () -> Unit,
    val onApplySubtitlePreset: (SubtitlePreset) -> Unit,
    val onSubtitleSizeChange: (Int) -> Unit,
    val onSubtitleColorChange: (String) -> Unit,
    val onCaptionFontStyleChange: (CaptionFontStyle) -> Unit,
    val onCaptionBoldChange: (Boolean) -> Unit,
    val onCaptionEdgeStyleChange: (CaptionEdgeStyle) -> Unit,
    val onCaptionBackgroundStyleChange: (CaptionBackgroundStyle) -> Unit,
    val onCaptionBackgroundOpacityChange: (Int) -> Unit,
    val onCaptionAnimationStyleChange: (CaptionAnimationStyle) -> Unit,
    val onCaptionVerticalPositionChange: (CaptionVerticalPosition) -> Unit,
    val onCaptionHorizontalAlignChange: (CaptionHorizontalAlign) -> Unit,
    val onCaptionVerticalOffsetChange: (Int) -> Unit,
    val onResetCaptionStyle: () -> Unit,
    val onSelectQuality: (VideoQualityOption) -> Unit,
    val onSelectAudioDecoderMode: (AudioDecoderMode) -> Unit,
    val onSelectSeekInterval: (Int) -> Unit,
    val onToggleSmartFailover: (Boolean) -> Unit,
    val onInteraction: () -> Unit,
    /** CC seam, REQUIRED — dekho file header. */
    val resolveQualityTitle: (VideoQualityOption) -> Pair<DrawableResource, String>,
    // Episode selector (app L1035-1036).
    val onSeasonSelect: (Int) -> Unit,
    val onEpisodeSelect: (EpisodeItem) -> Unit,
)

/** App handleBackNavigation (L210-217) ka decision, pure. */
enum class PlayerBackAction {
    DISMISS_TV_SHEET,
    DISMISS_CAST_SHEET,
    CLOSE_EPISODE_SELECTOR,
    CLOSE_SIDE_PANEL,
    SHOW_UNLOCK_BUTTON,
    EXIT,
}

fun playerBackAction(
    visibility: PlayerSheetsVisibility,
    isEpisodeSelectorOpen: Boolean,
    activeSidePanel: PlayerSidePanelType,
    isScreenLocked: Boolean,
): PlayerBackAction = when {
    visibility.showTvCompanionSheet -> PlayerBackAction.DISMISS_TV_SHEET
    visibility.showCastPickerSheet -> PlayerBackAction.DISMISS_CAST_SHEET
    isEpisodeSelectorOpen -> PlayerBackAction.CLOSE_EPISODE_SELECTOR
    activeSidePanel != PlayerSidePanelType.NONE -> PlayerBackAction.CLOSE_SIDE_PANEL
    isScreenLocked -> PlayerBackAction.SHOW_UNLOCK_BUTTON
    else -> PlayerBackAction.EXIT
}

/**
 * Back decision execute karta hai app-verbatim: TV back par
 * preselectedTv clear NAHI hota (app L212, CO consumeBack se farq —
 * file header dekho).
 */
fun executePlayerBack(
    visibility: PlayerSheetsVisibility,
    uiState: PlayerUiState,
    onVisibilityChange: (PlayerSheetsVisibility) -> Unit,
    actions: PlayerScreenActions,
) {
    when (
        playerBackAction(
            visibility = visibility,
            isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
            activeSidePanel = uiState.activeSidePanel,
            isScreenLocked = uiState.isScreenLocked,
        )
    ) {
        PlayerBackAction.DISMISS_TV_SHEET ->
            onVisibilityChange(visibility.copy(showTvCompanionSheet = false))
        PlayerBackAction.DISMISS_CAST_SHEET ->
            onVisibilityChange(visibility.dismissCastPicker())
        PlayerBackAction.CLOSE_EPISODE_SELECTOR ->
            actions.setEpisodeSelectorOpen(false)
        PlayerBackAction.CLOSE_SIDE_PANEL -> actions.closeSidePanel()
        PlayerBackAction.SHOW_UNLOCK_BUTTON -> actions.onShowUnlockButton()
        PlayerBackAction.EXIT -> actions.onExit()
    }
}

/** App focus-restore condition (L234-238), caller effect ke liye. */
fun playerShouldRestorePlayerFocus(
    visibility: PlayerSheetsVisibility,
    uiState: PlayerUiState,
): Boolean =
    !visibility.isLayer14Active &&
        uiState.activeSidePanel == PlayerSidePanelType.NONE &&
        !uiState.isEpisodeSelectorOpen

/**
 * Shell episodeSelector slot (Layer 10.5) ka content: app L1022-1041
 * verbatim — mount sirf multi-episode par, isOpen overlay derivation.
 */
@Composable
fun PlayerEpisodeSelectorAssembly(
    uiState: PlayerUiState,
    actions: PlayerScreenActions,
) {
    val isMultiEpisode = playerIsMultiEpisode(
        mediaType = uiState.mediaType,
        seasonNumber = uiState.seasonNumber,
        hasAvailableEpisodes = uiState.availableEpisodes.isNotEmpty(),
    )
    if (!isMultiEpisode) return
    EpisodeSelectorPanel(
        isOpen = playerIsEpisodeOverlayActive(
            isMultiEpisode = isMultiEpisode,
            isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
            isScreenLocked = uiState.isScreenLocked,
        ),
        currentSeason = uiState.seasonNumber,
        currentEpisode = uiState.episodeNumber,
        selectedSeasonInPanel = uiState.selectedSeasonForSelector,
        availableSeasons = uiState.availableSeasons,
        episodes = uiState.availableEpisodes,
        playbackMap = uiState.episodePlaybackMap,
        fallbackBackdropUrl = uiState.backdropUrl,
        isLoading = uiState.isEpisodesLoading,
        onSeasonSelect = actions.onSeasonSelect,
        onEpisodeSelect = actions.onEpisodeSelect,
        onDismiss = { actions.setEpisodeSelectorOpen(false) },
        onInteraction = actions.onInteraction,
        modifier = Modifier.fillMaxSize().zIndex(22f),
        seriesTitle = uiState.mediaTitle,
    )
}

/**
 * Shell sidePanel slot (Layer 11) ka content: app L1043-1114 verbatim
 * args uiState se, sources seams CO bundle se, panel select par close
 * (bottom dock select se farq — file header).
 */
@Composable
fun PlayerSidePanelAssembly(
    uiState: PlayerUiState,
    actions: PlayerScreenActions,
    sheetsBundle: PlayerSheetsBundle,
    isPipSupported: Boolean,
    onEnterPip: () -> Unit,
) {
    PlayerSidePanel(
        activePanel = uiState.activeSidePanel,
        playbackSpeed = uiState.playbackSpeed,
        onSelectSpeed = actions.onSelectSpeed,
        audioTracks = uiState.availableAudioTracks,
        selectedAudioTrack = uiState.selectedAudioTrack,
        onSelectAudioTrack = actions.onSelectAudioTrack,
        dialogueBoostLevel = uiState.dialogueBoostLevel,
        onSelectDialogueBoost = actions.onSelectDialogueBoost,
        isNightModeDrcEnabled = uiState.isNightModeDrcEnabled,
        onToggleNightModeDrc = actions.onToggleNightModeDrc,
        selectedSleepTimer = uiState.selectedSleepTimer,
        sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
        onSelectSleepTimer = actions.onSelectSleepTimer,
        subtitles = uiState.availableSubtitles,
        selectedSubtitle = uiState.selectedSubtitle,
        onSelectSubtitle = actions.onSelectSubtitle,
        subtitleOffsetMs = uiState.subtitleOffsetMs,
        onAdjustSubtitleOffset = actions.onAdjustSubtitleOffset,
        onResetSubtitleOffset = actions.onResetSubtitleOffset,
        isSearchingExternalSubtitles = uiState.isSearchingExternalSubtitles,
        onSearchExternalSubtitles = actions.onSearchExternalSubtitles,
        subtitleSizeSp = uiState.subtitleSizeSp,
        subtitleColor = uiState.subtitleColor,
        subtitleBackgroundEnabled = uiState.subtitleBackgroundEnabled,
        subtitleOutline = uiState.subtitleOutline,
        captionStyle = uiState.captionStyle,
        onApplySubtitlePreset = actions.onApplySubtitlePreset,
        onSubtitleSizeChange = actions.onSubtitleSizeChange,
        onSubtitleColorChange = actions.onSubtitleColorChange,
        onCaptionFontStyleChange = actions.onCaptionFontStyleChange,
        onCaptionBoldChange = actions.onCaptionBoldChange,
        onCaptionEdgeStyleChange = actions.onCaptionEdgeStyleChange,
        onCaptionBackgroundStyleChange = actions.onCaptionBackgroundStyleChange,
        onCaptionBackgroundOpacityChange = actions.onCaptionBackgroundOpacityChange,
        onCaptionAnimationStyleChange = actions.onCaptionAnimationStyleChange,
        onCaptionVerticalPositionChange = actions.onCaptionVerticalPositionChange,
        onCaptionHorizontalAlignChange = actions.onCaptionHorizontalAlignChange,
        onCaptionVerticalOffsetChange = actions.onCaptionVerticalOffsetChange,
        onResetCaptionStyle = actions.onResetCaptionStyle,
        isSearchingStreams = uiState.isSearchingStreams,
        servers = uiState.availableServers,
        selectedServer = uiState.selectedServer,
        onSelectServer = { server ->
            actions.selectServer(server)
            actions.closeSidePanel()
        },
        qualities = uiState.availableQualities,
        selectedQuality = uiState.selectedQuality,
        onSelectQuality = actions.onSelectQuality,
        aspectRatioMode = uiState.aspectRatioMode,
        onSelectAspectRatio = actions.onSelectAspectRatio,
        videoDecoderMode = uiState.videoDecoderMode,
        activeVideoDecoderName = uiState.activeVideoDecoderName,
        onSelectVideoDecoderMode = actions.onSelectVideoDecoderMode,
        audioDecoderMode = uiState.audioDecoderMode,
        activeAudioDecoderName = uiState.activeAudioDecoderName,
        onSelectAudioDecoderMode = actions.onSelectAudioDecoderMode,
        onOpenSleepTimer = {
            actions.openSidePanel(PlayerPanelOpenTargets.sleepTimer)
        },
        isPipSupported = isPipSupported,
        onEnterPip = onEnterPip,
        onLockScreen = { actions.setScreenLocked(true) },
        seekIntervalSeconds = uiState.seekIntervalSeconds,
        onSelectSeekInterval = actions.onSelectSeekInterval,
        smartFailoverEnabled = uiState.smartFailoverEnabled,
        onToggleSmartFailover = actions.onToggleSmartFailover,
        onDismiss = actions.closeSidePanel,
        onInteraction = actions.onInteraction,
        modifier = Modifier.zIndex(20f),
        resolveQualityTitle = actions.resolveQualityTitle,
        matchesStreamCategory = sheetsBundle.sourcesSeams.matchesStreamCategory,
        badgeSeams = sheetsBundle.sourcesSeams.badgeSeams,
    )
}

/**
 * Poora screen caller: shell + named slots (gestureMatrix,
 * episodeSelector, sidePanel, sheets) ek hi state/actions/bundle
 * se. Dekho file header wiring example aur caller-side bache kaam
 * (back handler, focus/PiP effects, handoff context) ke liye.
 */
@Composable
fun PlayerScreenCallerAssembly(
    player: TavroPlayer,
    uiState: PlayerUiState,
    actions: PlayerScreenActions,
    sheetsBundle: PlayerSheetsBundle,
    sheetsVisibility: PlayerSheetsVisibility,
    onSheetsVisibilityChange: (PlayerSheetsVisibility) -> Unit,
    handoffContext: () -> TvHandoffPayload?,
    onPlaybackHandedOffToTv: (() -> Unit)? = null,
    tvCompanionSheet: @Composable (
        handoffContext: TvHandoffPayload?,
        preselectedTv: TvDevice?,
        onDismiss: () -> Unit,
    ) -> Unit,
    gestureHudState: PlayerGestureHudState,
    onGestureHudStateChange: (PlayerGestureHudState) -> Unit,
    gestureFillScale: Float,
    gestureSeams: PlayerGesturePlatformSeams,
    gestureActions: PlayerGestureActions,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    showUnlockButton: Boolean,
    isPipSupported: Boolean,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
    playPauseFocusRequester: FocusRequester? = null,
    // Expert DA round26: host-owned surface scale / PiP gate / haze
    // source, shell tak forward (app L615-640/L564-567/L640).
    surfaceScale: Float = 1f,
    isInPip: Boolean = false,
    keepHazeSource: Boolean = false,
) {
    PlayerScreenShell(
        player = player,
        uiState = uiState,
        onSkipIntro = actions.onSkipIntro,
        onSkipOutro = actions.onSkipOutro,
        onDismissSkip = actions.onDismissSkip,
        onPlayNextEpisode = actions.onPlayNextEpisode,
        onCancelUpNext = actions.onCancelUpNext,
        onDismissFailoverNotice = actions.onDismissFailoverNotice,
        modifier = modifier,
        surfaceScale = surfaceScale,
        isInPip = isInPip,
        keepHazeSource = keepHazeSource,
        onPreviousEpisode = actions.onPreviousEpisode,
        onNextEpisode = actions.onNextEpisode,
        onTogglePlayPause = actions.onTogglePlayPause,
        onSeekRelative = actions.onSeekRelative,
        onTryAnotherSource = {
            actions.openSidePanel(PlayerPanelOpenTargets.tryAnotherSource)
        },
        playPauseFocusRequester = playPauseFocusRequester,
        onBack = {
            executePlayerBack(
                visibility = sheetsVisibility,
                uiState = uiState,
                onVisibilityChange = onSheetsVisibilityChange,
                actions = actions,
            )
        },
        onToggleLock = { actions.setScreenLocked(!uiState.isScreenLocked) },
        // onServerClick omit: app me bhi wired nahi (file header).
        onToggleEpisodeSelector = actions.toggleEpisodeSelector,
        onTopAudioSubtitlesClick = {
            actions.openSidePanel(PlayerPanelOpenTargets.topAudioSubtitles)
        },
        onCastClick = {
            onSheetsVisibilityChange(sheetsVisibility.openCastPicker())
        },
        onOverflowClick = {
            actions.openSidePanel(PlayerPanelOpenTargets.overflow)
        },
        isPipSupported = isPipSupported,
        onEnterPip = onEnterPip,
        showRemainingTime = showRemainingTime,
        onToggleRemainingTime = onToggleRemainingTime,
        onScrubStart = actions.onScrubStart,
        onScrubProgress = actions.onScrubProgress,
        onScrubEnd = actions.onScrubEnd,
        onOpenEpisodes = {
            actions.closeSidePanel()
            actions.setEpisodeSelectorOpen(true)
        },
        onOpenSources = {
            actions.openSidePanel(PlayerPanelOpenTargets.sources)
        },
        onSelectServer = actions.selectServer,
        onOpenSpeed = { actions.openSidePanel(PlayerPanelOpenTargets.speed) },
        onOpenAudioSubtitles = {
            actions.openSidePanel(PlayerPanelOpenTargets.bottomAudioSubtitles)
        },
        onOpenQuality = {
            actions.openSidePanel(PlayerPanelOpenTargets.quality)
        },
        onOpenAudio = { actions.openSidePanel(PlayerPanelOpenTargets.audio) },
        onOpenSubtitles = {
            actions.openSidePanel(PlayerPanelOpenTargets.subtitles)
        },
        onOpenExternalPlayer = {
            onSheetsVisibilityChange(sheetsVisibility.openCastPicker())
        },
        onCycleAspectRatio = actions.onCycleAspectRatio,
        onSelectAspectRatio = actions.onSelectAspectRatio,
        onSelectVideoDecoderMode = actions.onSelectVideoDecoderMode,
        onSelectSpeed = actions.onSelectSpeed,
        onLockScreen = { actions.setScreenLocked(true) },
        onOpenSettings = {
            actions.openSidePanel(PlayerPanelOpenTargets.settings)
        },
        showUnlockButton = showUnlockButton,
        onUnlocked = actions.onUnlocked,
        onDismissHudToast = {
            actions.dismissQualityIndicator()
            actions.dismissAspectToast()
        },
        onStartOver = {
            actions.restartFromBeginning()
            actions.dismissResumeNotice()
        },
        gestureHudState = gestureHudState,
        gestureMatrix = { state ->
            PlayerGestureMatrixAssembly(
                uiState = state,
                fillScale = gestureFillScale,
                seams = gestureSeams,
                actions = gestureActions,
                onHudStateChange = onGestureHudStateChange,
            )
        },
        episodeSelector = { state ->
            PlayerEpisodeSelectorAssembly(uiState = state, actions = actions)
        },
        sidePanel = { state ->
            PlayerSidePanelAssembly(
                uiState = state,
                actions = actions,
                sheetsBundle = sheetsBundle,
                isPipSupported = isPipSupported,
                onEnterPip = onEnterPip,
            )
        },
        sheets = { state ->
            PlayerSheetsSlotAssembly(
                uiState = state,
                visibility = sheetsVisibility,
                onVisibilityChange = onSheetsVisibilityChange,
                bundle = sheetsBundle,
                handoffContext = handoffContext,
                onPlaybackHandedOffToTv = onPlaybackHandedOffToTv,
                tvCompanionSheet = tvCompanionSheet,
            )
        },
    )
}
