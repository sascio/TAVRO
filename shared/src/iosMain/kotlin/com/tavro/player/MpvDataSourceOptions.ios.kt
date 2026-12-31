package com.tavro.player

/**
 * iOS/MPV side of the engine data-source lane (sascio, expert DM
 * round29). MPV/ffmpeg sniffs containers itself, so the Android
 * disguised-MIME/decoy-prefix wrappers have no iOS counterpart to
 * port; what does carry over from [PlaybackRequest] is:
 *
 *  - request headers -> `http-header-fields`, now with MPV
 *    string-list escaping ([EngineDataSourcePolicy.mpvHttpHeaderFields])
 *    so a comma inside a header value cannot split into a bogus
 *    header (the current plain join in IosTavroPlayer.load cannot
 *    represent such values). Always set, empty clears — stale
 *    Referer/auth must never leak to the next source's host.
 *  - inline DASH manifest -> sanitized payload for the caller to
 *    materialise (temp file / memory load is the caller's choice;
 *    nothing is written here).
 *  - HLS master token-query inheritance helper for playlist URL
 *    rewriting, sharing the Android policy verbatim.
 *
 * Honestly ignored on MPV (surfaced in [MpvDataSourceOptions.ignoredHints],
 * never silently dropped): response-header overrides and the
 * range-chunked-transfer hint — MPV exposes no data-source hook for
 * either, which [PlaybackRequest] already documents as allowed.
 * No quality/height cap is applied anywhere here.
 *
 * Caller-resolved: [applyMpvDataSourceOptions] takes the property
 * setter as a REQUIRED lambda (the bridge stays internal to the iOS
 * player; the wiring round passes its setter). Unwired in this batch.
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */
data class MpvDataSourceOptions(
    /** Ordered MPV properties to set before loadfile. */
    val properties: List<Pair<String, String>>,
    /** Sanitized inline manifest body, when the request carried one. */
    val sanitizedManifestContent: String?,
    /** Request hints MPV cannot honour, named for caller diagnostics. */
    val ignoredHints: List<String>,
)

fun mpvDataSourceOptions(request: PlaybackRequest): MpvDataSourceOptions {
    val ignored = mutableListOf<String>()
    if (request.responseHeaders.isNotEmpty()) ignored += "responseHeaders"
    if (request.preferRangeChunkedTransfer) ignored += "preferRangeChunkedTransfer"

    val manifest = request.manifestContent?.let { content ->
        if (EngineDataSourcePolicy.looksLikeDashManifest(content)) {
            EngineDataSourcePolicy.sanitizeDashManifest(content)
        } else {
            content
        }
    }

    return MpvDataSourceOptions(
        properties = listOf(
            "http-header-fields" to
                EngineDataSourcePolicy.mpvHttpHeaderFields(request.headers),
        ),
        sanitizedManifestContent = manifest,
        ignoredHints = ignored,
    )
}

/**
 * Apply [options] through the caller's REQUIRED property setter.
 * Returns the ignored hints so the caller can log/surface them.
 */
fun applyMpvDataSourceOptions(
    options: MpvDataSourceOptions,
    setPropertyString: (name: String, value: String) -> Unit,
): List<String> {
    options.properties.forEach { (name, value) -> setPropertyString(name, value) }
    return options.ignoredHints
}

/**
 * HLS segment URL with master-playlist token params inherited (same
 * append rule as the Android retry path). Returns [segmentUrl]
 * unchanged when there is nothing to inherit. String-level only:
 * [segmentEncodedQuery] is caller-resolved from its URL parser.
 */
fun mpvInheritedSegmentUrl(
    segmentUrl: String,
    segmentEncodedQuery: String?,
    masterQuery: String?,
): String {
    if (masterQuery.isNullOrBlank()) return segmentUrl
    val combined = EngineDataSourcePolicy.appendQueryParameters(
        targetEncodedQuery = segmentEncodedQuery,
        masterQuery = masterQuery,
    ) ?: return segmentUrl
    val base = segmentUrl.substringBefore('?')
    return "$base?$combined"
}
