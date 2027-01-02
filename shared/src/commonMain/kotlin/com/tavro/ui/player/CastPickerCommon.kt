// Pure helper for excluded CastPickerSheet.kt split; sheet itself stays out (CastController/TvCompanionManager/ExternalPlaybackHelper take Context).
// Compile/device UNVERIFIED (sascio, local staging).
package com.tavro.ui.player



/** Exact-semantics replacement for String.format(Locale.US, "%d:%02d", min, sec) (CastPickerSheet:326). */
internal fun formatCastResumePosition(positionMs: Long): String {
    val totalSec = positionMs / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "$min:${sec.toString().padStart(2, '0')}"
}
