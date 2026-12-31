// Expert BA round13 (sascio): player bottom-controls slice —
// PlayerBottomControls from :app PlayerControls.kt L1610-2289,
// extracted to commonMain. Base head 2729f09 (Big11: AW center/dock
// landed). AW held this as the next child batch; seams verified
// landed at head:
//  - PlayerScrubber (PlayerScrubberCommon, AS) + PlayerActionDock
//    (PlayerActionDockCommon, AW) — signatures match the app call
//    sites verbatim (dock non-null lambdas take the app's nullable
//    wrappers unchanged).
//  - R.string.* -> Res.string.* (9 keys in composeResources values,
//    verified: player_collapse_aspect_desc, player_aspect_ratio_desc,
//    player_aspect_{fit,fill,stretch}, player_speed,
//    player_decoder_desc %1$s, player_decoder_auto, player_live_badge).
//  - AspectRatioMode (PlayerCommon), VideoDecoderMode.label +
//    VideoDecoderSelectorPolicy (VideoDecoderMode.kt),
//    ServerSourceOption/VideoQualityOption (PlayerUiModels),
//    PlayerSidePanelType — same package, no import.
//  - coil3 AsyncImage (common precedent), Dot (MetaLine),
//    LucideIcons.{AspectRatio,Speed}, Accent/ImdbGold/AppFontFamily/
//    AppTypography.badge/ShapeXS/HairlineWidth/Dimens/TavroColors/
//    TavroMotionTokens/LocalReduceMotion/liquid-press/playerPressable/
//    videoOverlayGlass/PlayerTokens (all 12 used fields verified),
//    navigationBarsPadding + displayCutout insets (common precedent).
// Pure decisions -> PlayerBottomControlsLogic (metadata strip,
// aspect/speed pill labels, speed options, decoder SW/HW label),
// test-pinned. Unused-in-app params kept verbatim for call-site
// compat (hasNextEpisode, episodeTitle, season/episodeNumber,
// serverName, selectedServer, availableServers, onSelectServer,
// onLockScreen, onNextEpisode — AS/AW precedent).
// No android/media3/LocalContext. Unwired. Compile UNVERIFIED;
// CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tavro.ui.components.Dot
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.Accent
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.ImdbGold
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.ShapeXS
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.rememberLiquidPressState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.player_aspect_fill
import tavro.generated.resources.player_aspect_fit
import tavro.generated.resources.player_aspect_ratio_desc
import tavro.generated.resources.player_aspect_stretch
import tavro.generated.resources.player_collapse_aspect_desc
import tavro.generated.resources.player_decoder_auto
import tavro.generated.resources.player_decoder_desc
import tavro.generated.resources.player_live_badge
import tavro.generated.resources.player_speed

@Composable
fun PlayerBottomControls(
    visible: Boolean,
    isScrubbing: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    scrubPositionMs: Long,
    playbackSpeed: Float,
    isTvSeries: Boolean,
    isLiveStream: Boolean = false,
    hasNextEpisode: Boolean,
    mediaTitle: String = "",
    episodeTitle: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    serverName: String? = null,
    logoUrl: String? = null,
    genres: List<String> = emptyList(),
    rating: String? = null,
    contentRating: String? = null,
    showRemainingTime: Boolean = true,
    aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    videoDecoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
    activeVideoDecoderName: String? = null,
    selectedServer: ServerSourceOption? = null,
    selectedQuality: VideoQualityOption? = null,
    availableServers: List<ServerSourceOption> = emptyList(),
    activeSidePanel: PlayerSidePanelType = PlayerSidePanelType.NONE,
    isEpisodeSelectorOpen: Boolean = false,
    sleepTimerRemainingSeconds: Int? = null,
    onToggleRemainingTime: () -> Unit = {},
    onScrubStart: (positionMs: Long) -> Unit,
    onScrubProgress: (positionMs: Long) -> Unit,
    onScrubEnd: (positionMs: Long) -> Unit,
    onOpenEpisodes: (() -> Unit)? = null,
    onOpenSources: (() -> Unit)? = null,
    onSelectServer: ((ServerSourceOption) -> Unit)? = null,
    onOpenSpeed: () -> Unit,
    onOpenAudioSubtitles: () -> Unit,
    onOpenQuality: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onOpenSubtitles: (() -> Unit)? = null,
    onOpenExternalPlayer: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    onOpenCast: (() -> Unit)? = null,
    onCycleAspectRatio: (() -> Unit)? = null,
    onSelectAspectRatio: ((AspectRatioMode) -> Unit)? = null,
    onSelectVideoDecoderMode: ((VideoDecoderMode) -> Unit)? = null,
    onSelectSpeed: ((Float) -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onNextEpisode: () -> Unit,
    subtitlesActive: Boolean = false,
    hideRightQuickPills: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current

    var isSpeedExpanded by remember { mutableStateOf(false) }
    var isAspectExpanded by remember { mutableStateOf(false) }
    var isDecoderExpanded by remember { mutableStateOf(false) }

    val enterTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideInVertically(
                initialOffsetY = { slidePx },
                animationSpec = tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)
            ) + fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut))
        }
    }

    val exitTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideOutVertically(
                targetOffsetY = { slidePx },
                animationSpec = tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)
            ) + fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn))
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(start = Dimens.spacing24, end = Dimens.spacing24, top = Dimens.spacing2, bottom = 0.dp)
        ) {
            val bottomScrubAlpha by animateFloatAsState(
                targetValue = if (isScrubbing) 0.04f else 1f,
                animationSpec = if (reduceMotion) snap() else tween(150),
                label = "bottomMetadataScrubAlpha"
            )

            // Compact single-line strip above timeline: minimal metadata on left, Fit & Speed on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
                    .padding(horizontal = Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val metadata = playerBottomMetadata(
                    rating = rating,
                    contentRating = contentRating,
                    genres = genres,
                    logoUrl = logoUrl
                )
                val hasRating = metadata.hasRating
                val hasContentRating = metadata.hasContentRating
                val topGenres = metadata.topGenres
                val hasGenres = metadata.hasGenres
                val hasLogo = metadata.hasLogo

                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = Dimens.spacing12)
                        .graphicsLayer { alpha = bottomScrubAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    if (hasLogo) {
                        AsyncImage(
                            model = logoUrl,
                            contentDescription = mediaTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .heightIn(min = 18.dp, max = 26.dp)
                                .widthIn(max = 132.dp),
                            alignment = Alignment.CenterStart
                        )
                    }

                    if (hasContentRating) {
                        Box(
                            modifier = Modifier
                                .clip(ShapeXS)
                                .border(HairlineWidth, Color.White.copy(alpha = 0.36f), ShapeXS)
                                .background(TavroColors.SurfacePressed)
                                .padding(horizontal = 6.dp, vertical = Dimens.spacing2)
                        ) {
                            Text(
                                text = contentRating!!,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = Color.White,
                                    shadow = PlayerTokens.VideoTextShadow
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (hasRating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = ImdbGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = rating!!,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = TavroColors.TextWhite96,
                                    shadow = PlayerTokens.VideoTextShadow
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (!hasLogo && hasGenres) {
                        if (hasContentRating || hasRating) {
                            Dot()
                        }
                        Text(
                            text = topGenres.joinToString(", "),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                color = TavroColors.TextWhite82,
                                shadow = PlayerTokens.VideoTextShadow
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !hideRightQuickPills,
                    enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else 160)),
                    exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else 120))
                ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Dimens.spacing4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    // Quick Aspect Ratio Expandable Accordion
                    val aspectLabel = playerAspectPillLabel(aspectRatioMode)
                    val aspectPressState = rememberLiquidPressState()
                    val aspectPressProgress = animateLiquidPressProgress(
                        isPressed = aspectPressState.isPressed,
                        enabled = !isAspectExpanded
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .then(
                                if (isAspectExpanded) Modifier
                                else Modifier.playerPressable(
                                    pressState = aspectPressState,
                                    role = Role.Button,
                                    onClickLabel = "Aspect Ratio: $aspectLabel",
                                    onClick = {
                                        if (onSelectAspectRatio != null) {
                                            isSpeedExpanded = false
                                            isDecoderExpanded = false
                                            isAspectExpanded = true
                                        } else {
                                            onCycleAspectRatio?.invoke()
                                        }
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusPill,
                                    pressState = if (isAspectExpanded) null else aspectPressState,
                                    pressProgress = if (isAspectExpanded) 0f else aspectPressProgress
                                )
                                .then(
                                    if (reduceMotion) Modifier
                                    else Modifier.animateContentSize(tween(durationMillis = 200, easing = PlayerTokens.EaseOut))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isAspectExpanded) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing4),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing24)
                                            .playerPressable(
                                                liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                                                role = Role.Button,
                                                onClickLabel = stringResource(Res.string.player_collapse_aspect_desc)
                                            ) {
                                                isAspectExpanded = false
                                            }
                                            .clip(CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.AspectRatio,
                                            contentDescription = stringResource(Res.string.player_aspect_ratio_desc),
                                            tint = Color.White,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                    }
                                    val modes = listOf(
                                        AspectRatioMode.FIT to stringResource(Res.string.player_aspect_fit),
                                        AspectRatioMode.ZOOM to stringResource(Res.string.player_aspect_fill),
                                        AspectRatioMode.FIXED_16_9 to "16:9",
                                        AspectRatioMode.STRETCH to stringResource(Res.string.player_aspect_stretch)
                                    )
                                    modes.forEach { (mode, label) ->
                                        val isSelected = aspectRatioMode == mode
                                        Box(
                                            modifier = Modifier
                                                .height(Dimens.spacing24)
                                                .playerPressable(
                                                    isWhiteElement = isSelected,
                                                    role = Role.Button,
                                                    onClickLabel = label
                                                ) {
                                                    onSelectAspectRatio?.invoke(mode) ?: onCycleAspectRatio?.invoke()
                                                    isAspectExpanded = false
                                                }
                                                .clip(PlayerTokens.RadiusPill)
                                                .background(if (isSelected) Color.White else Color.Transparent)
                                                .padding(horizontal = Dimens.spacing8),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) PlayerTokens.LabelDark else TavroColors.TextWhite82,
                                                style = PlayerTokens.PillText.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.AspectRatio,
                                        contentDescription = stringResource(Res.string.player_aspect_ratio_desc),
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                                    Text(
                                        text = aspectLabel,
                                        color = Color.White,
                                        style = PlayerTokens.PillText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Quick Speed Expandable Accordion
                    val speedLabel = playerSpeedPillLabel(playbackSpeed) ?: stringResource(Res.string.player_speed)
                    val speedPressState = rememberLiquidPressState()
                    val speedPressProgress = animateLiquidPressProgress(
                        isPressed = speedPressState.isPressed,
                        enabled = !isSpeedExpanded
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .then(
                                if (isSpeedExpanded) Modifier
                                else Modifier.playerPressable(
                                    pressState = speedPressState,
                                    role = Role.Button,
                                    onClickLabel = "Speed",
                                    onClick = {
                                        if (onSelectSpeed != null) {
                                            isAspectExpanded = false
                                            isDecoderExpanded = false
                                            isSpeedExpanded = true
                                        } else {
                                            onOpenSpeed()
                                        }
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusPill,
                                    pressState = if (isSpeedExpanded) null else speedPressState,
                                    pressProgress = if (isSpeedExpanded) 0f else speedPressProgress
                                )
                                .then(
                                    if (reduceMotion) Modifier
                                    else Modifier.animateContentSize(tween(durationMillis = 200, easing = PlayerTokens.EaseOut))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSpeedExpanded) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing4),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing24)
                                            .playerPressable(
                                                liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                                                role = Role.Button,
                                                onClickLabel = "Collapse Speed"
                                            ) {
                                                isSpeedExpanded = false
                                            }
                                            .clip(CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.Speed,
                                            contentDescription = stringResource(Res.string.player_speed),
                                            tint = Color.White,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                    }
                                    val speeds = PlayerSpeedOptions
                                    speeds.forEach { spd ->
                                        val isSelected = playbackSpeed == spd
                                        val label = playerSpeedOptionLabel(spd)
                                        Box(
                                            modifier = Modifier
                                                .height(Dimens.spacing24)
                                                .playerPressable(
                                                    isWhiteElement = isSelected,
                                                    role = Role.Button,
                                                    onClickLabel = label
                                                ) {
                                                    onSelectSpeed?.invoke(spd) ?: onOpenSpeed()
                                                    isSpeedExpanded = false
                                                }
                                                .clip(PlayerTokens.RadiusPill)
                                                .background(if (isSelected) Color.White else Color.Transparent)
                                                .padding(horizontal = Dimens.spacing8),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) PlayerTokens.LabelDark else TavroColors.TextWhite82,
                                                style = PlayerTokens.PillText,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Speed,
                                        contentDescription = stringResource(Res.string.player_speed),
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                                    Text(
                                        text = speedLabel,
                                        color = Color.White,
                                        style = PlayerTokens.PillText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Quick HW / SW Video Decoder Expandable Accordion
                    if (onSelectVideoDecoderMode != null) {
                        val isRunningSoftware = playerDecoderIsRunningSoftware(
                            videoDecoderMode,
                            activeVideoDecoderName
                        )
                        val decoderCollapsedLabel = playerDecoderCollapsedLabel(
                            videoDecoderMode,
                            isRunningSoftware
                        )
                        val decoderPressState = rememberLiquidPressState()
                        val decoderPressProgress = animateLiquidPressProgress(
                            isPressed = decoderPressState.isPressed,
                            enabled = !isDecoderExpanded
                        )
                        val decoderClickDesc = stringResource(Res.string.player_decoder_desc, decoderCollapsedLabel)
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .then(
                                    if (isDecoderExpanded) Modifier
                                    else Modifier.playerPressable(
                                        pressState = decoderPressState,
                                        role = Role.Button,
                                        onClickLabel = decoderClickDesc,
                                        onClick = {
                                            isAspectExpanded = false
                                            isSpeedExpanded = false
                                            isDecoderExpanded = true
                                        }
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(30.dp)
                                    .videoOverlayGlass(
                                        shape = PlayerTokens.RadiusPill,
                                        pressState = if (isDecoderExpanded) null else decoderPressState,
                                        pressProgress = if (isDecoderExpanded) 0f else decoderPressProgress
                                    )
                                    .then(
                                        if (reduceMotion) Modifier
                                        else Modifier.animateContentSize(tween(durationMillis = 200, easing = PlayerTokens.EaseOut))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDecoderExpanded) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = Dimens.spacing4),
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                                    ) {
                                        val decoderModes = listOf(
                                            VideoDecoderMode.AUTO to stringResource(Res.string.player_decoder_auto),
                                            VideoDecoderMode.HARDWARE to "HW",
                                            VideoDecoderMode.SOFTWARE to "SW"
                                        )
                                        decoderModes.forEach { (mode, label) ->
                                            val isSelected = videoDecoderMode == mode
                                            Box(
                                                modifier = Modifier
                                                    .height(Dimens.spacing24)
                                                    .playerPressable(
                                                        isWhiteElement = isSelected,
                                                        role = Role.Button,
                                                        onClickLabel = mode.label
                                                    ) {
                                                        onSelectVideoDecoderMode(mode)
                                                        isDecoderExpanded = false
                                                    }
                                                    .clip(PlayerTokens.RadiusPill)
                                                    .background(if (isSelected) Color.White else Color.Transparent)
                                                    .padding(horizontal = Dimens.spacing8),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (isSelected) PlayerTokens.LabelDark else TavroColors.TextWhite82,
                                                    style = PlayerTokens.PillText.copy(
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                    ),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                    ) {
                                        if (isRunningSoftware) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                        Text(
                                            text = decoderCollapsedLabel,
                                            color = Color.White,
                                            style = PlayerTokens.PillText,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
            Spacer(modifier = Modifier.height(Dimens.spacing2))

            // Timeline / Live Indicator
            if (isLiveStream) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PlayerTokens.TouchTargetMin),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(PlayerTokens.RadiusPill)
                            .background(Accent.copy(alpha = 0.20f))
                            .border(Dimens.StrokeWidth, Accent.copy(alpha = 0.60f), PlayerTokens.RadiusPill)
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.spacing8)
                                    .clip(CircleShape)
                                    .background(Accent)
                            )
                            Spacer(modifier = Modifier.width(Dimens.spacing8))
                            Text(
                                text = stringResource(Res.string.player_live_badge),
                                color = Color.White,
                                style = AppTypography.badge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                PlayerScrubber(
                    currentPositionMs = currentPositionMs,
                    durationMs = durationMs,
                    bufferedPositionMs = bufferedPositionMs,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    showRemainingTime = showRemainingTime,
                    onToggleRemainingTime = onToggleRemainingTime,
                    onScrubStart = onScrubStart,
                    onScrubProgress = onScrubProgress,
                    onScrubEnd = onScrubEnd,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(1.dp))

            // Action Dock
            PlayerActionDock(
                isTvSeries = isTvSeries,
                activeSidePanel = activeSidePanel,
                isEpisodeSelectorOpen = isEpisodeSelectorOpen,
                onOpenEpisodes = { onOpenEpisodes?.invoke() },
                onOpenSources = { onOpenSources?.invoke() },
                onOpenQuality = onOpenQuality,
                selectedQuality = selectedQuality,
                onOpenAudio = { onOpenAudio?.invoke() ?: onOpenAudioSubtitles() },
                onOpenSubtitles = { onOpenSubtitles?.invoke() ?: onOpenAudioSubtitles() },
                onOpenTuning = onOpenSettings,
                onOpenPip = onEnterPip,
                onOpenCast = onOpenCast,
                onOpenExternalPlayer = onOpenExternalPlayer,
                sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                subtitlesActive = subtitlesActive,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Screen Unlock Circle (48dp Video-Overlay Glass circle).
 */
