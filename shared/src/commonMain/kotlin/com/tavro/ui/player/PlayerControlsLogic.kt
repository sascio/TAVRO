// Expert AS round11 (sascio): pure decision logic extracted from
// :app PlayerControls.kt PlayerTopBar (L368-388 meta parts) and
// PlayerScrubber (L1068-1072 fractions/display, L1125-1129 delta
// label), so commonMain composables and tests share one canonical
// copy. Semantics identical to app inline code, incl. dedupe rules,
// " — " join, coerceIn(0f, 1f) bounds and delta sign. Base 23486ba.
// No Compose/android deps. Unwired. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import kotlin.math.abs

/**
 * TopBar subtitle line: "S1 E4 — episode title — server — 1080p".
 * Season/episode default to 1 when null (app behaviour); blank or
 * duplicate subtitle/server parts are dropped; resolution is added
 * whenever non-blank (app does not dedupe it). Empty result = no line.
 */
fun playerTopBarSubtitleLine(
    isTvSeries: Boolean,
    seasonNumber: Int?,
    episodeNumber: Int?,
    subtitle: String?,
    serverName: String?,
    resolutionLabel: String?
): String {
    val metaParts = mutableListOf<String>()
    if (isTvSeries) {
        val s = seasonNumber ?: 1
        val e = episodeNumber ?: 1
        metaParts.add("S$s E$e")
    }
    if (!subtitle.isNullOrBlank() && !metaParts.contains(subtitle)) {
        metaParts.add(subtitle)
    }
    serverName?.let { sName ->
        if (sName.isNotBlank() && !metaParts.contains(sName)) {
            metaParts.add(sName)
        }
    }
    resolutionLabel?.let { res ->
        if (res.isNotBlank()) metaParts.add(res)
    }
    return metaParts.joinToString(" — ")
}

/** Scrubber played fraction: drag fraction while dragging, else position. */
fun playerScrubberActiveFraction(
    isDragging: Boolean,
    dragFraction: Float,
    currentPositionMs: Long,
    effectiveDurationMs: Long
): Float =
    if (isDragging) dragFraction
    else (currentPositionMs.toFloat() / effectiveDurationMs).coerceIn(0f, 1f)

/** Scrubber displayed position: drag target, scrub preview, or live. */
fun playerScrubberDisplayPositionMs(
    isDragging: Boolean,
    dragFraction: Float,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    currentPositionMs: Long,
    effectiveDurationMs: Long
): Long =
    if (isDragging) (dragFraction * effectiveDurationMs).toLong()
    else if (isScrubbing) scrubPositionMs
    else currentPositionMs

/** Scrubber buffered fraction, clamped to the track. */
fun playerScrubberBufferedFraction(
    bufferedPositionMs: Long,
    effectiveDurationMs: Long
): Float = (bufferedPositionMs.toFloat() / effectiveDurationMs).coerceIn(0f, 1f)

/** Seek-bubble delta label, e.g. "+01:30" / "-00:45" (app L1125-1129). */
fun playerScrubberDeltaLabel(
    displayPositionMs: Long,
    currentPositionMs: Long,
    hasHours: Boolean
): String {
    val deltaMs = displayPositionMs - currentPositionMs
    val deltaSign = if (deltaMs >= 0) "+" else "-"
    return "$deltaSign${formatTimecode(abs(deltaMs), forceHours = hasHours)}"
}
