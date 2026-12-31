// Expert BB round13 UI details action block batch (LOCAL staging, sascio, 2026-12-31).
// Plain-reading extraction only; compile UNVERIFIED, lead push + CI gate.
// Source PR77 68c7dd0 MediaDetailsScreen.kt: ResolvedDetailsActionState 3168-3178,
// rememberResolvedDetailsActionState 3180-3325, DetailsActionBlock 3327-3557.
// Destination absent at 2729f09, decl-clash none, unwired.
// Deltas only: private -> internal (x3); android download-repository singleton + platform context removed -> caller-resolved onPauseDownload/onResumeDownload(id) params
// (default {}), platform getString -> stringResource pre-resolved in composable;
// poster-tint remember (held, android Bitmap+Palette) -> caller-passed
// primaryAmbientGlow: Color = Color.White (landed caller-passes pattern).
// Bodies otherwise verbatim. PR77: exclude these 3 decls from MediaDetailsScreen at combine.
package com.tavro.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.EpisodeItem
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaType
import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.download.DownloadItem
import com.tavro.download.DownloadState
import com.tavro.ui.components.PrimaryButton
import com.tavro.ui.components.ProgressBarThin
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.action_retry
import tavro.generated.resources.details_add_to_watchlist
import tavro.generated.resources.details_already_downloaded
import tavro.generated.resources.details_download
import tavro.generated.resources.details_downloaded
import tavro.generated.resources.details_downloading
import tavro.generated.resources.details_live_no_download
import tavro.generated.resources.details_on_tv
import tavro.generated.resources.details_playlist
import tavro.generated.resources.details_share
import tavro.generated.resources.details_status_completed
import tavro.generated.resources.details_status_saved
import tavro.generated.resources.details_status_to_watch
import tavro.generated.resources.details_status_watching
import tavro.generated.resources.details_tv
import tavro.generated.resources.hero_minutes_left
import tavro.generated.resources.library_status_paused
import tavro.generated.resources.playback_watch_live

internal data class ResolvedDetailsActionState(
    val downloadLabel: String,
    val downloadIcon: ImageVector,
    val isDownloading: Boolean,
    val isPaused: Boolean,
    val isDownloaded: Boolean,
    val isDownloadFailed: Boolean,
    val progressFraction: Float,
    val watchlistLabel: String,
    val onDownloadClick: () -> Unit
)

@Composable
internal fun rememberResolvedDetailsActionState(
    detail: MediaDetail,
    targetEpisode: EpisodeItem?,
    isInWatchlist: Boolean,
    watchlistStatus: String?,
    downloads: List<DownloadItem>,
    onDownload: () -> Unit,
    onShowMessage: (String) -> Unit,
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {}
): ResolvedDetailsActionState {
    val liveNoDownloadMessage = stringResource(Res.string.details_live_no_download)
    val alreadyDownloadedMessage = stringResource(Res.string.details_already_downloaded)
    val isLiveTv = isLiveTvDetail(detail)
    val isTv = !isLiveTv && (detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME || detail.episodes.isNotEmpty())

    val mediaDownload = remember(downloads, detail.id, detail.title) {
        downloads.firstOrNull {
            (it.mediaId == detail.id || it.title.equals(detail.title, ignoreCase = true)) && it.episodeId == null
        }
    }

    val seriesDownloads = remember(downloads, detail.id, detail.title, detail.episodes, isTv) {
        if (!isTv) emptyList()
        else downloads.filter { item ->
            item.mediaId == detail.id ||
                item.title.contains(detail.title, ignoreCase = true) ||
                detail.episodes.any { ep -> ep.id == item.episodeId }
        }
    }

    val activeDownloadingEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }
    }
    val activePausedEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.PAUSED }
    }
    val activeFailedEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.FAILED }
    }
    val targetEpDownload = remember(seriesDownloads, targetEpisode) {
        if (targetEpisode == null) null
        else seriesDownloads.firstOrNull {
            it.episodeId == targetEpisode.id ||
                (it.seasonNumber == targetEpisode.seasonNumber && it.episodeNumber == targetEpisode.episodeNumber)
        }
    }

    val (resolvedDownloadState, resolvedProgressFraction) = remember(
        isTv, mediaDownload, seriesDownloads, activeDownloadingEp, activePausedEp, activeFailedEp, targetEpDownload
    ) {
        if (isTv) {
            when {
                activeDownloadingEp != null -> {
                    val p = (activeDownloadingEp.progressPercentage / 100f).coerceIn(0f, 1f)
                    DownloadState.DOWNLOADING to p
                }
                activePausedEp != null -> {
                    val p = (activePausedEp.progressPercentage / 100f).coerceIn(0f, 1f)
                    DownloadState.PAUSED to p
                }
                targetEpDownload != null -> {
                    val p = (targetEpDownload.progressPercentage / 100f).coerceIn(0f, 1f)
                    targetEpDownload.state to p
                }
                activeFailedEp != null -> {
                    DownloadState.FAILED to 0f
                }
                seriesDownloads.isNotEmpty() && seriesDownloads.all { it.state == DownloadState.COMPLETED } -> {
                    DownloadState.COMPLETED to 1f
                }
                else -> null to 0f
            }
        } else {
            if (mediaDownload != null) {
                val p = (mediaDownload.progressPercentage / 100f).coerceIn(0f, 1f)
                mediaDownload.state to p
            } else {
                null to 0f
            }
        }
    }

    val isDownloading = resolvedDownloadState == DownloadState.DOWNLOADING || resolvedDownloadState == DownloadState.QUEUED
    val isPaused = resolvedDownloadState == DownloadState.PAUSED
    val isDownloaded = resolvedDownloadState == DownloadState.COMPLETED
    val isDownloadFailed = resolvedDownloadState == DownloadState.FAILED

    val downloadLabel = when {
        isDownloaded -> stringResource(Res.string.details_downloaded)
        isDownloading -> stringResource(Res.string.details_downloading)
        isPaused -> stringResource(Res.string.library_status_paused)
        isDownloadFailed -> stringResource(Res.string.action_retry)
        else -> stringResource(Res.string.details_download)
    }
    val downloadIcon = when {
        isDownloaded -> Icons.Outlined.Check
        isDownloading -> LucideIcons.Pause
        isPaused -> LucideIcons.Play
        isDownloadFailed -> Icons.Outlined.Refresh
        else -> Icons.Outlined.Download
    }
    val watchlistLabel = when {
        !isInWatchlist -> stringResource(Res.string.details_add_to_watchlist)
        watchlistStatus == "WATCHING" -> stringResource(Res.string.details_status_watching)
        watchlistStatus == "COMPLETED" -> stringResource(Res.string.details_status_completed)
        watchlistStatus == "TO_BE_WATCHED" -> stringResource(Res.string.details_status_to_watch)
        else -> stringResource(Res.string.details_status_saved)
    }

    val handleDownloadClick: () -> Unit = {
        when {
            isLiveTv -> {
                onShowMessage(liveNoDownloadMessage)
            }
            isDownloading -> {
                val activeItem = if (isTv) activeDownloadingEp else mediaDownload
                if (activeItem != null) onPauseDownload(activeItem.id)
            }
            isPaused -> {
                val pausedItem = if (isTv) (activePausedEp ?: targetEpDownload) else mediaDownload
                if (pausedItem != null) onResumeDownload(pausedItem.id)
            }
            isDownloadFailed -> {
                val failedItem = if (isTv) (activeFailedEp ?: targetEpDownload) else mediaDownload
                if (failedItem != null) onResumeDownload(failedItem.id) else onDownload()
            }
            isDownloaded -> {
                onShowMessage(alreadyDownloadedMessage)
            }
            else -> onDownload()
        }
    }

    return ResolvedDetailsActionState(
        downloadLabel = downloadLabel,
        downloadIcon = downloadIcon,
        isDownloading = isDownloading,
        isPaused = isPaused,
        isDownloaded = isDownloaded,
        isDownloadFailed = isDownloadFailed,
        progressFraction = resolvedProgressFraction,
        watchlistLabel = watchlistLabel,
        onDownloadClick = handleDownloadClick
    )
}

@Composable
internal fun DetailsActionBlock(
    detail: MediaDetail,
    targetEpisode: EpisodeItem?,
    latestPlayback: PlaybackHistoryEntity?,
    isInWatchlist: Boolean,
    watchlistStatus: String? = null,
    isInPlaylist: Boolean = false,
    downloads: List<DownloadItem> = emptyList(),
    hasStreamEngine: Boolean = true,
    onPlay: () -> Unit,
    onWatchlist: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onTrailer: (() -> Unit)? = null,
    onPlaylist: (() -> Unit)? = null,
    onPlayOnTv: (() -> Unit)? = null,
    isTvConnected: Boolean = false,
    hazeState: HazeState? = null,
    onShowMessage: (String) -> Unit = {},
    primaryAmbientGlow: Color = Color.White,
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {}
) {
    val isLiveTv = isLiveTvDetail(detail)
    val actionState = remember(latestPlayback, detail.type) {
        PlaybackTargetHelper.resolveActionState(latestPlayback, detail.type)
    }

    val playFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val windowDimensions = rememberWindowDimensions()

    LaunchedEffect(windowDimensions.isTV, detail.id) {
        if (windowDimensions.isTV) {
            kotlinx.coroutines.delay(120)
            try {
                playFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val resolvedActions = rememberResolvedDetailsActionState(
        detail = detail,
        targetEpisode = targetEpisode,
        isInWatchlist = isInWatchlist,
        watchlistStatus = watchlistStatus,
        downloads = downloads,
        onDownload = onDownload,
        onShowMessage = onShowMessage,
        onPauseDownload = onPauseDownload,
        onResumeDownload = onResumeDownload
    )
    val isDownloading = resolvedActions.isDownloading
    val isPaused = resolvedActions.isPaused
    val isDownloaded = resolvedActions.isDownloaded
    val resolvedProgressFraction = resolvedActions.progressFraction
    val downloadLabel = resolvedActions.downloadLabel
    val downloadIcon = resolvedActions.downloadIcon
    val handleDownloadClick = resolvedActions.onDownloadClick

    Column(modifier = Modifier.fillMaxWidth()) {
        val primaryLabel = if (isLiveTv) {
            stringResource(Res.string.playback_watch_live)
        } else {
            actionState.localizedLabel()
        }
        PrimaryButton(
            text = primaryLabel,
            icon = LucideIcons.Play,
            onClick = onPlay,
            isFaded = !hasStreamEngine,
            ambientGlowColor = primaryAmbientGlow,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(playFocusRequester)
        )

        if (!isLiveTv && actionState is PlaybackActionState.Resume) {
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                modifier = Modifier.fillMaxWidth()
            ) {
                ProgressBarThin(
                    progress = actionState.progress,
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = 0.85f),
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Text(
                    text = stringResource(Res.string.hero_minutes_left, actionState.minutesLeft),
                    style = AppTypography.timeLabel.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = Color.White.copy(alpha = 0.60f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val watchlistLabel = resolvedActions.watchlistLabel
        val playlistButtonLabel = stringResource(Res.string.details_playlist)
        val shareButtonLabel = stringResource(Res.string.details_share)
        val tvButtonLabel = stringResource(if (isTvConnected) Res.string.details_on_tv else Res.string.details_tv)
        val watchlistIcon = if (isInWatchlist) Icons.Outlined.Check else LucideIcons.Bookmark

        // Action Buttons Row: 5 equal columns, glass rounded squares (up to 46x46dp, 15dp radius)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isTightActionRow = maxWidth < 310.dp
            if (isTightActionRow) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    val tightModifier = Modifier.widthIn(min = 56.dp, max = 72.dp)
                    ActionButtonItem(
                        icon = watchlistIcon,
                        label = watchlistLabel,
                        onClick = onWatchlist,
                        isActive = isInWatchlist,
                        hazeState = hazeState,
                        modifier = tightModifier
                    )
                    if (onPlaylist != null) {
                        ActionButtonItem(
                            icon = Icons.Outlined.PlaylistAdd,
                            label = playlistButtonLabel,
                            onClick = onPlaylist,
                            showDot = isInPlaylist,
                            isActive = isInPlaylist,
                            hazeState = hazeState,
                            modifier = tightModifier
                        )
                    }
                    if (!isLiveTv) {
                        ActionButtonItem(
                            icon = downloadIcon,
                            label = downloadLabel,
                            onClick = handleDownloadClick,
                            isActive = isDownloaded || isDownloading || isPaused,
                            isDownloading = isDownloading,
                            isPaused = isPaused,
                            downloadProgress = resolvedProgressFraction,
                            hazeState = hazeState,
                            modifier = tightModifier
                        )
                    }
                    ActionButtonItem(
                        icon = Icons.Outlined.Share,
                        label = shareButtonLabel,
                        onClick = onShare,
                        hazeState = hazeState,
                        modifier = tightModifier
                    )
                    if (onPlayOnTv != null) {
                        ActionButtonItem(
                            icon = if (isTvConnected) Icons.Outlined.CastConnected else Icons.Outlined.Tv,
                            label = tvButtonLabel,
                            onClick = onPlayOnTv,
                            isActive = isTvConnected,
                            showDot = isTvConnected,
                            hazeState = hazeState,
                            modifier = tightModifier
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    ActionButtonItem(
                        icon = watchlistIcon,
                        label = watchlistLabel,
                        onClick = onWatchlist,
                        isActive = isInWatchlist,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f)
                    )
                    if (onPlaylist != null) {
                        ActionButtonItem(
                            icon = Icons.Outlined.PlaylistAdd,
                            label = playlistButtonLabel,
                            onClick = onPlaylist,
                            showDot = isInPlaylist,
                            isActive = isInPlaylist,
                            hazeState = hazeState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!isLiveTv) {
                        ActionButtonItem(
                            icon = downloadIcon,
                            label = downloadLabel,
                            onClick = handleDownloadClick,
                            isActive = isDownloaded || isDownloading || isPaused,
                            isDownloading = isDownloading,
                            isPaused = isPaused,
                            downloadProgress = resolvedProgressFraction,
                            hazeState = hazeState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ActionButtonItem(
                        icon = Icons.Outlined.Share,
                        label = shareButtonLabel,
                        onClick = onShare,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f)
                    )
                    if (onPlayOnTv != null) {
                        ActionButtonItem(
                            icon = if (isTvConnected) Icons.Outlined.CastConnected else Icons.Outlined.Tv,
                            label = tvButtonLabel,
                            onClick = onPlayOnTv,
                            isActive = isTvConnected,
                            showDot = isTvConnected,
                            hazeState = hazeState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
