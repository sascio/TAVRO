// Expert BR round17 staging (sascio, 2026-12-31). Compile UNVERIFIED.
// Source: PR77 68c7dd0 PlaybackSettingsPage.kt whole-file, verbatim body
// except caller-resolved seam: playback VM seam (19 state flows) -> PlaybackSettingsUiState + 30 defaulted callbacks
// below. Defaults = VM initials; p2pStreamsEnabled VM was seeded from
// platform settings (default false here, caller binds real value) and
// maxSupportedBufferSizeMb was RAM-tier resolved (25/50/100; default
// 100 = top tier, caller binds device tier). Persisting/reset bundle
// stay caller-side. Do NOT take the playback VM file from PR77.
package com.tavro.ui.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.tavro.ui.player.subtitles.AnimatedCaptionCue
import com.tavro.ui.player.subtitles.CaptionAnimationStyle
import com.tavro.ui.player.subtitles.CaptionBackgroundStyle
import com.tavro.ui.player.subtitles.CaptionEdgeStyle
import com.tavro.ui.player.subtitles.CaptionFontStyle
import com.tavro.ui.player.subtitles.CaptionHorizontalAlign
import com.tavro.ui.player.subtitles.CaptionStyleConfig
import com.tavro.ui.player.subtitles.CaptionVerticalPosition
import com.tavro.ui.player.subtitles.SubtitlePreset
import com.tavro.ui.theme.SubtitleColors
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.player.AudioDecoderMode
import com.tavro.ui.settings.components.*
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeL
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/** Caller-resolved playback settings state (see header note). */
data class PlaybackSettingsUiState(
    val defaultQuality: String = "Auto",
    val autoPlayNext: Boolean = true,
    val autoSkipIntro: Boolean = false,
    val skipIntroDuration: Int = 85,
    val skipOutroDuration: Int = 90,
    val countdownDuration: Int = 10,
    val seekInterval: Int = 10,
    val subtitleSize: Int = 18,
    val captionStyle: CaptionStyleConfig = CaptionStyleConfig(),
    val externalSubtitlesEnabled: Boolean = true,
    val bufferSizeMb: Int = 50,
    val maxSupportedBufferSizeMb: Int = 100,
    val hardwareAcceleration: Boolean = true,
    val smartFailover: Boolean = false,
    val audioPassthrough: Boolean = false,
    val audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    val p2pStreamsEnabled: Boolean = false,
    val preferredAudioLanguage: String = "",
    val preferredSubtitleLanguage: String = "",
    val subtitleMode: String = "OFF"
)

/**
 * Redesigned "Playback" Settings Screen (formerly "Playback & Subtitles").
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("Playback").
 * - Upgraded "LIVE CINEMA & CAPTION STAGE" preview card:
 *   - Architectural glass container with resolution badge and GPU HW ACCEL indicator (monochrome glass chips).
 *   - Live caption viewport centered with sample dialogue reacting live to size, color, background box, and shadow outline.
 *   - Bottom telemetry with 2dp animated buffer meter and live seek readout chip.
 * - Section 1: STREAMING & QUALITY with Frosted Glass Dropdowns, Monochrome Segmented Buffer Row, and HW Acceleration toggle.
 * - Section 2: CONTROLS & AUTOMATIONS with Seek Interval popover, Auto-play toggle, Custom Glass Steppers, and smooth auto-skip sub-rows.
 * - Section 3: SUBTITLES & CAPTIONS with font size stepper, color dropdown with swatches, and high-contrast toggles.
 * - Bottom "Reset playback defaults" glass pill wired to shared Glass Confirmation Dialog.
 * - 100% monochrome design language, 98% press scale on all interactive elements.
 */
@Composable
fun PlaybackSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    state: PlaybackSettingsUiState = PlaybackSettingsUiState(),
    onDefaultQualityChange: (String) -> Unit = {},
    onBufferSizeMbChange: (Int) -> Unit = {},
    onHardwareAccelerationChange: (Boolean) -> Unit = {},
    onSmartFailoverChange: (Boolean) -> Unit = {},
    onAudioPassthroughChange: (Boolean) -> Unit = {},
    onAudioDecoderModeChange: (AudioDecoderMode) -> Unit = {},
    onP2pStreamsEnabledChange: (Boolean) -> Unit = {},
    onSeekIntervalChange: (Int) -> Unit = {},
    onAutoPlayNextChange: (Boolean) -> Unit = {},
    onCountdownDurationChange: (Int) -> Unit = {},
    onAutoSkipIntroChange: (Boolean) -> Unit = {},
    onSkipIntroDurationChange: (Int) -> Unit = {},
    onSkipOutroDurationChange: (Int) -> Unit = {},
    onPreferredAudioLanguageChange: (String) -> Unit = {},
    onPreferredSubtitleLanguageChange: (String) -> Unit = {},
    onSubtitleModeChange: (String) -> Unit = {},
    onApplyCaptionPreset: (SubtitlePreset) -> Unit = {},
    onSubtitleSizeChange: (Int) -> Unit = {},
    onCaptionFontStyleChange: (CaptionFontStyle) -> Unit = {},
    onCaptionBoldChange: (Boolean) -> Unit = {},
    onSubtitleColorChange: (String) -> Unit = {},
    onCaptionEdgeStyleChange: (CaptionEdgeStyle) -> Unit = {},
    onCaptionBackgroundStyleChange: (CaptionBackgroundStyle) -> Unit = {},
    onCaptionBackgroundOpacityChange: (Int) -> Unit = {},
    onCaptionAnimationStyleChange: (CaptionAnimationStyle) -> Unit = {},
    onCaptionVerticalPositionChange: (CaptionVerticalPosition) -> Unit = {},
    onCaptionHorizontalAlignChange: (CaptionHorizontalAlign) -> Unit = {},
    onCaptionVerticalOffsetPercentChange: (Int) -> Unit = {},
    onExternalSubtitlesEnabledChange: (Boolean) -> Unit = {},
    onResetDefaults: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    val defaultQuality = state.defaultQuality
    val autoPlayNext = state.autoPlayNext
    val autoSkipIntro = state.autoSkipIntro
    val skipIntroDuration = state.skipIntroDuration
    val skipOutroDuration = state.skipOutroDuration
    val countdownDuration = state.countdownDuration
    val seekInterval = state.seekInterval
    val subtitleSize = state.subtitleSize
    val captionStyle = state.captionStyle
    val externalSubtitlesEnabled = state.externalSubtitlesEnabled
    val bufferSizeMb = state.bufferSizeMb
    val hardwareAccel = state.hardwareAcceleration
    val smartFailover = state.smartFailover
    val audioPassthrough = state.audioPassthrough
    val audioDecoderMode = state.audioDecoderMode
    val p2pStreamsEnabled = state.p2pStreamsEnabled
    val preferredAudioLanguage = state.preferredAudioLanguage
    val preferredSubtitleLanguage = state.preferredSubtitleLanguage
    val subtitleMode = state.subtitleMode

    var showResetDialog by remember { mutableStateOf(false) }
    var captionReplayKey by remember { mutableIntStateOf(0) }

    val qualityOptions = remember {
        listOf(
            PopoverOption("Auto", "Auto", "Adaptive resolution based on connection"),
            PopoverOption("1080p", "1080p FHD", "High-definition for Wi-Fi"),
            PopoverOption("720p", "720p HD", "Balanced for data saving"),
            PopoverOption("480p", "480p SD", "Low bandwidth on mobile")
        )
    }

    val audioDecoderOptions = remember { AudioDecoderMode.entries }


    val seekOptions = remember {
        listOf(
            PopoverOption(5, "5 Seconds", "Precise scrub for short jumps"),
            PopoverOption(10, "10 Seconds", "Default double-tap jump"),
            PopoverOption(15, "15 Seconds", "Quick scene skip"),
            PopoverOption(30, "30 Seconds", "Extended jump")
        )
    }

    val fontOptions = remember {
        listOf(
            PopoverOption(CaptionFontStyle.SANS, "Clean Sans", "Modern crisp movie subtitles"),
            PopoverOption(CaptionFontStyle.SERIF, "Cinema Serif", "Classic arthouse editorial look"),
            PopoverOption(CaptionFontStyle.CONDENSED, "Condensed", "Bold tight theatrical style"),
            PopoverOption(CaptionFontStyle.MONO, "Typewriter", "Clean closed-caption mono")
        )
    }

    val edgeOptions = remember {
        listOf(
            PopoverOption(CaptionEdgeStyle.NONE, "None", "No shadow or border around text"),
            PopoverOption(CaptionEdgeStyle.DROP_SHADOW, "Soft Shadow", "Subtle cinema drop shadow"),
            PopoverOption(CaptionEdgeStyle.CRISP_OUTLINE, "Crisp Outline", "Sharp black outline for bright scenes"),
            PopoverOption(CaptionEdgeStyle.SOFT_GLOW, "Soft Glow", "Wide dark halo behind dialogue")
        )
    }

    val backgroundOptions = remember {
        listOf(
            PopoverOption(CaptionBackgroundStyle.NONE, "Transparent", "No box behind caption text"),
            PopoverOption(CaptionBackgroundStyle.SOFT_PILL, "Dark Pill", "Rounded smoked pill behind lines"),
            PopoverOption(CaptionBackgroundStyle.GLASS_PILL, "Glass Pill", "Translucent cinema glass with rim"),
            PopoverOption(CaptionBackgroundStyle.SOLID_BOX, "Solid Box", "High-contrast matte cinema bar")
        )
    }

    val animationOptions = remember {
        listOf(
            PopoverOption(CaptionAnimationStyle.NONE, "Off", "Instant swap with no transition"),
            PopoverOption(CaptionAnimationStyle.FADE, "Soft Fade", "Gentle cinema crossfade"),
            PopoverOption(CaptionAnimationStyle.SLIDE_UP, "Slide Up", "Smooth upward glide into view"),
            PopoverOption(CaptionAnimationStyle.SCALE_POP, "Soft Pop", "Subtle focus-in lift"),
            PopoverOption(CaptionAnimationStyle.OPTICAL_FOCUS, "Cinema Focus", "Gentle settle from slightly larger"),
            PopoverOption(CaptionAnimationStyle.SMOOTH_WIPE, "Smooth Wipe", "Clean left-to-right reveal")
        )
    }

    val bufferOptions = remember { listOf(25, 50, 75, 100) }

    val languageOptions = remember {
        listOf(
            PopoverOption("", "Auto / Default", "Follow the source and player defaults"),
            PopoverOption("en", "English", "English (en)"),
            PopoverOption("hi", "Hindi", "हिन्दी (hi)"),
            PopoverOption("ja", "Japanese", "日本語 (ja)"),
            PopoverOption("ko", "Korean", "한국어 (ko)"),
            PopoverOption("es", "Spanish", "Español (es)"),
            PopoverOption("fr", "French", "Français (fr)"),
            PopoverOption("de", "German", "Deutsch (de)"),
            PopoverOption("pt-BR", "Portuguese (Brazil)", "Português (pt-BR)"),
            PopoverOption("it", "Italian", "Italiano (it)"),
            PopoverOption("ru", "Russian", "Русский (ru)"),
            PopoverOption("ar", "Arabic", "العربية (ar)"),
            PopoverOption("zh-CN", "Chinese (Simplified)", "中文 (zh-CN)"),
            PopoverOption("ta", "Tamil", "தமிழ் (ta)"),
            PopoverOption("ml", "Malayalam", "മലയാളം (ml)"),
            PopoverOption("te", "Telugu", "తెలుగు (te)"),
            PopoverOption("kn", "Kannada", "ಕನ್ನಡ (kn)"),
            PopoverOption("bn", "Bengali", "বাংলা (bn)"),
            PopoverOption("mr", "Marathi", "मराठी (mr)"),
            PopoverOption("ur", "Urdu", "اردو (ur)"),
            PopoverOption("nl", "Dutch", "Nederlands (nl)"),
            PopoverOption("tr", "Turkish", "Türkçe (tr)")
        )
    }

    val subtitleModeOptions = remember {
        listOf(
            PopoverOption("FIRST_AVAILABLE", "First available", "Any subtitle when none is chosen (previous default)"),
            PopoverOption("PREFERRED_LANGUAGE", "Preferred language", "Match my preferred subtitle language"),
            PopoverOption("ORIGINAL_LANGUAGE", "Original language", "Match the audio/original language"),
            PopoverOption("OFF", "Off", "Never show subtitles automatically")
        )
    }

    SettingsScaffold(
        title = "Playback",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Upgraded Top Preview Card — "LIVE CINEMA & CAPTION STAGE"
        LiveCinemaCaptionStageCard(
            quality = defaultQuality,
            hardwareAcceleration = hardwareAccel,
            captionStyle = captionStyle,
            replayKey = captionReplayKey,
            onReplay = { captionReplayKey++ },
            bufferSizeMb = bufferSizeMb,
            seekInterval = seekInterval,
            hazeState = hazeState
        )

        // Section 1: Streaming & Quality
        OpenSettingsSectionHeader(title = "Streaming & Quality")

        // 1. Default Stream Quality Row
        OpenSettingsRow(
            title = "Default stream quality",
            subtitle = "Preferred video resolution when playback begins",
            trailingContent = {
                FrostedGlassDropdown(
                    options = qualityOptions,
                    selected = defaultQuality,
                    onSelected = { onDefaultQualityChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 2. Video Buffer Size Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Video buffer size",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            color = SettingsTokens.TextWhite96
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pre-loads forward video stream into memory",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = SettingsTokens.TextWhite54
                        )
                    )
                }

                SettingsMetadataChip(
                    text = "${bufferSizeMb} MB",
                    hazeState = hazeState
                )
            }

            MonochromeSegmentedPillRow(
                options = bufferOptions,
                selected = bufferSizeMb,
                onSelected = { onBufferSizeMbChange(it) },
                hazeState = hazeState,
                labelProvider = { "${it}M" },
                isAllowed = { it <= state.maxSupportedBufferSizeMb }
            )
        }

        // 3. Hardware Video Acceleration Row
        OpenSettingsToggleRow(
            title = "Hardware video acceleration",
            titleBadge = {
                SettingsMetadataChip(
                    text = "Restart required",
                    hazeState = hazeState
                )
            },
            subtitle = "Enables GPU surface decoding for 4K & HEVC",
            checked = hardwareAccel,
            onCheckedChange = { onHardwareAccelerationChange(it) },
            hazeState = hazeState
        )

        // 4. Smart Stream Failover Row
        OpenSettingsToggleRow(
            title = "Smart stream failover",
            subtitle = "Switch to backup streams on stalls or dead links",
            checked = smartFailover,
            onCheckedChange = { onSmartFailoverChange(it) },
            hazeState = hazeState
        )

        // 5. Audio Passthrough Row
        OpenSettingsToggleRow(
            title = "Audio passthrough",
            subtitle = "Send Dolby and DTS audio directly to receivers",
            checked = audioPassthrough,
            onCheckedChange = { onAudioPassthroughChange(it) },
            hazeState = hazeState
        )

        // 5b. Audio Decoder Engine Row (Auto / System / FFmpeg)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Text(
                text = "Audio decoder",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = SettingsTokens.TextWhite96
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "FFmpeg decodes AC3, EAC3, DTS, TrueHD & multi-channel tracks",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = SettingsTokens.TextWhite54
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            MonochromeSegmentedPillRow(
                options = audioDecoderOptions,
                selected = audioDecoderMode,
                onSelected = { onAudioDecoderModeChange(it) },
                hazeState = hazeState,
                labelProvider = { it.label }
            )
        }

        // 6. Allow P2P Torrent Streams Row
        OpenSettingsToggleRow(
            title = "Allow P2P torrent streams",
            subtitle = "Include BitTorrent and magnet sources",
            checked = p2pStreamsEnabled,
            onCheckedChange = { onP2pStreamsEnabledChange(it) },
            hazeState = hazeState
        )

        // Section 2: Controls & Automations
        OpenSettingsSectionHeader(title = "Controls & Automations")

        // 1. Seek Interval Row
        OpenSettingsRow(
            title = "Seek interval",
            subtitle = "Double tap to forward / rewind interval",
            trailingContent = {
                val currentSeekOption = seekOptions.firstOrNull { it.value == seekInterval }
                FrostedGlassDropdown(
                    options = seekOptions,
                    selected = seekInterval,
                    onSelected = { onSeekIntervalChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 230.dp
                )
            }
        )

        // 2. Auto-Play Next Episode Row
        OpenSettingsToggleRow(
            title = "Auto-play next episode",
            subtitle = "Plays the subsequent chapter automatically",
            checked = autoPlayNext,
            onCheckedChange = { onAutoPlayNextChange(it) },
            hazeState = hazeState
        )

        // 3. Next Episode Countdown Row
        OpenSettingsRow(
            title = "Next episode countdown",
            subtitle = "Seconds before next episode automatically starts",
            enabled = autoPlayNext,
            modifier = Modifier.alpha(if (autoPlayNext) 1f else 0.45f),
            trailingContent = {
                CustomGlassStepper(
                    value = countdownDuration,
                    unit = "s",
                    onValueChange = { onCountdownDurationChange(it) },
                    min = 3,
                    max = 30,
                    step = 1,
                    enabled = autoPlayNext,
                    hazeState = hazeState
                )
            }
        )

        // 4. Auto-Skip Intro Row
        OpenSettingsToggleRow(
            title = "Auto-skip intro",
            subtitle = "Jumps past opening sequence automatically",
            checked = autoSkipIntro,
            onCheckedChange = { onAutoSkipIntroChange(it) },
            hazeState = hazeState
        )

        // Sub-settings for Auto-Skip Intro (smooth spring expand/collapse)
        AnimatedVisibility(
            visible = autoSkipIntro,
            enter = if (reduceMotion) fadeIn(snap()) else expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + fadeIn(tween(Motion.DurationEnter)),
            exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically(tween(Motion.DurationExit)) + fadeOut(tween(Motion.DurationExit))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OpenSettingsRow(
                    title = "Intro duration",
                    subtitle = "Seconds skipped on opening theme",
                    trailingContent = {
                        CustomGlassStepper(
                            value = skipIntroDuration,
                            unit = "s",
                            onValueChange = { onSkipIntroDurationChange(it) },
                            min = 10,
                            max = 180,
                            step = 5,
                            hazeState = hazeState
                        )
                    }
                )

                OpenSettingsRow(
                    title = "Outro duration",
                    subtitle = "Seconds skipped at end credits",
                    trailingContent = {
                        CustomGlassStepper(
                            value = skipOutroDuration,
                            unit = "s",
                            onValueChange = { onSkipOutroDurationChange(it) },
                            min = 10,
                            max = 180,
                            step = 5,
                            hazeState = hazeState
                        )
                    }
                )
            }
        }

        // Section 3: Subtitles & Captions
        // Section: Languages (preferred audio/subtitle + subtitle mode)
        OpenSettingsSectionHeader(title = "Languages")

        OpenSettingsRow(
            title = "Preferred audio language",
            subtitle = "Auto-selected when a source offers it (regional variants match)",
            trailingContent = {
                FrostedGlassDropdown(
                    options = languageOptions,
                    selected = preferredAudioLanguage,
                    onSelected = { onPreferredAudioLanguageChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 260.dp
                )
            }
        )

        OpenSettingsRow(
            title = "Preferred subtitle language",
            subtitle = "Used by the subtitle mode below when available",
            trailingContent = {
                FrostedGlassDropdown(
                    options = languageOptions,
                    selected = preferredSubtitleLanguage,
                    onSelected = { onPreferredSubtitleLanguageChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 260.dp
                )
            }
        )

        OpenSettingsRow(
            title = "Subtitle mode",
            subtitle = "Automatic caption selection when playback starts",
            trailingContent = {
                FrostedGlassDropdown(
                    options = subtitleModeOptions,
                    selected = subtitleMode,
                    onSelected = { onSubtitleModeChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 280.dp
                )
            }
        )

        OpenSettingsSectionHeader(title = "Subtitles & Captions")

        // 0. Quick 1-Tap Presets Strip
        val matchedPreset = remember(captionStyle) { SubtitlePreset.matchingPreset(captionStyle) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Text(
                text = "Quick presets",
                style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                color = TavroColors.TextWhite96
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                SubtitlePreset.entries.forEach { preset ->
                    val active = matchedPreset == preset
                    SettingsCaptionChip(
                        label = preset.label,
                        selected = active,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            onApplyCaptionPreset(preset)
                            captionReplayKey++
                        }
                    )
                }
            }
        }

        // 1. Caption Font Size Row
        OpenSettingsRow(
            title = "Caption font size",
            subtitle = "Display scale for dialogue text",
            trailingContent = {
                CustomGlassStepper(
                    value = subtitleSize,
                    unit = "sp",
                    onValueChange = { onSubtitleSizeChange(it) },
                    min = CaptionStyleConfig.MIN_FONT_SIZE_SP,
                    max = CaptionStyleConfig.MAX_FONT_SIZE_SP,
                    step = 2,
                    hazeState = hazeState
                )
            }
        )

        // 2. Font Style Row
        OpenSettingsRow(
            title = "Caption font",
            subtitle = "Typography style for dialogue lines",
            trailingContent = {
                FrostedGlassDropdown(
                    options = fontOptions,
                    selected = captionStyle.fontStyle,
                    onSelected = { onCaptionFontStyleChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 3. Bold Weight Toggle
        OpenSettingsToggleRow(
            title = "Bold caption text",
            subtitle = "Makes dialogue thicker and easier to scan",
            checked = captionStyle.isBold,
            onCheckedChange = { onCaptionBoldChange(it) },
            hazeState = hazeState
        )

        // 4. Text Color Swatches Row (6 cinema colors)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text color",
                    style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = TavroColors.TextWhite96
                )
                Text(
                    text = SubtitleColors.displayLabel(captionStyle.color),
                    style = AppTypography.labelSmall,
                    color = TavroColors.TextWhite54
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubtitleColors.allPresets.forEach { (key, color) ->
                    val selected = captionStyle.color.equals(key, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.RadioButton,
                                onClickLabel = SubtitleColors.displayLabel(key),
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    onSubtitleColorChange(key)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 32.dp else 26.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 2.2.dp else 0.75.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }
        }

        // 5. Text Edge / Outline Style Row
        OpenSettingsRow(
            title = "Text edge & outline",
            subtitle = "Crisp outline or shadow for bright scenes",
            trailingContent = {
                FrostedGlassDropdown(
                    options = edgeOptions,
                    selected = captionStyle.edgeStyle,
                    onSelected = { onCaptionEdgeStyleChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 6. Background Style + Conditional Opacity Slider
        OpenSettingsRow(
            title = "Caption background",
            subtitle = "Pill, cinema glass, or solid box behind text",
            trailingContent = {
                FrostedGlassDropdown(
                    options = backgroundOptions,
                    selected = captionStyle.backgroundStyle,
                    onSelected = { onCaptionBackgroundStyleChange(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        AnimatedVisibility(
            visible = captionStyle.backgroundStyle != CaptionBackgroundStyle.NONE,
            enter = if (reduceMotion) fadeIn(snap()) else expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + fadeIn(tween(Motion.DurationEnter)),
            exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically(tween(Motion.DurationExit)) + fadeOut(tween(Motion.DurationExit))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing8),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Background opacity",
                        style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        color = TavroColors.TextWhite88
                    )
                    Text(
                        text = "${captionStyle.safeBackgroundOpacityPercent}%",
                        style = AppTypography.labelMedium.tabularNumbers(),
                        color = TavroColors.TextWhite72
                    )
                }
                Slider(
                    value = captionStyle.safeBackgroundOpacityPercent.toFloat(),
                    onValueChange = { onCaptionBackgroundOpacityChange(it.toInt().coerceIn(15, 95)) },
                    valueRange = 15f..95f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.78f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 7. Caption Animation Row (auto-replays live preview stage on change!)
        OpenSettingsRow(
            title = "Caption animation",
            subtitle = "Smooth transition whenever a new line appears",
            trailingContent = {
                FrostedGlassDropdown(
                    options = animationOptions,
                    selected = captionStyle.animationStyle,
                    onSelected = {
                        onCaptionAnimationStyleChange(it)
                        captionReplayKey++
                    },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 8. Caption Placement: Vertical Zone + Horizontal Alignment + Height Slider
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Caption position",
                    style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = TavroColors.TextWhite96
                )
                SettingsCaptionSegmentedRow(
                    options = CaptionVerticalPosition.entries,
                    selected = captionStyle.verticalPosition,
                    labelFor = { it.label },
                    onSelect = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        onCaptionVerticalPositionChange(it)
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Horizontal alignment",
                    style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = TavroColors.TextWhite96
                )
                SettingsCaptionSegmentedRow(
                    options = CaptionHorizontalAlign.entries,
                    selected = captionStyle.horizontalAlign,
                    labelFor = { it.label },
                    onSelect = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        onCaptionHorizontalAlignChange(it)
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (captionStyle.verticalPosition == CaptionVerticalPosition.TOP) {
                            "Distance from top"
                        } else {
                            "Height from bottom"
                        },
                        style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        color = TavroColors.TextWhite96
                    )
                    Text(
                        text = "${captionStyle.safeVerticalOffsetPercent}%",
                        style = AppTypography.labelMedium.tabularNumbers(),
                        color = TavroColors.TextWhite72
                    )
                }
                Text(
                    text = "Nudge captions into black letterbox bars or above hardcoded text",
                    style = AppTypography.bodySmall,
                    color = TavroColors.TextWhite54
                )
                Slider(
                    value = captionStyle.safeVerticalOffsetPercent.toFloat(),
                    onValueChange = { onCaptionVerticalOffsetPercentChange((it / 2f).toInt() * 2) },
                    valueRange = 0f..CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.78f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 9. External Online Subtitles Row
        OpenSettingsToggleRow(
            title = "External online subtitles",
            subtitle = "Auto-downloads OpenSubtitles & SubDL matching tracks",
            checked = externalSubtitlesEnabled,
            onCheckedChange = { onExternalSubtitlesEnabledChange(it) },
            hazeState = hazeState
        )


        // Bottom "Reset playback defaults" pill
        SettingsResetPill(
            text = "Reset playback defaults",
            onClick = { showResetDialog = true },
            hazeState = hazeState
        )

        // Shared Glass Confirmation Dialog
        if (showResetDialog) {
            TavroGlassDialog(
                title = "Reset playback defaults?",
                message = "This will return video stream quality, buffer memory allocation, seek jump intervals, countdown automations, and closed-caption styles to their original defaults.",
                confirmText = "Reset defaults",
                dismissText = "Cancel",
                onConfirm = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    onResetDefaults()
                    showResetDialog = false
                },
                onDismiss = { showResetDialog = false }
            )
        }
    }
}

/**
 * Cinema Viewport Glass Card — "LIVE CINEMA & CAPTION STAGE"
 * Reflects live typography, color, outline, backdrop, animation replay, and placement inside a 16:9 frame.
 */
@Composable
private fun LiveCinemaCaptionStageCard(
    quality: String,
    hardwareAcceleration: Boolean,
    captionStyle: CaptionStyleConfig,
    replayKey: Int,
    onReplay: () -> Unit,
    bufferSizeMb: Int,
    seekInterval: Int,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    // Smooth buffer progress fraction
    val targetBufferProgress = (bufferSizeMb.coerceIn(0, 100) / 100f)
    val animatedBufferProgress by animateFloatAsState(
        targetValue = targetBufferProgress,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "bufferProgress"
    )

    // Hardware acceleration chip opacity
    val hwChipAlpha by animateFloatAsState(
        targetValue = if (hardwareAcceleration) 1f else 0.38f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter),
        label = "hwChipAlpha"
    )

    val previewLine = if (replayKey % 2 == 0) {
        "\"I'm going to make him an offer he can't refuse.\""
    } else {
        "\"We'll always have Paris.\""
    }

    val stageAlignment = when (captionStyle.verticalPosition) {
        CaptionVerticalPosition.TOP -> when (captionStyle.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.TopStart
            CaptionHorizontalAlign.CENTER -> Alignment.TopCenter
            CaptionHorizontalAlign.END -> Alignment.TopEnd
        }
        CaptionVerticalPosition.LOWER_THIRD,
        CaptionVerticalPosition.BOTTOM -> when (captionStyle.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.BottomStart
            CaptionHorizontalAlign.CENTER -> Alignment.BottomCenter
            CaptionHorizontalAlign.END -> Alignment.BottomEnd
        }
    }
    val isTop = captionStyle.verticalPosition == CaptionVerticalPosition.TOP

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeL)
            .background(TavroColors.SurfaceLow)
            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeL)
            .padding(Dimens.spacing16)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            LiveCinemaTopTelemetryRow(
                quality = quality,
                hwChipAlpha = hwChipAlpha,
                hazeState = hazeState,
                onReplay = onReplay,
            )

            // Center Live Interactive Cinema Caption Viewport (142dp dark cinema frame with live placement!)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(ShapeM)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0A0C12),
                                Color(0xFF171C28),
                                Color(0xFF0D1017)
                            )
                        )
                    )
                    .border(
                        Dimens.HairlineWidth,
                        TavroColors.HairlineDividerSubtle,
                        ShapeM
                    )
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8)
            ) {
                val frameHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val baseFraction = captionStyle.safeVerticalOffsetPercent / 100f
                val lowerThirdBonus = if (captionStyle.verticalPosition == CaptionVerticalPosition.LOWER_THIRD) 0.14f else 0f
                val shiftPx = frameHeightPx * (baseFraction + lowerThirdBonus).coerceAtMost(0.50f)

                AnimatedCaptionCue(
                    text = previewLine,
                    config = captionStyle,
                    fontSizeOverrideSp = (captionStyle.safeFontSizeSp * 0.85f).toInt().coerceIn(12, 26),
                    maxLines = 2,
                    replayKey = replayKey,
                    modifier = Modifier
                        .align(stageAlignment)
                        .graphicsLayer {
                            translationY = if (isTop) shiftPx else -shiftPx
                        }
                )
            }

            LiveCinemaBottomTelemetryRow(
                animatedBufferProgress = animatedBufferProgress,
                bufferSizeMb = bufferSizeMb,
                seekInterval = seekInterval,
            )
        }
    }
}

@Composable
private fun LiveCinemaTopTelemetryRow(
    quality: String,
    hwChipAlpha: Float,
    hazeState: HazeState,
    onReplay: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsMetadataChip(
            text = if (quality == "Auto") "Auto (1080p)" else "$quality HD",
            hazeState = hazeState
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Row(
                modifier = Modifier
                    .clip(ShapeS)
                    .background(TavroColors.SurfaceMid)
                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeS)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Replay caption animation",
                        onClick = onReplay
                    )
                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = TavroColors.TextWhite88,
                    modifier = Modifier.size(Dimens.iconXS)
                )
                Text(
                    text = "Replay",
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = TavroColors.TextWhite82
                    )
                )
            }

            Box(
                modifier = Modifier
                    .graphicsLayer { alpha = hwChipAlpha }
                    .clip(ShapeS)
                    .background(TavroColors.SurfaceMid)
                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeS)
                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = TavroColors.TextWhite96,
                        modifier = Modifier.size(Dimens.iconXS)
                    )
                    Text(
                        text = "HW Accel",
                        style = AppTypography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = TavroColors.TextWhite82
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCinemaBottomTelemetryRow(
    animatedBufferProgress: Float,
    bufferSizeMb: Int,
    seekInterval: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Text(
                text = "Buffer",
                style = AppGlassTypography.sectionLabel.copy(
                    color = TavroColors.TextWhite45
                )
            )

            Box(
                modifier = Modifier
                    .width(Dimens.spacing56)
                    .height(Dimens.spacing2)
                    .clip(CircleShape)
                    .background(TavroColors.HairlineBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedBufferProgress
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(TavroColors.TextWhite88)
                )
            }

            Text(
                text = "$bufferSizeMb MB",
                style = AppTypography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = TavroColors.TextWhite88
                ).tabularNumbers()
            )
        }

        Box(
            modifier = Modifier
                .clip(ShapeS)
                .background(TavroColors.SurfaceMid)
                .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeS)
                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = TavroColors.TextWhite72,
                    modifier = Modifier.size(Dimens.iconXS)
                )
                Text(
                    text = "Seek ±${seekInterval}s",
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = TavroColors.TextWhite82
                    ).tabularNumbers()
                )
            }
        }
    }
}

@Composable
private fun SettingsCaptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) Color.White else TavroColors.SurfaceMid)
            .border(
                width = Dimens.HairlineWidth,
                color = if (selected) Color.White else TavroColors.HairlineBorder,
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = AppTypography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color(0xFF0A0B0E) else TavroColors.TextWhite88
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun <T> SettingsCaptionSegmentedRow(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    val trackShape = RoundedCornerShape(12.dp)
    val cellShape = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(TavroColors.SurfaceLow)
            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(cellShape)
                    .background(if (active) Color.White else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClickLabel = labelFor(option),
                        onClick = { onSelect(option) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFor(option),
                    style = AppTypography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) Color(0xFF0A0B0E) else TavroColors.TextWhite72
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
