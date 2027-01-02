// TAVRO GlassDefaults (sascio, 2026-12-30): verbatim ui/theme/GlassDefaults.kt lines 4-43; deps now
// covered by TavroGlassTokensCommon (BlurRadius/NoiseFactor/SpecularBorderBrush/AppleHazeMaterial/
// appleDarkTints) + landed TavroColors + haze. PR #77 copy is identical body: EXCLUDE it at combine.
// Compile UNVERIFIED.
package com.tavro.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * Shared styling constants for frosted-glass floating chrome (FloatingNavbar and Hero "More Details" pill).
 * Delegates blur, noise, specular borders, and AMOLED-aware fallbacks to [TavroGlassTokens].
 */
object GlassDefaults {
    val BlurRadius: Dp = TavroGlassTokens.BlurRadius
    const val TintAlpha: Float = 0.08f
    val TintColor: Color = Color.White.copy(alpha = TintAlpha)
    const val NoiseFactor: Float = TavroGlassTokens.NoiseFactor

    val BorderBrush: Brush = TavroGlassTokens.SpecularBorderBrush

    val NavbarFallbackColor: Color = TavroColors.GlassBaseDark.copy(alpha = 0.88f)
    val NavbarAmoledFallbackColor: Color = TavroColors.GlassAmoledBase.copy(alpha = 0.94f)
    val PillFallbackColor: Color = Color.White.copy(alpha = 0.16f)

    fun navbarFallback(isAmoled: Boolean): Color =
        if (isAmoled) NavbarAmoledFallbackColor else NavbarFallbackColor

    /**
     * Apple-calibrated dark frosted chrome tint stack (2-layer Overlay vibrancy + charcoal fill).
     */
    fun appleNavbarTints(isAmoled: Boolean): List<dev.chrisbanes.haze.HazeTint> =
        TavroGlassTokens.appleDarkTints(
            material = TavroGlassTokens.AppleHazeMaterial.THIN,
            isAmoled = isAmoled
        )

    fun appleChromeTints(
        material: TavroGlassTokens.AppleHazeMaterial,
        isAmoled: Boolean
    ): List<dev.chrisbanes.haze.HazeTint> =
        TavroGlassTokens.appleDarkTints(material = material, isAmoled = isAmoled)
}
