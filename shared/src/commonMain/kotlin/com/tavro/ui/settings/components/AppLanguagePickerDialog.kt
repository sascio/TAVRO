// TAVRO expert AH round8 (sascio): AppLanguagePickerDialog whole-file from
// PR77 kmp/ui-conversion@68c7dd0, base 973d080. Only delta: AppLanguage
// import data.preferences -> com.tavro.core (same-batch AppLanguage.kt).
// Deps landed: TavroGlassDialog signature, theme members, 6/6 strings.
// Delegate check: val rowBg by animateColorAsState only, getValue present,
// setValue not required (no delegated var). PR77 exclusion: whole file.
// Compile UNVERIFIED; lead push + CI gate.
package com.tavro.ui.settings.components

import tavro.generated.resources.Res
import tavro.generated.resources.action_done
import tavro.generated.resources.language_follow_device
import tavro.generated.resources.language_picker_subtitle
import tavro.generated.resources.language_picker_title
import tavro.generated.resources.language_system_default
import tavro.generated.resources.onboarding_selected_desc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.AppLanguage
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.pressable
import dev.chrisbanes.haze.HazeState

@Composable
fun AppLanguagePickerDialog(
    selectedTag: String,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
) {
    val activeLanguage = AppLanguage.fromTag(selectedTag)
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val systemTitle = stringResource(Res.string.language_system_default)
    val systemSubtitle = stringResource(Res.string.language_follow_device)
    val selectedDesc = stringResource(Res.string.onboarding_selected_desc)

    TavroGlassDialog(
        title = stringResource(Res.string.language_picker_title),
        message = stringResource(Res.string.language_picker_subtitle),
        confirmText = stringResource(Res.string.action_done),
        dismissText = null,
        icon = Icons.Outlined.Language,
        hazeState = hazeState,
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        itemPreview = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .clip(ShapeM)
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeM),
            ) {
                AppLanguage.entries.forEachIndexed { index, language ->
                    val isSelected = language == activeLanguage
                    val rowBg by animateColorAsState(
                        targetValue = if (isSelected) TavroColors.SurfaceSelected else Color.Transparent,
                        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro),
                        label = "langRowBg_${language.name}",
                    )
                    val titleText = if (language == AppLanguage.SYSTEM) systemTitle else language.nativeName
                    val subtitleText = when {
                        language == AppLanguage.SYSTEM -> systemSubtitle
                        language.englishName != language.nativeName -> language.englishName
                        else -> null
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .background(rowBg)
                            .pressable(
                                scaleDown = 0.98f,
                                role = Role.RadioButton,
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    } catch (_: Exception) {}
                                    onSelect(language)
                                },
                            )
                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titleText,
                                style = AppTypography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontSize = 15.sp,
                                    color = Color.White,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitleText != null) {
                                Spacer(modifier = Modifier.height(Dimens.spacing2))
                                Text(
                                    text = subtitleText,
                                    style = AppGlassTypography.caption.copy(
                                        color = if (isSelected) TavroColors.TextWhite72 else TavroColors.TextWhite54,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(Dimens.spacing12))

                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) Color.White else Color.Transparent)
                                .border(
                                    width = if (isSelected) 0.dp else Dimens.StrokeWidth,
                                    color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.30f),
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isSelected,
                                enter = if (reduceMotion) fadeIn(snap()) else {
                                    scaleIn(initialScale = 0.90f, animationSpec = TavroMotionTokens.SpringMicro) +
                                        fadeIn(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
                                },
                                exit = if (reduceMotion) fadeOut(snap()) else {
                                    scaleOut(targetScale = 0.90f) + fadeOut(tween(Motion.DurationMicro))
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = selectedDesc,
                                    tint = TavroColors.TextDark,
                                    modifier = Modifier.size(Dimens.iconXS),
                                )
                            }
                        }
                    }

                    if (index < AppLanguage.entries.lastIndex) {
                        HorizontalDivider(
                            thickness = Dimens.HairlineWidth,
                            color = TavroColors.HairlineDivider,
                            modifier = Modifier.padding(horizontal = Dimens.spacing12),
                        )
                    }
                }
            }
        },
    )
}
