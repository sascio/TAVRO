// Appearance + Layout settings pages (sascio): PR77 68c7dd0 whole-file,
// caller-resolved state seam. The platform settings holder
// and the in-page typography lookup stay on the caller side:
// state arrives as AppearanceSettingsUiState / LayoutSettingsUiState
// (defaults = the original initial values, media-details default is the
// reset default MONOGRAPH since it was seeded from a platform cache), every setter/reset is a defaulted callback, and the
// typography row summary arrives as typographySummaryLabel. Side effects
// the holder owned (persisting, LIQUID glass re-enabling blur, reset
// bundles) remain the caller's binding. Core enums carry no label or
// description, so those strings are private extensions below, verbatim
// from the app enums. Compile UNVERIFIED; lead push + CI gate.
package com.tavro.ui.settings.pages

import tavro.generated.resources.Res
import tavro.generated.resources.action_cancel
import tavro.generated.resources.details_episodes_layout_horizontal
import tavro.generated.resources.details_episodes_layout_title
import tavro.generated.resources.details_episodes_layout_vertical
import tavro.generated.resources.language_system_default
import tavro.generated.resources.settings_amoled_subtitle
import tavro.generated.resources.settings_amoled_title
import tavro.generated.resources.settings_app_language_subtitle
import tavro.generated.resources.settings_app_language_title
import tavro.generated.resources.settings_appearance_language_fonts
import tavro.generated.resources.settings_appearance_only_reset_message
import tavro.generated.resources.settings_appearance_only_reset_pill
import tavro.generated.resources.settings_appearance_only_reset_title
import tavro.generated.resources.settings_appearance_reset_confirm
import tavro.generated.resources.settings_appearance_title
import tavro.generated.resources.settings_appearance_visual_effects
import tavro.generated.resources.settings_auto_trailer_previews_title
import tavro.generated.resources.settings_card_scale_title
import tavro.generated.resources.settings_catalog_regions_multi_subtitle
import tavro.generated.resources.settings_catalog_regions_title
import tavro.generated.resources.settings_details_layout_title
import tavro.generated.resources.settings_glass_blur_off_hint
import tavro.generated.resources.settings_glass_blur_subtitle
import tavro.generated.resources.settings_glass_blur_title
import tavro.generated.resources.settings_glass_material_title
import tavro.generated.resources.settings_haptic_feedback_subtitle
import tavro.generated.resources.settings_haptic_feedback_title
import tavro.generated.resources.settings_layout_home_group
import tavro.generated.resources.settings_layout_reset_message
import tavro.generated.resources.settings_layout_reset_pill
import tavro.generated.resources.settings_layout_reset_title
import tavro.generated.resources.settings_live_preview
import tavro.generated.resources.settings_long_press_preview_title
import tavro.generated.resources.settings_preview_trending_movies
import tavro.generated.resources.settings_preview_trending_movies_upper
import tavro.generated.resources.settings_reduce_motion_appearance_subtitle
import tavro.generated.resources.settings_reduce_motion_title
import tavro.generated.resources.settings_section_header_style_subtitle
import tavro.generated.resources.settings_section_header_style_title
import tavro.generated.resources.settings_top10_style_title
import tavro.generated.resources.settings_trailer_detail_description
import tavro.generated.resources.settings_trailer_detail_page
import tavro.generated.resources.settings_trailer_home_description
import tavro.generated.resources.settings_trailer_home_layout
import tavro.generated.resources.settings_trailer_instant
import tavro.generated.resources.settings_trailer_mobile_data
import tavro.generated.resources.settings_trailer_seconds
import tavro.generated.resources.settings_trailer_sound_description
import tavro.generated.resources.settings_trailer_start_delay
import tavro.generated.resources.settings_trailer_start_sound
import tavro.generated.resources.settings_typography_row_subtitle
import tavro.generated.resources.settings_typography_title

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.ContentRegionPreset
import com.tavro.core.AppLanguage
import com.tavro.core.CardScaleMode
import com.tavro.core.EpisodeLayoutStyle
import com.tavro.core.GlassStyle
import com.tavro.core.MediaDetailsLayoutStyle
import com.tavro.core.SectionLabelStyle
import com.tavro.core.Top10Style
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.longpress.LongPressSheetStyle
import com.tavro.ui.settings.components.*
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppSmallFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeL
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.pressable
import dev.chrisbanes.haze.HazeState


/** Caller-resolved appearance state; defaults mirror the original initials. */
data class AppearanceSettingsUiState(
    val reduceMotion: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val amoledMode: Boolean = true,
    val uiBlurEnabled: Boolean = true,
    val glassStyle: GlassStyle = GlassStyle.LIQUID,
    val appLanguageTag: String = ""
)

/** Caller-resolved layout state; defaults mirror the original initials. */
data class LayoutSettingsUiState(
    val contentRegionPresets: List<ContentRegionPreset> = listOf(ContentRegionPreset.GLOBAL),
    val cardScaleMode: CardScaleMode = CardScaleMode.FLAGSHIP,
    val top10Style: Top10Style = Top10Style.PosterTinted,
    val sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    val longPressStyle: LongPressSheetStyle = LongPressSheetStyle.GLASS_MENU,
    val homeTrailerPreview: com.tavro.core.trailer.TrailerPreviewSettings =
        com.tavro.core.trailer.TrailerPreviewSettings(),
    val detailsTrailerPreview: com.tavro.core.trailer.TrailerPreviewSettings =
        com.tavro.core.trailer.TrailerPreviewSettings(),
    val mediaDetailsLayoutStyle: MediaDetailsLayoutStyle = MediaDetailsLayoutStyle.MONOGRAPH,
    val episodeLayoutStyle: EpisodeLayoutStyle = EpisodeLayoutStyle.HORIZONTAL
)

// Label/description strings verbatim from the app preference enums; the
// landed core enums carry only id (and card factors).
private val GlassStyle.appearanceLabel: String
    get() = when (this) {
        GlassStyle.FROSTED -> "Frosted Glass"
        GlassStyle.LIQUID -> "Liquid Glass"
    }

private val GlassStyle.appearanceDescription: String
    get() = when (this) {
        GlassStyle.FROSTED -> "Subtle 24dp frosted acrylic backdrop blur"
        GlassStyle.LIQUID -> "Optical light bending, edge refraction, and fluid lens morphing"
    }

private val SectionLabelStyle.appearanceLabel: String
    get() = when (this) {
        SectionLabelStyle.AccentBar -> "Accent bar"
        SectionLabelStyle.Eyebrow -> "Eyebrow"
        SectionLabelStyle.RuleLine -> "Rule line"
    }

private val Top10Style.appearanceLabel: String
    get() = when (this) {
        Top10Style.PosterTinted -> "Poster-tinted"
        Top10Style.CinemaOutline -> "Cinema outline"
    }

private val Top10Style.appearanceDescription: String
    get() = when (this) {
        Top10Style.PosterTinted -> "Dynamic poster color bleed and glowing numerals"
        Top10Style.CinemaOutline -> "Architectural etched monochrome numerals with clean OLED contrast"
    }

private val CardScaleMode.appearanceDescription: String
    get() = when (this) {
        CardScaleMode.FLAGSHIP -> "1.74x Vertical, 1.38x Horizontal cards"
        CardScaleMode.BALANCED -> "1.5x Vertical, 1.25x Horizontal cards"
        CardScaleMode.COMPACT -> "1.0x Vertical, 1.0x Horizontal cards"
    }

/**
 * Theme, typography, language, and app-wide visual effects.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsPage(
    onBack: () -> Unit,
    onOpenTypography: () -> Unit = {},
    state: AppearanceSettingsUiState = AppearanceSettingsUiState(),
    typographySummaryLabel: String = "",
    onReduceMotionChange: (Boolean) -> Unit = {},
    onHapticFeedbackEnabledChange: (Boolean) -> Unit = {},
    onAmoledModeChange: (Boolean) -> Unit = {},
    onUiBlurEnabledChange: (Boolean) -> Unit = {},
    onGlassStyleChange: (GlassStyle) -> Unit = {},
    onAppLanguageTagChange: (String) -> Unit = {},
    onResetAppearanceDefaults: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    val reduceMotion = state.reduceMotion
    val hapticFeedbackEnabled = state.hapticFeedbackEnabled
    val amoledMode = state.amoledMode
    val uiBlurEnabled = state.uiBlurEnabled
    val glassStyle = state.glassStyle
    val appLanguageTag = state.appLanguageTag

    var showResetDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val activeLanguage = AppLanguage.fromTag(appLanguageTag)
    val languageSummary = if (activeLanguage == AppLanguage.SYSTEM) {
        stringResource(Res.string.language_system_default)
    } else {
        activeLanguage.nativeName
    }

    SettingsScaffold(
        title = stringResource(Res.string.settings_appearance_title),
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->
        OpenSettingsSectionHeader(title = stringResource(Res.string.settings_appearance_language_fonts))
        OpenSettingsRow(
            title = stringResource(Res.string.settings_app_language_title),
            subtitle = stringResource(Res.string.settings_app_language_subtitle),
            onClick = { showLanguageDialog = true },
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = languageSummary,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = SettingsTokens.TextWhite72
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 148.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        OpenSettingsRow(
            title = stringResource(Res.string.settings_typography_title),
            subtitle = stringResource(Res.string.settings_typography_row_subtitle),
            onClick = onOpenTypography,
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = typographySummaryLabel,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = SettingsTokens.TextWhite72
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 148.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        OpenSettingsSectionHeader(title = stringResource(Res.string.settings_appearance_visual_effects))
        // Glass material selector: Classic Frosted vs Apple Liquid Glass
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
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(Res.string.settings_glass_material_title),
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
                    text = if (!uiBlurEnabled) {
                        stringResource(Res.string.settings_glass_blur_off_hint)
                    } else {
                        glassStyle.appearanceDescription
                    },
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }

            MonochromeSegmentedPillRow(
                options = GlassStyle.entries,
                selected = glassStyle,
                onSelected = { onGlassStyleChange(it) },
                hazeState = hazeState,
                labelProvider = { it.appearanceLabel }
            )
        }

        OpenSettingsToggleRow(
            title = stringResource(Res.string.settings_reduce_motion_title),
            subtitle = stringResource(Res.string.settings_reduce_motion_appearance_subtitle),
            checked = reduceMotion,
            onCheckedChange = { onReduceMotionChange(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = stringResource(Res.string.settings_haptic_feedback_title),
            subtitle = stringResource(Res.string.settings_haptic_feedback_subtitle),
            checked = hapticFeedbackEnabled,
            onCheckedChange = { onHapticFeedbackEnabledChange(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = stringResource(Res.string.settings_glass_blur_title),
            subtitle = stringResource(Res.string.settings_glass_blur_subtitle),
            checked = uiBlurEnabled,
            onCheckedChange = { onUiBlurEnabledChange(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = stringResource(Res.string.settings_amoled_title),
            subtitle = stringResource(Res.string.settings_amoled_subtitle),
            checked = amoledMode,
            onCheckedChange = { onAmoledModeChange(it) },
            hazeState = hazeState
        )

        // Bottom "Reset interface defaults" pill
        SettingsResetPill(
            text = stringResource(Res.string.settings_appearance_only_reset_pill),
            onClick = { showResetDialog = true },
            hazeState = hazeState
        )

        if (showLanguageDialog) {
            AppLanguagePickerDialog(
                selectedTag = appLanguageTag,
                onSelect = { chosen ->
                    onAppLanguageTagChange(chosen.tag)
                    showLanguageDialog = false
                },
                onDismiss = { showLanguageDialog = false },
                hazeState = hazeState
            )
        }

        // Shared Glass Confirmation Dialog
        if (showResetDialog) {
            TavroGlassDialog(
                title = stringResource(Res.string.settings_appearance_only_reset_title),
                message = stringResource(Res.string.settings_appearance_only_reset_message),
                confirmText = stringResource(Res.string.settings_appearance_reset_confirm),
                dismissText = stringResource(Res.string.action_cancel),
                onConfirm = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    onResetAppearanceDefaults()
                    showResetDialog = false
                },
                onDismiss = { showResetDialog = false }
            )
        }
    }
}

/**
 * Layout hub and its dedicated child screens. The same preference state and
 * setters are reused, so moving controls cannot change stored user settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayoutSettingsPage(
    onBack: () -> Unit,
    page: SettingsPage = SettingsPage.Layout,
    onOpenPage: (SettingsPage) -> Unit = {},
    onOpenCatalogRegions: () -> Unit = {},
    state: LayoutSettingsUiState = LayoutSettingsUiState(),
    onSectionLabelStyleChange: (SectionLabelStyle) -> Unit = {},
    onTop10StyleChange: (Top10Style) -> Unit = {},
    onCardScaleModeChange: (CardScaleMode) -> Unit = {},
    onLongPressStyleChange: (LongPressSheetStyle) -> Unit = {},
    onHomeTrailerPreviewChange: (com.tavro.core.trailer.TrailerPreviewSettings) -> Unit = {},
    onDetailsTrailerPreviewChange: (com.tavro.core.trailer.TrailerPreviewSettings) -> Unit = {},
    onMediaDetailsLayoutStyleChange: (MediaDetailsLayoutStyle) -> Unit = {},
    onEpisodeLayoutStyleChange: (EpisodeLayoutStyle) -> Unit = {},
    onResetLayoutDefaults: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val contentRegionPresets = state.contentRegionPresets
    val cardScale = state.cardScaleMode
    val top10Style = state.top10Style
    val sectionLabelStyle = state.sectionLabelStyle
    val longPressStyle = state.longPressStyle
    val homeTrailerPreview = state.homeTrailerPreview
    val detailsTrailerPreview = state.detailsTrailerPreview
    val mediaDetailsLayoutStyle = state.mediaDetailsLayoutStyle
    val episodeLayoutStyle = state.episodeLayoutStyle
    var showResetDialog by remember { mutableStateOf(false) }

    SettingsScaffold(title = stringResource(page.titleRes), onBack = onBack, modifier = modifier) { hazeState ->
        when (page) {
            SettingsPage.Layout -> {
                OpenSettingsSectionHeader(title = stringResource(Res.string.settings_layout_home_group))
                LayoutNavigationRow(SettingsPage.LayoutHome, onOpenPage)
                LayoutNavigationRow(SettingsPage.LayoutCards, onOpenPage)
                OpenSettingsSectionHeader(title = stringResource(Res.string.settings_trailer_detail_page))
                LayoutNavigationRow(SettingsPage.LayoutDetails, onOpenPage)
                SettingsResetPill(
                    text = stringResource(Res.string.settings_layout_reset_pill),
                    onClick = { showResetDialog = true },
                    hazeState = hazeState
                )
                if (showResetDialog) {
                    TavroGlassDialog(
                        title = stringResource(Res.string.settings_layout_reset_title),
                        message = stringResource(Res.string.settings_layout_reset_message),
                        confirmText = stringResource(Res.string.settings_appearance_reset_confirm),
                        dismissText = stringResource(Res.string.action_cancel),
                        onConfirm = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                            onResetLayoutDefaults()
                            showResetDialog = false
                        },
                        onDismiss = { showResetDialog = false }
                    )
                }
            }
            SettingsPage.LayoutHome -> {
                // Upgraded Top Preview Card — "LIVE INTERFACE STAGE"
                LiveInterfaceStageCard(
                    cardScale = cardScale,
                    top10Style = top10Style,
                    sectionLabelStyle = sectionLabelStyle,
                    hazeState = hazeState
                )

                val regionSummary = remember(contentRegionPresets) {
                    ContentRegionPreset.formatSelectionSummary(contentRegionPresets)
                }
                val multiRegionSubtitle = stringResource(Res.string.settings_catalog_regions_multi_subtitle, contentRegionPresets.size)
                val regionSubtitle = remember(contentRegionPresets, multiRegionSubtitle) {
                    if (contentRegionPresets.size <= 1) {
                        contentRegionPresets.firstOrNull()?.subtitle ?: ContentRegionPreset.GLOBAL.subtitle
                    } else {
                        multiRegionSubtitle
                    }
                }

                OpenSettingsRow(
                    title = stringResource(Res.string.settings_catalog_regions_title),
                    subtitle = regionSubtitle,
                    onClick = onOpenCatalogRegions,
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = regionSummary,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = SettingsTokens.TextWhite72
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 148.dp)
                            )
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = SettingsTokens.TextWhite42,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                )

                // 2. Section Header Style Row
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
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.settings_section_header_style_title),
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
                            text = stringResource(Res.string.settings_section_header_style_subtitle),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = SettingsTokens.TextWhite54
                            )
                        )
                    }

                    MonochromeSegmentedPillRow(
                        options = SectionLabelStyle.entries,
                        selected = sectionLabelStyle,
                        onSelected = { onSectionLabelStyleChange(it) },
                        hazeState = hazeState,
                        labelProvider = { it.appearanceLabel }
                    )
                }

                // 3. Top 10 Row Styling Row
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
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.settings_top10_style_title),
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
                            text = top10Style.appearanceDescription,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = SettingsTokens.TextWhite54
                            )
                        )
                    }

                    MonochromeSegmentedPillRow(
                        options = Top10Style.entries,
                        selected = top10Style,
                        onSelected = { onTop10StyleChange(it) },
                        hazeState = hazeState,
                        labelProvider = { it.appearanceLabel }
                    )
                }

                OpenSettingsSectionHeader(title = stringResource(Res.string.settings_trailer_home_layout))
                TrailerPlaybackSettingsGroup(
                    settings = homeTrailerPreview,
                    description = stringResource(Res.string.settings_trailer_home_description),
                    onChanged = onHomeTrailerPreviewChange,
                    hazeState = hazeState
                )

            }
            SettingsPage.LayoutCards -> {
                // Upgraded Top Preview Card — "LIVE INTERFACE STAGE"
                LiveInterfaceStageCard(
                    cardScale = cardScale,
                    top10Style = top10Style,
                    sectionLabelStyle = sectionLabelStyle,
                    hazeState = hazeState
                )

                // 1. Poster Card Scale Row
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
                                text = stringResource(Res.string.settings_card_scale_title),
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
                                text = cardScale.appearanceDescription,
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
                            text = "${cardScale.verticalFactor}x",
                            hazeState = hazeState
                        )
                    }

                    MonochromeSegmentedPillRow(
                        options = CardScaleMode.entries,
                        selected = cardScale,
                        onSelected = { onCardScaleModeChange(it) },
                        hazeState = hazeState,
                        labelProvider = { it.name.lowercase().replaceFirstChar { char -> char.uppercase() } }
                    )
                }

                // Long-press preview style selector: Glass menu vs Trailer card (1-tap inline segmented pill)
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
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.settings_long_press_preview_title),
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
                            text = longPressStyle.description,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = SettingsTokens.TextWhite54
                            )
                        )
                    }

                    MonochromeSegmentedPillRow(
                        options = LongPressSheetStyle.entries,
                        selected = longPressStyle,
                        onSelected = { onLongPressStyleChange(it) },
                        hazeState = hazeState,
                        labelProvider = { it.displayName }
                    )
                }

            }
            SettingsPage.LayoutDetails -> {
                OpenSettingsSectionHeader(title = stringResource(Res.string.settings_trailer_detail_page))
                TrailerPlaybackSettingsGroup(
                    settings = detailsTrailerPreview,
                    description = stringResource(Res.string.settings_trailer_detail_description),
                    onChanged = onDetailsTrailerPreviewChange,
                    hazeState = hazeState
                )

                // 4. Media Details Layout Preset Row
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
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.settings_details_layout_title),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                color = SettingsTokens.TextWhite96
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = mediaDetailsLayoutStyle.description,
                            style = TextStyle(
                                fontFamily = AppSmallFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                letterSpacing = 0.15.sp,
                                color = SettingsTokens.TextWhite54
                            )
                        )
                    }

                    val layoutAmoled = LocalAmoledMode.current
                    val layoutReduce = LocalReduceMotion.current

                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.spacing12),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(MediaDetailsLayoutStyle.entries, key = { it.id }) { option ->
                            DetailsPresetWireframeCard(
                                style = option,
                                selected = option == mediaDetailsLayoutStyle,
                                isAmoled = layoutAmoled,
                                reduceMotion = layoutReduce,
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                                    onMediaDetailsLayoutStyleChange(option)
                                }
                            )
                        }
                    }
                }

                // Episodes Layout: sleek 2-up schematic picker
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
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.details_episodes_layout_title),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                color = SettingsTokens.TextWhite96
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = episodeLayoutStyle.description,
                            style = TextStyle(
                                fontFamily = AppSmallFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                letterSpacing = 0.15.sp,
                                color = SettingsTokens.TextWhite54
                            )
                        )
                    }
                    val epAmoled = LocalAmoledMode.current
                    val epReduce = LocalReduceMotion.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.spacing12),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EpisodeLayoutStyle.entries.forEach { option ->
                            EpisodeLayoutWireframeCard(
                                style = option,
                                selected = option == episodeLayoutStyle,
                                isAmoled = epAmoled,
                                reduceMotion = epReduce,
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                                    onEpisodeLayoutStyleChange(option)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

            }
            else -> Unit
        }
    }
}

@Composable
private fun LayoutNavigationRow(page: SettingsPage, onOpenPage: (SettingsPage) -> Unit) {
    OpenSettingsRow(
        title = stringResource(page.titleRes),
        subtitle = stringResource(page.subtitleRes),
        onClick = { onOpenPage(page) },
        trailingContent = {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = SettingsTokens.TextWhite42,
                modifier = Modifier.size(18.dp)
            )
        }
    )
}

/**
 * Architectural Glass Stage Card — "LIVE INTERFACE STAGE"
 */
@Composable
private fun LiveInterfaceStageCard(
    cardScale: CardScaleMode,
    top10Style: Top10Style,
    sectionLabelStyle: SectionLabelStyle,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    // Animated poster dimensions based on scale mode
    val targetWidth = when (cardScale) {
        CardScaleMode.FLAGSHIP -> 64.dp
        CardScaleMode.BALANCED -> 56.dp
        CardScaleMode.COMPACT -> 48.dp
    }
    val targetHeight = when (cardScale) {
        CardScaleMode.FLAGSHIP -> 90.dp
        CardScaleMode.BALANCED -> 78.dp
        CardScaleMode.COMPACT -> 68.dp
    }

    val animatedWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "posterWidth"
    )
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "posterHeight"
    )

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
            // Header Row: Preview label + Active Scale Preset Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.settings_live_preview),
                    style = AppGlassTypography.sectionLabel.copy(color = TavroColors.TextWhite45)
                )

                SettingsMetadataChip(
                    text = "${cardScale.name.lowercase().replaceFirstChar { it.uppercase() }} (${cardScale.verticalFactor}x)",
                    hazeState = hazeState
                )
            }

            // Live Section Title Preview ("Trending movies")
            AnimatedContent(
                targetState = sectionLabelStyle,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)) togetherWith
                            fadeOut(tween(Motion.DurationPopoverExit))
                    }
                },
                label = "sectionLabelPreview"
            ) { style ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (style) {
                        SectionLabelStyle.AccentBar -> {
                            // 2dp wide by 12dp tall pure white vertical pill bar (#FFFFFF, never yellow)
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(12.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Text(
                                text = stringResource(Res.string.settings_preview_trending_movies),
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = Color.White.copy(alpha = 0.95f)
                                )
                            )
                        }
                        SectionLabelStyle.Eyebrow -> {
                            Column {
                                Text(
                                    text = stringResource(Res.string.settings_preview_trending_movies_upper),
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        letterSpacing = (10 * 0.09).sp,
                                        color = Color.White.copy(alpha = 0.60f)
                                    )
                                )
                            }
                        }
                        SectionLabelStyle.RuleLine -> {
                            Text(
                                text = stringResource(Res.string.settings_preview_trending_movies),
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = Color.White.copy(alpha = 0.95f)
                                )
                            )
                            HorizontalDivider(
                                thickness = SettingsTokens.HairlineWidth,
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Live 3-Poster Miniature Row
            LiveInterfaceMiniPosterRow(
                animatedWidth = animatedWidth,
                animatedHeight = animatedHeight,
                top10Style = top10Style,
            )
        }
    }
}

@Composable
private fun LiveInterfaceMiniPosterRow(
    animatedWidth: androidx.compose.ui.unit.Dp,
    animatedHeight: androidx.compose.ui.unit.Dp,
    top10Style: Top10Style,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val rankAlphas = listOf(0.92f, 0.60f, 0.35f)
        val rankLabels = listOf("01", "02", "03")

        for (i in 0 until 3) {
            Box(
                modifier = Modifier
                    .width(animatedWidth)
                    .height(animatedHeight)
                    .clip(ShapeM)
                    .drawWithCache {
                        val posterGradient = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = 0.11f),
                            1.0f to Color.White.copy(alpha = 0.03f),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                        onDrawBehind {
                            drawRect(brush = posterGradient)
                        }
                    }
                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeM),
                contentAlignment = Alignment.BottomStart
            ) {
                if (top10Style == Top10Style.PosterTinted) {
                    val density = LocalDensity.current
                    val glowRadiusPx = with(density) { 36.dp.toPx() }
                    val glowCenterX = with(density) { 16.dp.toPx() }
                    val glowCenterYOffset = with(density) { 14.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0.0f to Color.White.copy(alpha = 0.20f),
                                        1.0f to Color.Transparent,
                                        center = Offset(glowCenterX, size.height - glowCenterYOffset),
                                        radius = glowRadiusPx
                                    )
                                )
                            }
                    )
                    Text(
                        text = rankLabels[i],
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            fontFeatureSettings = "tnum",
                            color = Color.White.copy(alpha = rankAlphas[i])
                        ),
                        modifier = Modifier.padding(start = 5.dp, bottom = 3.dp)
                    )
                } else {
                    val density = LocalDensity.current
                    val miniStrokePx = with(density) { 1.35.dp.toPx() }
                    val outlineBrush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.90f),
                        0.65f to Color(0xFFC8D2E3).copy(alpha = 0.48f),
                        1.0f to Color(0xFF7B859A).copy(alpha = 0.22f)
                    )
                    Box(modifier = Modifier.padding(start = 5.dp, bottom = 3.dp)) {
                        Text(
                            text = rankLabels[i],
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontFeatureSettings = "tnum",
                                drawStyle = Stroke(width = miniStrokePx * 2f, join = StrokeJoin.Round),
                                brush = outlineBrush
                            )
                        )
                        Text(
                            text = rankLabels[i],
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontFeatureSettings = "tnum",
                                color = Color(0xFF0A0C12).copy(alpha = 0.85f)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsPresetWireframeCard(
    style: MediaDetailsLayoutStyle,
    selected: Boolean,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.White else SettingsTokens.HairlineBorder,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "presetBorder"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.64f,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "presetAlpha"
    )
    val frameBg = if (isAmoled) Color(0xFF0A0A0E) else Color(0xFF13151B)
    val shape = RoundedCornerShape(14.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .graphicsLayer { alpha = cardAlpha }
            .pressable(scaleDown = 0.95f, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .clip(shape)
                .background(frameBg)
                .border(if (selected) 1.2.dp else 0.5.dp, borderColor, shape)
                .padding(7.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val heroH = if (style == MediaDetailsLayoutStyle.KEY_ART_STAGE) 60.dp else 40.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroH)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
                            )
                        )
                ) {
                    if (style == MediaDetailsLayoutStyle.KEY_ART_STAGE) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(Modifier.width(42.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.90f)))
                            Box(Modifier.width(30.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.42f)))
                        }
                    }
                }

                when (style) {
                    MediaDetailsLayoutStyle.CLASSIC -> {
                        Box(Modifier.width(48.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(3) { Box(Modifier.width(16.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.18f))) }
                        }
                        Box(Modifier.fillMaxWidth().height(11.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(5) { Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.26f))) }
                        }
                    }
                    MediaDetailsLayoutStyle.MONOGRAPH -> {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(50.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.88f)))
                        Box(Modifier.align(Alignment.CenterHorizontally).width(34.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.36f)))
                        Box(Modifier.fillMaxWidth().height(11.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(5) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))) }
                        }
                    }
                    MediaDetailsLayoutStyle.POSTER_LEDGER -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(20.dp).height(30.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.32f)))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.width(42.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                                Box(Modifier.width(30.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.36f)))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                            repeat(2) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.22f)))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.14f)))
                    }
                    MediaDetailsLayoutStyle.SCREENING_ROOM -> {
                        Box(Modifier.width(50.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.86f)))
                        Box(Modifier.fillMaxWidth(0.92f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.30f)))
                        Box(Modifier.fillMaxWidth(0.72f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(11.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                            Box(Modifier.size(11.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(4) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))) }
                        }
                    }
                    MediaDetailsLayoutStyle.KEY_ART_STAGE -> {
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(5) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))) }
                        }
                        Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.78f).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            repeat(3) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(Modifier.width(14.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.72f)))
                                    Box(Modifier.width(10.dp).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = style.label,
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.25.sp,
                color = if (selected) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite54
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EpisodeLayoutWireframeCard(
    style: EpisodeLayoutStyle,
    selected: Boolean,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.White else SettingsTokens.HairlineBorder,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "epCardBorder"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.64f,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "epCardAlpha"
    )
    val frameBg = if (isAmoled) Color(0xFF0A0A0E) else Color(0xFF13151B)
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .graphicsLayer { alpha = cardAlpha }
            .clip(shape)
            .background(frameBg)
            .border(if (selected) 1.2.dp else 0.5.dp, borderColor, shape)
            .pressable(scaleDown = 0.96f, role = Role.RadioButton, onClick = onClick)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(34.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.72f)))
            Box(Modifier.width(20.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
        }

        if (style == EpisodeLayoutStyle.HORIZONTAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                repeat(2) { idx ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.White.copy(alpha = if (idx == 0) 0.22f else 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 3.dp, bottom = 4.dp)
                                    .size(width = 8.dp, height = 12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.52f))
                            )
                            if (idx == 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth(0.55f)
                                        .height(1.5.dp)
                                        .background(Color.White)
                                )
                            }
                        }
                        Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(3) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = 13.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = if (idx == 0) 0.26f else 0.15f))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(Modifier.width(44.dp).height(3.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.65f)))
                            Box(Modifier.width(28.dp).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(
                if (style == EpisodeLayoutStyle.HORIZONTAL) {
                    Res.string.details_episodes_layout_horizontal
                } else {
                    Res.string.details_episodes_layout_vertical
                }
            ),
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = if (selected) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite54
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}


@Composable
private fun TrailerPlaybackSettingsGroup(
    settings: com.tavro.core.trailer.TrailerPreviewSettings,
    description: String,
    onChanged: (com.tavro.core.trailer.TrailerPreviewSettings) -> Unit,
    hazeState: HazeState?
) {
    OpenSettingsToggleRow(
        title = stringResource(Res.string.settings_auto_trailer_previews_title),
        subtitle = description,
        checked = settings.enabled,
        onCheckedChange = { onChanged(settings.copy(enabled = it)) },
        hazeState = hazeState
    )
    if (settings.enabled) {
        OpenSettingsToggleRow(
            title = stringResource(Res.string.settings_trailer_start_sound),
            subtitle = stringResource(Res.string.settings_trailer_sound_description),
            checked = settings.startWithSound,
            onCheckedChange = { onChanged(settings.copy(startWithSound = it)) },
            hazeState = hazeState
        )
        var sliderValue by remember(settings.delaySeconds) { mutableStateOf(settings.delaySeconds.toFloat()) }
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(text = stringResource(Res.string.settings_trailer_start_delay), color = SettingsTokens.TextWhite96, fontSize = 15.sp)
                Text(
                    text = if (sliderValue.toInt() == 0) stringResource(Res.string.settings_trailer_instant)
                        else stringResource(Res.string.settings_trailer_seconds, sliderValue.toInt()),
                    color = SettingsTokens.TextWhite72,
                    fontSize = 13.sp
                )
            }
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = kotlin.math.round(it) },
                onValueChangeFinished = { onChanged(settings.copy(delaySeconds = sliderValue.toInt())) },
                valueRange = 0f..10f,
                steps = 9,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.22f))
            )
        }
        Text(
            text = stringResource(Res.string.settings_trailer_mobile_data),
            color = SettingsTokens.TextWhite54,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 10.dp)
        )
    }
}
