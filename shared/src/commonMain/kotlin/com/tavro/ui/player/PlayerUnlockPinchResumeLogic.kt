// Expert BE round14 (sascio): pure decisions lifted verbatim from
// :app PlayerUnlockCircle / PinchAspectBadge (PlayerControls.kt
// L2287-2605) so they are commonTest-pinnable. Base head f6e08b6
// (Big12). Semantics are app-identical; only the composition stays
// in PlayerUnlockPinchResumeCommon. No android/media3. Compile
// UNVERIFIED; CI is the gate.
package com.tavro.ui.player

/** Unlock icon flash before onUnlocked fires (app L2322). */
const val PlayerUnlockDelayMs: Long = 150L

/** Quality labels hold longer than aspect labels (app L2420-2429):
 * 2400ms when the label mentions a quality tier, else the shared
 * badge debounce hold. Matching is case-insensitive substring, in
 * app order — note "FHD" also contains "HD", either way 2400ms. */
fun playerPinchBadgeHoldMs(label: String): Long = when {
    label.contains("4K", ignoreCase = true) ||
        label.contains("1080", ignoreCase = true) ||
        label.contains("720", ignoreCase = true) ||
        label.contains("HD", ignoreCase = true) ||
        label.contains("Auto", ignoreCase = true) ||
        label.contains("SD", ignoreCase = true) -> 2400L
    else -> PlayerMotionMath.BADGE_DEBOUNCE_HOLD_MS
}

/** Badge icon/label classification (app L2527-2561). Aspect kinds
 * show a localized badge string; quality/generic kinds show the raw
 * (trimmed) label. Branch order is app order and load-bearing:
 * FIT before FILL/ZOOM, 16:9 before STRETCH, 4K/2160 before
 * 1440/2K before 1080/FHD before 720/HD before 480/SD before
 * AUTO/ADAPTIVE (so "FHD" classifies FHD, not HD). */
enum class PlayerPinchBadgeKind {
    ASPECT_FIT,
    ASPECT_FILL,
    ASPECT_16_9,
    ASPECT_STRETCH,
    QUALITY_4K,
    QUALITY_2K,
    QUALITY_FHD,
    QUALITY_HD,
    QUALITY_SD,
    QUALITY_ALL,
    ASPECT_GENERIC
}

fun playerPinchBadgeKind(rawLabel: String): PlayerPinchBadgeKind {
    val rawUpper = rawLabel.trim().uppercase()
    return when {
        rawUpper.contains("FIT") -> PlayerPinchBadgeKind.ASPECT_FIT
        rawUpper.contains("FILL") || rawUpper.contains("ZOOM") ->
            PlayerPinchBadgeKind.ASPECT_FILL
        rawUpper.contains("16:9") -> PlayerPinchBadgeKind.ASPECT_16_9
        rawUpper.contains("STRETCH") -> PlayerPinchBadgeKind.ASPECT_STRETCH
        rawUpper.contains("4K") || rawUpper.contains("2160") ->
            PlayerPinchBadgeKind.QUALITY_4K
        rawUpper.contains("1440") || rawUpper.contains("2K") ->
            PlayerPinchBadgeKind.QUALITY_2K
        rawUpper.contains("1080") || rawUpper.contains("FHD") ->
            PlayerPinchBadgeKind.QUALITY_FHD
        rawUpper.contains("720") || rawUpper.contains("HD") ->
            PlayerPinchBadgeKind.QUALITY_HD
        rawUpper.contains("480") || rawUpper.contains("SD") ->
            PlayerPinchBadgeKind.QUALITY_SD
        rawUpper.contains("AUTO") || rawUpper.contains("ADAPTIVE") ->
            PlayerPinchBadgeKind.QUALITY_ALL
        else -> PlayerPinchBadgeKind.ASPECT_GENERIC
    }
}

/** Badge composition gate (app L2500): only while fading/visible
 * and a non-blank label is latched. */
fun playerPinchBadgeVisible(alpha: Float, currentDisplayLabel: String?): Boolean =
    alpha > 0.01f && !currentDisplayLabel.isNullOrBlank()
