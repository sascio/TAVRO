// Expert DF round27 settings lane (sascio): head e285e93, PR77 68c7dd0.
// Integrations settings page, presence-only seam: PR77 body kept (debrid
// section, Simkl/Trakt tracker cards verbatim, Gemini row, disconnect
// confirmations) but every secret/identity value stays caller-side -- key
// presence is boolean (no masked last-4), Trakt shows "Linked" (no
// @username), and the inline debrid key editor, Trakt/Simkl OAuth connect
// dialogs and Gemini key sheet are caller-owned behind request* actions
// (auth lane, last). No VM/context/clipboard/uri-handler binding.
// Held GiftModels/StreamModels/entry/DI S6a/secret migration/draft_*
// untouched. Compile UNVERIFIED; CI at pushed head is the gate.
package com.tavro.ui.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.settings.components.FrostedGlassDropdown
import com.tavro.ui.settings.components.OpenSettingsRow
import com.tavro.ui.settings.components.OpenSettingsSectionHeader
import com.tavro.ui.settings.components.OpenSettingsToggleRow
import com.tavro.ui.settings.components.PopoverOption
import com.tavro.ui.settings.components.SettingsPillButton
import com.tavro.ui.settings.components.SettingsScaffold
import com.tavro.ui.settings.components.SettingsTokens
import com.tavro.ui.settings.components.SimklGradientWordmark
import com.tavro.ui.settings.components.TraktBrandWordmark
import com.tavro.ui.settings.components.settingsPressable
import com.tavro.ui.settings.models.DebridProvider
import com.tavro.ui.settings.models.IntegrationsPageActions
import com.tavro.ui.settings.models.IntegrationsPageState
import com.tavro.ui.settings.models.geminiKeyRowSubtitle
import com.tavro.ui.settings.models.integrationsKeyRowSubtitle
import com.tavro.ui.settings.models.simklSyncTelemetry
import com.tavro.ui.settings.models.traktSyncTelemetry
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeL
import com.tavro.ui.theme.TavroColors

/**
 * Integrations settings page (PR77 layout). [state] carries presence
 * booleans only; [nowMs] is the caller clock for "last synced" telemetry
 * (0 keeps relative times at "just now"). A caller with real integrations
 * state MUST supply both [state] and [actions].
 */
@Composable
fun IntegrationsSettingsPage(
    onBack: () -> Unit,
    state: IntegrationsPageState = IntegrationsPageState(),
    actions: IntegrationsPageActions = IntegrationsPageActions(),
    nowMs: Long = 0L,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    var showDisconnectTraktDialog by remember { mutableStateOf(false) }
    var showDisconnectSimklDialog by remember { mutableStateOf(false) }

    val debridOptions = remember {
        DebridProvider.entries.map { provider ->
            PopoverOption(provider, provider.label, provider.description)
        }
    }

    SettingsScaffold(
        title = "Integrations",
        onBack = onBack,
        modifier = modifier,
    ) { hazeState ->

        // Section 1: Debrid Cloud Services
        OpenSettingsSectionHeader(title = "Debrid Cloud Services")

        OpenSettingsToggleRow(
            title = "Enable Debrid services",
            subtitle = "Stream high-bitrate torrents directly from cloud caches",
            checked = state.debridEnabled,
            onCheckedChange = { actions.setDebridEnabled(it) },
            hazeState = hazeState,
        )

        AnimatedVisibility(
            visible = state.debridEnabled,
            enter = if (reduceMotion) fadeIn(snap()) else expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + fadeIn(tween(Motion.DurationEnter)),
            exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically(tween(Motion.DurationExit)) + fadeOut(tween(Motion.DurationExit)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OpenSettingsRow(
                    title = "Active Debrid provider",
                    subtitle = "Primary engine used to resolve cloud torrent streams",
                    trailingContent = {
                        FrostedGlassDropdown(
                            options = debridOptions,
                            selected = state.activeDebridProvider,
                            onSelected = { actions.setActiveDebridProvider(it) },
                            hazeState = hazeState,
                            popoverWidth = 270.dp,
                        )
                    },
                )

                // Key rows: presence only. Editing opens the caller's
                // secret-entry UI; no key value is shown or typed here.
                DebridProvider.entries.forEach { provider ->
                    val hasKey = state.hasKeyFor(provider)
                    OpenSettingsRow(
                        title = "${provider.label} API key",
                        subtitle = integrationsKeyRowSubtitle(hasKey),
                        trailingContent = {
                            SettingsPillButton(
                                text = if (hasKey) "Edit" else "Set key",
                                onClick = { actions.requestEditDebridKey(provider) },
                                hazeState = hazeState,
                            )
                        },
                    )
                }
            }
        }

        // Section 2: Simkl Watchlist & History (Primary Tracker)
        OpenSettingsSectionHeader(title = "Simkl Watchlist & History")

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        SimklSyncSectionCard(
            isConnected = state.simklConnected,
            isValidating = state.isSimklValidating,
            isSyncing = state.isSimklSyncing,
            capabilitySummary = "Watchlist, watch history & anime",
            statusConnectedLabel = "Linked",
            telemetryText = simklSyncTelemetry(state, nowMs),
            syncError = if (state.simklConnected) state.simklSyncError else null,
            hazeState = hazeState,
            onConnectClick = actions.requestConnectSimkl,
            onSyncNowClick = {
                actions.syncSimklNow()
                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
            },
            onDisconnectClick = { showDisconnectSimklDialog = true },
        )

        AnimatedVisibility(
            visible = state.simklConnected,
            enter = if (reduceMotion) {
                fadeIn(snap())
            } else {
                expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                    fadeIn(tween(Motion.DurationEnter))
            },
            exit = if (reduceMotion) {
                fadeOut(snap())
            } else {
                shrinkVertically(tween(Motion.DurationExit)) +
                    fadeOut(tween(Motion.DurationExit))
            },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OpenSettingsToggleRow(
                    title = "Live scrobbling",
                    subtitle = "Mark episodes and movies watched automatically at 80% playback",
                    checked = state.simklScrobbleEnabled,
                    onCheckedChange = { actions.setSimklScrobble(it) },
                    hazeState = hazeState,
                )

                OpenSettingsToggleRow(
                    title = "Plan to Watch",
                    subtitle = "Two-way sync between your TAVRO watchlist and Simkl",
                    checked = state.simklSyncWatchlist,
                    onCheckedChange = { actions.setSimklSyncWatchlist(it) },
                    hazeState = hazeState,
                )

                OpenSettingsToggleRow(
                    title = "Watch history",
                    subtitle = "Import and export completed series, anime, and movie records",
                    checked = state.simklSyncHistory,
                    onCheckedChange = { actions.setSimklSyncHistory(it) },
                    hazeState = hazeState,
                )
            }
        }

        // Section 3: Trakt.tv Tracking
        OpenSettingsSectionHeader(title = "Trakt.tv Tracking")

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        TraktSyncSectionCard(
            isConnected = state.traktConnected,
            isValidating = state.isTraktValidating,
            isSyncing = state.isTraktSyncing,
            capabilitySummary = "Watchlist, resume points, history & lists",
            // Presence only: PR77 showed "@username"; identity stays caller-side.
            statusConnectedLabel = "Linked",
            telemetryText = traktSyncTelemetry(state, nowMs),
            syncError = if (state.traktConnected) state.traktSyncError else null,
            hazeState = hazeState,
            onConnectClick = actions.requestConnectTrakt,
            onSyncNowClick = {
                actions.syncTraktNow()
                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
            },
            onDisconnectClick = { showDisconnectTraktDialog = true },
        )

        AnimatedVisibility(
            visible = state.traktConnected,
            enter = if (reduceMotion) {
                fadeIn(snap())
            } else {
                expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                    fadeIn(tween(Motion.DurationEnter))
            },
            exit = if (reduceMotion) {
                fadeOut(snap())
            } else {
                shrinkVertically(tween(Motion.DurationExit)) +
                    fadeOut(tween(Motion.DurationExit))
            },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OpenSettingsToggleRow(
                    title = "Live scrobbling",
                    subtitle = "Send playback progress & mark watched automatically",
                    checked = state.traktScrobbleEnabled,
                    onCheckedChange = { actions.setTraktScrobble(it) },
                    hazeState = hazeState,
                )

                OpenSettingsToggleRow(
                    title = "Watchlist two-way sync",
                    subtitle = "Keep bookmarks synchronized between TAVRO and Trakt",
                    checked = state.traktSyncWatchlist,
                    onCheckedChange = { actions.setTraktSyncWatchlist(it) },
                    hazeState = hazeState,
                )

                OpenSettingsToggleRow(
                    title = "Resume points sync",
                    subtitle = "Synchronize Continue Watching progress with Trakt playback",
                    checked = state.traktSyncPlayback,
                    onCheckedChange = { actions.setTraktSyncPlayback(it) },
                    hazeState = hazeState,
                )

                OpenSettingsToggleRow(
                    title = "Watch history sync",
                    subtitle = "Sync completed watch history and badges with your profile",
                    checked = state.traktSyncHistory,
                    onCheckedChange = { actions.setTraktSyncHistory(it) },
                    hazeState = hazeState,
                )

                OpenSettingsToggleRow(
                    title = "Custom lists & playlists",
                    subtitle = "Sync personal Trakt lists as in-app playlists",
                    checked = state.traktSyncLists,
                    onCheckedChange = { actions.setTraktSyncLists(it) },
                    hazeState = hazeState,
                )
            }
        }

        // Section 4: Movie Recommendations - Google AI Studio (Bring Your Own Key)
        OpenSettingsSectionHeader(title = "Google AI Studio")

        OpenSettingsRow(
            title = "API key for recommendations",
            subtitle = geminiKeyRowSubtitle(state),
            trailingContent = {
                SettingsPillButton(
                    text = if (state.hasGeminiKey) "Manage" else "Set up",
                    onClick = actions.requestManageGeminiKey,
                    hazeState = hazeState,
                )
            },
        )

        // Confirmation Dialog for Trakt Disconnect (no identity in copy)
        if (showDisconnectTraktDialog) {
            TavroGlassDialog(
                title = "Disconnect Trakt.tv?",
                message = "Your scrobbling and playback history syncing with Trakt will be paused until you sign in again.",
                confirmText = "Disconnect",
                dismissText = "Cancel",
                icon = Icons.Outlined.LinkOff,
                isDestructive = true,
                hazeState = hazeState,
                onConfirm = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    actions.disconnectTrakt()
                    showDisconnectTraktDialog = false
                },
                onDismiss = { showDisconnectTraktDialog = false },
            )
        }

        // Confirmation Dialog for Simkl Disconnect
        if (showDisconnectSimklDialog) {
            TavroGlassDialog(
                title = "Disconnect Simkl?",
                message = "Your automated watchlist and episode progress sync with Simkl will be unlinked.",
                confirmText = "Disconnect",
                dismissText = "Cancel",
                icon = Icons.Outlined.LinkOff,
                isDestructive = true,
                hazeState = hazeState,
                onConfirm = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    actions.disconnectSimkl()
                    showDisconnectSimklDialog = false
                },
                onDismiss = { showDisconnectSimklDialog = false },
            )
        }
    }
}

private data class TrackerCardPalette(
    val amoledFill: Color,
    val lcdFill: Color,
    val borderHighlight: Color,
    val borderAccent: Color,
    val glowPrimary: Color,
    val statusActiveColor: Color,
    val statusSyncingColor: Color,
    val statusBgTint: Color,
    val statusBorderTint: Color,
    val statusLabelConnected: Color,
    val telemetryColor: Color,
    val dividerColor: Color,
    val connectLabel: String
)

private val SimklCardPalette = TrackerCardPalette(
    amoledFill = Color(0xFF05080D).copy(alpha = 0.94f),
    lcdFill = Color(0xFF0C121C).copy(alpha = 0.80f),
    borderHighlight = Color(0xFF7DD3FC),
    borderAccent = Color(0xFF38BDF8),
    glowPrimary = Color(0xFF38BDF8),
    statusActiveColor = Color(0xFF38BDF8),
    statusSyncingColor = Color(0xFF7DD3FC),
    statusBgTint = Color(0xFF38BDF8).copy(alpha = 0.13f),
    statusBorderTint = Color(0xFF7DD3FC).copy(alpha = 0.30f),
    statusLabelConnected = Color(0xFFE0F2FE),
    telemetryColor = Color(0xFFE2F1FA).copy(alpha = 0.78f),
    dividerColor = Color(0xFFBAE6FD).copy(alpha = 0.11f),
    connectLabel = "Connect Simkl"
)

private val TraktCardPalette = TrackerCardPalette(
    amoledFill = Color(0xFF0B0507).copy(alpha = 0.94f),
    lcdFill = Color(0xFF170B0E).copy(alpha = 0.80f),
    borderHighlight = Color(0xFFFF8A8E),
    borderAccent = Color(0xFFED1C24),
    glowPrimary = Color(0xFFED1C24),
    statusActiveColor = Color(0xFFFF5C62),
    statusSyncingColor = Color(0xFFFF9498),
    statusBgTint = Color(0xFFED1C24).copy(alpha = 0.14f),
    statusBorderTint = Color(0xFFFF8A8E).copy(alpha = 0.30f),
    statusLabelConnected = Color(0xFFFFECEE),
    telemetryColor = Color(0xFFFCE7E9).copy(alpha = 0.78f),
    dividerColor = Color(0xFFFECDD3).copy(alpha = 0.11f),
    connectLabel = "Connect Trakt"
)

/**
 * Architectural Frosted-Glass Surface for the Simkl Integration Section.
 */
@Composable
private fun SimklSyncSectionCard(
    isConnected: Boolean,
    isValidating: Boolean,
    isSyncing: Boolean,
    capabilitySummary: String,
    statusConnectedLabel: String,
    telemetryText: String,
    syncError: String? = null,
    hazeState: dev.chrisbanes.haze.HazeState?,
    onConnectClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TrackerSyncSectionCard(
        palette = SimklCardPalette,
        wordmark = { SimklGradientWordmark(height = 19.dp) },
        isConnected = isConnected,
        isValidating = isValidating,
        isSyncing = isSyncing,
        capabilitySummary = capabilitySummary,
        statusConnectedLabel = statusConnectedLabel,
        telemetryText = telemetryText,
        syncError = syncError,
        hazeState = hazeState,
        onConnectClick = onConnectClick,
        onSyncNowClick = onSyncNowClick,
        onDisconnectClick = onDisconnectClick,
        modifier = modifier
    )
}

/**
 * Architectural Frosted-Glass Surface for the Trakt.tv Integration Section.
 */
@Composable
private fun TraktSyncSectionCard(
    isConnected: Boolean,
    isValidating: Boolean,
    isSyncing: Boolean,
    capabilitySummary: String,
    statusConnectedLabel: String,
    telemetryText: String,
    syncError: String? = null,
    hazeState: dev.chrisbanes.haze.HazeState?,
    onConnectClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TrackerSyncSectionCard(
        palette = TraktCardPalette,
        wordmark = { TraktBrandWordmark(emblemSize = 21.dp) },
        isConnected = isConnected,
        isValidating = isValidating,
        isSyncing = isSyncing,
        capabilitySummary = capabilitySummary,
        statusConnectedLabel = statusConnectedLabel,
        telemetryText = telemetryText,
        syncError = syncError,
        hazeState = hazeState,
        onConnectClick = onConnectClick,
        onSyncNowClick = onSyncNowClick,
        onDisconnectClick = onDisconnectClick,
        modifier = modifier
    )
}

/**
 * Shared frosted-glass tracker card for Simkl and Trakt.tv.
 * Keeps unlinked surfaces neutral and reserves brand color for active/syncing status.
 */
@Composable
private fun TrackerSyncSectionCard(
    palette: TrackerCardPalette,
    wordmark: @Composable () -> Unit,
    isConnected: Boolean,
    isValidating: Boolean,
    isSyncing: Boolean,
    capabilitySummary: String,
    statusConnectedLabel: String,
    telemetryText: String,
    syncError: String? = null,
    hazeState: dev.chrisbanes.haze.HazeState?,
    onConnectClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val haptic = LocalHapticFeedback.current
    val cardShape = ShapeL
    val isActiveSurface = isConnected || isSyncing

    val baseFill = if (isActiveSurface) {
        if (isAmoled) palette.amoledFill else palette.lcdFill
    } else {
        if (isAmoled) TavroColors.GlassFallbackAmoled else TavroColors.GlassFallbackDark
    }

    val specularBorderBrush = remember(isActiveSurface, palette) {
        if (isActiveSurface) {
            Brush.linearGradient(
                0.00f to palette.borderHighlight.copy(alpha = 0.34f),
                0.50f to Color.White.copy(alpha = 0.14f),
                1.00f to palette.borderAccent.copy(alpha = 0.20f)
            )
        } else {
            Brush.linearGradient(
                0.00f to Color.White.copy(alpha = 0.18f),
                1.00f to Color.White.copy(alpha = 0.08f)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(baseFill)
            .then(
                if (isActiveSurface) {
                    Modifier.drawBehind {
                        val glowRadius = size.width * 0.65f
                        drawRect(
                            brush = Brush.radialGradient(
                                0.00f to palette.glowPrimary.copy(alpha = 0.11f),
                                0.65f to palette.glowPrimary.copy(alpha = 0.02f),
                                1.00f to Color.Transparent,
                                center = Offset(size.width * 0.16f, size.height * 0.14f),
                                radius = glowRadius.coerceAtLeast(1f)
                            )
                        )
                    }
                } else {
                    Modifier
                }
            )
            .border(
                width = Dimens.HairlineWidth,
                brush = specularBorderBrush,
                shape = cardShape
            )
            .padding(Dimens.spacing20)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = Dimens.spacing12)
                ) {
                    wordmark()
                }

                val statusLabel = when {
                    isSyncing -> "Syncing"
                    isConnected -> statusConnectedLabel
                    else -> "Not linked"
                }

                Row(
                    modifier = Modifier
                        .widthIn(max = 172.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActiveSurface) palette.statusBgTint else Color.White.copy(alpha = 0.05f)
                        )
                        .border(
                            width = SettingsTokens.HairlineWidth,
                            color = if (isActiveSurface) palette.statusBorderTint else SettingsTokens.HairlineBorder,
                            shape = CircleShape
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when {
                        isSyncing -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                color = palette.statusSyncingColor,
                                strokeWidth = 1.6.dp
                            )
                        }
                        isConnected -> {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.statusActiveColor)
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(6.5.dp)
                                    .border(
                                        width = 1.2.dp,
                                        color = Color.White.copy(alpha = 0.42f),
                                        shape = CircleShape
                                    )
                            )
                        }
                    }

                    Text(
                        text = statusLabel,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            color = if (isActiveSurface) {
                                palette.statusLabelConnected
                            } else {
                                Color.White.copy(alpha = 0.62f)
                            }
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isConnected) {
                    Text(
                        text = capabilitySummary,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = Color.White.copy(alpha = 0.84f)
                        )
                    )
                    Text(
                        text = telemetryText,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                            color = Color.White.copy(alpha = 0.54f)
                        )
                    )
                } else {
                    Text(
                        text = telemetryText,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.sp,
                            lineHeight = 18.5.sp,
                            fontFeatureSettings = "tnum",
                            color = palette.telemetryColor
                        )
                    )
                    if (!syncError.isNullOrBlank()) {
                        Text(
                            text = syncError,
                            style = AppTypography.labelMedium.copy(
                                color = TavroColors.DestructiveText
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = capabilitySummary,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp,
                            color = Color.White.copy(alpha = 0.46f)
                        )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SettingsTokens.HairlineWidth)
                    .background(
                        if (isActiveSurface) palette.dividerColor else SettingsTokens.HairlineDivider
                    )
            )

            if (!isConnected) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .settingsPressable(
                            enabled = !isValidating,
                            scaleDown = 0.97f,
                            onClick = {
                                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                onConnectClick()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.buttonHeight)
                            .clip(ShapeFull)
                            .background(Color.White, ShapeFull)
                            .padding(horizontal = Dimens.spacing16),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isValidating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(Dimens.iconS),
                                color = TavroColors.TextDark,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = palette.connectLabel,
                                style = AppGlassTypography.primaryButton,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .settingsPressable(
                                enabled = !isSyncing,
                                scaleDown = 0.97f,
                                onClick = onSyncNowClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.buttonHeight)
                                .clip(ShapeFull)
                                .background(Color.White, ShapeFull)
                                .padding(horizontal = Dimens.spacing16),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSyncing) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(Dimens.iconS),
                                        color = TavroColors.TextDark,
                                        strokeWidth = 1.8.dp
                                    )
                                    Text(
                                        text = "Syncing…",
                                        style = AppGlassTypography.primaryButton,
                                        maxLines = 1
                                    )
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = TavroColors.TextDark,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                    Text(
                                        text = "Sync now",
                                        style = AppGlassTypography.primaryButton,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .settingsPressable(
                                scaleDown = 0.97f,
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    onDisconnectClick()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.buttonHeight)
                                .clip(ShapeFull)
                                .background(TavroColors.SurfaceLow, ShapeFull)
                                .border(
                                    Dimens.HairlineWidth,
                                    TavroColors.HairlineBorder,
                                    ShapeFull
                                )
                                .padding(horizontal = Dimens.spacing16),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Disconnect",
                                style = AppGlassTypography.secondaryButton,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
