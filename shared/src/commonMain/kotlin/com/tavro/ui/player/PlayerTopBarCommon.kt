// Expert AS round11 (sascio): player scrubber/topbar slice, part 1 —
// PlayerTopBar from :app PlayerControls.kt L225-545, extracted to
// commonMain. Base head 23486ba (Big9: AO controls/gestures landed).
// AO held this as a K7 child batch pending R.string/tvFocusable/
// liquid-press seams — all three have since landed in shared:
//  - R.string.* -> Res.string.* (same keys already in
//    commonMain/composeResources values + 7 locales, verified at head)
//  - R.drawable.ic_player_{pip,cast,lock,unlock} -> Res.drawable.*
//    (drawables already in commonMain/composeResources)
//  - tvFocusable (ui.components.TvFocus), rememberLiquidPressState /
//    animateLiquidPressProgress (ui.theme), playerPressable /
//    videoOverlayGlass / PlayerTokens (PlayerTokensCommon),
//    ServerSourceOption (PlayerUiModels) — all landed, verbatim use.
// Only change besides resource seam: subtitle meta-parts builder moved
// to pure playerTopBarSubtitleLine (PlayerControlsLogic, test-pinned,
// semantics identical incl. dedupe + " — " join). Unused-in-body params
// (isEpisodeSelectorOpen, onServerClick, onToggleEpisodeSelector,
// onAudioSubtitlesClick, onOverflowClick) kept verbatim for call-site
// compatibility — app body ignores them too.
// Held: PlayerCenterCluster/ActionDock/BottomControls/UnlockCircle/
// PinchAspectBadge/ResumeNoticeSnackbar (own child batches), P2P badge.
// No LocalContext/media3/android. Delegates read-only `by` (getValue).
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.Accent
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.rememberLiquidPressState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.ic_player_cast
import tavro.generated.resources.ic_player_lock
import tavro.generated.resources.ic_player_pip
import tavro.generated.resources.ic_player_unlock
import tavro.generated.resources.onboarding_back
import tavro.generated.resources.player_cast_external_desc
import tavro.generated.resources.player_live_badge
import tavro.generated.resources.player_lock_desc
import tavro.generated.resources.player_offline_badge
import tavro.generated.resources.player_offline_desc
import tavro.generated.resources.player_pip_desc
import tavro.generated.resources.player_unlock_desc

@Composable
fun PlayerTopBar(
    visible: Boolean,
    isScrubbing: Boolean,
    title: String,
    subtitle: String?,
    isTvSeries: Boolean,
    isLiveStream: Boolean = false,
    seasonNumber: Int?,
    episodeNumber: Int?,
    isEpisodeSelectorOpen: Boolean = false,
    isOfflinePlayback: Boolean = false,
    selectedServer: ServerSourceOption? = null,
    isScreenLocked: Boolean = false,
    onToggleLock: (() -> Unit)? = null,
    onServerClick: () -> Unit = {},
    onToggleEpisodeSelector: () -> Unit = {},
    onAudioSubtitlesClick: () -> Unit = {},
    onCastClick: () -> Unit = {},
    onOverflowClick: () -> Unit = {},
    isPipSupported: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val scrubAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 0.04f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(150),
        label = "topBarScrubAlpha"
    )

    val enterTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideInVertically(
                initialOffsetY = { -slidePx },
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
                targetOffsetY = { -slidePx },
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing12)
                .graphicsLayer { alpha = scrubAlpha },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Back button (44dp visual glass circle inside 48dp hit target)
            val backPressState = rememberLiquidPressState()
            val backPressProgress = animateLiquidPressProgress(backPressState.isPressed)
            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .playerPressable(
                        pressState = backPressState,
                        liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                        role = Role.Button,
                        onClickLabel = "Back",
                        onClick = onBack
                    )
                    .tvFocusable(shape = PlayerTokens.RadiusCircle),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeHeaderButton)
                        .videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = backPressState,
                            pressProgress = backPressProgress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(Res.string.onboarding_back),
                        tint = Color.White,
                        modifier = Modifier.size(PlayerTokens.IconBackArrow)
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            // Title block (15 sp medium, 12 sp subtitle)
            Column(
                modifier = Modifier.weight(1f, fill = true)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = PlayerTokens.HeaderTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isLiveStream) {
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Box(
                            modifier = Modifier
                                .clip(PlayerTokens.RadiusPill)
                                .background(Accent)
                                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                        ) {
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

                // Subtitle: S1 E4 / episode title / server / quality
                // (pure builder in PlayerControlsLogic, test-pinned)
                val subtitleLine = playerTopBarSubtitleLine(
                    isTvSeries = isTvSeries,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    subtitle = subtitle,
                    serverName = selectedServer?.serverName,
                    resolutionLabel = selectedServer?.resolutionLabel
                )
                if (subtitleLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing2))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subtitleLine,
                            style = PlayerTokens.HeaderSubtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isOfflinePlayback) {
                            Spacer(modifier = Modifier.width(Dimens.spacing8))
                            Box(
                                modifier = Modifier
                                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.DownloadDone,
                                        contentDescription = stringResource(Res.string.player_offline_desc),
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconXS)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                                    Text(
                                        text = stringResource(Res.string.player_offline_badge),
                                        style = PlayerTokens.TooltipLabel,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            // Right: Row of 44dp circular Video-Overlay Glass buttons inside 48dp hit targets
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                if (isPipSupported && onEnterPip != null) {
                    val pipPressState = rememberLiquidPressState()
                    val pipPressProgress = animateLiquidPressProgress(pipPressState.isPressed)
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .playerPressable(
                                pressState = pipPressState,
                                liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                                role = Role.Button,
                                onClickLabel = "Picture in Picture",
                                onClick = onEnterPip
                            )
                            .tvFocusable(shape = PlayerTokens.RadiusCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(PlayerTokens.SizeHeaderButton)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = pipPressState,
                                    pressProgress = pipPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_player_pip),
                                contentDescription = stringResource(Res.string.player_pip_desc),
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconHeader)
                            )
                        }
                    }
                }

                val castPressState = rememberLiquidPressState()
                val castPressProgress = animateLiquidPressProgress(castPressState.isPressed)
                val castExternalDesc = stringResource(Res.string.player_cast_external_desc)
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .playerPressable(
                            pressState = castPressState,
                            liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                            role = Role.Button,
                            onClickLabel = castExternalDesc,
                            onClick = onCastClick
                        )
                        .tvFocusable(shape = PlayerTokens.RadiusCircle),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(PlayerTokens.SizeHeaderButton)
                            .videoOverlayGlass(
                                shape = PlayerTokens.RadiusCircle,
                                pressState = castPressState,
                                pressProgress = castPressProgress
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_player_cast),
                            contentDescription = castExternalDesc,
                            tint = Color.White,
                            modifier = Modifier.size(PlayerTokens.IconHeader)
                        )
                    }
                }

                if (onToggleLock != null) {
                    val lockPressState = rememberLiquidPressState()
                    val lockPressProgress = animateLiquidPressProgress(lockPressState.isPressed)
                    val lockToggleDesc = stringResource(
                        if (isScreenLocked) Res.string.player_unlock_desc else Res.string.player_lock_desc
                    )
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .playerPressable(
                                pressState = lockPressState,
                                liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                                role = Role.Button,
                                onClickLabel = lockToggleDesc,
                                onClick = onToggleLock
                            )
                            .tvFocusable(shape = PlayerTokens.RadiusCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(PlayerTokens.SizeHeaderButton)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = lockPressState,
                                    pressProgress = lockPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isScreenLocked) Res.drawable.ic_player_unlock else Res.drawable.ic_player_lock
                                ),
                                contentDescription = lockToggleDesc,
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconHeader)
                            )
                        }
                    }
                }
            }
        }
    }
}
