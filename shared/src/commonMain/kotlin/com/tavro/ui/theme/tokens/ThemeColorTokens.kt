package com.tavro.ui.theme.tokens

/**
 * Colour tokens transcribed value-for-value from the Android theme
 * (`ui/theme/Color.kt`, the colour-scheme block of `ui/theme/Theme.kt`,
 * `ui/theme/Scrims.kt`, `ui/theme/SubtitleColors.kt`).
 *
 * TAVRO is dark-only: there is no light scheme and no dynamic (wallpaper)
 * colour anywhere in the Android theme, so this file is the complete colour
 * system. AMOLED is a variant of the same scheme, not a separate theme.
 */
object ThemeColorTokens {

    // Semantic surfaces (calm dark design system)
    val Background = ArgbColor(0xFF0B_0B0FL)
    val SurfaceLow = ArgbColor(0xFF14_141AL) // cards, content rows, poster surfaces
    val SurfaceMid = ArgbColor(0xFF1C_1C24L) // bottom sheets, dialogs, search inputs
    val SurfaceHigh = ArgbColor(0xFF26_262FL) // selected pills, pressed surfaces
    val OverlayScrim = ArgbColor(0x9900_0000L) // 60% black scrim
    val Outline = ArgbColor(0x1AFF_FFFFL) // 10% white hairline border
    val BorderSubtle: ArgbColor get() = Outline

    val TextPrimary = ArgbColor(0xFFFF_FFFFL)
    val TextSecondary = ArgbColor(0xFFB3_B3BDL)
    val TextTertiary = ArgbColor(0xFF8A_8A96L)
    val TextWhite96 = ArgbColor.white(0.96f)
    val TextWhite72 = ArgbColor.white(0.72f)
    val TextWhite54 = ArgbColor.white(0.54f)

    val Accent = ArgbColor(0xFFE5_0914L)
    val Success = ArgbColor(0xFF34_C759L)
    val Warning = ArgbColor(0xFFFF_9F0AL)
    val Error = ArgbColor(0xFFFF_453AL)

    // Signal health and player tokens
    val SignalGood = ArgbColor(0xFF3D_DC97L)
    val SignalFair = ArgbColor(0xFFF5_B83DL)
    val SignalPoor = ArgbColor(0xFFFF_5A5FL)
    val GoldAccent = ArgbColor(0xFFD4_AF37L)

    // Background variants
    val AmoledBackground = ArgbColor(0xFF00_0000L)
    val LcdBackground = ArgbColor(0xFF09_090DL)

    // Translucent white surface steps
    val SurfaceSubtle = ArgbColor.white(0.06f)
    val SurfaceElevated = ArgbColor.white(0.10f)
    val SurfacePressed = ArgbColor.white(0.12f)
    val SurfaceSelected = ArgbColor.white(0.14f)
    val SurfaceDisabled = ArgbColor.white(0.04f)

    // Frosted glass fills and opaque non-blur fallbacks
    val GlassBaseDark = ArgbColor(0xFF0F_1219L)
    val GlassAmoledBase = ArgbColor(0xFF06_070AL)
    val GlassFallbackDark = GlassBaseDark.withAlpha(0.95f)
    val GlassFallbackAmoled = ArgbColor(0xFF05_0507L).withAlpha(0.95f)
    val GlassSurfaceNavbar = ArgbColor(0xD90E_1118L)
    val GlassBorder: ArgbColor get() = Outline
    val RefractiveGlassBorder: ArgbColor get() = Outline

    // Hairline borders and dividers
    val HairlineDividerSubtle = ArgbColor.white(0.08f)
    val HairlineDivider = ArgbColor.white(0.10f)
    val HairlineBorder = ArgbColor.white(0.16f)
    val HairlineBorderActive = ArgbColor.white(0.28f)
    val HairlineBorderBright: ArgbColor get() = HairlineBorderActive
    val HairlineBorderStrong: ArgbColor get() = HairlineBorderActive

    // Text contrast hierarchy
    val TextWhite88 = ArgbColor.white(0.88f)
    val TextWhite82 = ArgbColor.white(0.82f)
    val TextWhite45 = ArgbColor.white(0.45f)
    val TextWhite42 = ArgbColor.white(0.42f)
    val TextWhite38 = ArgbColor.white(0.38f)
    val TextMuted: ArgbColor get() = TextTertiary
    val TextDark: ArgbColor get() = Background

    // Semantic status and subtle pill backgrounds
    val DestructiveText = ArgbColor(0xFFFF_6B6BL)
    val DestructiveSurface = Error.withAlpha(0.14f)
    val SuccessSurface = Success.withAlpha(0.14f)
    val WarningSurface = Warning.withAlpha(0.14f)

    // Ambient backdrop washes
    val AmbientIndigo = ArgbColor(0xFF1E_243BL)
    val AmbientViolet = ArgbColor(0xFF28_213DL)
    val AmbientTeal = ArgbColor(0xFF16_2C33L)
    val AmbientRose = ArgbColor(0xFF33_1B26L)

    // Specular border gradient (top to bottom)
    val SpecularBorderStops: List<GradientStop> = listOf(
        GradientStop(0f, ArgbColor.white(0.22f)),
        GradientStop(1f, ArgbColor.white(0.04f)),
    )

    // Skeleton loading
    val SkeletonBase = ArgbColor(0xFF0F_1318L)
    val SkeletonHighlight = ArgbColor(0xFF1B_222BL)

    // Brand rating colours
    val ImdbGold = ArgbColor(0xFFF5_C518L)
    val RottenTomatoesFresh = ArgbColor(0xFFFA_320AL)
    val RottenTomatoesRotten = ArgbColor(0xFF00_B020L)

    /** Deprecated on Android in favour of [Warning]/[TextPrimary]; kept so
     * the token set covers every colour the Android theme declares. */
    val StarGold = ArgbColor(0xFFFF_D700L)
}

/**
 * Material colour-scheme roles as tokens. Only the roles the Android theme
 * sets explicitly are listed; the rest keep Material defaults there and must
 * keep doing so in any port. [amoled] applies the AMOLED overrides
 * (background/surface to pure black, surfaceVariant to near-black).
 */
data class ColorSchemeTokens(
    val primary: ArgbColor,
    val onPrimary: ArgbColor,
    val primaryContainer: ArgbColor,
    val onPrimaryContainer: ArgbColor,
    val secondary: ArgbColor,
    val onSecondary: ArgbColor,
    val secondaryContainer: ArgbColor,
    val onSecondaryContainer: ArgbColor,
    val tertiary: ArgbColor,
    val background: ArgbColor,
    val onBackground: ArgbColor,
    val surface: ArgbColor,
    val onSurface: ArgbColor,
    val surfaceVariant: ArgbColor,
    val onSurfaceVariant: ArgbColor,
    val outline: ArgbColor,
    val error: ArgbColor,
) {
    companion object {
        fun resolve(amoled: Boolean): ColorSchemeTokens {
            val base = ColorSchemeTokens(
                primary = ThemeColorTokens.TextPrimary,
                onPrimary = ThemeColorTokens.Background,
                primaryContainer = ThemeColorTokens.SurfaceHigh,
                onPrimaryContainer = ThemeColorTokens.TextPrimary,
                secondary = ThemeColorTokens.TextPrimary,
                onSecondary = ThemeColorTokens.Background,
                secondaryContainer = ThemeColorTokens.SurfaceLow,
                onSecondaryContainer = ThemeColorTokens.TextPrimary,
                tertiary = ThemeColorTokens.Accent,
                background = ThemeColorTokens.Background,
                onBackground = ThemeColorTokens.TextPrimary,
                surface = ThemeColorTokens.SurfaceLow,
                onSurface = ThemeColorTokens.TextPrimary,
                surfaceVariant = ThemeColorTokens.SurfaceMid,
                onSurfaceVariant = ThemeColorTokens.TextSecondary,
                outline = ThemeColorTokens.Outline,
                error = ThemeColorTokens.Error,
            )
            return if (amoled) {
                base.copy(
                    background = ArgbColor.Black,
                    surface = ArgbColor.Black,
                    surfaceVariant = ArgbColor(0xFF0A_0A0AL),
                )
            } else {
                base
            }
        }
    }
}

/**
 * The app-surfaces bundle the theme provides to glass chrome: scrim, glass
 * tint and outline for the current AMOLED / UI-blur combination. Mirrors the
 * resolution in the Android theme exactly, including the near-opaque glass
 * tint used when blur is off.
 */
data class AppSurfaceTokens(
    val scrim: ArgbColor,
    val glassTint: ArgbColor,
    val outline: ArgbColor,
    val isAmoled: Boolean,
) {
    companion object {
        /** Composition-local default before the theme resolves preferences. */
        val Default = AppSurfaceTokens(
            scrim = ArgbColor(0x9900_0000L),
            glassTint = ArgbColor(0xD90E_1118L),
            outline = ArgbColor(0x1AFF_FFFFL),
            isAmoled = false,
        )

        fun resolve(isAmoled: Boolean, uiBlurEnabled: Boolean): AppSurfaceTokens =
            if (isAmoled) {
                AppSurfaceTokens(
                    scrim = ArgbColor(0xCC00_0000L),
                    glassTint = if (uiBlurEnabled) {
                        ArgbColor(0xA607_080CL)
                    } else {
                        ArgbColor(0xF005_0507L)
                    },
                    outline = ArgbColor(0x33FF_FFFFL),
                    isAmoled = true,
                )
            } else {
                AppSurfaceTokens(
                    scrim = ThemeColorTokens.OverlayScrim,
                    glassTint = if (uiBlurEnabled) {
                        ThemeColorTokens.GlassSurfaceNavbar
                    } else {
                        ArgbColor(0xEC10_1219L)
                    },
                    outline = ThemeColorTokens.Outline,
                    isAmoled = false,
                )
            }
    }
}

/** Player scrim gradients, top and bottom, as gradient-stop tokens. */
object PlayerScrimTokens {
    val TopStops: List<GradientStop> = listOf(
        GradientStop(0.00f, ArgbColor.black(0.64f)),
        GradientStop(0.40f, ArgbColor.black(0.38f)),
        GradientStop(0.70f, ArgbColor.black(0.14f)),
        GradientStop(1.00f, ArgbColor.Transparent),
    )

    val BottomStops: List<GradientStop> = listOf(
        GradientStop(0.00f, ArgbColor.Transparent),
        GradientStop(0.30f, ArgbColor.black(0.20f)),
        GradientStop(0.65f, ArgbColor.black(0.60f)),
        GradientStop(1.00f, ArgbColor.black(0.88f)),
    )
}

/**
 * Subtitle colour presets. These are user content customisation presets,
 * not UI chrome tokens; the ids are the persisted preference values.
 */
object SubtitleColorTokens {
    val White = ArgbColor(0xFFFF_FFFFL)
    val WarmCream = ArgbColor(0xFFFF_F4D6L)
    val Yellow = ArgbColor(0xFFFA_CC15L)
    val Cyan = ArgbColor(0xFF38_BDF8L)
    val Green = ArgbColor(0xFF4A_DE80L)
    val Rose = ArgbColor(0xFFFF_B8CEL)

    val allPresets: List<Pair<String, ArgbColor>> = listOf(
        "WHITE" to White,
        "WARM_CREAM" to WarmCream,
        "YELLOW" to Yellow,
        "CYAN" to Cyan,
        "GREEN" to Green,
        "ROSE" to Rose,
    )

    fun resolve(colorName: String?): ArgbColor = when (colorName?.trim()?.uppercase()) {
        "WARM_CREAM", "CREAM" -> WarmCream
        "YELLOW" -> Yellow
        "CYAN" -> Cyan
        "GREEN" -> Green
        "ROSE", "PINK" -> Rose
        else -> White
    }

    fun displayLabel(colorName: String?): String = when (colorName?.trim()?.uppercase()) {
        "WARM_CREAM", "CREAM" -> "Warm Cream"
        "YELLOW" -> "Yellow"
        "CYAN" -> "Cyan"
        "GREEN" -> "Green"
        "ROSE", "PINK" -> "Rose"
        else -> "White"
    }
}
