// TAVRO expert-A UI batch (sascio): QualityPreference EXTRACTION from PR77
// kmp/ui-conversion: qualityPreferenceHeight + explicitQualityPreferenceHeight verbatim
// (pure, zero deps). streamHeightFromMetadata HELD: needs parseResolutionHeightFromMeta
// (absent at head, defined in an unlanded PR77 file); restore it when that lands.
// Unwired, no new expect. Compile UNVERIFIED.
package com.tavro.ui.player

/**
 * Maps the "Default stream quality" preference ("Auto", "1080p", "720p", "480p", ...)
 * to a target vertical resolution, defaulting "Auto" to 1080 to match auto-play scoring.
 */
fun qualityPreferenceHeight(pref: String): Int = when {
    pref.contains("4K", ignoreCase = true) || pref.contains("2160", ignoreCase = true) -> 2160
    pref.contains("1440", ignoreCase = true) || pref.contains("2K", ignoreCase = true) -> 1440
    pref.contains("720", ignoreCase = true) -> 720
    pref.contains("480", ignoreCase = true) -> 480
    pref.contains("360", ignoreCase = true) -> 360
    else -> 1080
}

/**
 * Explicit target height from "Default stream quality", or null when set to "Auto".
 */
fun explicitQualityPreferenceHeight(pref: String): Int? =
    if (pref.isBlank() || pref.equals("Auto", ignoreCase = true)) null else qualityPreferenceHeight(pref)
