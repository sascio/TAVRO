package com.tavro.ui.theme.tokens

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Glass theme tokens and the glass render-mode decision, transcribed from
 * the Android theme (`GlassDefaults.kt`, `TavroGlassTokens.kt`,
 * `LiquidGlassTokens.kt`, and the gating inside the glass card modifier).
 *
 * The design values — blur radii, tint stacks, alphas, optical constants —
 * are platform-neutral and live here. How a platform *renders* them is not:
 * Android draws refraction with a runtime shader and blur through its
 * backdrop pipeline; another platform may only manage blur plus tints, or
 * tints alone. [resolveGlassCardStyle] is where that decision lands: the
 * platform reports capabilities, the shared code picks the mode, and the
 * tint stack / fallback fill for the mode come from these tokens, so the
 * look degrades along one designed path instead of per-screen improvisation.
 */

/** User-selectable glass style. [id] is the persisted preference value. */
enum class GlassStyleToken(val id: String, val label: String, val description: String) {
    FROSTED("frosted", "Frosted Glass", "Subtle 24dp frosted acrylic backdrop blur"),
    LIQUID("liquid", "Liquid Glass", "Optical light bending, edge refraction, and fluid lens morphing");

    companion object {
        /** Liquid is the default style; unknown ids resolve to it. */
        fun fromId(id: String?): GlassStyleToken =
            entries.firstOrNull { it.id == id } ?: LIQUID
    }
}

/**
 * Theme preference defaults, as the Android theme resolves them before/without
 * stored preferences: AMOLED on, UI blur on, liquid glass, haptics on,
 * reduce-motion off (the system setting can still turn it on).
 */
object ThemeDefaultTokens {
    const val AmoledMode: Boolean = true
    const val UiBlurEnabled: Boolean = true
    val GlassStyle: GlassStyleToken = GlassStyleToken.LIQUID
    const val HapticFeedbackEnabled: Boolean = true
    const val ReduceMotion: Boolean = false
}

/** Shared constants for frosted floating chrome (navbar, hero pill). */
object GlassChromeTokens {
    const val BlurRadiusDp: Float = 24f
    const val TintAlpha: Float = 0.08f
    val TintColor: ArgbColor = ArgbColor.white(TintAlpha)
    const val NoiseFactor: Float = 0.045f

    val NavbarFallbackColor: ArgbColor = ThemeColorTokens.GlassBaseDark.withAlpha(0.88f)
    val NavbarAmoledFallbackColor: ArgbColor = ThemeColorTokens.GlassAmoledBase.withAlpha(0.94f)
    val PillFallbackColor: ArgbColor = ArgbColor.white(0.16f)

    fun navbarFallback(isAmoled: Boolean): ArgbColor =
        if (isAmoled) NavbarAmoledFallbackColor else NavbarFallbackColor
}

/**
 * Frosted-glass material tokens: blur radii, noise, the calibrated dark
 * tint stacks per material thickness, and the opaque fills used when blur
 * is unavailable.
 */
object FrostedGlassTokens {
    const val BlurRadiusDp: Float = 24f
    const val BlurRadiusCompactDp: Float = 18f
    const val RadiusDialogDp: Float = ThemeRadiiTokens.Dialog
    const val RadiusSheetDp: Float = ThemeRadiiTokens.Sheet
    const val RadiusPillDp: Float = ThemeRadiiTokens.Pill
    const val HairlineWidthDp: Float = ThemeDimensTokens.HairlineWidth
    val HairlineBorder: ArgbColor get() = ThemeColorTokens.HairlineBorder
    val HairlineDivider: ArgbColor get() = ThemeColorTokens.HairlineDivider

    const val ScrimAlpha: Float = 0.65f
    const val NoiseFactor: Float = 0.045f
    const val FrostNoiseFactor: Float = 0.022f

    val BaseDark: ArgbColor get() = ThemeColorTokens.GlassBaseDark
    val TextDark: ArgbColor get() = ThemeColorTokens.TextDark

    /** Specular border gradient stops, top to bottom. */
    val SpecularBorderStops: List<GradientStop> = listOf(
        GradientStop(0f, ArgbColor.white(0.28f)),
        GradientStop(0.5f, ArgbColor.white(0.12f)),
        GradientStop(1f, ArgbColor.white(0.18f)),
    )

    /** Silky cloud diffusion radius for frosted chrome. */
    const val FrostBlurRadiusDp: Float = 36f

    /** Dark-mode material thickness tiers. */
    enum class Material { ULTRA_THIN, THIN, REGULAR, THICK }

    fun darkFillColor(material: Material, isAmoled: Boolean = false): ArgbColor =
        when (material) {
            Material.ULTRA_THIN -> if (isAmoled) {
                ArgbColor(0xFF0E_1017L).withAlpha(0.24f)
            } else {
                ArgbColor(0xFF14_1824L).withAlpha(0.18f)
            }
            Material.THIN -> if (isAmoled) {
                ArgbColor(0xFF0E_1017L).withAlpha(0.36f)
            } else {
                ArgbColor(0xFF15_1924L).withAlpha(0.28f)
            }
            Material.REGULAR -> if (isAmoled) {
                ArgbColor(0xFF0C_0E14L).withAlpha(0.66f)
            } else {
                ArgbColor(0xFF14_1720L).withAlpha(0.56f)
            }
            Material.THICK -> if (isAmoled) {
                ArgbColor(0xFF09_0B10L).withAlpha(0.82f)
            } else {
                ArgbColor(0xFF11_131BL).withAlpha(0.74f)
            }
        }

    /**
     * Two-layer tint stack: a soft overlay vibrancy lift that preserves
     * backdrop chroma, then the translucent dark fill.
     */
    fun darkTints(
        material: Material,
        isAmoled: Boolean = false,
        customFill: ArgbColor? = null,
    ): List<TintLayer> {
        val overlayColor = when (material) {
            Material.ULTRA_THIN -> ArgbColor(0xFFC8_D2E8L).withAlpha(0.18f)
            Material.THIN -> ArgbColor(0xFFC4_CEE2L).withAlpha(0.20f)
            Material.REGULAR -> ArgbColor(0xFFB4_BED2L).withAlpha(0.20f)
            Material.THICK -> ArgbColor(0xFFA2_ACC0L).withAlpha(0.16f)
        }
        val fillColor = customFill ?: darkFillColor(material, isAmoled)
        return listOf(
            TintLayer(overlayColor, TintBlendMode.OVERLAY),
            TintLayer(fillColor),
        )
    }

    fun cardFill(isAmoled: Boolean): ArgbColor =
        if (isAmoled) {
            ThemeColorTokens.GlassAmoledBase.withAlpha(0.60f)
        } else {
            BaseDark.withAlpha(0.54f)
        }

    fun chromeFill(isAmoled: Boolean): ArgbColor =
        if (isAmoled) {
            ThemeColorTokens.GlassAmoledBase.withAlpha(0.72f)
        } else {
            BaseDark.withAlpha(0.66f)
        }

    /** Opaque fill when no blur material can be drawn. */
    fun fallbackFill(isAmoled: Boolean): ArgbColor =
        if (isAmoled) ThemeColorTokens.GlassFallbackAmoled else ThemeColorTokens.GlassFallbackDark

    fun backdropBaseColor(isAmoled: Boolean): ArgbColor =
        if (isAmoled) ThemeColorTokens.AmoledBackground else ThemeColorTokens.Background

    /**
     * Sheet container fill. [supportsBackdropBlur] is the platform capability
     * (Android: API 31+); without it, or with blur off, the opaque fallback
     * fill is used.
     */
    fun sheetWindowFill(
        isAmoled: Boolean,
        blurEnabled: Boolean,
        supportsBackdropBlur: Boolean,
    ): ArgbColor =
        if (blurEnabled && supportsBackdropBlur) {
            if (isAmoled) {
                ThemeColorTokens.GlassAmoledBase.withAlpha(0.66f)
            } else {
                BaseDark.withAlpha(0.60f)
            }
        } else {
            fallbackFill(isAmoled)
        }

    fun resolveSheetContainerColor(
        isLiquidGlass: Boolean,
        isAmoled: Boolean,
        blurEnabled: Boolean,
        supportsBackdropBlur: Boolean,
    ): ArgbColor =
        if (isLiquidGlass && blurEnabled && supportsBackdropBlur) {
            LiquidGlassTokens.sheetWindowFill(isAmoled = isAmoled, blurEnabled = true)
        } else {
            sheetWindowFill(isAmoled, blurEnabled, supportsBackdropBlur)
        }
}

/**
 * OS-window blur radius decision for dialogs/sheets in separate windows:
 * liquid glass uses a reduced radius with a floor, frosted uses the
 * requested radius, disabled/dismissing means no blur. Pure arithmetic;
 * applying it to a window is platform work.
 */
fun resolveWindowBlurRadiusPx(
    enabled: Boolean,
    dismissing: Boolean,
    requestedBlurPx: Int,
    isLiquidGlass: Boolean,
): Int {
    if (!enabled || dismissing || requestedBlurPx <= 0) return 0
    return if (isLiquidGlass) {
        (requestedBlurPx * 0.68f).toInt().coerceAtLeast(30)
    } else {
        requestedBlurPx
    }
}

/** Frosted header-bar tokens: smoked grey tints and bottom rim glow. */
object FrostedHeaderTokens {
    const val BlurRadiusDp: Float = FrostedGlassTokens.FrostBlurRadiusDp
    const val NoiseFactor: Float = FrostedGlassTokens.FrostNoiseFactor
    const val BottomGlowHeightDp: Float = 6f
    const val BottomRimWidthDp: Float = 0.75f
    const val BottomGlowAlpha: Float = 0.08f
    val BottomGlowColor: ArgbColor = ArgbColor(0xFF9B_A2B2L)
    const val ProgressiveFeatherStartIntensity: Float = 1.0f
    const val ProgressiveFeatherEndIntensity: Float = 0.12f

    fun fallbackColor(isAmoled: Boolean): ArgbColor =
        if (isAmoled) {
            ThemeColorTokens.GlassAmoledBase.withAlpha(0.94f)
        } else {
            ThemeColorTokens.GlassBaseDark.withAlpha(0.88f)
        }

    fun tints(isAmoled: Boolean): List<TintLayer> = listOf(
        TintLayer(ArgbColor(0xFFA6_AEBFL).withAlpha(0.16f), TintBlendMode.OVERLAY),
        TintLayer(
            if (isAmoled) {
                ArgbColor(0xFF0C_0E14L).withAlpha(0.56f)
            } else {
                ArgbColor(0xFF15_1822L).withAlpha(0.48f)
            },
        ),
    )

    /** Bottom rim gradient stops, left to right. */
    fun bottomRimStops(isAmoled: Boolean): List<GradientStop> {
        val base = ArgbColor(0xFFA8_AFBD)
        return listOf(
            GradientStop(0.0f, base.withAlpha(if (isAmoled) 0.12f else 0.16f)),
            GradientStop(0.30f, base.withAlpha(if (isAmoled) 0.24f else 0.30f)),
            GradientStop(0.70f, base.withAlpha(if (isAmoled) 0.20f else 0.26f)),
            GradientStop(1.0f, base.withAlpha(if (isAmoled) 0.10f else 0.14f)),
        )
    }
}

/** Optical geometry presets for liquid-glass surfaces. */
enum class LiquidGlassPresetToken {
    FLOATING_CHROME,
    COMPACT_PILL,
    RAIL,
    HEADER_BAR,
}

/** Surface material tone variant for liquid-glass buttons and capsules. */
enum class LiquidGlassVariantToken {
    DARK_CRYSTAL,
    PROMINENT_LIGHT,
}

/** Resolved optical parameters for a [LiquidGlassPresetToken]. Dp values. */
data class LiquidGlassSpecToken(
    val refractionHeightDp: Float,
    val refractionAmountDp: Float,
    val pressRefractionBoostDp: Float,
    val opticalBlurRadiusDp: Float,
    val hardwarePreBlurRadiusDp: Float = 1.6f,
    val dispersion: Float,
    val depthEffect: Float,
    val strokeWidthDp: Float,
    val strokeBlurRadiusDp: Float,
)

data class LightDirection(val x: Float, val y: Float)

/**
 * Liquid-glass optical tokens. On Android these feed a runtime shader
 * (refraction, dispersion, rim light). A platform without that shader
 * still uses the glaze/tint/alpha values here for the blur-plus-tints
 * fallback, so the fallback is the same design minus the lens bending.
 */
object LiquidGlassTokens {

    // Backdrop vibrancy colour-matrix constants
    const val VibrancySaturation: Float = 1.20f
    const val VibrancyContrast: Float = 1.04f
    const val VibrancyBrightness: Float = 4f

    // Primary key-light direction and counter-light
    const val KeyLightDirX: Float = -0.58f
    const val KeyLightDirY: Float = -0.815f
    const val KeyLightFalloff: Float = 1.85f
    const val CounterLightScale: Float = 0.52f
    const val CounterLightFalloff: Float = 2.25f
    const val AmbientPerimeterRim: Float = 0.08f

    // Tilt-reactive specular and backdrop-adaptive constants
    const val TiltLightMaxRadians: Float = 0.34f
    const val AdaptiveBrightDarken: Float = 0.14f
    const val AdaptiveDarkLift: Float = 0.028f
    const val InnerRimColorBleed: Float = 0.22f
    const val CornerSpecularBoost: Float = 0.42f

    // Prismatic grazing caustics and tap refractive ripple
    const val PrismaticCausticChrome: Float = 0.20f
    const val PrismaticCausticPill: Float = 0.14f
    const val TapRippleMaxPullPx: Float = 4.2f
    const val TapRippleDurationMs: Int = 340

    // Rim specular and overhead ambient sheen
    const val HighlightAlphaBaseDark: Float = 0.56f
    const val HighlightAlphaBaseAmoled: Float = 0.48f
    const val HighlightAlphaPressBoost: Float = 0.24f
    const val HighlightAlphaMax: Float = 0.88f
    const val SheenTopAlpha: Float = 0.035f
    const val SheenMidAlpha: Float = 0.010f

    // Interactive button touch glow and rim illumination
    const val ButtonCrystalTintAlpha: Float = 0.22f
    const val PressGlassLiftAlpha: Float = 0.16f
    const val TouchGlowCenterAlpha: Float = 0.46f
    const val TouchGlowMidAlpha: Float = 0.16f
    const val TouchRimBoostAlpha: Float = 0.42f
    const val ProminentLightRestTintAlpha: Float = 0.84f
    const val ProminentLightPressedTintAlpha: Float = 0.92f

    // Optical glaze tints
    val GlazeDark: ArgbColor = ArgbColor(0xFF14_161DL).withAlpha(0.24f)
    val GlazeAmoled: ArgbColor = ArgbColor(0xFF0A_0C12L).withAlpha(0.30f)
    val BackdropBaseDark: ArgbColor = ArgbColor(0xFF10_1218L)
    val BackdropBaseAmoled: ArgbColor = ArgbColor(0xFF06_070BL)

    // Crystal optical transmission (no frosted grain in liquid mode)
    const val CrystalBlurRadiusDp: Float = 2.8f
    const val CrystalNoiseFactor: Float = 0f
    const val OverlayCrystalBlurRadiusDp: Float = 8f

    // Modal / dialog liquid glass
    const val DialogCrystalBlurRadiusDp: Float = 16f
    const val DialogCrystalNoiseFactor: Float = 0f
    const val DialogScrimAlpha: Float = 0.48f
    val DialogScrimTint: ArgbColor = ArgbColor(0xFF04_060BL)
    const val DialogOverlayLiftAlpha: Float = 0.16f
    const val DialogBodyGlazeDarkAlpha: Float = 0.38f
    const val DialogBodyGlazeAmoledAlpha: Float = 0.48f
    const val DialogWindowFillDarkAlpha: Float = 0.48f
    const val DialogWindowFillAmoledAlpha: Float = 0.56f
    const val SheetWindowFillDarkAlpha: Float = 0.42f
    const val SheetWindowFillAmoledAlpha: Float = 0.50f
    const val DialogRimTopLeftDark: Float = 0.64f
    const val DialogRimTopLeftAmoled: Float = 0.54f
    const val DialogRimSideAlpha: Float = 0.18f
    const val DialogRimBottomRightDark: Float = 0.44f
    const val DialogRimBottomRightAmoled: Float = 0.36f
    const val DialogInnerTopLipAlpha: Float = 0.24f
    const val DialogDomeTopAlpha: Float = 0.06f

    // Fallback blur material when refraction is unavailable
    val FallbackTint: ArgbColor = ArgbColor(0xFF0E_1016L).withAlpha(0.38f)
    const val FallbackBlurRadiusDp: Float = 20f
    const val FallbackNoise: Float = 0.018f

    // Active liquid droplet indicator alphas
    const val DropletRestFillAlpha: Float = 0.18f
    const val DropletActiveFillBoost: Float = 0.14f
    const val DropletRimHighlightAlpha: Float = 0.72f
    const val DropletRimLowlightAlpha: Float = 0.26f
    const val DropletUndersideShadowAlpha: Float = 0.20f

    fun crystalTints(
        isAmoled: Boolean,
        variant: LiquidGlassVariantToken = LiquidGlassVariantToken.DARK_CRYSTAL,
        pressProgress: Float = 0f,
    ): List<TintLayer> {
        val t = pressProgress.coerceIn(0f, 1f)
        return when (variant) {
            LiquidGlassVariantToken.PROMINENT_LIGHT -> listOf(
                TintLayer(
                    ArgbColor.white(
                        ProminentLightRestTintAlpha +
                            (ProminentLightPressedTintAlpha - ProminentLightRestTintAlpha) * t,
                    ),
                ),
            )
            LiquidGlassVariantToken.DARK_CRYSTAL -> listOf(
                TintLayer(
                    ArgbColor(0xFFC4_CEE2L).withAlpha(0.24f + 0.14f * t),
                    TintBlendMode.OVERLAY,
                ),
                TintLayer(
                    if (isAmoled) {
                        ArgbColor(0xFF0B_0E16L)
                            .withAlpha((0.28f - 0.08f * t).coerceAtLeast(0.14f))
                    } else {
                        ArgbColor(0xFF12_1622L)
                            .withAlpha((ButtonCrystalTintAlpha - 0.06f * t).coerceAtLeast(0.12f))
                    },
                ),
            )
        }
    }

    fun dialogTints(isAmoled: Boolean): List<TintLayer> = listOf(
        TintLayer(
            ArgbColor(0xFFBC_C8E0L).withAlpha(DialogOverlayLiftAlpha),
            TintBlendMode.OVERLAY,
        ),
        TintLayer(
            if (isAmoled) {
                ArgbColor(0xFF0A_0D14L).withAlpha(DialogBodyGlazeAmoledAlpha)
            } else {
                ArgbColor(0xFF11_1520L).withAlpha(DialogBodyGlazeDarkAlpha)
            },
        ),
    )

    fun sheetWindowFill(isAmoled: Boolean, blurEnabled: Boolean): ArgbColor =
        if (blurEnabled) {
            if (isAmoled) {
                ArgbColor(0xFF0A_0D14L).withAlpha(SheetWindowFillAmoledAlpha)
            } else {
                ArgbColor(0xFF12_1622L).withAlpha(SheetWindowFillDarkAlpha)
            }
        } else {
            FrostedGlassTokens.fallbackFill(isAmoled)
        }

    fun dialogWindowFill(isAmoled: Boolean, blurEnabled: Boolean): ArgbColor =
        if (blurEnabled) {
            if (isAmoled) {
                ArgbColor(0xFF0A_0D14L).withAlpha(DialogWindowFillAmoledAlpha)
            } else {
                ArgbColor(0xFF12_1622L).withAlpha(DialogWindowFillDarkAlpha)
            }
        } else {
            FrostedGlassTokens.fallbackFill(isAmoled)
        }

    fun glazeFill(
        isAmoled: Boolean,
        variant: LiquidGlassVariantToken = LiquidGlassVariantToken.DARK_CRYSTAL,
        pressProgress: Float = 0f,
    ): ArgbColor = when (variant) {
        LiquidGlassVariantToken.DARK_CRYSTAL -> if (isAmoled) GlazeAmoled else GlazeDark
        LiquidGlassVariantToken.PROMINENT_LIGHT -> ArgbColor.white(
            ProminentLightRestTintAlpha +
                (ProminentLightPressedTintAlpha - ProminentLightRestTintAlpha) *
                pressProgress.coerceIn(0f, 1f),
        )
    }

    fun backdropBaseFill(isAmoled: Boolean): ArgbColor =
        if (isAmoled) BackdropBaseAmoled else BackdropBaseDark

    fun highlightAlpha(isAmoled: Boolean, pressProgress: Float = 0f): Float {
        val base = if (isAmoled) HighlightAlphaBaseAmoled else HighlightAlphaBaseDark
        return (base + HighlightAlphaPressBoost * pressProgress.coerceIn(0f, 1f))
            .coerceAtMost(HighlightAlphaMax)
    }

    /** Key-light direction rotated by device tilt, clamped and normalised. */
    fun tiltedLightDirection(rollRad: Float, pitchRad: Float): LightDirection {
        val delta = (rollRad * 0.55f + pitchRad * 0.30f)
            .coerceIn(-TiltLightMaxRadians, TiltLightMaxRadians)
        val c = cos(delta)
        val s = sin(delta)
        val rx = KeyLightDirX * c - KeyLightDirY * s
        val ry = KeyLightDirX * s + KeyLightDirY * c
        val len = hypot(rx, ry).coerceAtLeast(1e-4f)
        return LightDirection(rx / len, ry / len)
    }

    fun specFor(preset: LiquidGlassPresetToken): LiquidGlassSpecToken = when (preset) {
        LiquidGlassPresetToken.FLOATING_CHROME -> LiquidGlassSpecToken(
            refractionHeightDp = 22f,
            refractionAmountDp = 26f,
            pressRefractionBoostDp = 5.0f,
            opticalBlurRadiusDp = 11f,
            hardwarePreBlurRadiusDp = 1.8f,
            dispersion = 0.22f,
            depthEffect = 0.26f,
            strokeWidthDp = 0.90f,
            strokeBlurRadiusDp = 0.38f,
        )
        LiquidGlassPresetToken.COMPACT_PILL -> LiquidGlassSpecToken(
            refractionHeightDp = 14f,
            refractionAmountDp = 16f,
            pressRefractionBoostDp = 3.5f,
            opticalBlurRadiusDp = 8.5f,
            hardwarePreBlurRadiusDp = 1.6f,
            dispersion = 0.16f,
            depthEffect = 0.20f,
            strokeWidthDp = 0.85f,
            strokeBlurRadiusDp = 0.34f,
        )
        LiquidGlassPresetToken.RAIL -> LiquidGlassSpecToken(
            refractionHeightDp = 20f,
            refractionAmountDp = 24f,
            pressRefractionBoostDp = 4.0f,
            opticalBlurRadiusDp = 11f,
            hardwarePreBlurRadiusDp = 2.0f,
            dispersion = 0.19f,
            depthEffect = 0.24f,
            strokeWidthDp = 0.90f,
            strokeBlurRadiusDp = 0.38f,
        )
        LiquidGlassPresetToken.HEADER_BAR -> LiquidGlassSpecToken(
            refractionHeightDp = 20f,
            refractionAmountDp = 24f,
            pressRefractionBoostDp = 0f,
            opticalBlurRadiusDp = 11f,
            hardwarePreBlurRadiusDp = 2.2f,
            dispersion = 0.16f,
            depthEffect = 0.16f,
            strokeWidthDp = 0.85f,
            strokeBlurRadiusDp = 0.34f,
        )
    }
}

/** Liquid-glass tokens for top-docked header bars (smoked cool grey). */
object HeaderLiquidTokens {
    val Preset: LiquidGlassPresetToken = LiquidGlassPresetToken.HEADER_BAR
    val GlazeDark: ArgbColor = ArgbColor(0xFF16_1922L).withAlpha(0.26f)
    val GlazeAmoled: ArgbColor = ArgbColor(0xFF0D_0F16L).withAlpha(0.32f)
    val BackdropBaseDark: ArgbColor = ArgbColor(0xFF10_1218L)
    val BackdropBaseAmoled: ArgbColor = ArgbColor(0xFF06_070BL)
    val RimColor: ArgbColor = ArgbColor(0xFFB4_BCCBL)
    val BottomSheenColor: ArgbColor = ArgbColor(0xFF9E_A6B6L).withAlpha(0.05f)
    const val BottomRimAlphaDark: Float = 0.38f
    const val BottomRimAlphaAmoled: Float = 0.32f
    const val BottomRimFalloff: Float = 1.65f

    fun glazeFill(isAmoled: Boolean): ArgbColor = if (isAmoled) GlazeAmoled else GlazeDark

    fun backdropBaseFill(isAmoled: Boolean): ArgbColor =
        if (isAmoled) BackdropBaseAmoled else BackdropBaseDark

    fun rimAlpha(isAmoled: Boolean): Float =
        if (isAmoled) BottomRimAlphaAmoled else BottomRimAlphaDark
}

/** What a glass surface is for; dialogs and compact pills calibrate apart. */
enum class GlassSurfaceRoleToken {
    MODAL_DIALOG,
    COMPACT_PILL,
}

/**
 * How a glass surface will be drawn, best to simplest. Every platform
 * starts from the same preference and capability inputs and lands on one
 * of these; the visual design (tints, edge highlight, fallback fill) is
 * shared, only the backdrop treatment differs.
 */
enum class GlassRenderMode {
    /** Live refraction shader over the backdrop (Android API 33+ path). */
    LIVE_REFRACTION,

    /** Backdrop blur plus tint stack plus edge highlight. */
    BACKDROP_BLUR,

    /** No backdrop sampling: calibrated translucent/opaque fill plus edge. */
    TINT_ONLY,
}

/**
 * Capability inputs a platform reports for the glass decision. Android
 * derives these from API level, low-RAM flag and whether a backdrop source
 * is in scope; another platform derives them from its own renderer. The
 * shared decision never sees an API level.
 */
data class GlassCapabilities(
    val supportsRefraction: Boolean,
    val supportsBackdropBlur: Boolean,
    val hasBackdropSource: Boolean,
    val isLowEndDevice: Boolean,
    /** Surface lives in a separate OS window (dialog/popup), so it cannot
     * sample the main window's backdrop. */
    val inSeparateWindow: Boolean = false,
)

/** Resolved glass-card style: mode plus the exact material values to draw. */
data class GlassCardStyle(
    val mode: GlassRenderMode,
    val blurRadiusDp: Float,
    val noiseFactor: Float,
    val tints: List<TintLayer>,
    val fallbackFill: ArgbColor,
    val backdropBaseColor: ArgbColor,
)

/**
 * The glass-card decision, mirroring the Android modifier's gating:
 * live refraction only for liquid style with blur on, a capable device, a
 * backdrop source in the same window, and the caller opting in; backdrop
 * blur when blur is on, the device is capable, and a source exists;
 * otherwise the tint-only fallback fill. Blur radius, noise and tint stack
 * follow style and role exactly as on Android.
 */
fun resolveGlassCardStyle(
    glassStyle: GlassStyleToken,
    uiBlurEnabled: Boolean,
    isAmoled: Boolean,
    role: GlassSurfaceRoleToken,
    capabilities: GlassCapabilities,
    useLiveRefraction: Boolean = false,
    pressProgress: Float = 0f,
    frostedBlurRadiusDp: Float = FrostedGlassTokens.FrostBlurRadiusDp,
): GlassCardStyle {
    val isLiquid = glassStyle == GlassStyleToken.LIQUID
    val isDialogRole = role == GlassSurfaceRoleToken.MODAL_DIALOG

    val canRefract = isLiquid &&
        useLiveRefraction &&
        !capabilities.inSeparateWindow &&
        uiBlurEnabled &&
        !capabilities.isLowEndDevice &&
        capabilities.supportsRefraction &&
        capabilities.hasBackdropSource

    val canBlur = uiBlurEnabled &&
        !capabilities.isLowEndDevice &&
        capabilities.supportsBackdropBlur &&
        capabilities.hasBackdropSource &&
        !capabilities.inSeparateWindow

    val mode = when {
        canRefract -> GlassRenderMode.LIVE_REFRACTION
        canBlur -> GlassRenderMode.BACKDROP_BLUR
        else -> GlassRenderMode.TINT_ONLY
    }

    val blurRadiusDp = when {
        isLiquid && isDialogRole -> LiquidGlassTokens.DialogCrystalBlurRadiusDp
        isLiquid -> LiquidGlassTokens.OverlayCrystalBlurRadiusDp
        else -> frostedBlurRadiusDp
    }
    val noiseFactor = when {
        isLiquid && isDialogRole -> LiquidGlassTokens.DialogCrystalNoiseFactor
        isLiquid -> LiquidGlassTokens.CrystalNoiseFactor
        else -> FrostedGlassTokens.FrostNoiseFactor
    }
    val tints = when {
        isLiquid && isDialogRole -> LiquidGlassTokens.dialogTints(isAmoled)
        isLiquid -> LiquidGlassTokens.crystalTints(
            isAmoled = isAmoled,
            variant = LiquidGlassVariantToken.DARK_CRYSTAL,
            pressProgress = pressProgress,
        )
        else -> FrostedGlassTokens.darkTints(
            material = FrostedGlassTokens.Material.REGULAR,
            isAmoled = isAmoled,
        )
    }

    // Separate-window surfaces (dialogs/sheets) cannot sample the main
    // backdrop; with window blur available they use the translucent window
    // fill, otherwise the opaque fallback. Same-window tint-only surfaces
    // always use the opaque fallback fill.
    val fallbackFill = if (
        capabilities.inSeparateWindow &&
        uiBlurEnabled &&
        !capabilities.isLowEndDevice &&
        capabilities.supportsBackdropBlur
    ) {
        if (isLiquid && isDialogRole) {
            LiquidGlassTokens.dialogWindowFill(isAmoled = isAmoled, blurEnabled = true)
        } else {
            FrostedGlassTokens.sheetWindowFill(
                isAmoled = isAmoled,
                blurEnabled = true,
                supportsBackdropBlur = true,
            )
        }
    } else {
        FrostedGlassTokens.fallbackFill(isAmoled)
    }

    return GlassCardStyle(
        mode = mode,
        blurRadiusDp = blurRadiusDp,
        noiseFactor = noiseFactor,
        tints = tints,
        fallbackFill = fallbackFill,
        backdropBaseColor = FrostedGlassTokens.backdropBaseColor(isAmoled),
    )
}
