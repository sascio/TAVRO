// Widened model staging (LOCAL, sascio, 2026-12-30). Compile UNVERIFIED.
// Source: local branch copy kmp/ios-player-engine (hash vs main UNVERIFIED — re-verify before combine).
// commonMain-safe transforms only: @Immutable/Room annotations dropped, File->String path,
// System.currentTimeMillis() default -> 0L (caller sets), java.net logic excluded. Fields/defaults otherwise exact.
package com.tavro.data.local


/**
 * Persisted authentication and scraper context for in-flight and resumable downloads.
 * Hoists custom headers (Referer, Origin, Authorization tokens) and stream metadata into Room
 * so downloads can survive process death and refresh expired tokens seamlessly.
 */
data class DownloadAuthContextEntity(
    val downloadId: String,
    val headersJson: String,
    val scraperId: String? = null,
    val mediaType: String? = null,
    val videoId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val updatedAt: Long = 0L /* was System.currentTimeMillis(); caller/clock sets */
)
