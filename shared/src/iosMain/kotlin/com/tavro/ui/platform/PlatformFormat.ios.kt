package com.tavro.ui.platform
// NOTE compile-unverified: vararg bridging limited; supports %d/%02d/%.1f/%s common cases via manual fallback if needed at first compile.
actual fun platformFormat(pattern: String, vararg args: Any?): String {
    // Manual common-case formatter (avoids NSString vararg interop risk)
    var i = 0; val sb = StringBuilder(); var p = 0
    while (p < pattern.length) {
        if (pattern[p] == '%' && p + 1 < pattern.length) {
            val rest = pattern.substring(p)
            when {
                rest.startsWith("%%") -> { sb.append('%'); p += 2 }
                rest.startsWith("%02d") -> { sb.append((args[i++] as Number).toInt().toString().padStart(2, '0')); p += 4 }
                rest.startsWith("%.1f") -> { val v = (args[i++] as Number).toDouble(); val r = kotlin.math.round(v * 10) / 10; sb.append(r.toString()); p += 4 }
                rest.startsWith("%d") -> { sb.append((args[i++] as Number).toInt()); p += 2 }
                rest.startsWith("%s") -> { sb.append(args[i++]?.toString() ?: "null"); p += 2 }
                else -> { sb.append(pattern[p]); p++ }
            }
        } else { sb.append(pattern[p]); p++ }
    }
    return sb.toString()
}
