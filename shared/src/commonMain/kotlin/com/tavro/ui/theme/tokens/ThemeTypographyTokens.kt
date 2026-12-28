package com.tavro.ui.theme.tokens

/**
 * Typography tokens transcribed from the Android theme (`ui/theme/Type.kt`
 * and the TV scale in `ui/theme/Adaptive.kt`).
 *
 * A text style here is numbers plus a font *role*: which of the three
 * runtime font slots it draws from. The Android side resolves roles through
 * its runtime font state (built-in families or a user-imported font); the
 * sizes, weights, spacing and colours are fixed design values and live here.
 * A null [TextStyleToken.color] means "unspecified" (inherit), matching the
 * one Android style that leaves colour unset.
 */
enum class FontRoleToken {
    HEADING,
    PRIMARY,
    META,
}

data class TextStyleToken(
    val fontRole: FontRoleToken,
    /** Numeric weight: 400 normal, 500 medium, 600 semibold, 700 bold. */
    val fontWeight: Int,
    val fontSizeSp: Float,
    val lineHeightSp: Float,
    val letterSpacingSp: Float = 0f,
    val color: ArgbColor? = null,
    /** Tabular numerals ("tnum") so counters and clocks never jitter. */
    val tabularNumbers: Boolean = false,
) {
    fun withSize(fontSizeSp: Float, lineHeightSp: Float): TextStyleToken =
        copy(fontSizeSp = fontSizeSp, lineHeightSp = lineHeightSp)
}

/** One font file of a built-in family, by resource name and weight. */
data class FontFaceToken(val resourceName: String, val fontWeight: Int)

data class FontFamilyToken(val name: String, val faces: List<FontFaceToken>)

/**
 * The three built-in font families. Resource names are the Android font
 * resource names; a resources migration keeps the same file names, so the
 * mapping survives the move. Note the JetBrains Sans semibold file is
 * mapped to both medium and semibold on Android — kept exactly, so text
 * weight rendering does not change.
 */
object BuiltInFontTokens {
    val JetBrainsSans = FontFamilyToken(
        name = "JetBrains Sans",
        faces = listOf(
            FontFaceToken("jetbrains_sans_regular", 400),
            FontFaceToken("jetbrains_sans_semibold", 500),
            FontFaceToken("jetbrains_sans_semibold", 600),
            FontFaceToken("jetbrains_sans_bold", 700),
        ),
    )

    val Inter = FontFamilyToken(
        name = "Inter",
        faces = listOf(
            FontFaceToken("inter_regular", 400),
            FontFaceToken("inter_medium", 500),
            FontFaceToken("inter_semibold", 600),
            FontFaceToken("inter_bold", 700),
        ),
    )

    val Oswald = FontFamilyToken(
        name = "Oswald",
        faces = listOf(
            FontFaceToken("oswald_regular", 400),
            FontFaceToken("oswald_medium", 500),
            FontFaceToken("oswald_semibold", 600),
            FontFaceToken("oswald_bold", 700),
        ),
    )

    val all: List<FontFamilyToken> = listOf(JetBrainsSans, Inter, Oswald)
}

/** The app type scale. Headline roles alias the matching title style. */
object ThemeTypographyTokens {
    val DisplayHero = TextStyleToken(
        FontRoleToken.HEADING, 700, 34f, 38f, color = ThemeColorTokens.TextPrimary,
    )
    val DisplaySmall = TextStyleToken(
        FontRoleToken.HEADING, 600, 28f, 34f, color = ThemeColorTokens.TextPrimary,
    )
    val TitleLarge = TextStyleToken(
        FontRoleToken.HEADING, 600, 22f, 28f, color = ThemeColorTokens.TextPrimary,
    )
    val HeadlineLarge: TextStyleToken get() = TitleLarge
    val TitleMedium = TextStyleToken(
        FontRoleToken.HEADING, 600, 18f, 24f, color = ThemeColorTokens.TextPrimary,
    )
    val HeadlineMedium: TextStyleToken get() = TitleMedium
    val TitleSmall = TextStyleToken(
        FontRoleToken.HEADING, 600, 16f, 22f, color = ThemeColorTokens.TextPrimary,
    )
    val HeadlineSmall: TextStyleToken get() = TitleSmall
    val BodyLarge = TextStyleToken(
        FontRoleToken.PRIMARY, 400, 16f, 24f, color = ThemeColorTokens.TextPrimary,
    )
    val BodyMedium = TextStyleToken(
        FontRoleToken.PRIMARY, 400, 14f, 20f, color = ThemeColorTokens.TextSecondary,
    )
    val LabelLarge = TextStyleToken(
        FontRoleToken.META, 600, 14f, 18f,
        letterSpacingSp = 0.15f, color = ThemeColorTokens.TextPrimary,
    )
    val LabelMedium = TextStyleToken(
        FontRoleToken.META, 500, 12f, 16f,
        letterSpacingSp = 0.2f, color = ThemeColorTokens.TextSecondary,
    )
    val LabelSmall = TextStyleToken(
        FontRoleToken.META, 500, 11f, 14f,
        letterSpacingSp = 0.25f, color = ThemeColorTokens.TextTertiary,
    )
    val TimeLabel = TextStyleToken(
        FontRoleToken.META, 500, 12f, 16f,
        letterSpacingSp = 0.2f, color = ThemeColorTokens.TextPrimary,
        tabularNumbers = true,
    )
    val Badge = TextStyleToken(
        FontRoleToken.META, 600, 11f, 14f,
        letterSpacingSp = 0.25f, color = ThemeColorTokens.TextSecondary,
        tabularNumbers = true,
    )
    val NumeralDisplay = TextStyleToken(
        FontRoleToken.HEADING, 700, 86f, 86f,
        color = null, tabularNumbers = true,
    )
    val BodySmall = TextStyleToken(
        FontRoleToken.META, 500, 12f, 16f,
        letterSpacingSp = 0.2f, color = ThemeColorTokens.TextSecondary,
    )
}

/** Typography for modal glass dialogs, sheets and section titles. */
object GlassTypographyTokens {
    val SheetTitle: TextStyleToken = ThemeTypographyTokens.TitleMedium.copy(
        fontSizeSp = 20f, lineHeightSp = 24f, fontWeight = 700,
        color = ThemeColorTokens.TextWhite96,
    )
    val SheetSubtitle: TextStyleToken = ThemeTypographyTokens.BodySmall.copy(
        fontSizeSp = 13f, lineHeightSp = 18f, fontWeight = 400,
        color = ThemeColorTokens.TextWhite54,
    )
    val SectionTitle: TextStyleToken = ThemeTypographyTokens.TitleSmall.copy(
        fontSizeSp = 16f, lineHeightSp = 22f, fontWeight = 600,
        color = ThemeColorTokens.TextWhite96,
    )
    val SectionLabel: TextStyleToken = ThemeTypographyTokens.LabelMedium.copy(
        fontSizeSp = 13f, lineHeightSp = 18f, fontWeight = 500,
        color = ThemeColorTokens.TextWhite54,
    )
    val Body: TextStyleToken = ThemeTypographyTokens.BodyMedium.copy(
        fontSizeSp = 14f, lineHeightSp = 20f,
        color = ThemeColorTokens.TextWhite72,
    )
    val Caption: TextStyleToken = ThemeTypographyTokens.BodySmall.copy(
        fontSizeSp = 12f, lineHeightSp = 16f, fontWeight = 400,
        color = ThemeColorTokens.TextWhite54,
    )
    val PrimaryButton: TextStyleToken = ThemeTypographyTokens.LabelLarge.copy(
        fontSizeSp = 14f, lineHeightSp = 18f,
        color = ThemeColorTokens.TextDark,
    )
    val SecondaryButton: TextStyleToken = ThemeTypographyTokens.LabelLarge.copy(
        fontSizeSp = 14f, lineHeightSp = 18f, fontWeight = 500,
        color = ThemeColorTokens.TextWhite82,
    )
}

/**
 * Material typography roles mapped onto the app scale, exactly as the
 * Android theme wires them, plus the enlarged TV variant. Role names are
 * Material's; the values are TAVRO's.
 */
data class TypographyRoleTokens(
    val displayLarge: TextStyleToken,
    val displayMedium: TextStyleToken,
    val displaySmall: TextStyleToken,
    val headlineLarge: TextStyleToken,
    val headlineMedium: TextStyleToken,
    val headlineSmall: TextStyleToken,
    val titleLarge: TextStyleToken,
    val titleMedium: TextStyleToken,
    val titleSmall: TextStyleToken,
    val bodyLarge: TextStyleToken,
    val bodyMedium: TextStyleToken,
    val bodySmall: TextStyleToken,
    val labelLarge: TextStyleToken,
    val labelMedium: TextStyleToken,
    val labelSmall: TextStyleToken,
) {
    companion object {
        fun resolve(isTv: Boolean): TypographyRoleTokens {
            val t = ThemeTypographyTokens
            val base = TypographyRoleTokens(
                displayLarge = t.DisplayHero,
                displayMedium = t.DisplayHero,
                displaySmall = t.TitleLarge,
                headlineLarge = t.TitleLarge,
                headlineMedium = t.TitleMedium,
                headlineSmall = t.TitleSmall,
                titleLarge = t.TitleLarge,
                titleMedium = t.TitleMedium,
                titleSmall = t.TitleSmall,
                bodyLarge = t.BodyLarge,
                bodyMedium = t.BodyMedium,
                bodySmall = t.BodySmall,
                labelLarge = t.LabelLarge,
                labelMedium = t.LabelMedium,
                labelSmall = t.LabelSmall,
            )
            if (!isTv) return base
            return TypographyRoleTokens(
                displayLarge = t.DisplayHero.withSize(40f, 46f),
                displayMedium = t.DisplayHero.withSize(36f, 42f),
                displaySmall = t.TitleLarge.withSize(28f, 34f),
                headlineLarge = t.TitleLarge.withSize(28f, 34f),
                headlineMedium = t.TitleMedium.withSize(22f, 28f),
                headlineSmall = t.TitleSmall.withSize(18f, 24f),
                titleLarge = t.TitleLarge.withSize(24f, 30f),
                titleMedium = t.TitleMedium.withSize(20f, 26f),
                titleSmall = t.TitleSmall.withSize(18f, 24f),
                bodyLarge = t.BodyLarge.withSize(18f, 26f),
                bodyMedium = t.BodyMedium.withSize(16f, 22f),
                bodySmall = t.BodySmall.withSize(16f, 22f),
                labelLarge = t.LabelLarge.withSize(16f, 22f),
                labelMedium = t.LabelMedium.withSize(16f, 22f),
                labelSmall = t.LabelSmall.withSize(16f, 22f),
            )
        }
    }
}

/**
 * Font-scale normalisation the theme applies on top of the system scale:
 * clamp the system font scale, multiply by the user's text-scale factor,
 * clamp the result. Pure arithmetic; the platform supplies the system
 * font scale and the preference supplies the factor.
 */
object FontScaleTokens {
    const val NormalizeSystemMin: Float = 0.92f
    const val NormalizeSystemMax: Float = 1.15f
    const val RawSystemMin: Float = 0.85f
    const val RawSystemMax: Float = 1.6f
    const val EffectiveMin: Float = 0.82f
    const val EffectiveMax: Float = 1.65f

    fun effectiveFontScale(
        systemFontScale: Float,
        textScaleFactor: Float,
        displayNormalizeEnabled: Boolean,
    ): Float {
        val sysScale = if (displayNormalizeEnabled) {
            systemFontScale.coerceIn(NormalizeSystemMin, NormalizeSystemMax)
        } else {
            systemFontScale.coerceIn(RawSystemMin, RawSystemMax)
        }
        return (sysScale * textScaleFactor).coerceIn(EffectiveMin, EffectiveMax)
    }
}
