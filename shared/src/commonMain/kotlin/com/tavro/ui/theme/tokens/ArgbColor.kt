package com.tavro.ui.theme.tokens

import kotlin.math.roundToInt

/**
 * Platform-neutral colour token: a packed 0xAARRGGBB value with no Compose,
 * Android or iOS type involved.
 *
 * This is the commonMain representation of the Android theme colours. When
 * Compose Multiplatform lands, the adapter is a one-liner per colour
 * (`Color(token.argb)`); until then these tokens are the single transcribed
 * source the conversion will be checked against, and the Android UI keeps
 * using its existing Compose colours unchanged.
 *
 * Alpha note: Android declares several colours as an opaque hex plus a float
 * alpha (for example white at 0.96). [withAlpha] quantises that float to the
 * nearest alpha byte, exactly like an ARGB conversion of the Compose colour
 * would. The float itself is kept wherever it is a named design constant
 * (see the glass tokens), so nothing is lost.
 */
data class ArgbColor(val argb: Long) {

    init {
        require(argb in 0L..0xFFFF_FFFFL) { "argb out of range: $argb" }
    }

    val alpha: Int get() = ((argb shr 24) and 0xFF).toInt()
    val red: Int get() = ((argb shr 16) and 0xFF).toInt()
    val green: Int get() = ((argb shr 8) and 0xFF).toInt()
    val blue: Int get() = (argb and 0xFF).toInt()

    val alphaFloat: Float get() = alpha / 255f

    /** Same RGB, alpha replaced by [alpha] (0f..1f), rounded to a byte. */
    fun withAlpha(alpha: Float): ArgbColor {
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt().toLong()
        return ArgbColor((a shl 24) or (argb and 0x00FF_FFFFL))
    }

    companion object {
        val Transparent = ArgbColor(0x0000_0000L)
        val Black = ArgbColor(0xFF00_0000L)
        val White = ArgbColor(0xFFFF_FFFFL)

        fun white(alpha: Float): ArgbColor = White.withAlpha(alpha)

        fun black(alpha: Float): ArgbColor = Black.withAlpha(alpha)
    }
}

/** One stop of a vertical/horizontal gradient token. [fraction] is 0f..1f. */
data class GradientStop(val fraction: Float, val color: ArgbColor)

/** Blend mode a tint layer is composited with, named without Compose types. */
enum class TintBlendMode {
    /** Normal source-over tint. */
    NORMAL,

    /** Overlay vibrancy lift layer used under the glass fill tint. */
    OVERLAY,
}

/**
 * One layer of a glass tint stack, in paint order. The Android side maps
 * this to a Haze tint; a future iOS side maps it to whatever the glass
 * implementation there accepts. The stack contents are identical either way.
 */
data class TintLayer(
    val color: ArgbColor,
    val blendMode: TintBlendMode = TintBlendMode.NORMAL,
)
