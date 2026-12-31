// Expert BI round15 (sascio): pure speed-label logic for the held
// P2pSwarmTelemetryBadge (app PlayerControls.kt L991-1032), the last
// un-moved composable in that file. Base head 4c43ae4 (Big13).
// Held reason (AO/AW/BE): the badge called
// com.tavro.core.p2p.formatP2pSpeed, and :core p2p is not in shared.
// Checked at head: that formatter (core P2pModels.kt L170-185) is
// pure Kotlin — kotlin.math.round only, no android/java/io — so it
// ports verbatim here instead of staying held. Renamed
// formatP2pSpeedLabel so a later shared core.p2p move cannot create
// a same-name ambiguity in this package; thresholds, rounding and
// units are byte-identical to :app, quirks included (1024 KB/s just
// under 1 MiB, negative speeds fall through to B/s), test-pinned.
// The badge takes it through a caller-resolved formatSpeed seam
// (default = this function), so wiring can still inject the :core
// formatter on Android if sascio prefers one canonical copy later.
// No parser/model/stream semantics moved; P2pModels stays held in
// :core. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

/**
 * Verbatim port of :core `formatP2pSpeed` (P2pModels.kt): MiB/s with
 * one decimal at or above 1 MiB/s, whole KiB/s at or above 1 KiB/s,
 * raw B/s below that.
 */
fun formatP2pSpeedLabel(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_048_576 -> "${(bytesPerSec / 1_048_576.0).formatP2pOneDecimal()} MB/s"
        bytesPerSec >= 1_024 -> "${(bytesPerSec / 1_024.0).formatP2pNoDecimal()} KB/s"
        else -> "$bytesPerSec B/s"
    }
}

private fun Double.formatP2pOneDecimal(): String {
    val rounded = kotlin.math.round(this * 10.0) / 10.0
    return if (rounded % 1.0 == 0.0) {
        "${rounded.toLong()}.0"
    } else {
        "$rounded"
    }
}

private fun Double.formatP2pNoDecimal(): String =
    "${kotlin.math.round(this).toLong()}"
