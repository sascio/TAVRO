package com.tavro.ui.platform
// Manual common-case formatter (avoids NSString vararg interop risk).
// Supports %%, %d, %02d, %s and %.Nf fixed-decimal patterns.
actual fun platformFormat(pattern: String, vararg args: Any?): String {
    var i = 0; val sb = StringBuilder(); var p = 0
    while (p < pattern.length) {
        if (pattern[p] == '%' && p + 1 < pattern.length) {
            val rest = pattern.substring(p)
            val fixed = Regex("^%\\.(\\d+)f").find(rest)
            when {
                rest.startsWith("%%") -> { sb.append('%'); p += 2 }
                rest.startsWith("%02d") -> { sb.append((args[i++] as Number).toInt().toString().padStart(2, '0')); p += 4 }
                fixed != null -> {
                    val decimals = fixed.groupValues[1].toInt()
                    val v = (args[i++] as Number).toDouble()
                    sb.append(formatFixed(v, decimals))
                    p += fixed.value.length
                }
                rest.startsWith("%d") -> { sb.append((args[i++] as Number).toInt()); p += 2 }
                rest.startsWith("%s") -> { sb.append(args[i++]?.toString() ?: "null"); p += 2 }
                else -> { sb.append(pattern[p]); p++ }
            }
        } else { sb.append(pattern[p]); p++ }
    }
    return sb.toString()
}

private fun formatFixed(v: Double, decimals: Int): String {
    var scale = 1.0
    repeat(decimals) { scale *= 10.0 }
    val rounded = kotlin.math.round(v * scale).toLong()
    val sign = if (rounded < 0) "-" else ""
    val abs = kotlin.math.abs(rounded)
    val scaleLong = scale.toLong()
    val intPart = abs / scaleLong
    if (decimals == 0) return "$sign$intPart"
    val fracPart = (abs % scaleLong).toString().padStart(decimals, '0')
    return "$sign$intPart.$fracPart"
}
