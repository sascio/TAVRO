// CastPickerSheet common migration (sascio, expert CK round22, base 537fc66).
// Compile/device UNVERIFIED — CI gate lead karega. Push nahi, staging only.
//
// Caller-resolved cast seam: common me LocalContext / TvCompanionManager
// .getInstance / CastController / ExternalPlaybackHelper / Clipboard NAHI.
// Screen caller state+actions feed karega (dono REQUIRED, degraded default
// nahi — bina actions sheet inert fake hoti):
//   state   = CastPickerState(isScanning=CastController.isScanning,
//             discoveredDevices=..., activeDevice=..., scanError=...,
//             tvConnectionState=tvManager.connectionState, connectedTv=...,
//             savedTv=..., discoveredTvs=..., isDiscoveringTvs=...)
//             (caller collectAsState karke plain values dega)
//   actions = CastPickerActions(
//             onRefreshDiscovery = { tvManager.refreshDiscovery();
//               scope.launch { CastController.scanDevices(context) } },
//             onDisconnectDlna = { CastController.disconnect() },
//             onPlayOnTv = { tvManager.playOnTv(it) },
//             onDisconnectTv = { tvManager.disconnect(forgetSaved = false) },
//             externalPlayers = ExternalPlaybackHelper.POPULAR_PLAYERS
//               .map { ExternalPlayerOption(it.id, it.name, it.packageName) },
//             onLaunchExternalPlayer = { player ->
//               ExternalPlaybackHelper.launchExternalPlayer(context,
//                 streamSource!!, mediaTitle, appOption(player)) { msg ->
//                 snackbar.show(msg) } },
//             onCastToDlna = { d, url, title ->
//               CastController.castToDlnaDevice(appDevice(d), url, title) },
//             onCopyStreamLink = { url -> clipboard.setPrimaryClip(
//               ClipData.newPlainText("Stream URL", url)) })
// onRefreshDiscovery original ke dono call sites (LaunchedEffect + refresh
// button) cover karta hai — caller ko dono kaam (TV refresh + DLNA scan)
// karne hain, sirf ek nahi. onLaunchExternalPlayer sirf tab call hota hai
// jab streamSource != null (original guard sheet me hi hai); error snackbar
// caller-side hai, sheet sirf launched=true par dismiss karti hai.
// CastDevice/ExternalPlayerOption pure-data verbatim copies hain (app
// originals CastController.kt/ExternalPlaybackHelper.kt me rehte hain;
// ServerSourceOption precedent — duplicate FQCN abhi coexist karta hai,
// :app wiring round me ek side delete hoga).
// R.string.* -> Res.string.* (8 cast_* keys composeResources me landed).
// Resume label: landed formatCastResumePosition (CastPickerCommon.kt) use
// hota hai, String.format/Locale copy nahi. 720p/Media3: n/a, kuch nahi.
package com.tavro.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.StreamSource
import com.tavro.data.tv.TvCompanionProtocol
import com.tavro.data.tv.TvConnectionState
import com.tavro.data.tv.TvDevice
import com.tavro.data.tv.TvHandoffPayload
import com.tavro.ui.components.LocalSnackbarController
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.rememberLiquidPressState
import com.tavro.ui.theme.tabularNumbers
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.cast_copy_stream_link
import tavro.generated.resources.cast_external_player_header
import tavro.generated.resources.cast_network_header
import tavro.generated.resources.cast_no_devices_found
import tavro.generated.resources.cast_searching_devices
import tavro.generated.resources.cast_stream_link_copied
import tavro.generated.resources.cast_subtitle
import tavro.generated.resources.cast_title

/** Pure-data verbatim copy of app CastDevice (CastController.kt). */
data class CastDevice(
    val id: String,
    val name: String,
    val location: String,
    val ipAddress: String,
    val deviceType: String = "DLNA / Smart TV",
    val controlUrl: String? = null,
    val isTavroTv: Boolean = false
)

/** Pure-data verbatim copy of app ExternalPlayerOption (ExternalPlaybackHelper.kt). */
data class ExternalPlayerOption(
    val id: String,
    val name: String,
    val packageName: String? = null
)

/** Caller-resolved cast state (plain values; caller collectAsState karega). */
data class CastPickerState(
    val isScanning: Boolean,
    val discoveredDevices: List<CastDevice>,
    val activeDevice: CastDevice?,
    val scanError: String?,
    val tvConnectionState: TvConnectionState,
    val connectedTv: TvDevice?,
    val savedTv: TvDevice?,
    val discoveredTvs: List<TvDevice>,
    val isDiscoveringTvs: Boolean
)

/** Caller-resolved cast actions. Wiring example file header me hai. */
class CastPickerActions(
    /** TV discovery refresh + DLNA scan dono (original dono call sites). */
    val onRefreshDiscovery: () -> Unit,
    val onDisconnectDlna: () -> Unit,
    val onPlayOnTv: suspend (TvHandoffPayload) -> Result<Unit>,
    /** Original forgetSaved=false caller-side bind karega. */
    val onDisconnectTv: () -> Unit,
    val externalPlayers: List<ExternalPlayerOption>,
    /** Return launched; error snackbar caller-side. streamSource!=null par hi call. */
    val onLaunchExternalPlayer: (ExternalPlayerOption) -> Boolean,
    val onCastToDlna: suspend (device: CastDevice, streamUrl: String, title: String) -> Result<Unit>,
    /** Clipboard write caller-side; copied snackbar + dismiss sheet karti hai. */
    val onCopyStreamLink: (String) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastPickerSheet(
    streamSource: StreamSource?,
    mediaTitle: String,
    onDismiss: () -> Unit,
    state: CastPickerState,
    actions: CastPickerActions,
    handoffContext: TvHandoffPayload? = null,
    onPlaybackHandedOffToTv: (() -> Unit)? = null,
    onOpenTvRemote: ((TvDevice?) -> Unit)? = null
) {
    val snackbarController = LocalSnackbarController.current
    val coroutineScope = rememberCoroutineScope()

    val isScanning = state.isScanning
    val discoveredDevices = state.discoveredDevices
    val activeDevice = state.activeDevice
    val scanError = state.scanError
    val tvConnectionState = state.tvConnectionState
    val connectedTv = state.connectedTv
    val savedTv = state.savedTv
    val discoveredTvs = state.discoveredTvs
    val isDiscoveringTvs = state.isDiscoveringTvs

    var isSendingToTv by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        actions.onRefreshDiscovery()
    }

    PlayerGlassModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.spacing24)
                .padding(bottom = Dimens.spacing32)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.cast_title),
                        style = PlayerTokens.SheetHeadline.copy(fontSize = 20.sp, lineHeight = 24.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(Res.string.cast_subtitle),
                        style = PlayerTokens.SheetSubtitle,
                        color = TavroColors.TextWhite72,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(PlayerTokens.TouchTargetMin)
                        .playerPressable(
                            role = Role.Button,
                            onClickLabel = "Scan for devices",
                            onClick = { actions.onRefreshDiscovery() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isScanning || isDiscoveringTvs || isSendingToTv) {
                        BufferingSpinnerArc(modifier = Modifier.size(Dimens.iconM))
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Scan for devices",
                            tint = Color.White,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing16))

            // Active DLNA Cast Banner if connected
            if (activeDevice != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Dimens.spacing12)
                        .videoOverlayGlass(PlayerTokens.RadiusMedium)
                        .padding(Dimens.spacing12)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
                        ) {
                            Icon(
                                imageVector = LucideIcons.CastConnected,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                            Spacer(modifier = Modifier.width(Dimens.spacing12))
                            Text(
                                text = "Casting to ${activeDevice?.name}",
                                color = Color.White,
                                style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .playerPressable(
                                    role = Role.Button,
                                    onClickLabel = "Disconnect",
                                    onClick = { actions.onDisconnectDlna() }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Disconnect",
                                    color = TavroColors.TextWhite88,
                                    style = PlayerTokens.PillText,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Section 1: Tavro TV Companion Handoff
            Text(
                text = "TAVRO TV Companion",
                style = AppGlassTypography.sectionLabel,
                modifier = Modifier.padding(bottom = Dimens.spacing8)
            )

            val pairedTv = connectedTv ?: savedTv
            if (pairedTv != null) {
                val effectiveHandoff = handoffContext ?: TvHandoffPayload(
                    mediaId = mediaTitle.ifBlank { "direct_stream" },
                    title = mediaTitle.ifBlank { "TAVRO Stream" },
                    mediaType = "MOVIE",
                    streamUrl = streamSource?.url,
                    streamHeaders = streamSource?.headers ?: emptyMap(),
                    isM3u8 = streamSource?.isM3u8 == true
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing4)
                        .clip(PlayerTokens.RadiusMedium)
                        .background(Color.White)
                        .playerPressable(
                            enabled = !isSendingToTv,
                            isWhiteElement = true,
                            role = Role.Button,
                            onClickLabel = "Play on ${pairedTv.name}",
                            onClick = {
                                coroutineScope.launch {
                                    isSendingToTv = true
                                    val res = actions.onPlayOnTv(effectiveHandoff)
                                    isSendingToTv = false
                                    res.fold(
                                        onSuccess = {
                                            onPlaybackHandedOffToTv?.invoke()
                                            snackbarController.show("Playing on ${pairedTv.name}")
                                            if (onOpenTvRemote != null) {
                                                onOpenTvRemote(pairedTv)
                                            } else {
                                                onDismiss()
                                            }
                                        },
                                        onFailure = { err ->
                                            snackbarController.show(err.message ?: "Unable to reach ${pairedTv.name}")
                                        }
                                    )
                                }
                            }
                        )
                        .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (tvConnectionState == TvConnectionState.CONNECTED) {
                                LucideIcons.CastConnected
                            } else {
                                Icons.Outlined.Tv
                            },
                            contentDescription = null,
                            tint = PlayerTokens.LabelDark,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing12))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Play on ${pairedTv.name}",
                                style = PlayerTokens.RowTitle.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = PlayerTokens.LabelDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val epTag = TvCompanionProtocol.formatEpisodeTag(
                                handoffContext?.seasonNumber,
                                handoffContext?.episodeNumber
                            )
                            val resumeText = handoffContext?.positionMs?.takeIf { it > 3_000L }?.let { ms ->
                                formatCastResumePosition(ms)
                            }
                            val handoffSummary = listOfNotNull(
                                epTag,
                                resumeText?.let { "Resumes at $it" }
                            ).joinToString(" · ")
                            val tvStatusLine = when (tvConnectionState) {
                                TvConnectionState.CONNECTED -> if (handoffSummary.isNotBlank()) {
                                    "Connected · $handoffSummary"
                                } else {
                                    "Connected · Instant handoff with resume"
                                }
                                TvConnectionState.RECONNECTING -> "Reconnecting to ${pairedTv.name}… tap to send"
                                else -> "${pairedTv.host}:${pairedTv.port} · Tap to wake & play on TV"
                            }
                            Text(
                                text = tvStatusLine,
                                style = PlayerTokens.SheetSubtitle.tabularNumbers(),
                                color = PlayerTokens.LabelDark.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isSendingToTv) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(Dimens.iconM),
                            color = PlayerTokens.LabelDark,
                            strokeWidth = 2.dp
                        )
                    } else if (onOpenTvRemote != null) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .playerPressable(
                                    isWhiteElement = true,
                                    role = Role.Button,
                                    onClickLabel = "Open TV Remote",
                                    onClick = { onOpenTvRemote(pairedTv) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.chipHeight)
                                    .clip(CircleShape)
                                    .background(PlayerTokens.LabelDark.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SettingsRemote,
                                    contentDescription = "Open TV Remote",
                                    tint = PlayerTokens.LabelDark,
                                    modifier = Modifier.size(Dimens.iconS)
                                )
                            }
                        }
                    }
                }

                if (tvConnectionState == TvConnectionState.CONNECTED || tvConnectionState == TvConnectionState.RECONNECTING) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.spacing4),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .playerPressable(
                                    role = Role.Button,
                                    onClickLabel = "Disconnect ${pairedTv.name}",
                                    onClick = {
                                        actions.onDisconnectTv()
                                        snackbarController.show("Disconnected from ${pairedTv.name}")
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LinkOff,
                                    contentDescription = null,
                                    tint = TavroColors.TextWhite88,
                                    modifier = Modifier.size(Dimens.iconS)
                                )
                                Text(
                                    text = "Disconnect",
                                    color = TavroColors.TextWhite88,
                                    style = PlayerTokens.PillText,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            } else {
                discoveredTvs.forEach { tv ->
                    val tvPressState = rememberLiquidPressState()
                    val tvPressProgress = animateLiquidPressProgress(tvPressState.isPressed)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .padding(vertical = Dimens.spacing4)
                            .playerPressable(
                                pressState = tvPressState,
                                role = Role.Button,
                                onClickLabel = "Pair ${tv.name}",
                                onClick = {
                                    if (onOpenTvRemote != null) {
                                        onOpenTvRemote(tv)
                                    } else {
                                        onDismiss()
                                    }
                                }
                            )
                            .videoOverlayGlass(
                                shape = PlayerTokens.RadiusMedium,
                                pressState = tvPressState,
                                pressProgress = tvPressProgress
                            )
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tv,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                            Spacer(modifier = Modifier.width(Dimens.spacing12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tv.name,
                                    style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tv.host}:${tv.port} — tap to pair with PIN",
                                    style = PlayerTokens.SheetSubtitle.tabularNumbers(),
                                    color = TavroColors.TextWhite72,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "Pair",
                            style = PlayerTokens.PillText,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (onOpenTvRemote != null) {
                    val remotePressState = rememberLiquidPressState()
                    val remotePressProgress = animateLiquidPressProgress(remotePressState.isPressed)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .padding(vertical = Dimens.spacing4)
                            .playerPressable(
                                pressState = remotePressState,
                                role = Role.Button,
                                onClickLabel = "Pair or connect to TAVRO TV",
                                onClick = { onOpenTvRemote(null) }
                            )
                            .videoOverlayGlass(
                                shape = PlayerTokens.RadiusMedium,
                                pressState = remotePressState,
                                pressProgress = remotePressProgress
                            )
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SettingsRemote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                            Spacer(modifier = Modifier.width(Dimens.spacing12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pair or open TAVRO TV remote",
                                    style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Connect via Wi-Fi IP and 6-digit PIN shown on TV",
                                    style = PlayerTokens.SheetSubtitle.tabularNumbers(),
                                    color = TavroColors.TextWhite72,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = TavroColors.TextWhite54,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing16))

            // Section 2: External Player Apps
            CastPickerExternalPlayersSection(
                streamSource = streamSource,
                mediaTitle = mediaTitle,
                onDismiss = onDismiss,
                actions = actions,
            )

            Spacer(modifier = Modifier.height(Dimens.spacing16))

            // Section 3: Discovered Smart TVs (DLNA / UPnP)
            CastPickerDlnaSection(
                discoveredDevices = discoveredDevices,
                isScanning = isScanning,
                scanError = scanError,
                isSendingToTv = isSendingToTv,
                onSendingChange = { isSendingToTv = it },
                streamSource = streamSource,
                mediaTitle = mediaTitle,
                onPlaybackHandedOffToTv = onPlaybackHandedOffToTv,
                onDismiss = onDismiss,
                actions = actions,
            )

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            val copyLinkCopiedMsg = stringResource(Res.string.cast_stream_link_copied)
            val copyPressState = rememberLiquidPressState()
            val copyPressProgress = animateLiquidPressProgress(copyPressState.isPressed)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Dimens.buttonHeight)
                    .playerPressable(
                        pressState = copyPressState,
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.cast_copy_stream_link),
                        onClick = {
                            if (streamSource != null) {
                                actions.onCopyStreamLink(streamSource.url)
                                snackbarController.show(copyLinkCopiedMsg)
                                onDismiss()
                            } else {
                                snackbarController.show("Video source not loaded yet")
                            }
                        }
                    )
                    .videoOverlayGlass(
                        shape = PlayerTokens.RadiusPill,
                        pressState = copyPressState,
                        pressProgress = copyPressProgress
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = Dimens.spacing16)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Text(
                        text = stringResource(Res.string.cast_copy_stream_link),
                        style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CastPickerExternalPlayersSection(
    streamSource: StreamSource?,
    mediaTitle: String,
    onDismiss: () -> Unit,
    actions: CastPickerActions,
) {
    val snackbarController = LocalSnackbarController.current

    Text(
        text = stringResource(Res.string.cast_external_player_header),
        style = AppGlassTypography.sectionLabel,
        modifier = Modifier.padding(bottom = Dimens.spacing8)
    )

    actions.externalPlayers.forEach { player ->
        val playerPressState = rememberLiquidPressState()
        val playerPressProgress = animateLiquidPressProgress(playerPressState.isPressed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .padding(vertical = Dimens.spacing4)
                .playerPressable(
                    pressState = playerPressState,
                    role = Role.Button,
                    onClickLabel = player.name,
                    onClick = {
                        if (streamSource != null) {
                            val launched = actions.onLaunchExternalPlayer(player)
                            if (launched) onDismiss()
                        } else {
                            snackbarController.show("Video source not loaded yet")
                        }
                    }
                )
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusMedium,
                    pressState = playerPressState,
                    pressProgress = playerPressProgress
                )
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
            ) {
                Icon(
                    imageVector = when (player.id) {
                        "vlc" -> Icons.Outlined.PlayCircle
                        "mx" -> Icons.Outlined.SmartDisplay
                        "system" -> Icons.Outlined.Share
                        else -> Icons.Outlined.PlayArrow
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconM)
                )
                Spacer(modifier = Modifier.width(Dimens.spacing12))
                Text(
                    text = player.name,
                    style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.OpenInNew,
                contentDescription = null,
                tint = TavroColors.TextWhite54,
                modifier = Modifier.size(Dimens.iconS)
            )
        }
    }
}

@Composable
private fun CastPickerDlnaSection(
    discoveredDevices: List<CastDevice>,
    isScanning: Boolean,
    scanError: String?,
    isSendingToTv: Boolean,
    onSendingChange: (Boolean) -> Unit,
    streamSource: StreamSource?,
    mediaTitle: String,
    onPlaybackHandedOffToTv: (() -> Unit)?,
    onDismiss: () -> Unit,
    actions: CastPickerActions,
) {
    val snackbarController = LocalSnackbarController.current
    val coroutineScope = rememberCoroutineScope()

    Text(
        text = stringResource(Res.string.cast_network_header),
        style = AppGlassTypography.sectionLabel,
        modifier = Modifier.padding(bottom = Dimens.spacing8)
    )

    if (discoveredDevices.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacing8)
                .videoOverlayGlass(shape = PlayerTokens.RadiusMedium)
                .padding(Dimens.spacing16),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = scanError ?: if (isScanning) {
                    stringResource(Res.string.cast_searching_devices)
                } else {
                    stringResource(Res.string.cast_no_devices_found)
                },
                style = PlayerTokens.SheetSubtitle,
                color = TavroColors.TextWhite72
            )
        }
    } else {
        discoveredDevices.forEach { device ->
            val devicePressState = rememberLiquidPressState()
            val devicePressProgress = animateLiquidPressProgress(devicePressState.isPressed, enabled = !isSendingToTv)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .padding(vertical = Dimens.spacing4)
                    .playerPressable(
                        enabled = !isSendingToTv,
                        pressState = devicePressState,
                        role = Role.Button,
                        onClickLabel = device.name,
                        onClick = {
                            if (streamSource == null) {
                                snackbarController.show("Video source not loaded yet")
                                return@playerPressable
                            }
                            coroutineScope.launch {
                                onSendingChange(true)
                                val res = actions.onCastToDlna(
                                    device = device,
                                    streamUrl = streamSource.url,
                                    title = mediaTitle
                                )
                                onSendingChange(false)
                                res.fold(
                                    onSuccess = {
                                        onPlaybackHandedOffToTv?.invoke()
                                        snackbarController.show("Casting to ${device.name}")
                                        onDismiss()
                                    },
                                    onFailure = { err ->
                                        snackbarController.show(err.message ?: "Failed to cast to ${device.name}")
                                    }
                                )
                            }
                        }
                    )
                    .videoOverlayGlass(
                        shape = PlayerTokens.RadiusMedium,
                        pressState = devicePressState,
                        pressProgress = devicePressProgress
                    )
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tv,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing12))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.name,
                            style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${device.deviceType} (${device.ipAddress})",
                            style = PlayerTokens.SheetSubtitle.tabularNumbers(),
                            color = TavroColors.TextWhite54,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = LucideIcons.Cast,
                    contentDescription = null,
                    tint = TavroColors.TextWhite54,
                    modifier = Modifier.size(Dimens.iconS)
                )
            }
        }
    }
}
