// Extracted common subset of excluded OnboardingScreen.kt (piece1). Screen/pages stay out (managers, legacy prefs, Bitmap/Uri crop launcher, LocalView haptics).
// Compile/device UNVERIFIED (sascio, local staging).
package com.tavro.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tavro.core.CardScaleMode
import com.tavro.core.GlassStyle
import com.tavro.ui.theme.AppFontFamily
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.onboarding_glass_frosted
import tavro.generated.resources.onboarding_glass_liquid
import tavro.generated.resources.onboarding_posters_balanced
import tavro.generated.resources.onboarding_posters_compact
import tavro.generated.resources.onboarding_posters_large
import tavro.generated.resources.onboarding_quality_1080p
import tavro.generated.resources.onboarding_quality_4k
import tavro.generated.resources.onboarding_quality_720p
import tavro.generated.resources.onboarding_quality_auto

internal object OnboardingDefaults {
    const val TOTAL_STEPS: Int = 5
    val QUALITY_OPTIONS: List<String> = listOf("Auto", "4K", "1080p", "720p")

    fun normalizeQuality(raw: String?): String =
        raw?.trim()?.takeIf { it in QUALITY_OPTIONS } ?: "Auto"
}

internal enum class OnboardingRegionTab {
    POPULAR,
    INDIA,
    ASIA,
    EUROPE,
    AMERICAS_MENA,
    ALL,
}


@Composable
internal fun rememberOnboardingHeadlineStyle(compactHeight: Boolean): TextStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = if (compactHeight) 32.sp else 40.sp,
    lineHeight = if (compactHeight) 34.sp else 40.sp,
    letterSpacing = (-0.03).em,
    color = Color.White,
)

@Composable
internal fun cardScaleDisplayLabel(mode: CardScaleMode): String = when (mode) {
    CardScaleMode.FLAGSHIP -> stringResource(Res.string.onboarding_posters_large)
    CardScaleMode.BALANCED -> stringResource(Res.string.onboarding_posters_balanced)
    CardScaleMode.COMPACT -> stringResource(Res.string.onboarding_posters_compact)
}

@Composable
internal fun glassStyleDisplayLabel(style: GlassStyle): String = when (style) {
    GlassStyle.LIQUID -> stringResource(Res.string.onboarding_glass_liquid)
    GlassStyle.FROSTED -> stringResource(Res.string.onboarding_glass_frosted)
}

@Composable
internal fun qualityDisplayLabel(quality: String): String = when (quality) {
    "4K" -> stringResource(Res.string.onboarding_quality_4k)
    "1080p" -> stringResource(Res.string.onboarding_quality_1080p)
    "720p" -> stringResource(Res.string.onboarding_quality_720p)
    else -> stringResource(Res.string.onboarding_quality_auto)
}
