// Expert DE round27 (sascio): VM binds slice, hissa 1 — engine state
// se PlayerUiState derivation. Base head e285e93 (PR #40
// kmp/shared-integration draft). Compile/device UNVERIFIED; CI gate
// lead ke paas. Push/repo/board edit nahi.
//
// Census @e285e93 (plain reading): host assembly (DA) ke baad bacha
// join VM binds hai — PlayerScreenActions (~55) + gestureActions +
// keyActions + sheetsBundle ka koi builder nahi, aur engine
// PlayerState -> PlayerUiState derivation sirf transport
// syncFromEngine ke 8 fields hai (phase/position/duration/buffered/
// live/error). Engine ke audioTracks/subtitleTracks/qualities/
// selectedSubtitleId/subtitleDelayMs/aspectRatioMode/speed/video
// dims state me hote hue bhi UiState tak nahi pahunchte — side panel
// hamesha default Auto/Off lists dikhayega. Ye file woh derivation
// pure function me band karti hai; PlayerVmBinds.kt usi par actions
// bundle banata hai.
//
// Derivation rules, kuch invent nahi:
//  - Engine-owned fields engine se, baaki base verbatim (media
//    identity, servers, panels, lock, toasts, skip/up-next, p2p,
//    caption style, decoder modes/names, sleep timer, failover/
//    quality-conflict notices, episode lists — sab VM/screen owned).
//  - isLoading = phase LOADING, isBuffering = engine.isBuffering
//    (LOADING bhi shamil — transport syncFromEngine precedent,
//    app buffering UI waisa hi padhta hai), errorMessage engine
//    error se warna base (transport precedent; terminal UserError
//    load controller ka hai, yahan chhua nahi).
//  - Tracks: engine list khaali ho to base lists verbatim (default
//    Auto/Off defaults bache rehte hain, load se pehle panel khaali
//    nahi hota). Audio selected = engine isSelected, warna base
//    selected agar list me hai, warna pehla. Subtitles me Off
//    hamesha pehla (UiState default shape), selected =
//    selectedSubtitleId (null = Off); id list me na mile to base
//    selected (external subtitle VM-owned hai, engine list se
//    gayab hone par selection nahi udta).
//  - Qualities: engine renditions + base ke server-switch entries
//    appended (PlayerVideoQuality scope note: server-switch entries
//    VM merge karta hai, derivation unhe clobber nahi karegi).
//    Selected = engine isSelected, warna base selected agar merged
//    list me hai (server-switch selection bachta hai), warna auto
//    entry, warna pehla. Engine list khaali ho to base verbatim.
//  - Aspect/speed/subtitleOffset engine se; isFastForwarding2x base
//    se (hold-2x flag VM/gesture owned hai, app speed state bhi
//    hold ke dauraan nahi badalta — PlayerVmBinds header dekho).
//  - mediaFormatInfo.resolutionBadge sirf tab jab engine dims
//    asal me aaye hon (resolveAccurateResolutionBadge, landed
//    helper); dims na hon to base badge verbatim, label se guess
//    nahi. Baaki badges/flags base se.
//  - hasPrev/hasNext episode: availableEpisodes + season/episode
//    dono maujood hon to landed findNext/PrevEpisode se derive;
//    warna base verbatim (VM apni loaded list se set karta hai).
//    upNextEpisode derive NAHI kiya — countdown policy VM ki hai.
//  - Quality height/bitrate engine se verbatim; koi cap, koi
//    filtering, koi label rewrite yahan nahi — woh resolver/VM
//    policy hai aur caller ke paas hi rehti hai.
//
// No platform imports; sab commonMain, engine implementation
// platform source set me hi rehta hai. Held items untouched.
// PR77: naya file, koi app copy exclude nahi; app PlayerViewModel
// wiring round me is derivation se replace hoga.
package com.tavro.ui.player

import com.tavro.player.PlaybackPhase
import com.tavro.player.PlayerAspectRatioMode
import com.tavro.player.PlayerState

/** Engine aspect mode -> UI aspect mode, 1:1 (entries identical). */
fun PlayerAspectRatioMode.toUiAspectRatioMode(): AspectRatioMode = when (this) {
    PlayerAspectRatioMode.FIT -> AspectRatioMode.FIT
    PlayerAspectRatioMode.ZOOM -> AspectRatioMode.ZOOM
    PlayerAspectRatioMode.FIXED_16_9 -> AspectRatioMode.FIXED_16_9
    PlayerAspectRatioMode.STRETCH -> AspectRatioMode.STRETCH
}

/** UI aspect mode -> engine aspect mode, 1:1. */
fun AspectRatioMode.toEngineAspectRatioMode(): PlayerAspectRatioMode = when (this) {
    AspectRatioMode.FIT -> PlayerAspectRatioMode.FIT
    AspectRatioMode.ZOOM -> PlayerAspectRatioMode.ZOOM
    AspectRatioMode.FIXED_16_9 -> PlayerAspectRatioMode.FIXED_16_9
    AspectRatioMode.STRETCH -> PlayerAspectRatioMode.STRETCH
}

/** UiState default Off entry, derivation aur binds dono ka ek shape. */
val PlayerSubtitleOffOption: SubtitleOption = SubtitleOption("off", "Off")

/**
 * Engine snapshot ko [base] par overlay karke naya PlayerUiState.
 * Pure hai — caller ticker/event par controller.updateUiState me
 * chalaye (PlayerVmBindsAssembly.syncFromEngine). Rules file
 * header me hain.
 */
fun playerUiStateFromEngine(
    base: PlayerUiState,
    engine: PlayerState,
): PlayerUiState {
    val audioTracks: List<AudioTrackOption>
    val selectedAudioTrack: AudioTrackOption
    if (engine.audioTracks.isEmpty()) {
        audioTracks = base.availableAudioTracks
        selectedAudioTrack = base.selectedAudioTrack
    } else {
        val mapped = engine.audioTracks.map { track ->
            AudioTrackOption(
                id = track.id,
                label = track.label,
                language = track.language,
                isSelected = track.isSelected,
            )
        }
        val selected = mapped.firstOrNull { it.isSelected }
            ?: mapped.firstOrNull { it.id == base.selectedAudioTrack.id }
            ?: mapped.first()
        audioTracks = mapped.map { it.copy(isSelected = it.id == selected.id) }
        selectedAudioTrack = selected.copy(isSelected = true)
    }

    val subtitles: List<SubtitleOption>
    val selectedSubtitle: SubtitleOption
    if (engine.subtitleTracks.isEmpty()) {
        subtitles = base.availableSubtitles
        selectedSubtitle = base.selectedSubtitle
    } else {
        subtitles = listOf(PlayerSubtitleOffOption) + engine.subtitleTracks.map { track ->
            SubtitleOption(
                id = track.id,
                label = track.label,
                language = track.language,
            )
        }
        selectedSubtitle = when (val selectedId = engine.selectedSubtitleId) {
            null -> PlayerSubtitleOffOption
            else -> subtitles.firstOrNull { it.id == selectedId }
                ?: base.selectedSubtitle
        }
    }

    val qualities: List<VideoQualityOption>
    val selectedQuality: VideoQualityOption
    if (engine.qualities.isEmpty()) {
        qualities = base.availableQualities
        selectedQuality = base.selectedQuality
    } else {
        val engineQualities = engine.qualities.map { quality ->
            VideoQualityOption(
                id = quality.id,
                label = quality.label,
                height = quality.height,
                bitrate = quality.bitrate,
                isAuto = quality.isAuto,
            )
        }
        // Server-switch entries VM-merged hain; engine renditions ke
        // baad appended rehte hain, duplicate id engine wala jeet-ta hai.
        val serverSwitch = base.availableQualities.filter { option ->
            option.isServerSwitch &&
                engineQualities.none { it.id == option.id }
        }
        qualities = engineQualities + serverSwitch
        val engineSelectedId = engine.qualities
            .firstOrNull { it.isSelected }?.id
        selectedQuality = qualities.firstOrNull { it.id == engineSelectedId }
            ?: qualities.firstOrNull { it.id == base.selectedQuality.id }
            ?: qualities.firstOrNull { it.isAuto }
            ?: qualities.first()
    }

    val videoWidth = engine.videoWidth ?: 0
    val videoHeight = engine.videoHeight ?: 0
    val mediaFormatInfo = if (videoWidth > 0 || videoHeight > 0) {
        base.mediaFormatInfo.copy(
            resolutionBadge = resolveAccurateResolutionBadge(
                decodedWidth = videoWidth,
                decodedHeight = videoHeight,
                selectedQualityHeight = selectedQuality.height ?: 0,
            ) ?: base.mediaFormatInfo.resolutionBadge,
        )
    } else {
        base.mediaFormatInfo
    }

    val season = base.seasonNumber
    val episode = base.episodeNumber
    val hasPrevEpisode: Boolean
    val hasNextEpisode: Boolean
    if (season != null && episode != null &&
        base.availableEpisodes.isNotEmpty()
    ) {
        hasPrevEpisode =
            findPrevEpisode(base.availableEpisodes, season, episode) != null
        hasNextEpisode =
            findNextEpisode(base.availableEpisodes, season, episode) != null
    } else {
        hasPrevEpisode = base.hasPrevEpisode
        hasNextEpisode = base.hasNextEpisode
    }

    return base.copy(
        isLoading = engine.phase == PlaybackPhase.LOADING,
        isBuffering = engine.isBuffering,
        errorMessage = engine.error?.message ?: base.errorMessage,
        isPlaying = engine.isPlaying,
        currentPositionMs = engine.positionMs,
        durationMs = engine.durationMs ?: 0L,
        bufferedPositionMs = engine.bufferedPositionMs,
        availableQualities = qualities,
        selectedQuality = selectedQuality,
        availableSubtitles = subtitles,
        selectedSubtitle = selectedSubtitle,
        availableAudioTracks = audioTracks,
        selectedAudioTrack = selectedAudioTrack,
        playbackSpeed = engine.speed,
        aspectRatioMode = engine.aspectRatioMode.toUiAspectRatioMode(),
        subtitleOffsetMs = engine.subtitleDelayMs,
        hasPrevEpisode = hasPrevEpisode,
        hasNextEpisode = hasNextEpisode,
        mediaFormatInfo = mediaFormatInfo,
        isLiveStream = engine.isLive,
    )
}
