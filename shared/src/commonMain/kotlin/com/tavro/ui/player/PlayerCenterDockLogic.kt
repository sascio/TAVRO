// Expert AW round12 (sascio): pure decision logic extracted from
// :app PlayerControls.kt PlayerCenterCluster (L588-597 gaps/episode
// nav, SeekIntervalButton L824-828 icon bucket), PlayerActionDock
// (L1284-1287 timecode math) and :app PlayerTokens.kt
// resolveQualityIconAndLabel/resolveQualityFullTitle (L672-745 tier +
// label decision), so commonMain composables and tests share one
// canonical copy. Semantics identical to app inline code, incl.
// noise-token stripping, height-over-label priority, take(8) on the
// short label only, and duration/remaining clamps. Only delta:
// cleanQualityLabelForTokenMatch lowercases without java.util.Locale
// (common String.lowercase()); quality labels are ASCII tokens, and
// the regexes are already case-insensitive where it matters.
// Base head e1fc8f2. No Compose/android deps. Unwired.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

/** Episode prev/next buttons show only for non-live with an episode. */
fun playerCenterHasEpisodeNav(
    isLiveStream: Boolean,
    hasPreviousEpisode: Boolean,
    hasNextEpisode: Boolean
): Boolean = !isLiveStream && (hasPreviousEpisode || hasNextEpisode)

/** Center cluster gap in dp (app L591-595): portrait 20, episode-nav
 *  landscape 32, plain landscape 44. */
fun playerCenterGapDp(isPortrait: Boolean, hasEpisodeNav: Boolean): Int = when {
    isPortrait -> 20
    hasEpisodeNav -> 32
    else -> 44
}

/** Gap between episode-nav button and seek button in dp (app L597). */
fun playerCenterEpisodeNavGapDp(isPortrait: Boolean): Int =
    if (isPortrait) 26 else 40

/** Seek icon bucket: only 5s and 30s have dedicated icons; every
 *  other interval (incl. the 10s default) uses the 10s icon. */
fun playerSeekIntervalBucketSeconds(intervalSeconds: Int): Int = when (intervalSeconds) {
    5 -> 5
    30 -> 30
    else -> 10
}

/** Dock timecode inputs (app L1285-1287): duration floored at 1ms so
 *  remaining/format never divide or render negative, remaining floored
 *  at 0, hours shown once the effective duration reaches one hour. */
data class PlayerDockTimecode(
    val effectiveDurationMs: Long,
    val remainingMs: Long,
    val hasHours: Boolean
)

fun playerDockTimecode(currentPositionMs: Long, durationMs: Long): PlayerDockTimecode {
    val effectiveDuration = durationMs.coerceAtLeast(1L)
    return PlayerDockTimecode(
        effectiveDurationMs = effectiveDuration,
        remainingMs = (effectiveDuration - currentPositionMs).coerceAtLeast(0L),
        hasHours = effectiveDuration >= 3600_000L
    )
}

/** Quality badge tier; icon mapping lives with the dock composable
 *  (DrawableResource), tier/label decision lives here. OTHER is the
 *  app fallback (FHD icon + height/label display). */
enum class PlayerQualityTier {
    AUTO,
    UHD_4K,
    QHD_2K,
    FHD_1080,
    HD_720,
    SD_480,
    OTHER
}

data class PlayerQualityBadge(
    val tier: PlayerQualityTier,
    val label: String,
    val fullTitle: String
)

private val TOKEN_4K_REGEX = Regex("""\b(?:4k|2160p?|uhd)\b""")
private val TOKEN_2K_REGEX = Regex("""\b(?:2k|1440p?|qhd)\b""")
private val TOKEN_1080_REGEX = Regex("""\b(?:1080p?|fhd)\b""")
private val TOKEN_720_REGEX = Regex("""\b(?:720p?|hd)\b""")
private val TOKEN_SD_REGEX = Regex("""\b(?:480p?|360p?|sd)\b""")
private val TOKEN_NOISE_REGEX = Regex("""(?i)\b(?:4khdhub|ds4k|hdr10\+?|hdr|hdrip|hdts|hdtv|hdtc|hdcam)\b""")

private fun cleanQualityLabelForTokenMatch(label: String): String =
    label.replace('_', ' ')
        .replace(TOKEN_NOISE_REGEX, " ")
        .lowercase()

/**
 * Tier + short label + full title for a quality option, merging app
 * resolveQualityIconAndLabel and resolveQualityFullTitle (identical
 * tier decision; only the strings differ). Height wins when present;
 * label tokens are consulted only when height is null, except the
 * SD branch which also fires on a low height. Auto with no/zero
 * height (or a null option) is AUTO; auto WITH a height falls
 * through to the height tiers, as in app.
 */
fun playerQualityBadge(quality: VideoQualityOption?): PlayerQualityBadge {
    if (quality == null || ((quality.isAuto || quality.id == "auto") && (quality.height == null || quality.height <= 0))) {
        return PlayerQualityBadge(PlayerQualityTier.AUTO, "Auto", "Auto (Adaptive)")
    }
    val h = quality.height
    val lbl = cleanQualityLabelForTokenMatch(quality.label)
    return when {
        h != null && h >= 2160 || (h == null && TOKEN_4K_REGEX.containsMatchIn(lbl)) -> {
            PlayerQualityBadge(PlayerQualityTier.UHD_4K, "4K", "4K Ultra HD")
        }
        h != null && h >= 1440 || (h == null && TOKEN_2K_REGEX.containsMatchIn(lbl)) -> {
            PlayerQualityBadge(PlayerQualityTier.QHD_2K, "1440p", "1440p Quad HD")
        }
        h != null && h >= 1080 || (h == null && TOKEN_1080_REGEX.containsMatchIn(lbl)) -> {
            PlayerQualityBadge(PlayerQualityTier.FHD_1080, "1080p", "1080p Full HD")
        }
        h != null && h >= 720 || (h == null && TOKEN_720_REGEX.containsMatchIn(lbl)) -> {
            PlayerQualityBadge(PlayerQualityTier.HD_720, "720p", "720p HD")
        }
        h != null && h <= 480 || (h == null && TOKEN_SD_REGEX.containsMatchIn(lbl)) -> {
            PlayerQualityBadge(PlayerQualityTier.SD_480, "480p", "480p SD")
        }
        else -> {
            val display = if (quality.height != null) "${quality.height}p" else quality.label.take(8)
            val fullDisplay = if (quality.height != null) "${quality.height}p" else quality.label
            PlayerQualityBadge(PlayerQualityTier.OTHER, display, fullDisplay)
        }
    }
}
