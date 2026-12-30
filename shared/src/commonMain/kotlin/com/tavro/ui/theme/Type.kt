// TAVRO UI conversion chunk 1 (theme+icons) — source: sascio/TAVRO main app/src/main/java/com/tavro/ui/theme/Type.kt
// Status: commonMain-ready
// UI/UX unchanged per TAVRO rule. See ../README.md.
package com.tavro.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import tavro.generated.resources.Res
import tavro.generated.resources.inter_bold
import tavro.generated.resources.inter_medium
import tavro.generated.resources.inter_regular
import tavro.generated.resources.inter_semibold
import tavro.generated.resources.jetbrains_sans_bold
import tavro.generated.resources.jetbrains_sans_regular
import tavro.generated.resources.jetbrains_sans_semibold
import tavro.generated.resources.oswald_bold
import tavro.generated.resources.oswald_medium
import tavro.generated.resources.oswald_regular
import tavro.generated.resources.oswald_semibold

// CMP compose-resources Font() is @Composable, so the built-in families are
// composable getters (same names/syntax as the old top-level vals) instead of
// eager vals. remember keeps one FontFamily instance per call site so
// AppFontRuntime.apply equality checks do not churn on recomposition.
val JetBrainsSansFontFamily: FontFamily
    @Composable
    get() {
        val regular = Font(Res.font.jetbrains_sans_regular, FontWeight.Normal)
        val semiboldAsMedium = Font(Res.font.jetbrains_sans_semibold, FontWeight.Medium)
        val semibold = Font(Res.font.jetbrains_sans_semibold, FontWeight.SemiBold)
        val bold = Font(Res.font.jetbrains_sans_bold, FontWeight.Bold)
        return remember(regular, semiboldAsMedium, semibold, bold) {
            FontFamily(regular, semiboldAsMedium, semibold, bold)
        }
    }

val InterFontFamily: FontFamily
    @Composable
    get() {
        val regular = Font(Res.font.inter_regular, FontWeight.Normal)
        val medium = Font(Res.font.inter_medium, FontWeight.Medium)
        val semibold = Font(Res.font.inter_semibold, FontWeight.SemiBold)
        val bold = Font(Res.font.inter_bold, FontWeight.Bold)
        return remember(regular, medium, semibold, bold) {
            FontFamily(regular, medium, semibold, bold)
        }
    }

val OswaldFontFamily: FontFamily
    @Composable
    get() {
        val regular = Font(Res.font.oswald_regular, FontWeight.Normal)
        val medium = Font(Res.font.oswald_medium, FontWeight.Medium)
        val semibold = Font(Res.font.oswald_semibold, FontWeight.SemiBold)
        val bold = Font(Res.font.oswald_bold, FontWeight.Bold)
        return remember(regular, medium, semibold, bold) {
            FontFamily(regular, medium, semibold, bold)
        }
    }

/**
 * Reactive runtime font state observed by all [AppHeadingFontFamily], [AppFontFamily],
 * and [AppSmallFontFamily] call sites so switching built-in or imported fonts updates
 * live without restarting the Activity or losing scroll position.
 */
object AppFontRuntime {
    var headingFontFamily: FontFamily by mutableStateOf(FontFamily.SansSerif)
        private set
    var primaryFontFamily: FontFamily by mutableStateOf(FontFamily.SansSerif)
        private set
    var metaFontFamily: FontFamily by mutableStateOf(FontFamily.SansSerif)
        private set
    var fontGeneration: Int by mutableIntStateOf(0)
        private set

    fun apply(
        heading: FontFamily,
        primary: FontFamily,
        meta: FontFamily
    ) {
        if (headingFontFamily != heading || primaryFontFamily != primary || metaFontFamily != meta) {
            headingFontFamily = heading
            primaryFontFamily = primary
            metaFontFamily = meta
            fontGeneration++
        }
    }
}

val AppHeadingFontFamily: FontFamily
    get() = AppFontRuntime.headingFontFamily

val AppFontFamily: FontFamily
    get() = AppFontRuntime.primaryFontFamily

val AppSmallFontFamily: FontFamily
    get() = AppFontRuntime.metaFontFamily

object AppTypography {
    val displayHero: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 38.sp,
            color = TextPrimary
        )
    val displaySmall: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            color = TextPrimary
        )
    val titleLarge: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            color = TextPrimary
        )
    val headlineLarge: TextStyle
        get() = titleLarge
    val titleMedium: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            color = TextPrimary
        )
    val headlineMedium: TextStyle
        get() = titleMedium
    val titleSmall: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = TextPrimary
        )
    val headlineSmall: TextStyle
        get() = titleSmall
    val bodyLarge: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = TextPrimary
        )
    val bodyMedium: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = TextSecondary
        )
    val labelLarge: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.15.sp,
            color = TextPrimary
        )
    val labelMedium: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            color = TextSecondary
        )
    val labelSmall: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.25.sp,
            color = TextTertiary
        )
    val timeLabel: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            fontFeatureSettings = "tnum",
            color = TextPrimary
        )
    val badge: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.25.sp,
            fontFeatureSettings = "tnum",
            color = TextSecondary
        )
    val numeralDisplay: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 86.sp,
            lineHeight = 86.sp,
            fontFeatureSettings = "tnum",
            color = Color.Unspecified
        )
    val bodySmall: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            color = TextSecondary
        )
}

/**
 * Applies monospaced tabular numerals ("tnum") so dynamic counters, clocks,
 * progress percentages, bitrates, and countdowns never jitter horizontally.
 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Standardized typography for modal glass dialogs, bottom sheets, and clean sentence-case section titles.
 */
object AppGlassTypography {
    val sheetTitle: TextStyle
        get() = AppTypography.titleMedium.copy(
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            color = TavroColors.TextWhite96
        )
    val sheetSubtitle: TextStyle
        get() = AppTypography.bodySmall.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Normal,
            color = TavroColors.TextWhite54
        )
    val sectionTitle: TextStyle
        get() = AppTypography.titleSmall.copy(
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = TavroColors.TextWhite96
        )
    val sectionLabel: TextStyle
        get() = AppTypography.labelMedium.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = TavroColors.TextWhite54
        )
    val body: TextStyle
        get() = AppTypography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = TavroColors.TextWhite72
        )
    val caption: TextStyle
        get() = AppTypography.bodySmall.copy(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Normal,
            color = TavroColors.TextWhite54
        )
    val primaryButton: TextStyle
        get() = AppTypography.labelLarge.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = TavroColors.TextDark
        )
    val secondaryButton: TextStyle
        get() = AppTypography.labelLarge.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = TavroColors.TextWhite82
        )
}

val Typography: Typography
    get() = Typography(
        displayLarge = AppTypography.displayHero,
        displayMedium = AppTypography.displayHero,
        displaySmall = AppTypography.titleLarge,
        headlineLarge = AppTypography.titleLarge,
        headlineMedium = AppTypography.titleMedium,
        headlineSmall = AppTypography.titleSmall,
        titleLarge = AppTypography.titleLarge,
        titleMedium = AppTypography.titleMedium,
        titleSmall = AppTypography.titleSmall,
        bodyLarge = AppTypography.bodyLarge,
        bodyMedium = AppTypography.bodyMedium,
        bodySmall = AppTypography.bodySmall,
        labelLarge = AppTypography.labelLarge,
        labelMedium = AppTypography.labelMedium,
        labelSmall = AppTypography.labelSmall
    )
