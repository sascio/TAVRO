// Expert P round4 (sascio): K2 slice, PlayerUiState verbatim from :app
// PlayerViewModel.kt:185-272 (fields/defaults unchanged, FQ refs kept).
// Rebinds (all landed in shared by head 3337ac3 per board big/big2 batches):
//  - ServerSourceOption/VideoQualityOption/SubtitleOption/AudioTrackOption/
//    SleepTimerOption/MediaFormatInfo: K1 PlayerUiModels.kt, same package.
//  - AspectRatioMode: PlayerCommon.kt, same package, entries identical.
//  - VideoDecoderMode/AudioDecoderMode: expert-H VideoDecoderMode.kt, same pkg.
//  - FailoverNotice: FailoverPill.kt, same package.
//  - PlayerSidePanelType: PlayerSidePanelModels.kt (this slice), same package.
//  - DialogueBoostLevel: com.tavro.player.PlayerModels (gainDb, NO label);
//    app version had label+gainMb (=gainDb*100). Call-site conversion is
//    K5/K7 work — do NOT redeclare here (clash).
//  - MediaType/EpisodeItem/PlaybackHistoryEntity: imports below (landed).
// No 720p-cap field invented (resolver-side, sascio decision pending).
// PR #77 combine: exclude PlayerUiState from the PlayerViewModel copy;
// never overwrite this file whole. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.core.model.EpisodeItem
import com.tavro.core.model.MediaType
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.player.DialogueBoostLevel

data class PlayerUiState(
    val isLoading: Boolean = true,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val userError: com.tavro.ui.util.UserError? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val mediaTitle: String = "",
    val episodeTitle: String? = null,
    val providerName: String = "Universal",
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val isPlaying: Boolean = false,
    val isOfflinePlayback: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val availableServers: List<ServerSourceOption> = emptyList(),
    val selectedServer: ServerSourceOption? = null,
    val availableQualities: List<VideoQualityOption> = listOf(VideoQualityOption("auto", "Auto (Adaptive)", isAuto = true)),
    val selectedQuality: VideoQualityOption = VideoQualityOption("auto", "Auto (Adaptive)", isAuto = true),
    val availableSubtitles: List<SubtitleOption> = listOf(SubtitleOption("off", "Off")),
    val selectedSubtitle: SubtitleOption = SubtitleOption("off", "Off"),
    val availableAudioTracks: List<AudioTrackOption> = listOf(AudioTrackOption("auto", "Auto (Default)", isAuto = true)),
    val selectedAudioTrack: AudioTrackOption = AudioTrackOption("auto", "Auto (Default)", isAuto = true),
    val dialogueBoostLevel: DialogueBoostLevel = DialogueBoostLevel.OFF,
    val isNightModeDrcEnabled: Boolean = false,
    val selectedSleepTimer: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingSeconds: Int? = null,
    val playbackSpeed: Float = 1.0f,
    val isFastForwarding2x: Boolean = false,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val videoDecoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
    val activeVideoDecoderName: String? = null,
    val audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    val activeAudioDecoderName: String? = null,
    val playerInstanceVersion: Int = 0,
    val controlsVisible: Boolean = true,
    val hasPrevEpisode: Boolean = false,
    val hasNextEpisode: Boolean = false,
    val toastMessage: String? = null,
    val isScrubbing: Boolean = false,
    val scrubPositionMs: Long = 0L,
    val resumeNotice: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val subtitleSizeSp: Int = 18,
    val subtitleBackgroundEnabled: Boolean = false,
    val subtitleColor: String = "WHITE",
    val subtitleOutline: Boolean = true,
    val captionStyle: com.tavro.ui.player.subtitles.CaptionStyleConfig =
        com.tavro.ui.player.subtitles.CaptionStyleConfig(),
    val seekIntervalSeconds: Int = 10,
    val availableEpisodes: List<EpisodeItem> = emptyList(),
    val availableSeasons: List<Int> = emptyList(),
    val isEpisodeSelectorOpen: Boolean = false,
    val selectedSeasonForSelector: Int = 1,
    val episodePlaybackMap: Map<Pair<Int, Int>, PlaybackHistoryEntity> = emptyMap(),
    val isEpisodesLoading: Boolean = false,
    val activeSidePanel: PlayerSidePanelType = PlayerSidePanelType.NONE,
    val smartFailoverEnabled: Boolean = false,
    val isScreenLocked: Boolean = false,
    val pinchAspectToast: String? = null,
    val qualityIndicatorToast: String? = null,
    val showUpNextCard: Boolean = false,
    val upNextCountdownSeconds: Int = 10,
    val upNextEpisode: EpisodeItem? = null,
    val isSearchingExternalSubtitles: Boolean = false,
    val showSkipIntro: Boolean = false,
    val showSkipOutro: Boolean = false,
    val skipIntroSeconds: Int = 85,
    val skipOutroSeconds: Int = 90,
    val skipIntroLabel: String = "Skip Intro",
    val backdropUrl: String? = null,
    val mediaFormatInfo: MediaFormatInfo = MediaFormatInfo(),
    val failoverNotice: FailoverNotice? = null,
    val qualityConflictNotice: com.tavro.core.network.QualityConflict? = null,
    val isP2pStream: Boolean = false,
    val p2pPeers: Int = 0,
    val p2pSeeds: Int = 0,
    val p2pDownloadSpeed: Long = 0L,
    val p2pBufferProgress: Float = 0f,
    val p2pPhaseLabel: String? = null,
    val isSearchingStreams: Boolean = false,
    val isLiveStream: Boolean = false,
    val logoUrl: String? = null,
    val genres: List<String> = emptyList(),
    val rating: String? = null,
    val contentRating: String? = null
)
