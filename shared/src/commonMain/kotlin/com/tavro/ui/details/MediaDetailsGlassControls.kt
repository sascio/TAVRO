// TAVRO expert AP round10 (sascio): details glass controls extraction,
// base b663ec4, verbatim from PR77 MediaDetailsScreen.kt FrostedMuteButton
// 2374-2417 + MediaDetailsGlassChip 2498-2533 + MediaDetailsGlassIconButton
// 2535-2577 (decls absent at b663ec4; mediaDetailsGlassSurface already
// landed AL/Big8, future MediaDetailsScreen landing will reuse these).
// No body deltas. Deps landed at b663ec4: HeaderGlassActionButton
// (TopHeaderBar, params checked), adaptiveGlassSurface, pressable
// (role/onClickLabel/debounceIntervalMs), tvFocusable, LocalReduceMotion,
// LocalAmoledMode, liquidButtonIconMotion, LucideIcons VolumeMute/VolumeUp,
// Dimens.minTouchTarget/spacing8, ShapeFull/ShapeS, TavroGlassTokens
// .AppleHazeMaterial, AppSmallFontFamily, tabularNumbers, TextPrimary,
// Res.string details_mute/unmute_trailer_desc. Unwired, no new expect,
// no delegates. Compile UNVERIFIED; lead push + CI gate.
// PR77: exclude these 3 decls from MediaDetailsScreen at combine
// (duplicate-declaration break otherwise).
package com.tavro.ui.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.components.HeaderGlassActionButton
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.theme.AppSmallFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.adaptiveGlassSurface
import com.tavro.ui.theme.liquidButtonIconMotion
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.details_mute_trailer_desc
import tavro.generated.resources.details_unmute_trailer_desc

@Composable
fun FrostedMuteButton(
    isMuted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    val muteLabel = stringResource(
        if (isMuted) Res.string.details_unmute_trailer_desc else Res.string.details_mute_trailer_desc
    )
    Box(
        modifier = modifier
            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pressable(
                role = Role.Button,
                onClickLabel = muteLabel,
                debounceIntervalMs = 0L,
                onClick = onToggle
            )
            .tvFocusable(shape = ShapeFull),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = 18.dp,
                    hazeState = hazeState,
                    appleHazeMaterial = TavroGlassTokens.AppleHazeMaterial.THIN,
                    isAmoled = isAmoled
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMuted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
                contentDescription = muteLabel,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Monochromatic Glass Chip (Fix 4):
 * 24dp tall, 8dp radius (not fully rounded), 8dp horizontal padding, 12sp medium white text.
 * No yellow badge, no red tomato, no logos, no colors.
 */
@Composable
fun MediaDetailsGlassChip(
    text: String,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    Box(
        modifier = modifier
            .height(24.dp)
            .mediaDetailsGlassSurface(
                shape = ShapeS,
                hazeState = hazeState,
                alphaFill = 0.07f
            )
            .padding(horizontal = Dimens.spacing8),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = TextPrimary
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Header circle Back / Close button aligned to Home Header glass tokens.
 */
@Composable
fun MediaDetailsGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    radius: Dp = 20.dp,
    iconSize: Dp = 20.dp,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false,
    scrollDockFraction: Float? = null
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = contentDescription.orEmpty(),
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = isOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion,
        size = size,
        cornerRadius = radius,
        scrollDockFraction = scrollDockFraction
    ) { pressProgress ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.96f),
            modifier = Modifier
                .size(iconSize)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    nudgeX = if (icon == Icons.AutoMirrored.Filled.ArrowBack) (-2).dp else 0.dp,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}
