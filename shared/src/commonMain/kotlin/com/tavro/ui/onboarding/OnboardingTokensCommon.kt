package com.tavro.ui.onboarding

// Extracted from OnboardingAtmosphere.kt for commonMain; exclude the original
// OnboardingTokens declaration at PR #77 combine.
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors

/**
 * Onboarding Design Tokens & Atmosphere.
 * Delegates canonical colors, glass fills, hairlines, and radii to [ui/theme/].
 */
object OnboardingTokens {
    val DarkBackground: Color get() = TavroColors.Background
    val AmoledBackground: Color get() = TavroColors.AmoledBackground

    val GlassFill: Color = Color.White.copy(alpha = 0.07f)
    val GlassFillPressed: Color get() = TavroColors.SurfaceElevated
    val GlassFallbackFill: Color get() = TavroColors.GlassFallbackDark
    val GlassHairlineBorder: Color get() = TavroColors.HairlineBorder
    val HairlineDivider: Color get() = TavroColors.HairlineDivider

    // Soft Haze Atmosphere Blobs (delegating to canonical TavroColors ambient tones)
    val HazeIndigo: Color get() = TavroColors.AmbientIndigo
    val HazeRose: Color get() = TavroColors.AmbientRose
    val HazeTeal: Color get() = TavroColors.AmbientTeal

    val TextDarkButton: Color get() = TavroColors.TextDark
    val TextMuted55: Color get() = TavroColors.TextWhite54
    val TextMuted50: Color get() = TavroColors.TextWhite54
    val TextMuted45: Color get() = TavroColors.TextWhite45
    val TextMuted70: Color get() = TavroColors.TextWhite72
    val TextWhite90: Color get() = TavroColors.TextWhite88
    val TextWhite18: Color = Color.White.copy(alpha = 0.18f)

    val HairlineWidth: Dp get() = Dimens.HairlineWidth
}

