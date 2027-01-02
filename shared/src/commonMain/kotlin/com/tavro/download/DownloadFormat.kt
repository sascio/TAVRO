// Expert Y round6 (sascio): pure extraction of app DownloadRepository.formatBytes (e428e5c app,
// lines 893-906) for commonMain DownloadsLedgerTab. Logic/thresholds verbatim; only delta:
// String.format(Locale.US,...) -> landed ui.platform.platformFormat (actuals android/ios/jvm).
// Unwired beyond DownloadsLedgerTab, compile UNVERIFIED.
package com.tavro.download

import com.tavro.ui.platform.platformFormat

fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        platformFormat("%.2f GB", gb)
    } else {
        val mb = bytes / (1024.0 * 1024.0)
        if (mb < 10.0) {
            platformFormat("%.1f MB", mb)
        } else {
            platformFormat("%.0f MB", mb)
        }
    }
}
