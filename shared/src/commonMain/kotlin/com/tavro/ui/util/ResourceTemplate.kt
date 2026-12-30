package com.tavro.ui.util

/**
 * Formats a pre-resolved CMP string-resource template in non-composable
 * callbacks (snackbar/share/onClick), where stringResource() cannot be
 * called. Supports Android-style %1$s/%2$d and sequential %s/%d, plus %%.
 * Templates are resolved with stringResource() in composition; this only
 * substitutes arguments captured later. Verify placeholders against
 * composeResources strings at first compile.
 */
fun formatResourceTemplate(template: String, vararg args: Any?): String {
    var result = template
    args.forEachIndexed { index, arg ->
        val value = arg?.toString().orEmpty()
        result = result
            .replace("%${index + 1}$s", value)
            .replace("%${index + 1}$d", value)
    }
    args.forEach { arg ->
        val value = arg?.toString().orEmpty()
        result = when {
            result.contains("%s") -> result.replaceFirst("%s", value)
            result.contains("%d") -> result.replaceFirst("%d", value)
            else -> result
        }
    }
    return result.replace("%%", "%")
}
