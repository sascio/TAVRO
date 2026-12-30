package com.tavro.ui.player

// Extracted pure declarations from PlayerViewModel.kt and VideoDecoderMode.kt;
// exclude both original declarations at PR #77 combine.

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom (Fill)"),
    FIXED_16_9("16:9 Standard"),
    STRETCH("Stretch")
}

/**
 * Pure runtime sanity checks to detect placeholder, promo, or discontinuation clips
 * (such as short 22-second notices returned instead of a full episode or movie).
 */
object StreamDurationGuard {
    fun parseDurationTextToMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val lower = raw.trim().lowercase()
        val hours = Regex("""(\d+)\s*h""").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val mins = Regex("""(\d+)\s*m""").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val totalMins = (hours * 60L) + mins
        if (totalMins > 0L) return totalMins * 60_000L
        val bareMins = Regex("""^(\d{1,3})$""").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return bareMins * 60_000L
    }

    fun isSuspiciouslyShortDuration(
        actualDurationMs: Long,
        expectedDurationMs: Long,
        isLiveOrOffline: Boolean
    ): Boolean {
        if (isLiveOrOffline || actualDurationMs <= 0L) return false
        if (actualDurationMs in 1_000L..95_000L) return true
        return expectedDurationMs > 3 * 60_000L && actualDurationMs < (expectedDurationMs * 0.50).toLong()
    }
}

/**
 * Pure codec classification and ordering policy used by [VideoDecoderMediaCodecSelector].
 */
object VideoDecoderSelectorPolicy {
    fun isSoftwareCodecName(name: String): Boolean {
