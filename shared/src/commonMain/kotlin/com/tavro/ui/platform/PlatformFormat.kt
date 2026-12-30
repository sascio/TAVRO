package com.tavro.ui.platform
// CMP compile-fix: replaces JVM-only String.format / "%.1f".format (~26 sites, FIX-LIST P0-6)
expect fun platformFormat(pattern: String, vararg args: Any?): String
fun formatOneDecimal(v: Double): String = platformFormat("%.1f", v)
fun formatTwoDigit(v: Int): String = platformFormat("%02d", v)
fun formatDuration(min: Int, sec: Int): String = platformFormat("%d:%02d", min, sec)
