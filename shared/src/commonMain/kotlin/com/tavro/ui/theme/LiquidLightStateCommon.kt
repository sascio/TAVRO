// TAVRO LiquidLightStateCommon extraction (sascio, 2026-12-30): verbatim ui/theme/LiquidGlassEffects.kt
// lines 76-91 (LiquidLightState + LocalLiquidLightState), GlassStyleCommon pattern. Sensor tilt
// (rememberLiquidTiltLightState, LocalContext/SensorManager) stays held in the original.
// DUPLICATE-DECL RISK: exclude these decls from LiquidGlassEffects.kt at combine (or delete this file
// same push). Compile UNVERIFIED.
package com.tavro.ui.theme

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Stable snapshot-backed state holder for the active overhead key-light direction in Apple Liquid Glass.
 * Read exclusively inside draw phases so handheld tilt updates never trigger UI recompositions.
 */
@Stable
class LiquidLightState(
    initialDirection: Offset = Offset(
        TavroLiquidGlassTokens.KeyLightDirX,
        TavroLiquidGlassTokens.KeyLightDirY
    )
) {
    var direction: Offset by mutableStateOf(initialDirection)
        internal set
}

val LocalLiquidLightState = staticCompositionLocalOf { LiquidLightState() }
