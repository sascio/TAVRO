package com.tavro.ui.util

/**
 * Formats a pre-resolved CMP string-resource template in non-composable
 * callbacks (snackbar/share/onClick), where stringResource() cannot be
 * called. Supports Android-style positional %1$s/%2$d and sequential
 * %s/%d placeholders, plus %% for a literal percent sign.
 * Templates are resolved with stringResource() in composition; this only
 * substitutes arguments captured later. Verify placeholders against
 * composeResources strings at first compile.
 *
 * Single left-to-right pass over [template] only: sequential placeholders
 * consume [args] in textual order (independent of positional ones, which
 * neither read nor advance the sequential counter), and substituted values
 * are appended literally, never rescanned, so an argument containing
 * %s/%d/%1$s/%% survives untouched. A placeholder with no matching
 * argument is left unchanged, extra arguments are ignored, and a null
 * argument substitutes as empty. A '%' that starts no recognised
 * placeholder (e.g. "%x", a trailing "%") is kept as-is.
 */
fun formatResourceTemplate(template: String, vararg args: Any?): String {
    val result = StringBuilder(template.length)
    var sequentialIndex = 0
    var i = 0
    while (i < template.length) {
        val char = template[i]
        if (char != '%' || i + 1 >= template.length) {
            result.append(char)
            i++
            continue
        }
        val next = template[i + 1]
        when {
            next == '%' -> {
                result.append('%')
                i += 2
            }
            next == 's' || next == 'd' -> {
                if (sequentialIndex < args.size) {
                    result.append(args[sequentialIndex]?.toString().orEmpty())
                } else {
                    result.append('%').append(next)
                }
                sequentialIndex++
                i += 2
            }
            next in '0'..'9' -> {
                var end = i + 1
                var position = 0
                while (end < template.length && template[end] in '0'..'9') {
                    // Stop accumulating once past args.size so a huge
                    // position cannot overflow; it stays "missing".
                    if (position <= args.size) {
                        position = position * 10 + (template[end] - '0')
                    }
                    end++
                }
                val isPositional = end + 1 < template.length &&
                    template[end] == '$' &&
                    (template[end + 1] == 's' || template[end + 1] == 'd')
                if (!isPositional) {
                    result.append('%')
                    i++
                } else if (position in 1..args.size) {
                    result.append(args[position - 1]?.toString().orEmpty())
                    i = end + 2
                } else {
                    result.append(template.substring(i, end + 2))
                    i = end + 2
                }
            }
            else -> {
                result.append('%')
                i++
            }
        }
    }
    return result.toString()
}
