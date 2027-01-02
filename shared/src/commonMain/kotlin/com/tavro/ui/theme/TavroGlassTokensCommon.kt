// TAVRO TavroGlassTokensCommon extraction (sascio, 2026-12-30): verbatim pure-common subset of
// ui/theme/TavroGlassTokens.kt (PR #77 copy): object lines 85-189 + 208-228 (resolveSheetContainerColor/sheetWindowFill added slice C via platformSupportsWindowBlur expect),
// rememberIsSheetDismissing 269-281, TavroHeaderHazeTokens 318-371, GlassSurfaceRole 373-378.
// Held in original: isHostedInSeparateWindow/rememberIsHostedInSeparateWindow/isLowEndHardware/
// ApplyWindowBlurEffect/tavroGlassCard (android View/Window/Context/LocalContext/LocalActiveHazeState).
// DUPLICATE-DECL RISK: when original TavroGlassTokens.kt lands, exclude every decl in this file from it
// (or delete this file same push). Compile UNVERIFIED; CI at exact head is the gate.
package com.tavro.ui.theme

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeTint

/**
 * Gold-standard frosted glassmorphism tokens centralized as the sole source of truth for
 * floating navigation, player HUD overlays, modal sheets, dialogs, and popovers.
 */
object TavroGlassTokens {
    val BlurRadius: Dp = 24.dp
    val BlurRadiusCompact: Dp = 18.dp
    val RadiusDialog: Dp = TavroRadii.dialog
    val RadiusSheet: Dp = TavroRadii.sheet
    val RadiusPill: Dp = TavroRadii.pill

    val HairlineWidth: Dp = Dimens.HairlineWidth
    val HairlineBorder: Color = TavroColors.HairlineBorder
    val HairlineDivider: Color = TavroColors.HairlineDivider

    const val ScrimAlpha: Float = 0.65f
    const val NoiseFactor: Float = 0.045f
    const val AppleFrostNoiseFactor: Float = 0.022f

    // Translucent frosted fills when blur material is enabled; opaque fallback when disabled
    val BaseDark: Color = TavroColors.GlassBaseDark
    val TextDark: Color = TavroColors.TextDark

    val SpecularBorderBrush: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.18f)
        )
    )

    /** Apple iOS/iPadOS CoreUI silky cloud diffusion radius (`36.dp`) calibrated against Spotlight & Control Center. */
    val AppleFrostBlurRadius: Dp = 36.dp

    /**
     * Apple iOS/iPadOS dark-mode material thickness tiers calibrated for vibrant translucent saturation:
     * keeps underlying blues/teals/artwork hues glowing vividly instead of smothering under chalky grey Overlay.
     */
    enum class AppleHazeMaterial {
        ULTRA_THIN,
        THIN,
        REGULAR,
        THICK
    }

    /**
     * Calibrated 2-layer Apple Spotlight-style dark Haze tint stack:
     * 1. Soft partial-alpha cool vibrancy lift (`Overlay`, preserving backdrop chroma without muddying shadows)
     * 2. Translucent obsidian-quartz tint leaving underlying backdrop hues glowing deeply
     */
    fun appleDarkFillColor(
        material: AppleHazeMaterial,
        isAmoled: Boolean = false
    ): Color = when (material) {
        AppleHazeMaterial.ULTRA_THIN -> if (isAmoled) {
            Color(0xFF0E1017).copy(alpha = 0.24f)
        } else {
            Color(0xFF141824).copy(alpha = 0.18f)
        }
        AppleHazeMaterial.THIN -> if (isAmoled) {
            Color(0xFF0E1017).copy(alpha = 0.36f)
        } else {
            Color(0xFF151924).copy(alpha = 0.28f)
        }
        AppleHazeMaterial.REGULAR -> if (isAmoled) {
            Color(0xFF0C0E14).copy(alpha = 0.66f)
        } else {
            Color(0xFF141720).copy(alpha = 0.56f)
        }
        AppleHazeMaterial.THICK -> if (isAmoled) {
            Color(0xFF090B10).copy(alpha = 0.82f)
        } else {
            Color(0xFF11131B).copy(alpha = 0.74f)
        }
    }

    fun appleDarkTints(
        material: AppleHazeMaterial,
        isAmoled: Boolean = false,
        customFill: Color? = null
    ): List<HazeTint> {
        val overlayColor = when (material) {
            AppleHazeMaterial.ULTRA_THIN -> Color(0xFFC8D2E8).copy(alpha = 0.18f)
            AppleHazeMaterial.THIN -> Color(0xFFC4CEE2).copy(alpha = 0.20f)
            AppleHazeMaterial.REGULAR -> Color(0xFFB4BED2).copy(alpha = 0.20f)
            AppleHazeMaterial.THICK -> Color(0xFFA2ACC0).copy(alpha = 0.16f)
        }
        val fillColor = customFill ?: appleDarkFillColor(material, isAmoled)
        return listOf(
            HazeTint(
                color = overlayColor,
                blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
            ),
            HazeTint(color = fillColor)
        )
    }

    fun cardFill(isAmoled: Boolean): Color =
        if (isAmoled) TavroColors.GlassAmoledBase.copy(alpha = 0.60f)
        else BaseDark.copy(alpha = 0.54f)

    fun chromeFill(isAmoled: Boolean): Color =
        if (isAmoled) TavroColors.GlassAmoledBase.copy(alpha = 0.72f)
        else BaseDark.copy(alpha = 0.66f)


    fun resolveSheetContainerColor(
        isLiquidGlass: Boolean,
        isAmoled: Boolean,
        blurEnabled: Boolean
    ): Color = if (isLiquidGlass && blurEnabled && platformSupportsWindowBlur()) {
        TavroLiquidGlassTokens.sheetWindowFill(isAmoled = isAmoled, blurEnabled = true)
    } else {
        sheetWindowFill(isAmoled = isAmoled, blurEnabled = blurEnabled)
    }

    fun sheetWindowFill(isAmoled: Boolean, blurEnabled: Boolean): Color =
        if (blurEnabled && platformSupportsWindowBlur()) {
            if (isAmoled) TavroColors.GlassAmoledBase.copy(alpha = 0.66f)
            else BaseDark.copy(alpha = 0.60f)
        } else {
            fallbackFill(isAmoled)
        }

    fun fallbackFill(isAmoled: Boolean): Color =
        if (isAmoled) TavroColors.GlassFallbackAmoled else TavroColors.GlassFallbackDark

    fun backdropBaseColor(isAmoled: Boolean): Color =
        if (isAmoled) TavroColors.AmoledBackground else TavroColors.Background

    // Text colors (delegating to canonical TavroColors)
    val TextWhite96: Color get() = TavroColors.TextWhite96
    val TextWhite82: Color get() = TavroColors.TextWhite82
    val TextWhite72: Color get() = TavroColors.TextWhite72
    val TextWhite54: Color get() = TavroColors.TextWhite54
    val TextWhite42: Color get() = TavroColors.TextWhite42

    // Typography styles (delegating to AppGlassTypography)
    val HeaderTitle: TextStyle get() = AppGlassTypography.sheetTitle
    val HeaderSubtitle: TextStyle get() = AppGlassTypography.sheetSubtitle
    val SectionHeader: TextStyle get() = AppGlassTypography.sectionTitle
    val BodyText: TextStyle get() = AppGlassTypography.body
    val PrimaryButtonText: TextStyle get() = AppGlassTypography.primaryButton
    val SecondaryButtonText: TextStyle get() = AppGlassTypography.secondaryButton
}

/**
 * Tracks when a Material3 [SheetState] begins dismissing so window blur clears synchronously
 * instead of lingering until the slide-out completes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberIsSheetDismissing(sheetState: SheetState): Boolean {
    var hasOpened by remember(sheetState) { mutableStateOf(false) }
    if (sheetState.targetValue != SheetValue.Hidden || sheetState.currentValue != SheetValue.Hidden) {
        hasOpened = true
    }
    return hasOpened && sheetState.targetValue == SheetValue.Hidden
}

/**
 * Standard modifier for modal glass cards (Dialogs, Popovers & Sheets) adhering to frosted blur material.
 * Automatically honors [LocalUiBlurEnabled], [LocalAmoledMode], API >= 31 gate, and low-end RAM fallback
 * without double-painting opaque fills over the Haze effect.
 */
/**
 * Dedicated Apple-calibrated Haze blur tokens for top-docked headers (`TopHeaderBar`).
 * Uses silky 36dp [AppleFrostBlurRadius] with color-only smoked cool-grey tints (zero `HazeProgressive`
 * brush issues on API 36) paired with bottom-only cool-grey edge illumination.
 */
object TavroHeaderHazeTokens {
    val BlurRadius: Dp = TavroGlassTokens.AppleFrostBlurRadius
    const val NoiseFactor: Float = TavroGlassTokens.AppleFrostNoiseFactor
    val BottomGlowHeight: Dp = 6.dp
    val BottomRimWidth: Dp = 0.75.dp
    const val BottomGlowAlpha: Float = 0.08f
    val BottomGlowColor: Color = Color(0xFF9BA2B2)
    const val ProgressiveFeatherStartIntensity: Float = 1.0f
    const val ProgressiveFeatherEndIntensity: Float = 0.12f

    /** Calibration for diffuse matte appear/disappear motion in Frosted Glass headers. */
    val Motion: HeaderMotionSpec get() = TavroHeaderTokens.FrostedMotion

    fun fallbackColor(isAmoled: Boolean): Color =
        if (isAmoled) TavroColors.GlassAmoledBase.copy(alpha = 0.94f)
        else TavroColors.GlassBaseDark.copy(alpha = 0.88f)

    fun tints(isAmoled: Boolean): List<HazeTint> = listOf(
        HazeTint(
            color = Color(0xFFA6AEBF).copy(alpha = 0.16f),
            blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
        ),
        HazeTint(
            color = if (isAmoled) {
                Color(0xFF0C0E14).copy(alpha = 0.56f)
            } else {
                Color(0xFF151822).copy(alpha = 0.48f)
            }
        )
    )

    /**
     * Kept as a color-only HazeTint list because Brush tints with `HazeProgressive` disable
     * background blur on Android API 36; returns the exact smoked grey [tints] stack.
     */
    fun progressiveTints(isAmoled: Boolean): List<HazeTint> = tints(isAmoled)

    fun bottomRimBrush(isAmoled: Boolean): Brush = Brush.horizontalGradient(
        0.0f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.12f else 0.16f),
        0.30f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.24f else 0.30f),
        0.70f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.20f else 0.26f),
        1.0f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.10f else 0.14f)
    )
}

enum class GlassSurfaceRole {
    /** Large modal dialogs, alert cards, bottom sheets, and popovers. */
    MODAL_DIALOG,
    /** Compact floating pills, snackbars, and small interactive chips. */
    COMPACT_PILL
}
