// Expert AW round12 (sascio): player center/dock slice, part 2 —
// PlayerActionDock + DockBareIcon from :app PlayerControls.kt
// L1246-1608, extracted to commonMain. Base head e1fc8f2 (Big10).
// AS held this as a K7 child batch; seams verified landed at head:
//  - R.string.* -> Res.string.* (10 dock keys in composeResources
//    values, verified); R.drawable.ic_player_{audio,subtitles,sources,
//    episodes,tuning,pip,external,cast} -> Res.drawable.* (drawables
//    in composeResources, verified)
//  - DockBareIcon iconRes: Int -> DrawableResource (CMP painterResource)
//  - resolveQualityIconAndLabel (:app PlayerTokens.kt, Pair<Int,String>,
//    java Locale) -> playerQualityIconAndLabel below, backed by pure
//    playerQualityBadge (PlayerCenterDockLogic, test-pinned against app
//    semantics incl. noise-token strip + take(8)); ic_quality_*
//    drawables already in composeResources. DUPLICATE-LOGIC WARNING:
//    app resolveQualityIconAndLabel/FullTitle stay canonical for :app
//    until the app-original delete decision; do not copy them again
//    from PR #77 — canonical common copy is this + the logic file.
//  - PlayerSidePanelType (PlayerSidePanelModels), VideoQualityOption
//    (PlayerUiModels), formatTimecode (AO), Popup/PopupProperties
//    (common, GlassOverlayHost precedent), tvFocusable/liquid-press/
//    playerPressable/videoOverlayGlass/PlayerTokens/Dimens/
//    TavroColors/HairlineWidth — all landed, verbatim use.
// sleepTimerRemainingSeconds kept verbatim (unused in app body too,
// AS call-site-compat precedent). Timecode math -> PlayerCenterDockLogic.
// No android/media3/LocalContext. Delegates: `var by remember`
// (getValue+setValue) + read-only chevron `by` (getValue).
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.rememberLiquidPressState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.ic_player_audio
import tavro.generated.resources.ic_player_cast
import tavro.generated.resources.ic_player_episodes
import tavro.generated.resources.ic_player_external
import tavro.generated.resources.ic_player_pip
import tavro.generated.resources.ic_player_sources
import tavro.generated.resources.ic_player_subtitles
import tavro.generated.resources.ic_player_tuning
import tavro.generated.resources.ic_quality_2k
import tavro.generated.resources.ic_quality_4k
import tavro.generated.resources.ic_quality_all
import tavro.generated.resources.ic_quality_fhd
import tavro.generated.resources.ic_quality_hd
import tavro.generated.resources.ic_quality_sd
import tavro.generated.resources.player_audio_tracks_desc
import tavro.generated.resources.player_cast_device_desc
import tavro.generated.resources.player_episodes
import tavro.generated.resources.player_info_desc
import tavro.generated.resources.player_open_external_desc
import tavro.generated.resources.player_pip_desc
import tavro.generated.resources.player_settings_desc
import tavro.generated.resources.player_stream_sources_desc
import tavro.generated.resources.player_subtitles_desc
import tavro.generated.resources.player_video_quality_desc

/**
 * Common twin of :app resolveQualityIconAndLabel (PlayerTokens.kt):
 * same tier/label decision (PlayerCenterDockLogic), icon as CMP
 * DrawableResource instead of an Android R id.
 */
private fun playerQualityIconAndLabel(
    quality: VideoQualityOption?
): Pair<DrawableResource, String> {
    val badge = playerQualityBadge(quality)
    val icon = when (badge.tier) {
        PlayerQualityTier.AUTO -> Res.drawable.ic_quality_all
        PlayerQualityTier.UHD_4K -> Res.drawable.ic_quality_4k
        PlayerQualityTier.QHD_2K -> Res.drawable.ic_quality_2k
        PlayerQualityTier.FHD_1080 -> Res.drawable.ic_quality_fhd
        PlayerQualityTier.HD_720 -> Res.drawable.ic_quality_hd
        PlayerQualityTier.SD_480 -> Res.drawable.ic_quality_sd
        PlayerQualityTier.OTHER -> Res.drawable.ic_quality_fhd
    }
    return icon to badge.label
}

@Composable
fun PlayerActionDock(
    isTvSeries: Boolean,
    activeSidePanel: PlayerSidePanelType,
    isEpisodeSelectorOpen: Boolean = false,
    onOpenEpisodes: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenAudio: () -> Unit = {},
    onOpenSubtitles: () -> Unit = {},
    onOpenAudioSubtitles: (() -> Unit)? = null,
    onOpenQuality: (() -> Unit)? = null,
    selectedQuality: VideoQualityOption? = null,
    onOpenTuning: () -> Unit,
    onOpenPip: (() -> Unit)? = null,
    onOpenCast: (() -> Unit)? = null,
    onOpenExternalPlayer: (() -> Unit)? = null,
    onOpenInfo: (() -> Unit)? = null,
    sleepTimerRemainingSeconds: Int? = null,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    subtitlesActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current

    // Chevron rotation 180 degrees via fluid rotational spring
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "dockChevronRotate"
    )

    // Timecode format: elapsed / total or elapsed / -remaining
    val dockTimecode = playerDockTimecode(currentPositionMs, durationMs)
    val effectiveDuration = dockTimecode.effectiveDurationMs
    val remainingMs = dockTimecode.remainingMs
    val hasHours = dockTimecode.hasHours

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerTokens.TouchTargetMin),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing2)
        ) {
            // 1. Audio Button
            DockBareIcon(
                iconRes = Res.drawable.ic_player_audio,
                contentDescription = stringResource(Res.string.player_audio_tracks_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.AUDIO,
                onClick = {
                    isExpanded = false
                    if (onOpenAudioSubtitles != null) onOpenAudioSubtitles() else onOpenAudio()
                }
            )

            // 2. Subtitles Button
            DockBareIcon(
                iconRes = Res.drawable.ic_player_subtitles,
                contentDescription = stringResource(Res.string.player_subtitles_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.SUBTITLES || subtitlesActive,
                onClick = {
                    isExpanded = false
                    if (onOpenAudioSubtitles != null) onOpenAudioSubtitles() else onOpenSubtitles()
                }
            )

            // Video Quality Button
            if (onOpenQuality != null) {
                val (qIcon, _) = playerQualityIconAndLabel(selectedQuality)
                DockBareIcon(
                    iconRes = qIcon,
                    contentDescription = stringResource(Res.string.player_video_quality_desc),
                    hasDot = activeSidePanel == PlayerSidePanelType.VIDEO_QUALITY,
                    onClick = {
                        isExpanded = false
                        onOpenQuality()
                    }
                )
            }

            // 3. Sources ("Stream") Button
            DockBareIcon(
                iconRes = Res.drawable.ic_player_sources,
                contentDescription = stringResource(Res.string.player_stream_sources_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.SOURCES,
                onClick = {
                    isExpanded = false
                    onOpenSources()
                }
            )

            // 4. Episodes (TV Series only, hidden for movies)
            if (isTvSeries) {
                DockBareIcon(
                    iconRes = Res.drawable.ic_player_episodes,
                    contentDescription = stringResource(Res.string.player_episodes),
                    hasDot = isEpisodeSelectorOpen,
                    onClick = {
                        isExpanded = false
                        onOpenEpisodes()
                    }
                )
            }

            // 5. Settings / Tuning
            DockBareIcon(
                iconRes = Res.drawable.ic_player_tuning,
                contentDescription = stringResource(Res.string.player_settings_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.SETTINGS ||
                        activeSidePanel == PlayerSidePanelType.SLEEP_TIMER,
                onClick = {
                    isExpanded = false
                    onOpenTuning()
                }
            )

            // Expanded items with crisp asymmetric animation
            AnimatedVisibility(
                visible = isExpanded,
                enter = if (reduceMotion) {
                    fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
                } else {
                    expandHorizontally(
                        animationSpec = tween(PlayerTokens.DockExpandDurationMs, easing = PlayerTokens.EaseOut)
                    ) + fadeIn(tween(PlayerTokens.DockExpandDurationMs, easing = PlayerTokens.EaseOut))
                },
                exit = if (reduceMotion) {
                    fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
                } else {
                    shrinkHorizontally(
                        animationSpec = tween(PlayerTokens.DockCollapseDurationMs, easing = PlayerTokens.EaseIn)
                    ) + fadeOut(tween(PlayerTokens.DockCollapseDurationMs, easing = PlayerTokens.EaseIn))
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = Dimens.spacing4)
                            .width(HairlineWidth)
                            .height(Dimens.spacing20)
                            .background(TavroColors.HairlineBorder)
                    )

                    if (onOpenPip != null) {
                        DockBareIcon(
                            iconRes = Res.drawable.ic_player_pip,
                            contentDescription = stringResource(Res.string.player_pip_desc),
                            hasDot = false,
                            onClick = onOpenPip
                        )
                    }

                    if (onOpenExternalPlayer != null) {
                        DockBareIcon(
                            iconRes = Res.drawable.ic_player_external,
                            contentDescription = stringResource(Res.string.player_open_external_desc),
                            hasDot = false,
                            onClick = onOpenExternalPlayer
                        )
                    }

                    if (onOpenCast != null) {
                        DockBareIcon(
                            iconRes = Res.drawable.ic_player_cast,
                            contentDescription = stringResource(Res.string.player_cast_device_desc),
                            hasDot = false,
                            onClick = onOpenCast
                        )
                    }

                    if (onOpenInfo != null) {
                        DockBareIcon(
                            icon = Icons.Outlined.Info,
                            contentDescription = stringResource(Res.string.player_info_desc),
                            hasDot = false,
                            onClick = onOpenInfo
                        )
                    }
                }
            }

            // Expander Chevron inside 32 dp Video-Overlay Glass circle in 48 dp touch target
            val expanderPressState = rememberLiquidPressState()
            val expanderPressProgress = animateLiquidPressProgress(expanderPressState.isPressed)
            Box(
                modifier = Modifier
                    .size(PlayerTokens.TouchTargetMin)
                    .playerPressable(
                        pressState = expanderPressState,
                        liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                        role = Role.Button,
                        onClickLabel = if (isExpanded) "Collapse dock" else "Expand dock",
                        onClick = { isExpanded = !isExpanded }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeExpanderCircle)
                        .videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = expanderPressState,
                            pressProgress = expanderPressProgress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(Dimens.iconM)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(Dimens.spacing8))

        // Pinned Timecode at right end of the dock row (13 sp regular tabular, 48dp touch height)
        Box(
            modifier = Modifier
                .heightIn(min = Dimens.minTouchTarget)
                .playerPressable(
                    role = Role.Button,
                    onClickLabel = "Toggle elapsed / remaining time",
                    onClick = { showRemainingTime = !showRemainingTime }
                ),
            contentAlignment = Alignment.CenterEnd
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = formatTimecode(currentPositionMs, forceHours = hasHours),
                    style = PlayerTokens.Timecode,
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
                Text(
                    text = " / ",
                    style = PlayerTokens.Timecode.copy(color = Color.White.copy(alpha = 0.50f)),
                    maxLines = 1
                )
                Text(
                    text = if (showRemainingTime) "-${formatTimecode(remainingMs, forceHours = hasHours)}" else formatTimecode(effectiveDuration, forceHours = hasHours),
                    style = PlayerTokens.Timecode,
                    textAlign = TextAlign.Start,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Bare Outline Dock Icon (48dp touch target, 22dp outline icon).
 * Shows a 4dp white dot underneath for active states.
 * Long press shows an unclipped Popup tooltip pill for 1.5s.
 */
@Composable
private fun DockBareIcon(
    icon: ImageVector? = null,
    iconRes: DrawableResource? = null,
    contentDescription: String,
    hasDot: Boolean = false,
    onClick: () -> Unit
) {
    var showTooltip by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .size(Dimens.minTouchTarget)
            .semantics {
                this.contentDescription = contentDescription
            }
            .playerPressable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onLongClick = {
                    showTooltip = true
                    scope.launch {
                        delay(1500L)
                        showTooltip = false
                    }
                },
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = contentDescription,
                    tint = Color.White,
                    modifier = Modifier.size(PlayerTokens.IconDock)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = Color.White,
                    modifier = Modifier.size(PlayerTokens.IconDock)
                )
            }

            if (hasDot) {
                Spacer(modifier = Modifier.height(Dimens.spacing2))
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeActiveDot)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }

        if (showTooltip) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, with(density) { (-40).dp.roundToPx() }),
                onDismissRequest = { showTooltip = false },
                properties = PopupProperties(focusable = false)
            ) {
                Box(
                    modifier = Modifier
                        .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                        .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4)
                ) {
                    Text(
                        text = contentDescription,
                        style = PlayerTokens.TooltipLabel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Modern Bottom Controls (Section 3.4 & 3.5).
