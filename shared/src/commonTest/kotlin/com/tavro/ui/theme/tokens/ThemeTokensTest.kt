package com.tavro.ui.theme.tokens

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pins the transcribed theme tokens to the Android theme values they came
 * from. If a token drifts from the Android design, one of these fails.
 */
class ThemeTokensTest {

    @Test
    fun argbColorChannelsAndAlpha() {
        val c = ArgbColor(0xFF0B_0B0FL)
        assertEquals(0xFF, c.alpha)
        assertEquals(0x0B, c.red)
        assertEquals(0x0B, c.green)
        assertEquals(0x0F, c.blue)
        // Float alpha quantises to the nearest byte, like an ARGB conversion.
        assertEquals(0xF5FF_FFFFL, ArgbColor.white(0.96f).argb)
        assertEquals(0x9900_0000L, ArgbColor.black(0.60f).argb)
        assertEquals(0xF20F_1219L, ThemeColorTokens.GlassFallbackDark.argb)
    }

    @Test
    fun coreColoursMatchAndroidTheme() {
        assertEquals(0xFF0B_0B0FL, ThemeColorTokens.Background.argb)
        assertEquals(0xFF14_141AL, ThemeColorTokens.SurfaceLow.argb)
        assertEquals(0xFF1C_1C24L, ThemeColorTokens.SurfaceMid.argb)
        assertEquals(0xFF26_262FL, ThemeColorTokens.SurfaceHigh.argb)
        assertEquals(0xFFE5_0914L, ThemeColorTokens.Accent.argb)
        assertEquals(0xFFB3_B3BDL, ThemeColorTokens.TextSecondary.argb)
        assertEquals(0xD90E_1118L, ThemeColorTokens.GlassSurfaceNavbar.argb)
        assertEquals(0xFFF5_C518L, ThemeColorTokens.ImdbGold.argb)
    }

    @Test
    fun colorSchemeRolesAndAmoledOverrides() {
        val dark = ColorSchemeTokens.resolve(amoled = false)
        assertEquals(ThemeColorTokens.TextPrimary, dark.primary)
        assertEquals(ThemeColorTokens.Background, dark.onPrimary)
        assertEquals(ThemeColorTokens.Accent, dark.tertiary)
        assertEquals(ThemeColorTokens.SurfaceMid, dark.surfaceVariant)
        assertEquals(ThemeColorTokens.Outline, dark.outline)

        val amoled = ColorSchemeTokens.resolve(amoled = true)
        assertEquals(ArgbColor.Black, amoled.background)
        assertEquals(ArgbColor.Black, amoled.surface)
        assertEquals(0xFF0A_0A0AL, amoled.surfaceVariant.argb)
        // Non-overridden roles stay put.
        assertEquals(dark.primary, amoled.primary)
        assertEquals(dark.surfaceVariant, ThemeColorTokens.SurfaceMid)
    }

    @Test
    fun appSurfacesResolveLikeAndroidTheme() {
        val amoledBlur = AppSurfaceTokens.resolve(isAmoled = true, uiBlurEnabled = true)
        assertEquals(0xCC00_0000L, amoledBlur.scrim.argb)
        assertEquals(0xA607_080CL, amoledBlur.glassTint.argb)
        assertEquals(0x33FF_FFFFL, amoledBlur.outline.argb)
        assertTrue(amoledBlur.isAmoled)

        val amoledNoBlur = AppSurfaceTokens.resolve(isAmoled = true, uiBlurEnabled = false)
        assertEquals(0xF005_0507L, amoledNoBlur.glassTint.argb)

        val darkBlur = AppSurfaceTokens.resolve(isAmoled = false, uiBlurEnabled = true)
        assertEquals(ThemeColorTokens.GlassSurfaceNavbar, darkBlur.glassTint)
        val darkNoBlur = AppSurfaceTokens.resolve(isAmoled = false, uiBlurEnabled = false)
        assertEquals(0xEC10_1219L, darkNoBlur.glassTint.argb)
    }

    @Test
    fun dimensAndRadiiMatchAndroidTheme() {
        assertEquals(16f, ThemeDimensTokens.ScreenHorizontalMarginPhone)
        assertEquals(62f, ThemeDimensTokens.NavBarHeight)
        assertEquals(88f, ThemeDimensTokens.BottomClearanceFloating)
        assertEquals(0.5f, ThemeDimensTokens.HairlineWidth)
        assertEquals(2f / 3f, ThemeDimensTokens.PosterAspectRatio)
        assertEquals(48f, ThemeDimensTokens.tvHorizontalMarginDp(800f))
        assertEquals(60f, ThemeDimensTokens.tvHorizontalMarginDp(1200f))

        assertEquals(28f, ThemeRadiiTokens.Dialog)
        assertEquals(28f, ThemeRadiiTokens.Sheet)
        assertEquals(24f, ThemeRadiiTokens.Pill)
        // Concentric radius floors at xs.
        assertEquals(12f, ThemeRadiiTokens.concentricDp(28f, 16f))
        assertEquals(4f, ThemeRadiiTokens.concentricDp(8f, 16f))
    }

    @Test
    fun adaptiveBreakpointsMatchAndroidTheme() {
        assertEquals(WindowWidthClassToken.COMPACT, AdaptiveTokens.widthClass(599f))
        assertEquals(WindowWidthClassToken.MEDIUM, AdaptiveTokens.widthClass(600f))
        assertEquals(WindowWidthClassToken.MEDIUM, AdaptiveTokens.widthClass(839f))
        assertEquals(WindowWidthClassToken.EXPANDED, AdaptiveTokens.widthClass(840f))
        assertEquals(WindowHeightClassToken.COMPACT, AdaptiveTokens.heightClass(479f))
        assertEquals(WindowHeightClassToken.MEDIUM, AdaptiveTokens.heightClass(480f))
        assertEquals(WindowHeightClassToken.EXPANDED, AdaptiveTokens.heightClass(900f))
        assertTrue(AdaptiveTokens.isPhone(412f, 915f, isTv = false))
        assertTrue(!AdaptiveTokens.isPhone(412f, 915f, isTv = true))
        assertEquals(94f, AdaptiveTokens.bottomContentPaddingDp(true, 94f))
        assertEquals(28f, AdaptiveTokens.bottomContentPaddingDp(false, 94f))
    }

    @Test
    fun typographyScaleMatchesAndroidTheme() {
        val hero = ThemeTypographyTokens.DisplayHero
        assertEquals(FontRoleToken.HEADING, hero.fontRole)
        assertEquals(700, hero.fontWeight)
        assertEquals(34f, hero.fontSizeSp)
        assertEquals(38f, hero.lineHeightSp)

        assertEquals(ThemeTypographyTokens.TitleLarge, ThemeTypographyTokens.HeadlineLarge)
        assertNull(ThemeTypographyTokens.NumeralDisplay.color)
        assertTrue(ThemeTypographyTokens.TimeLabel.tabularNumbers)
        assertEquals(0.25f, ThemeTypographyTokens.LabelSmall.letterSpacingSp)

        val roles = TypographyRoleTokens.resolve(isTv = false)
        assertEquals(ThemeTypographyTokens.DisplayHero, roles.displayLarge)
        assertEquals(ThemeTypographyTokens.TitleLarge, roles.displaySmall)
        assertEquals(ThemeTypographyTokens.BodySmall, roles.bodySmall)

        val tv = TypographyRoleTokens.resolve(isTv = true)
        assertEquals(40f, tv.displayLarge.fontSizeSp)
        assertEquals(46f, tv.displayLarge.lineHeightSp)
        assertEquals(16f, tv.labelSmall.fontSizeSp)
        // TV scale changes size only, not role/weight/colour.
        assertEquals(roles.displayLarge.fontWeight, tv.displayLarge.fontWeight)
        assertEquals(roles.displayLarge.color, tv.displayLarge.color)
    }

    @Test
    fun builtInFontsKeepAndroidMapping() {
        assertEquals(3, BuiltInFontTokens.all.size)
        val jetBrains = BuiltInFontTokens.JetBrainsSans
        assertEquals(4, jetBrains.faces.size)
        // Semibold file serves both medium and semibold, as on Android.
        assertEquals("jetbrains_sans_semibold", jetBrains.faces[1].resourceName)
        assertEquals(500, jetBrains.faces[1].fontWeight)
        assertEquals("jetbrains_sans_semibold", jetBrains.faces[2].resourceName)
        assertEquals(600, jetBrains.faces[2].fontWeight)
        assertEquals(
            listOf("inter_regular", "inter_medium", "inter_semibold", "inter_bold"),
            BuiltInFontTokens.Inter.faces.map { it.resourceName },
        )
    }

    @Test
    fun fontScaleNormalisationMatchesAndroidTheme() {
        // Normalise on: system scale clamped to 1.15, factor 1.
        assertEquals(1.15f, FontScaleTokens.effectiveFontScale(1.3f, 1f, true))
        // Normalise off: system scale clamped to 1.6, then result to 1.65.
        assertEquals(1.6f, FontScaleTokens.effectiveFontScale(2f, 1f, false))
        assertEquals(1.65f, FontScaleTokens.effectiveFontScale(1.6f, 1.2f, false))
        assertEquals(0.82f, FontScaleTokens.effectiveFontScale(0.5f, 0.5f, true))
    }

    @Test
    fun glassStyleDefaultsAndIds() {
        assertEquals(GlassStyleToken.LIQUID, GlassStyleToken.fromId(null))
        assertEquals(GlassStyleToken.LIQUID, GlassStyleToken.fromId("unknown"))
        assertEquals(GlassStyleToken.FROSTED, GlassStyleToken.fromId("frosted"))
        assertEquals("liquid", GlassStyleToken.LIQUID.id)
        assertTrue(ThemeDefaultTokens.AmoledMode)
        assertTrue(ThemeDefaultTokens.UiBlurEnabled)
        assertEquals(GlassStyleToken.LIQUID, ThemeDefaultTokens.GlassStyle)
    }

    @Test
    fun frostedTintStacksMatchAndroidTheme() {
        val thin = FrostedGlassTokens.darkTints(FrostedGlassTokens.Material.THIN, isAmoled = false)
        assertEquals(2, thin.size)
        assertEquals(TintBlendMode.OVERLAY, thin[0].blendMode)
        assertEquals(ArgbColor(0xFFC4_CEE2L).withAlpha(0.20f), thin[0].color)
        assertEquals(ArgbColor(0xFF15_1924L).withAlpha(0.28f), thin[1].color)

        val regularAmoled = FrostedGlassTokens.darkTints(
            FrostedGlassTokens.Material.REGULAR, isAmoled = true,
        )
        assertEquals(ArgbColor(0xFF0C_0E14L).withAlpha(0.66f), regularAmoled[1].color)

        assertEquals(36f, FrostedGlassTokens.FrostBlurRadiusDp)
        assertEquals(24f, FrostedGlassTokens.BlurRadiusDp)
        assertEquals(
            ThemeColorTokens.GlassFallbackAmoled,
            FrostedGlassTokens.fallbackFill(isAmoled = true),
        )
        // Sheet fill needs both blur preference and platform capability.
        assertEquals(
            ThemeColorTokens.GlassBaseDark.withAlpha(0.60f),
            FrostedGlassTokens.sheetWindowFill(false, blurEnabled = true, supportsBackdropBlur = true),
        )
        assertEquals(
            ThemeColorTokens.GlassFallbackDark,
            FrostedGlassTokens.sheetWindowFill(false, blurEnabled = true, supportsBackdropBlur = false),
        )
    }

    @Test
    fun liquidGlassTokensMatchAndroidTheme() {
        assertEquals(2.8f, LiquidGlassTokens.CrystalBlurRadiusDp)
        assertEquals(8f, LiquidGlassTokens.OverlayCrystalBlurRadiusDp)
        assertEquals(16f, LiquidGlassTokens.DialogCrystalBlurRadiusDp)
        assertEquals(20f, LiquidGlassTokens.FallbackBlurRadiusDp)

        val chrome = LiquidGlassTokens.specFor(LiquidGlassPresetToken.FLOATING_CHROME)
        assertEquals(22f, chrome.refractionHeightDp)
        assertEquals(26f, chrome.refractionAmountDp)
        assertEquals(11f, chrome.opticalBlurRadiusDp)
        assertEquals(0.22f, chrome.dispersion)
        val header = LiquidGlassTokens.specFor(LiquidGlassPresetToken.HEADER_BAR)
        assertEquals(0f, header.pressRefractionBoostDp)
        assertEquals(2.2f, header.hardwarePreBlurRadiusDp)

        // Highlight alpha: base + press boost, capped.
        assertEquals(0.56f, LiquidGlassTokens.highlightAlpha(isAmoled = false))
        assertEquals(0.48f, LiquidGlassTokens.highlightAlpha(isAmoled = true))
        assertTrue(abs(LiquidGlassTokens.highlightAlpha(false, 1f) - 0.80f) < 0.001f)

        val crystal = LiquidGlassTokens.crystalTints(isAmoled = false)
        assertEquals(TintBlendMode.OVERLAY, crystal[0].blendMode)
        assertEquals(ArgbColor(0xFF12_1622L).withAlpha(0.22f), crystal[1].color)

        // Tilted light stays a unit vector; zero tilt keeps the key light.
        val still = LiquidGlassTokens.tiltedLightDirection(0f, 0f)
        val len = kotlin.math.hypot(still.x, still.y)
        assertTrue(abs(len - 1f) < 0.001f)
        assertTrue(still.x < 0f && still.y < 0f)
    }

    @Test
    fun windowBlurRadiusDecision() {
        assertEquals(0, resolveWindowBlurRadiusPx(false, false, 76, true))
        assertEquals(0, resolveWindowBlurRadiusPx(true, true, 76, true))
        assertEquals(0, resolveWindowBlurRadiusPx(true, false, 0, true))
        assertEquals(76, resolveWindowBlurRadiusPx(true, false, 76, false))
        assertEquals(51, resolveWindowBlurRadiusPx(true, false, 76, true))
        assertEquals(30, resolveWindowBlurRadiusPx(true, false, 40, true))
    }

    private fun capable(
        refraction: Boolean = true,
        blur: Boolean = true,
        source: Boolean = true,
        lowEnd: Boolean = false,
        separateWindow: Boolean = false,
    ) = GlassCapabilities(
        supportsRefraction = refraction,
        supportsBackdropBlur = blur,
        hasBackdropSource = source,
        isLowEndDevice = lowEnd,
        inSeparateWindow = separateWindow,
    )

    @Test
    fun glassCardModeDecisionMirrorsAndroidGating() {
        // Liquid + opt-in + capable device + source = live refraction.
        val live = resolveGlassCardStyle(
            GlassStyleToken.LIQUID, uiBlurEnabled = true, isAmoled = false,
            role = GlassSurfaceRoleToken.COMPACT_PILL,
            capabilities = capable(), useLiveRefraction = true,
        )
        assertEquals(GlassRenderMode.LIVE_REFRACTION, live.mode)
        assertEquals(8f, live.blurRadiusDp)
        assertEquals(0f, live.noiseFactor)

        // No refraction support (the iOS-shaped case): blur + tints fallback.
        val blurFallback = resolveGlassCardStyle(
            GlassStyleToken.LIQUID, uiBlurEnabled = true, isAmoled = false,
            role = GlassSurfaceRoleToken.MODAL_DIALOG,
            capabilities = capable(refraction = false), useLiveRefraction = true,
        )
        assertEquals(GlassRenderMode.BACKDROP_BLUR, blurFallback.mode)
        assertEquals(16f, blurFallback.blurRadiusDp)
        assertEquals(LiquidGlassTokens.dialogTints(false), blurFallback.tints)

        // Frosted style never refracts; it blurs with the regular tint stack.
        val frosted = resolveGlassCardStyle(
            GlassStyleToken.FROSTED, uiBlurEnabled = true, isAmoled = true,
            role = GlassSurfaceRoleToken.MODAL_DIALOG,
            capabilities = capable(), useLiveRefraction = true,
        )
        assertEquals(GlassRenderMode.BACKDROP_BLUR, frosted.mode)
        assertEquals(36f, frosted.blurRadiusDp)
        assertEquals(0.022f, frosted.noiseFactor)

        // Blur off, low-end, or no backdrop source: tint-only opaque fill.
        for (caps in listOf(
            capable(),
            capable(lowEnd = true),
            capable(source = false),
            capable(blur = false, refraction = false),
        )) {
            val style = resolveGlassCardStyle(
                GlassStyleToken.LIQUID,
                uiBlurEnabled = caps != capable(),
                isAmoled = false,
                role = GlassSurfaceRoleToken.COMPACT_PILL,
                capabilities = caps, useLiveRefraction = true,
            )
            assertEquals(GlassRenderMode.TINT_ONLY, style.mode)
            assertEquals(ThemeColorTokens.GlassFallbackDark, style.fallbackFill)
        }

        // Separate-window dialog with window blur: translucent window fill.
        val windowed = resolveGlassCardStyle(
            GlassStyleToken.LIQUID, uiBlurEnabled = true, isAmoled = false,
            role = GlassSurfaceRoleToken.MODAL_DIALOG,
            capabilities = capable(separateWindow = true), useLiveRefraction = true,
        )
        assertEquals(GlassRenderMode.TINT_ONLY, windowed.mode)
        assertEquals(
            LiquidGlassTokens.dialogWindowFill(isAmoled = false, blurEnabled = true),
            windowed.fallbackFill,
        )
    }

    @Test
    fun subtitlePresetsAndScrims() {
        assertEquals(6, SubtitleColorTokens.allPresets.size)
        assertEquals(SubtitleColorTokens.WarmCream, SubtitleColorTokens.resolve("cream"))
        assertEquals(SubtitleColorTokens.Rose, SubtitleColorTokens.resolve("PINK"))
        assertEquals(SubtitleColorTokens.White, SubtitleColorTokens.resolve(null))
        assertEquals("Warm Cream", SubtitleColorTokens.displayLabel("WARM_CREAM"))

        assertEquals(4, PlayerScrimTokens.TopStops.size)
        assertEquals(ArgbColor.black(0.64f), PlayerScrimTokens.TopStops.first().color)
        assertEquals(ArgbColor.Transparent, PlayerScrimTokens.TopStops.last().color)
        assertEquals(ArgbColor.black(0.88f), PlayerScrimTokens.BottomStops.last().color)
    }
}
