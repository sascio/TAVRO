// Expert AW round12 (sascio): player center/dock slice, part 1 —
// PlayerCenterCluster + SeekIntervalButton from :app PlayerControls.kt
// L554-893, extracted to commonMain. Base head e1fc8f2 (Big10: AS
// topbar/scrubber landed). AS held this as a K7 child batch; seams now
// verified landed at head:
//  - R.string.* -> Res.string.* (player_prev/next_episode_desc,
//    library_action_pause, details_play, player_forward/rewind_seconds_desc
//    %1$d — keys in commonMain/composeResources values, verified)
//  - LocalConfiguration.screenHeightDp>screenWidthDp ->
//    rememberWindowDimensions().heightDp>widthDp (landed expect,
//    SeasonSheet/CreatePlaylistDialog rebind pattern; Dp compare)
//  - tvFocusable, liquid-press, playerPressable/videoOverlayGlass/
//    PlayerTokens, LucideIcons.Play/Pause, BufferingSpinnerArc (AO,
//    PlayerControlsCommon), LocalReduceMotion — all landed, verbatim.
// Only structural change: P2pSwarmTelemetryBadge branch (held: p2p
// speed formatter not in shared) becomes the [below] slot, exactly the
// AO BufferingSpinner precedent — invoked only while the buffering
// spinner shows, slot owns its 16dp gap + P2P condition. The isP2p/
// p2p* params are therefore dropped; onTryAnotherSource kept verbatim
// (unused in app body too, AS call-site-compat precedent).
// Gap/episode-nav/seek-bucket decisions -> PlayerCenterDockLogic
// (test-pinned, semantics identical). No android/media3/LocalContext.
// Delegates: read-only `by` (getValue) + `var by remember` (setValue).
// Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Forward30
import androidx.compose.material.icons.outlined.Forward5
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Replay30
import androidx.compose.material.icons.outlined.Replay5
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.animateLiquidPressProgress
import com.tavro.ui.theme.rememberLiquidPressState
import com.tavro.ui.theme.rememberWindowDimensions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.details_play
import tavro.generated.resources.library_action_pause
import tavro.generated.resources.player_forward_seconds_desc
import tavro.generated.resources.player_next_episode_desc
import tavro.generated.resources.player_prev_episode_desc
import tavro.generated.resources.player_rewind_seconds_desc

@Composable
fun PlayerCenterCluster(
    visible: Boolean,
    isScrubbing: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    isBuffering: Boolean,
    seekIntervalSeconds: Int,
    isLiveStream: Boolean = false,
    hasPreviousEpisode: Boolean = false,
    hasNextEpisode: Boolean = false,
    onPreviousEpisode: () -> Unit = {},
    onNextEpisode: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekRelative: (deltaMs: Long) -> Unit,
    onTryAnotherSource: (() -> Unit)? = null,
    playPauseFocusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    modifier: Modifier = Modifier,
    below: @Composable () -> Unit = {}
) {
    val windowDimensions = rememberWindowDimensions()
    val isPortrait = windowDimensions.heightDp > windowDimensions.widthDp
    val isSpinning = isLoading || isBuffering
    val reduceMotion = LocalReduceMotion.current

    val playSize = if (isPortrait) PlayerTokens.SizePlayPausePortrait else PlayerTokens.SizePlayPauseLandscape
    val sideSize = if (isPortrait) PlayerTokens.SizeSeekButtonPortrait else PlayerTokens.SizeSeekButtonLandscape
    val episodeNavSize = if (isPortrait) PlayerTokens.SizeEpisodeNavPortrait else PlayerTokens.SizeEpisodeNavLandscape
    val hasEpisodeNav = playerCenterHasEpisodeNav(isLiveStream, hasPreviousEpisode, hasNextEpisode)
    val gap = playerCenterGapDp(isPortrait, hasEpisodeNav).dp
    val epNavGap = playerCenterEpisodeNavGapDp(isPortrait).dp

    val scrubAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 0.04f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(150),
        label = "centerScrubAlpha"
    )

    // Delay showing buffering spinner by 300 ms to prevent flashing on sub-second stalls
    var showBufferingSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(isSpinning) {
        if (isSpinning) {
            delay(PlayerTokens.BufferingDelayMs)
            showBufferingSpinner = true
        } else {
            showBufferingSpinner = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize()
                .graphicsLayer { alpha = scrubAlpha },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                if (!isLiveStream) {
                    if (hasPreviousEpisode) {
                        val prevPressState = rememberLiquidPressState()
                        val prevPressProgress = animateLiquidPressProgress(prevPressState.isPressed, enabled = !isSpinning)
                        val prevEpDesc = stringResource(Res.string.player_prev_episode_desc)
                        val prevAlpha by animateFloatAsState(
                            targetValue = if (isSpinning) 0.40f else 0.85f,
                            animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.ReduceMotionFadeInMs),
                            label = "prevEpAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(episodeNavSize)
                                .graphicsLayer { alpha = prevAlpha }
                                .playerPressable(
                                    enabled = !isSpinning,
                                    pressState = prevPressState,
                                    liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                                    role = Role.Button,
                                    onClickLabel = prevEpDesc,
                                    onClick = onPreviousEpisode
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusCircle)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = prevPressState,
                                    pressProgress = prevPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SkipPrevious,
                                contentDescription = prevEpDesc,
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconEpisodeNav)
                            )
                        }
                        Spacer(modifier = Modifier.width(epNavGap))
                    } else if (hasNextEpisode) {
                        Spacer(modifier = Modifier.size(episodeNavSize))
                        Spacer(modifier = Modifier.width(epNavGap))
                    }

                    // Rewind 10 seconds button (56 dp circle, rotates 20 deg on tap)
                    SeekIntervalButton(
                        isForward = false,
                        size = sideSize,
                        intervalSeconds = seekIntervalSeconds,
                        dimmed = isSpinning,
                        onClick = { onSeekRelative(-seekIntervalSeconds * 1000L) }
                    )
                    Spacer(modifier = Modifier.width(gap))
                }

                // Play / Pause / Buffering Primary Button
                Box(
                    modifier = Modifier.size(playSize),
                    contentAlignment = Alignment.Center
                ) {
                    // Faint outer ring while buffering (76 dp, white 14%, 1 dp)
                    if (showBufferingSpinner) {
                        Box(
                            modifier = Modifier
                                .size(playSize)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        )
                    }

                    // Solid White Play/Pause Circle (THE ONLY solid white element)
                    val playPauseLabel = stringResource(
                        if (isPlaying) Res.string.library_action_pause else Res.string.details_play
                    )
                    Box(
                        modifier = Modifier
                            .size(playSize)
                            .playerPressable(
                                enabled = !showBufferingSpinner,
                                isWhiteElement = true,
                                role = Role.Button,
                                onClickLabel = playPauseLabel,
                                onClick = onTogglePlayPause
                            )
                            .tvFocusable(shape = CircleShape)
                            .then(if (playPauseFocusRequester != null) Modifier.focusRequester(playPauseFocusRequester) else Modifier)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        if (showBufferingSpinner) {
                            // Thin spinner: 2.5 dp stroke, 36 dp arc, linear 1.1s rotation
                            BufferingSpinnerArc()
                        } else {
                            // Play/Pause crossfade (160 ms with 90%->100% scale on incoming icon)
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (fadeIn(tween(PlayerTokens.PlayPauseCrossfadeMs)) + scaleIn(tween(PlayerTokens.PlayPauseCrossfadeMs), initialScale = 0.90f))
                                        .togetherWith(fadeOut(tween(PlayerTokens.PlayPauseCrossfadeMs)))
                                },
                                label = "PlayPauseMorph"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) LucideIcons.Pause else LucideIcons.Play,
                                    contentDescription = stringResource(
                                        if (playing) Res.string.library_action_pause else Res.string.details_play
                                    ),
                                    tint = PlayerTokens.LabelDark,
                                    modifier = Modifier.size(PlayerTokens.IconPlayPause)
                                )
                            }
                        }
                    }
                }

                if (!isLiveStream) {
                    Spacer(modifier = Modifier.width(gap))
                    // Forward 10 seconds button (56 dp circle, rotates 20 deg on tap)
                    SeekIntervalButton(
                        isForward = true,
                        size = sideSize,
                        intervalSeconds = seekIntervalSeconds,
                        dimmed = isSpinning,
                        onClick = { onSeekRelative(seekIntervalSeconds * 1000L) }
                    )

                    if (hasNextEpisode) {
                        Spacer(modifier = Modifier.width(epNavGap))
                        val nextPressState = rememberLiquidPressState()
                        val nextPressProgress = animateLiquidPressProgress(nextPressState.isPressed, enabled = !isSpinning)
                        val nextEpDesc = stringResource(Res.string.player_next_episode_desc)
                        val nextAlpha by animateFloatAsState(
                            targetValue = if (isSpinning) 0.40f else 0.85f,
                            animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.ReduceMotionFadeInMs),
                            label = "nextEpAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(episodeNavSize)
                                .graphicsLayer { alpha = nextAlpha }
                                .playerPressable(
                                    enabled = !isSpinning,
                                    pressState = nextPressState,
                                    liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                                    role = Role.Button,
                                    onClickLabel = nextEpDesc,
                                    onClick = onNextEpisode
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusCircle)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = nextPressState,
                                    pressProgress = nextPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SkipNext,
                                contentDescription = nextEpDesc,
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconEpisodeNav)
                            )
                        }
                    } else if (hasPreviousEpisode) {
                        Spacer(modifier = Modifier.width(epNavGap))
                        Spacer(modifier = Modifier.size(episodeNavSize))
                    }
                }
            }

            // :app put 16dp + P2pSwarmTelemetryBadge here only for P2P
            // while buffering; badge held (p2p formatter), slot owns gap.
            if (showBufferingSpinner) {
                below()
            }
            }
        }
    }
}

/**
 * 20-degree feedback rotation on seek button taps.
 */
@Composable
private fun SeekIntervalButton(
    isForward: Boolean,
    size: androidx.compose.ui.unit.Dp,
    intervalSeconds: Int,
    dimmed: Boolean,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    val reduceMotion = LocalReduceMotion.current

    val icon = when (playerSeekIntervalBucketSeconds(intervalSeconds)) {
        5 -> if (isForward) Icons.Outlined.Forward5 else Icons.Outlined.Replay5
        30 -> if (isForward) Icons.Outlined.Forward30 else Icons.Outlined.Replay30
        else -> if (isForward) Icons.Outlined.Forward10 else Icons.Outlined.Replay10
    }

    val alpha by animateFloatAsState(
        targetValue = if (dimmed) 0.40f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.BufferingFadeMs),
        label = "seekDimmedAlpha"
    )

    val labelText = stringResource(
        if (isForward) Res.string.player_forward_seconds_desc else Res.string.player_rewind_seconds_desc,
        intervalSeconds
    )
    val shortLabel = if (isForward) "Forward ${intervalSeconds}s" else "Rewind ${intervalSeconds}s"

    val seekPressState = rememberLiquidPressState()
    val seekPressProgress = animateLiquidPressProgress(seekPressState.isPressed, enabled = !dimmed)

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                clip = false
                this.alpha = alpha
            }
            .playerPressable(
                enabled = !dimmed,
                pressState = seekPressState,
                liquidSwellScale = TavroMotionTokens.LiquidButtonSwellScaleCircle,
                role = Role.Button,
                onClickLabel = labelText,
                onClick = {
                    if (!reduceMotion) {
                        scope.launch {
                            val targetDeg = if (isForward) PlayerTokens.SeekRotateDegrees else -PlayerTokens.SeekRotateDegrees
                            rotation.animateTo(targetDeg, tween(100, easing = PlayerTokens.EaseOut))
                            rotation.animateTo(0f, tween(100, easing = PlayerTokens.EaseIn))
                        }
                    }
                    onClick()
                }
            )
            .tvFocusable(shape = PlayerTokens.RadiusCircle)
            .videoOverlayGlass(
                shape = PlayerTokens.RadiusCircle,
                pressState = seekPressState,
                pressProgress = seekPressProgress
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = shortLabel,
            tint = Color.White,
            modifier = Modifier
                .size(PlayerTokens.IconSeekButton)
                .graphicsLayer { rotationZ = rotation.value }
        )
    }
}

/**
 * Thin buffering spinner (2.5 dp stroke, 36 dp arc, 1.1s linear rotation).
 */
