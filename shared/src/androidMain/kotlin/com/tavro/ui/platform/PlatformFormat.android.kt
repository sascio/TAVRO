package com.tavro.ui.platform
actual fun platformFormat(pattern: String, vararg args: Any?): String =
    String.format(java.util.Locale.US, pattern, *args)
