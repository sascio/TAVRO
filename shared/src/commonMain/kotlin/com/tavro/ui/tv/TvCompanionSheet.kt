// Expert CL round22 (sascio): PR77 68c7dd0 TvCompanionSheet (1944L) caller-resolved seam.
// Pairing/remote/card/subcomponent bodies verbatim except the seam lines:
// manager/context/flow collection, device identity, PIN/host entry, QR parse,
// handoff payload and config-push secrets stay caller-side. Presence/state
// in (TvCompanionPanelModels), index/season-episode callbacks out; PIN and
// manual-IP entry are caller slots (held TvPinOtpInput binds there later).
// GlassStyle rebind data.preferences -> com.tavro.core (landed precedent).
// Unwired, compile UNVERIFIED.
package com.tavro.ui.tv

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.GlassStyle
import com.tavro.data.tv.TvCompanionProtocol
import com.tavro.data.tv.TvConnectionState
import com.tavro.data.tv.TvRemoteCommand
import com.tavro.data.tv.TvRemoteMode
import com.tavro.ui.components.AppBottomSheet
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.player.formatTimecode
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.appleFrostedEdgeIllumination
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.liquidGlassButtonEdgeOverlay
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.tabularNumbers
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.Warning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvCompanionSheet(
    connectionState: TvConnectionState = TvConnectionState.DISCONNECTED,
    discoveredTvs: List<TvDevicePresence> = emptyList(),
    savedTv: TvDevicePresence? = null,
    connectedTv: TvDevicePresence? = null,
    nowPlaying: TvNowPlayingPresence? = null,
    isDiscovering: Boolean = false,
    remoteMode: TvRemoteMode = TvRemoteMode.DPAD,
    pendingHandoff: TvHandoffPresence? = null,
    availableEpisodes: List<TvEpisodePresence> = emptyList(),
    preselectedIndex: Int? = null,
    pairReady: Boolean = false,
    isSendingHandoff: Boolean = false,
    isPushingAddons: Boolean = false,
    isPushingDebrid: Boolean = false,
    statusMessage: String? = null,
    statusIsError: Boolean = false,
    onDiscoveryActiveChange: (Boolean) -> Unit = {},
    onRefreshDiscovery: () -> Unit = {},
    onSelectDiscoveredTv: (Int) -> Unit = {},
    onClearSelectedTv: () -> Unit = {},
    onPairSubmit: () -> Unit = {},
    onReconnectSaved: () -> Unit = {},
    onForgetSaved: () -> Unit = {},
    onSendCommand: (TvRemoteCommand) -> Unit = {},
    onSetRemoteMode: (TvRemoteMode) -> Unit = {},
    onSendHandoff: (seasonNumber: Int?, episodeNumber: Int?) -> Unit = { _, _ -> },
    onPushConfig: (includeAddons: Boolean, includeDebrid: Boolean) -> Unit = { _, _ -> },
    onDisconnect: () -> Unit = {},
    onForgetTv: () -> Unit = {},
    pinEntry: @Composable (autoFocus: Boolean) -> Unit = {},
    manualEntry: @Composable () -> Unit = {},
    onDismiss: () -> Unit
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.spacing20)
                .padding(bottom = Dimens.spacing24)
        ) {
            TvCompanionPanel(
                connectionState = connectionState,
                discoveredTvs = discoveredTvs,
                savedTv = savedTv,
                connectedTv = connectedTv,
                nowPlaying = nowPlaying,
                isDiscovering = isDiscovering,
                remoteMode = remoteMode,
                pendingHandoff = pendingHandoff,
                availableEpisodes = availableEpisodes,
                preselectedIndex = preselectedIndex,
                pairReady = pairReady,
                isSendingHandoff = isSendingHandoff,
                isPushingAddons = isPushingAddons,
                isPushingDebrid = isPushingDebrid,
                statusMessage = statusMessage,
                statusIsError = statusIsError,
                onDiscoveryActiveChange = onDiscoveryActiveChange,
                onRefreshDiscovery = onRefreshDiscovery,
                onSelectDiscoveredTv = onSelectDiscoveredTv,
                onClearSelectedTv = onClearSelectedTv,
                onPairSubmit = onPairSubmit,
                onReconnectSaved = onReconnectSaved,
                onForgetSaved = onForgetSaved,
                onSendCommand = onSendCommand,
                onSetRemoteMode = onSetRemoteMode,
                onSendHandoff = onSendHandoff,
                onPushConfig = onPushConfig,
                onDisconnect = onDisconnect,
                onForgetTv = onForgetTv,
                pinEntry = pinEntry,
                manualEntry = manualEntry
            )
        }
    }
}

@Composable
fun TvCompanionPanel(
    connectionState: TvConnectionState = TvConnectionState.DISCONNECTED,
    discoveredTvs: List<TvDevicePresence> = emptyList(),
    savedTv: TvDevicePresence? = null,
    connectedTv: TvDevicePresence? = null,
    nowPlaying: TvNowPlayingPresence? = null,
    isDiscovering: Boolean = false,
    remoteMode: TvRemoteMode = TvRemoteMode.DPAD,
    pendingHandoff: TvHandoffPresence? = null,
    availableEpisodes: List<TvEpisodePresence> = emptyList(),
    preselectedIndex: Int? = null,
    pairReady: Boolean = false,
    isSendingHandoff: Boolean = false,
    isPushingAddons: Boolean = false,
    isPushingDebrid: Boolean = false,
    statusMessage: String? = null,
    statusIsError: Boolean = false,
    onDiscoveryActiveChange: (Boolean) -> Unit = {},
    onRefreshDiscovery: () -> Unit = {},
    onSelectDiscoveredTv: (Int) -> Unit = {},
    onClearSelectedTv: () -> Unit = {},
    onPairSubmit: () -> Unit = {},
    onReconnectSaved: () -> Unit = {},
    onForgetSaved: () -> Unit = {},
    onSendCommand: (TvRemoteCommand) -> Unit = {},
    onSetRemoteMode: (TvRemoteMode) -> Unit = {},
    onSendHandoff: (seasonNumber: Int?, episodeNumber: Int?) -> Unit = { _, _ -> },
    onPushConfig: (includeAddons: Boolean, includeDebrid: Boolean) -> Unit = { _, _ -> },
    onDisconnect: () -> Unit = {},
    onForgetTv: () -> Unit = {},
    pinEntry: @Composable (autoFocus: Boolean) -> Unit = {},
    manualEntry: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    var selectedIndex by remember(preselectedIndex) { mutableStateOf(preselectedIndex) }
    var showManualEntry by remember { mutableStateOf(false) }
    var showSwitchTvPairing by remember { mutableStateOf(false) }

    LaunchedEffect(preselectedIndex) {
        if (preselectedIndex != null) {
            selectedIndex = preselectedIndex
            showSwitchTvPairing = true
        }
    }

    // Keep the streamlined remote visible while connected OR auto-reconnecting to a saved TV
    val view = TvCompanionPanelPolicy.view(
        connectionState = connectionState,
        hasConnectedTv = connectedTv != null,
        hasSavedTv = savedTv != null,
        showSwitchTvPairing = showSwitchTvPairing
    )
    val activeRemoteTv = if (view == TvCompanionView.REMOTE) {
        if (connectionState == TvConnectionState.CONNECTED) connectedTv else savedTv
    } else {
        null
    }

    DisposableEffect(activeRemoteTv == null) {
        onDiscoveryActiveChange(activeRemoteTv == null)
        onDispose {
            onDiscoveryActiveChange(false)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        AnimatedContent(
            targetState = activeRemoteTv,
            contentKey = { it != null },
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None.togetherWith(ExitTransition.None)
                } else {
                    fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
                        .togetherWith(fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)))
                }
            },
            label = "tvCompanionViewMode"
        ) { targetTv ->
            if (targetTv == null) {
                TvPairingView(
                    pendingHandoff = pendingHandoff,
                    discoveredTvs = discoveredTvs,
                    savedTv = savedTv,
                    selectedIndex = selectedIndex,
                    connectionState = connectionState,
                    isDiscovering = isDiscovering,
                    showManualEntry = showManualEntry,
                    showBackToRemote = showSwitchTvPairing && (connectedTv != null || savedTv != null),
                    pairReady = pairReady,
                    onBackToRemote = { showSwitchTvPairing = false },
                    onRefreshDiscovery = onRefreshDiscovery,
                    onSelectDiscoveredTv = { index ->
                        selectedIndex = index
                        showManualEntry = false
                        onSelectDiscoveredTv(index)
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    },
                    onClearSelectedTv = {
                        selectedIndex = null
                        onClearSelectedTv()
                    },
                    onToggleManualEntry = { showManualEntry = !showManualEntry },
                    onPairSubmit = onPairSubmit,
                    onReconnectSaved = {
                        showSwitchTvPairing = false
                        onReconnectSaved()
                    },
                    onForgetSaved = {
                        selectedIndex = null
                        onForgetSaved()
                    },
                    pinEntry = pinEntry,
                    manualEntry = manualEntry
                )
            } else {
                TvRemoteControlView(
                    tv = targetTv,
                    isReconnecting = connectionState == TvConnectionState.RECONNECTING,
                    nowPlaying = nowPlaying,
                    remoteMode = remoteMode,
                    pendingHandoff = pendingHandoff,
                    availableEpisodes = availableEpisodes,
                    isSendingHandoff = isSendingHandoff,
                    isPushingAddons = isPushingAddons,
                    isPushingDebrid = isPushingDebrid,
                    onSendCommand = onSendCommand,
                    onSetRemoteMode = onSetRemoteMode,
                    onSendHandoff = onSendHandoff,
                    onPushConfig = onPushConfig,
                    onSwitchTv = { showSwitchTvPairing = true },
                    onDisconnect = {
                        showSwitchTvPairing = false
                        onDisconnect()
                    },
                    onForgetTv = {
                        showSwitchTvPairing = false
                        selectedIndex = null
                        onForgetTv()
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = !statusMessage.isNullOrBlank(),
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)),
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(if (statusIsError) TavroColors.DestructiveSurface else TavroColors.SurfaceSubtle)
                    .border(
                        width = TavroGlassTokens.HairlineWidth,
                        color = if (statusIsError) TavroColors.Error.copy(alpha = 0.35f) else TavroGlassTokens.HairlineBorder,
                        shape = ShapeM
                    )
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                if (statusIsError) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = TavroColors.DestructiveText,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
                Text(
                    text = statusMessage.orEmpty(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = if (statusIsError) TavroColors.DestructiveText else TavroColors.TextWhite88
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TvPairingView(
    pendingHandoff: TvHandoffPresence?,
    discoveredTvs: List<TvDevicePresence>,
    savedTv: TvDevicePresence?,
    selectedIndex: Int?,
    connectionState: TvConnectionState,
    isDiscovering: Boolean,
    showManualEntry: Boolean,
    showBackToRemote: Boolean,
    pairReady: Boolean,
    onBackToRemote: () -> Unit,
    onRefreshDiscovery: () -> Unit,
    onSelectDiscoveredTv: (Int) -> Unit,
    onClearSelectedTv: () -> Unit,
    onToggleManualEntry: () -> Unit,
    onPairSubmit: () -> Unit,
    onReconnectSaved: () -> Unit,
    onForgetSaved: () -> Unit,
    pinEntry: @Composable (autoFocus: Boolean) -> Unit,
    manualEntry: @Composable () -> Unit
) {
    val isConnecting = connectionState == TvConnectionState.CONNECTING

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = Dimens.spacing12)) {
                Text(
                    text = "TAVRO TV",
                    style = AppGlassTypography.sheetTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isDiscovering) "Scanning Wi-Fi for TAVRO TV…" else "Select your TV on Wi-Fi or enter its IP",
                    style = AppGlassTypography.sheetSubtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8), verticalAlignment = Alignment.CenterVertically) {
                if (showBackToRemote) {
                    HeaderIconCircleButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Back to Remote",
                        onClick = onBackToRemote
                    )
                }
                HeaderIconCircleButton(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Scan for TAVRO TV",
                    isLoading = isDiscovering,
                    onClick = onRefreshDiscovery
                )
            }
        }

        // Contextual Handoff Badge when launched from Details or Player
        if (pendingHandoff != null) {
            val epTag = TvCompanionProtocol.formatEpisodeTag(pendingHandoff.seasonNumber, pendingHandoff.episodeNumber)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CastConnected,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconM)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(pendingHandoff.title)
                            if (epTag != null) append(" · $epTag")
                        },
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Pair a TV below to start playing",
                        style = AppGlassTypography.caption,
                        maxLines = 1
                    )
                }
            }
        }

        // Quick Reconnect Card for Previously Paired TV
        if (savedTv != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(TavroColors.SurfaceSubtle)
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                    .padding(Dimens.spacing16),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tv,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconL)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = savedTv.displayName,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = TavroColors.TextWhite96
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = savedTv.detailLabel.ifBlank { "Paired" },
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = TavroColors.TextWhite54
                            ).tabularNumbers(),
                            maxLines = 1
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .pressable(
                                enabled = !isConnecting,
                                scaleDown = TavroMotionTokens.PressScaleLarge,
                                role = Role.Button,
                                onClick = onReconnectSaved
                            )
                            .clip(CircleShape)
                            .background(Color.White, CircleShape)
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(Dimens.iconS),
                                color = TavroColors.TextDark,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = if (pendingHandoff != null) "Reconnect & Play" else "Reconnect",
                                style = AppGlassTypography.primaryButton,
                                maxLines = 1
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                            .pressable(
                                scaleDown = TavroMotionTokens.PressScaleLarge,
                                role = Role.Button,
                                onClick = onForgetSaved
                            )
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f), CircleShape)
                            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape)
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Forget",
                            style = AppGlassTypography.secondaryButton,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Discovered Nearby TVs
        Text(
            text = "Nearby TVs on Wi-Fi",
            style = AppGlassTypography.sectionTitle.copy(fontSize = 14.sp)
        )

        if (discoveredTvs.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(TavroColors.SurfaceSubtle)
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                    .padding(Dimens.spacing16),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
            ) {
                if (isDiscovering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.iconS),
                        color = Color.White,
                        strokeWidth = 1.8.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Tv,
                        contentDescription = null,
                        tint = TavroColors.TextWhite54,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
                Text(
                    text = if (isDiscovering) {
                        "Open TAVRO TV on the same Wi-Fi network…"
                    } else {
                        "No TV found automatically. Use Scan above or enter your TV IP manually."
                    },
                    style = AppGlassTypography.caption,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                discoveredTvs.forEachIndexed { index, tv ->
                    val isSelected = selectedIndex == index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .clip(ShapeM)
                            .background(if (isSelected) Color.White.copy(alpha = 0.12f) else TavroColors.SurfaceSubtle)
                            .border(
                                width = if (isSelected) Dimens.StrokeWidth else TavroGlassTokens.HairlineWidth,
                                color = if (isSelected) TavroColors.HairlineBorderActive else TavroGlassTokens.HairlineBorder,
                                shape = ShapeM
                            )
                            .pressable(
                                scaleDown = 0.98f,
                                role = Role.Button,
                                onClick = { onSelectDiscoveredTv(index) }
                            )
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tv,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tv.displayName,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.5.sp,
                                    color = TavroColors.TextWhite96
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tv.detailLabel,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = TavroColors.TextWhite54
                                ).tabularNumbers(),
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = Dimens.spacing12, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isSelected) "Enter PIN" else "Pair",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = if (isSelected) TavroColors.TextDark else Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Focused 6-Digit PIN Card when a TV is chosen OR Manual IP is opened
        if (TvCompanionPanelPolicy.showPinCard(selectedIndex != null, showManualEntry)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(TavroColors.SurfaceSubtle)
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                    .padding(Dimens.spacing16),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedIndex?.let { discoveredTvs.getOrNull(it) }?.let { "Enter 6-digit PIN on ${it.displayName}" } ?: "Pair by TV IP & PIN",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedIndex != null) {
                        Text(
                            text = "Change",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = TavroColors.TextWhite72
                            ),
                            modifier = Modifier.clickable(onClick = onClearSelectedTv)
                        )
                    }
                }

                if (showManualEntry || selectedIndex == null) {
                    manualEntry()
                }

                pinEntry(selectedIndex != null || showManualEntry)

                val canPair = TvCompanionPanelPolicy.canPair(pairReady, isConnecting)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Dimens.buttonHeight)
                        .pressable(
                            enabled = canPair,
                            scaleDown = TavroMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            onClick = onPairSubmit
                        )
                        .clip(CircleShape)
                        .background(if (canPair) Color.White else TavroColors.SurfaceSelected, CircleShape)
                        .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                    contentAlignment = Alignment.Center
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(Dimens.iconS),
                            color = TavroColors.TextDark,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (pendingHandoff != null) "Pair & Play on TV" else "Pair TV",
                            style = AppGlassTypography.primaryButton.copy(
                                color = if (canPair) TavroColors.TextDark else TavroColors.TextWhite42
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Collapsible "Enter IP manually" link + subtle QR tip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tip: Scan TV's QR code with camera to pair",
                style = AppGlassTypography.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleManualEntry)
                    .padding(horizontal = Dimens.spacing8, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (showManualEntry) "Hide IP" else "Enter IP",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = Color.White
                    )
                )
                Icon(
                    imageVector = if (showManualEntry) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconS)
                )
            }
        }
    }
}

@Composable
private fun TvRemoteControlView(
    tv: TvDevicePresence,
    isReconnecting: Boolean,
    nowPlaying: TvNowPlayingPresence?,
    remoteMode: TvRemoteMode,
    pendingHandoff: TvHandoffPresence?,
    availableEpisodes: List<TvEpisodePresence>,
    isSendingHandoff: Boolean,
    isPushingAddons: Boolean,
    isPushingDebrid: Boolean,
    onSendCommand: (TvRemoteCommand) -> Unit,
    onSetRemoteMode: (TvRemoteMode) -> Unit,
    onSendHandoff: (seasonNumber: Int?, episodeNumber: Int?) -> Unit,
    onPushConfig: (Boolean, Boolean) -> Unit,
    onSwitchTv: () -> Unit,
    onDisconnect: () -> Unit,
    onForgetTv: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val inputFocusedOnTv = nowPlaying?.activeInputFocused == true

    var showKeyboardBar by remember { mutableStateOf(false) }
    var autoShownForInput by remember { mutableStateOf(false) }
    var showSetupDrawer by remember { mutableStateOf(false) }
    var keyboardText by remember { mutableStateOf("") }

    LaunchedEffect(inputFocusedOnTv) {
        if (inputFocusedOnTv && !autoShownForInput) {
            showKeyboardBar = true
            autoShownForInput = true
        } else if (!inputFocusedOnTv) {
            autoShownForInput = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        // 1. Compact Header Row (Status + Name + Keyboard, Setup & 1-Tap Disconnect icons)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            TvConnectionStatusDot(isReconnecting = isReconnecting)
            Spacer(modifier = Modifier.width(Dimens.spacing4))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tv.displayName,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.5.sp,
                        color = TavroColors.TextWhite96
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isReconnecting) "Reconnecting…" else tv.detailLabel.ifBlank { "Connected" },
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = if (isReconnecting) Warning else TavroColors.TextWhite54
                    ).tabularNumbers(),
                    maxLines = 1
                )
            }

            Box {
                HeaderIconCircleButton(
                    icon = Icons.Outlined.Keyboard,
                    contentDescription = "TV Keyboard",
                    isActive = showKeyboardBar,
                    onClick = {
                        showKeyboardBar = !showKeyboardBar
                        if (showKeyboardBar) showSetupDrawer = false
                    }
                )
                if (inputFocusedOnTv && !showKeyboardBar) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            HeaderIconCircleButton(
                icon = Icons.Outlined.Tune,
                contentDescription = "TV Setup & Sync",
                isActive = showSetupDrawer,
                onClick = {
                    showSetupDrawer = !showSetupDrawer
                    if (showSetupDrawer) showKeyboardBar = false
                }
            )

            HeaderIconCircleButton(
                icon = Icons.Outlined.LinkOff,
                contentDescription = "Disconnect TV",
                onClick = onDisconnect
            )
        }

        // 2a. Collapsible Phone Keyboard Input
        AnimatedVisibility(
            visible = showKeyboardBar,
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter)) + expandVertically(),
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit)) + shrinkVertically()
        ) {
            val sendText = {
                val text = keyboardText
                if (text.isNotEmpty()) {
                    onSendCommand(TvRemoteCommand("text_input", text = text))
                    keyboardText = ""
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .clip(ShapeM)
                    .background(TavroColors.SurfaceSubtle)
                    .border(
                        width = if (inputFocusedOnTv) Dimens.StrokeWidth else TavroGlassTokens.HairlineWidth,
                        color = if (inputFocusedOnTv) TavroColors.HairlineBorderActive else TavroGlassTokens.HairlineBorder,
                        shape = ShapeM
                    )
                    .padding(start = Dimens.spacing12, end = Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (keyboardText.isEmpty()) {
                        Text(
                            text = nowPlaying?.currentInputHint?.ifBlank { null } ?: "Type text to send to TV…",
                            style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.5.sp, color = TavroColors.TextWhite42),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = keyboardText,
                        onValueChange = { keyboardText = it },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = AppFontFamily, fontSize = 14.sp, color = Color.White),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendText() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .pressable(
                            enabled = keyboardText.isNotEmpty(),
                            scaleDown = TavroMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            onClick = sendText
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ShapeS)
                            .background(if (keyboardText.isNotEmpty()) Color.White else TavroColors.SurfaceSelected),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "Send text to TV",
                            tint = if (keyboardText.isNotEmpty()) TavroColors.TextDark else TavroColors.TextWhite42,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                    }
                }
            }
        }

        // 2b. Collapsible Setup & Sync Drawer (Addons, Debrid, Switch TV, Disconnect, Forget)
        AnimatedVisibility(
            visible = showSetupDrawer,
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter)) + expandVertically(),
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit)) + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(TavroColors.SurfaceSubtle)
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                    .padding(Dimens.spacing12),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                val busy = isPushingAddons || isPushingDebrid
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                    RemoteActionPill(
                        icon = Icons.Outlined.Extension,
                        label = "Push addons",
                        enabled = !busy,
                        isLoading = isPushingAddons,
                        onClick = { onPushConfig(true, false) },
                        modifier = Modifier.weight(1f)
                    )
                    RemoteActionPill(
                        icon = Icons.Outlined.Key,
                        label = "Push Debrid",
                        enabled = !busy,
                        isLoading = isPushingDebrid,
                        onClick = { onPushConfig(false, true) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                    CompactTextPill(label = "Switch TV", onClick = onSwitchTv, modifier = Modifier.weight(1f))
                    CompactTextPill(label = "Disconnect", onClick = onDisconnect, modifier = Modifier.weight(1f))
                    CompactTextPill(label = "Forget", isDestructive = true, onClick = onForgetTv, modifier = Modifier.weight(1f))
                }
            }
        }

        // 3. Episode / Media Handoff Card (when launched from Details or Player)
        if (pendingHandoff != null) {
            TvHandoffSelectorCard(
                tvName = tv.displayName,
                initialHandoff = pendingHandoff,
                availableEpisodes = availableEpisodes,
                isSending = isSendingHandoff,
                onSendHandoff = onSendHandoff
            )
        }

        // 4. Compact Now Playing Strip (when TV is playing)
        val activeTitle = nowPlaying?.title?.takeIf { it.isNotBlank() }
        var lastNowPlaying by remember { mutableStateOf<TvNowPlayingPresence?>(null) }
        if (activeTitle != null && nowPlaying != null) {
            lastNowPlaying = nowPlaying
        }

        AnimatedVisibility(
            visible = activeTitle != null && nowPlaying != null,
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + expandVertically(),
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) + shrinkVertically()
        ) {
            val np = lastNowPlaying
            val npTitle = np?.title?.takeIf { it.isNotBlank() }
            if (np != null && npTitle != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeM)
                        .background(TavroColors.SurfaceSubtle)
                        .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
                        .padding(Dimens.spacing12),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)) {
                            Text(
                                text = npTitle,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val epLine = TvCompanionProtocol.formatEpisodeTag(np.seasonNumber, np.episodeNumber)
                            if (epLine != null || !np.episodeTitle.isNullOrBlank()) {
                                Text(
                                    text = listOfNotNull(epLine, np.episodeTitle?.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    style = AppGlassTypography.caption.tabularNumbers(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (np.durationMs > 0L) {
                            Text(
                                text = "${formatTimecode(np.positionMs)} / ${formatTimecode(np.durationMs)}",
                                style = AppGlassTypography.caption.copy(fontSize = 11.sp).tabularNumbers()
                            )
                        }
                    }

                    if (np.durationMs > 0L) {
                        val fraction = (np.positionMs.toFloat() / np.durationMs.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .graphicsLayer {
                                            scaleX = fraction
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasEp = np.seasonNumber != null && np.episodeNumber != null
                        if (hasEp) {
                            MiniTransportButton(
                                icon = Icons.Outlined.SkipPrevious,
                                contentDescription = "Previous episode",
                                onClick = { onSendCommand(TvRemoteCommand("prev_episode")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        MiniTransportButton(
                            icon = Icons.Outlined.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            onClick = { onSendCommand(TvRemoteCommand("seek_relative", valueMs = -10_000L)) },
                            modifier = Modifier.weight(1f)
                        )
                        MiniTransportButton(
                            icon = Icons.Outlined.Stop,
                            contentDescription = "Stop",
                            onClick = { onSendCommand(TvRemoteCommand("stop")) },
                            modifier = Modifier.weight(1f)
                        )
                        MiniTransportButton(
                            icon = Icons.Outlined.Forward10,
                            contentDescription = "Forward 10 seconds",
                            onClick = { onSendCommand(TvRemoteCommand("seek_relative", valueMs = 10_000L)) },
                            modifier = Modifier.weight(1f)
                        )
                        if (hasEp) {
                            MiniTransportButton(
                                icon = Icons.Outlined.SkipNext,
                                contentDescription = "Next episode",
                                onClick = { onSendCommand(TvRemoteCommand("next_episode")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 5. Center Hero Navigation Area: Mode Toggle + Circular D-Pad OR Touchpad
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            TvRemoteModeToggle(
                mode = remoteMode,
                onModeSelected = onSetRemoteMode
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(232.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = remoteMode,
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        if (reduceMotion) EnterTransition.None.togetherWith(ExitTransition.None)
                        else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
                            .togetherWith(fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)))
                    },
                    label = "navSurfaceSwitch"
                ) { mode ->
                    if (mode == TvRemoteMode.DPAD) {
                        SculptedCircularDPad(
                            onDirection = { cmd -> onSendCommand(TvRemoteCommand(cmd)) },
                            onSelect = { onSendCommand(TvRemoteCommand("dpad_center")) }
                        )
                    } else {
                        GestureTrackpadSurface(
                            onDirection = { cmd -> onSendCommand(TvRemoteCommand(cmd)) },
                            onSelect = { onSendCommand(TvRemoteCommand("dpad_center")) }
                        )
                    }
                }
            }
        }

        // 6. Primary Thumb Row: Back · Play/Pause · Home
        val isTvPlaying = nowPlaying?.isPlaying == true
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RemoteCircleButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                size = 56.dp,
                onClick = { onSendCommand(TvRemoteCommand("back")) }
            )

            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(56.dp)
                    .pressable(
                        scaleDown = TavroMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClickLabel = if (isTvPlaying) "Pause TV" else "Play TV",
                        onClick = { onSendCommand(TvRemoteCommand(if (isTvPlaying) "pause" else "play")) }
                    )
                    .clip(CircleShape)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isTvPlaying) LucideIcons.Pause else LucideIcons.Play,
                    contentDescription = if (isTvPlaying) "Pause TV" else "Play TV",
                    tint = TavroColors.TextDark,
                    modifier = Modifier.size(Dimens.iconL)
                )
            }

            RemoteCircleButton(
                icon = Icons.Outlined.Home,
                contentDescription = "Home",
                size = 56.dp,
                onClick = { onSendCommand(TvRemoteCommand("home")) }
            )
        }

        // 7. Volume Rocker + Menu Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            TvVolumeRockerBar(
                onCommand = { cmd -> onSendCommand(TvRemoteCommand(cmd)) },
                modifier = Modifier.weight(1f)
            )
            RemoteCircleButton(
                icon = Icons.Outlined.MoreHoriz,
                contentDescription = "TV Menu",
                size = 52.dp,
                onClick = { onSendCommand(TvRemoteCommand("menu")) }
            )
        }
    }
}

@Composable
private fun TvConnectionStatusDot(isReconnecting: Boolean) {
    val reduceMotion = LocalReduceMotion.current
    val alpha = if (isReconnecting && !reduceMotion) {
        val pulseTransition = rememberInfiniteTransition(label = "tvStatusPulse")
        val animatedAlpha by pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
            label = "pulseAlpha"
        )
        animatedAlpha
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(Dimens.spacing8)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(if (isReconnecting) Warning else TavroColors.Success)
    )
}

@Composable
private fun TvHandoffSelectorCard(
    tvName: String,
    initialHandoff: TvHandoffPresence,
    availableEpisodes: List<TvEpisodePresence>,
    isSending: Boolean,
    onSendHandoff: (seasonNumber: Int?, episodeNumber: Int?) -> Unit
) {
    val seasons = remember(availableEpisodes) {
        availableEpisodes.map { it.seasonNumber }.distinct().sorted()
    }
    var selectedSeason by remember(initialHandoff.seasonNumber) {
        mutableIntStateOf(initialHandoff.seasonNumber ?: seasons.firstOrNull() ?: 1)
    }
    val seasonEpisodes = remember(availableEpisodes, selectedSeason) {
        availableEpisodes.filter { it.seasonNumber == selectedSeason }
    }
    var selectedEpisode by remember(initialHandoff.seasonNumber, initialHandoff.episodeNumber) {
        mutableStateOf(
            availableEpisodes.firstOrNull {
                it.seasonNumber == initialHandoff.seasonNumber && it.episodeNumber == initialHandoff.episodeNumber
            } ?: seasonEpisodes.firstOrNull()
        )
    }

    // Presence only: caller rebuilds the real payload (stream/profile) from
    // the chosen season/episode. Resume position is caller-resolved state.
    val isInitialEpisode = selectedEpisode != null &&
        selectedEpisode?.seasonNumber == initialHandoff.seasonNumber &&
        selectedEpisode?.episodeNumber == initialHandoff.episodeNumber
    val effectiveSeason = selectedEpisode?.seasonNumber ?: initialHandoff.seasonNumber
    val effectiveEpisode = selectedEpisode?.episodeNumber ?: initialHandoff.episodeNumber
    val effectiveEpisodeTitle = if (isInitialEpisode) initialHandoff.episodeTitle else selectedEpisode?.title
    val effectivePositionMs = when {
        selectedEpisode == null -> initialHandoff.positionMs
        isInitialEpisode && initialHandoff.positionMs > 0L -> initialHandoff.positionMs
        else -> selectedEpisode?.resumePositionMs ?: 0L
    }

    val epTag = TvCompanionProtocol.formatEpisodeTag(effectiveSeason, effectiveEpisode)
    val resumeLabel = if (TvCompanionPanelPolicy.showResume(effectivePositionMs)) {
        " · Resumes ${formatTimecode(effectivePositionMs)}"
    } else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(Color.White.copy(alpha = 0.08f))
            .border(TavroGlassTokens.HairlineWidth, Color.White.copy(alpha = 0.24f), ShapeM)
            .padding(Dimens.spacing12),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        Text(
            text = buildString {
                append(initialHandoff.title)
                if (epTag != null) append(" · $epTag")
                append(resumeLabel)
            },
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = Color.White
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        effectiveEpisodeTitle?.takeIf { it.isNotBlank() }?.let { epTitle ->
            Text(
                text = epTitle,
                style = AppGlassTypography.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (availableEpisodes.isNotEmpty()) {
            if (seasons.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(seasons) { s ->
                        val active = s == selectedSeason
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    selectedSeason = s
                                    selectedEpisode = availableEpisodes.firstOrNull { it.seasonNumber == s }
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Season $s",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    color = if (active) TavroColors.TextDark else TavroColors.TextWhite88
                                ).tabularNumbers()
                            )
                        }
                    }
                }
            }

            if (seasonEpisodes.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(seasonEpisodes, key = { it.seasonNumber to it.episodeNumber }) { ep ->
                        val active = selectedEpisode?.seasonNumber == ep.seasonNumber &&
                            selectedEpisode?.episodeNumber == ep.episodeNumber
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color.White else Color.White.copy(alpha = 0.08f))
                                .border(
                                    width = TavroGlassTokens.HairlineWidth,
                                    color = if (active) Color.Transparent else TavroGlassTokens.HairlineBorder,
                                    shape = CircleShape
                                )
                                .clickable { selectedEpisode = ep }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "E${ep.episodeNumber}",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (active) TavroColors.TextDark else TavroColors.TextWhite88
                                ).tabularNumbers()
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.buttonHeight)
                .pressable(
                    enabled = !isSending,
                    scaleDown = TavroMotionTokens.PressScaleLarge,
                    role = Role.Button,
                    onClick = { onSendHandoff(effectiveSeason, effectiveEpisode) }
                )
                .clip(CircleShape)
                .background(Color.White, CircleShape)
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            if (isSending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconS),
                    color = TavroColors.TextDark,
                    strokeWidth = 2.dp
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CastConnected,
                        contentDescription = null,
                        tint = TavroColors.TextDark,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                    Text(
                        text = if (epTag != null) "Play $epTag on $tvName" else "Play on $tvName",
                        style = AppGlassTypography.primaryButton,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean = false,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(Dimens.minTouchTarget)
            .pressable(
                enabled = !isLoading,
                scaleDown = TavroMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (isActive) Color.White else TavroColors.SurfaceSubtle)
                .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconS),
                    color = Color.White,
                    strokeWidth = 1.8.dp
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (isActive) TavroColors.TextDark else Color.White,
                    modifier = Modifier.size(Dimens.iconS)
                )
            }
        }
    }
}

@Composable
private fun RemoteCircleButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp,
    onClick: () -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val fill = if (isLiquidGlass) Color.White.copy(alpha = 0.09f) else TavroColors.SurfaceSubtle
    val edgeMod = if (isLiquidGlass) {
        Modifier.liquidGlassButtonEdgeOverlay(shape = CircleShape, isAmoled = isAmoled)
    } else {
        Modifier.appleFrostedEdgeIllumination(
            shape = CircleShape,
            isAmoled = isAmoled,
            borderWidth = TavroGlassTokens.HairlineWidth,
            borderColorOverride = TavroGlassTokens.HairlineBorder,
            showBodySheen = true,
            showInnerTopGlow = true
        )
    }
    Box(
        modifier = Modifier
            .size(size)
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(fill, CircleShape)
            .then(edgeMod),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(Dimens.iconL)
        )
    }
}

@Composable
private fun MiniTransportButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f), CircleShape)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(Dimens.iconM)
        )
    }
}

@Composable
private fun CompactTextPill(
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(if (isDestructive) TavroColors.DestructiveSurface else Color.White.copy(alpha = 0.08f), CircleShape)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = if (isDestructive) TavroColors.DestructiveText else TavroColors.TextWhite88
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TvCompanionInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    useMonospace: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .clip(ShapeM)
            .background(TavroColors.SurfaceSubtle)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeM)
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 13.5.sp,
                    color = TavroColors.TextWhite42
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = if (useMonospace) FontFamily.Monospace else AppFontFamily,
                fontSize = 14.sp,
                color = TavroColors.TextWhite96
            ).tabularNumbers(),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RemoteActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .pressable(
                enabled = enabled && !isLoading,
                scaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f), CircleShape)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape)
            .padding(horizontal = Dimens.spacing12, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(Dimens.iconS),
                color = Color.White,
                strokeWidth = 1.8.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconS)
            )
        }
        Spacer(modifier = Modifier.width(Dimens.spacing8))
        Text(
            text = label,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = TavroColors.TextWhite88
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
