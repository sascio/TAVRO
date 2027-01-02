package com.tavro.player

/**
 * Engine data-source policy (sascio, expert DM round29) — the pure
 * decisions behind :app's live Media3 data-source chain, extracted
 * verbatim so Android (Media3 wrappers, androidMain) and iOS (MPV
 * options, iosMain) share one tested copy:
 *
 *  - ResponseHeaderOverridingDataSource.getResponseHeaders() MIME
 *    inference/normalisation -> [responseHeaderContentType]
 *  - its DASH-manifest intercept predicate + sanitize ->
 *    [isDashManifestRequest] / [sanitizeDashManifest]
 *    (SanitizingDashManifestParser.sanitizeXml is the same transform)
 *  - DisguisedHlsDataSource playlist/token-query inheritance, query
 *    append, decoy-prefix TS sync probe and header normalisation ->
 *    [isHlsPlaylist] / [isTokenQuery] / [shouldAdoptMasterQuery] /
 *    [appendQueryParameters] / [tsSyncOffset] /
 *    [disguisedHlsContentType]
 *
 * Caller-resolved by design: this file sees only strings/bytes the
 * platform layer already resolved (URL, path, raw Content-Type).
 * No platform types, no singletons, no quality/height cap anywhere —
 * rendition selection stays with the engine/UI, untouched here.
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */

/** What the platform layer should do with the Content-Type header. */
sealed interface ContentTypeDecision {
    /** Leave the upstream header exactly as sent. */
    data object Keep : ContentTypeDecision

    /** Strip Content-Type so the demuxer sniffs magic bytes itself. */
    data object Remove : ContentTypeDecision

    /** Present [mimeType] to the demuxer instead of the upstream value. */
    data class Replace(val mimeType: String) : ContentTypeDecision
}

object EngineDataSourcePolicy {

    // ------------------------------------------------------------------
    // URL classification (app predicates, verbatim)
    // ------------------------------------------------------------------

    /** DisguisedHlsDataSource playlist predicate. Inputs pre-lowercased by caller? No — lowered here. */
    fun isHlsPlaylist(url: String, path: String): Boolean {
        val uriStr = url.lowercase()
        val p = path.lowercase()
        return p.endsWith(".m3u8") || p.endsWith(".m3u") || uriStr.contains("format=m3u8")
    }

    /** ResponseHeaderOverridingDataSource DASH-manifest intercept predicate. */
    fun isDashManifestRequest(url: String, path: String): Boolean {
        val uriStr = url.lowercase()
        val p = path.lowercase()
        return (uriStr.contains(".mpd") ||
            uriStr.contains("format=mpd") ||
            p.endsWith(".mpd")) && !p.endsWith(".m4s")
    }

    // ------------------------------------------------------------------
    // DASH manifest sanitize (SanitizingDashManifestParser, verbatim)
    // ------------------------------------------------------------------

    private val UNESCAPED_AMP_REGEX =
        Regex("""&(?!amp;|lt;|gt;|quot;|apos;|#\d+;|#x[0-9a-fA-F]+;)""")
    private val HEV1_CODECS_REGEX = Regex("""codecs="hev1\.""")

    /**
     * Escape raw unescaped ampersands (CDN query params in attribute
     * values) and normalise hev1 -> hvc1 so hardware decoders bind.
     * Idempotent for already-escaped entities.
     */
    fun sanitizeDashManifest(xml: String): String {
        var sanitized = UNESCAPED_AMP_REGEX.replace(xml, "&amp;")
        sanitized = sanitized.replace(HEV1_CODECS_REGEX, """codecs="hvc1.""")
        return sanitized
    }

    /** App intercept only sanitizes payloads that actually look like an MPD. */
    fun looksLikeDashManifest(text: String): Boolean =
        text.contains("<MPD", ignoreCase = true)

    // ------------------------------------------------------------------
    // Response-header MIME inference (ResponseHeaderOverridingDataSource)
    // ------------------------------------------------------------------

    private val AUDIO_SEGMENT_REGEXES = listOf(
        Regex("""(?:init|chunk)[-_]stream[1-9]"""),
        Regex("""[-_/]a(?:udio)?[-_\d.]"""),
        Regex("""track[-_]?(?:a|audio|[1-9])"""),
    )
    private val VIDEO_SEGMENT_REGEX = Regex("""track[-_]?(?:v|video)""")

    /**
     * Verbatim port of the app getResponseHeaders() decision tree.
     * [rawContentType] is the effective Content-Type after explicit
     * response-header overrides were applied (lowered here). Subtitle
     * URLs always [ContentTypeDecision.Keep]. Ambiguous .m4s and
     * disguised-extension segments [ContentTypeDecision.Remove] so the
     * extractor sniffs ftyp/moof or the TS sync byte itself.
     */
    fun responseHeaderContentType(
        url: String,
        path: String,
        rawContentType: String,
    ): ContentTypeDecision {
        val uriStr = url.lowercase()
        val p = path.lowercase()
        val raw = rawContentType.lowercase()

        val isSubtitle = p.endsWith(".vtt") || p.endsWith(".srt") ||
            p.endsWith(".ass") || p.endsWith(".ssa") ||
            uriStr.contains("/subtitles") || uriStr.contains(".vtt?") || uriStr.contains(".srt?")
        if (isSubtitle) return ContentTypeDecision.Keep

        val isGenericOrDisguised = raw.isBlank() ||
            raw.startsWith("image/") ||
            raw.startsWith("text/html") ||
            raw.startsWith("text/plain") ||
            raw.startsWith("text/css") ||
            raw.startsWith("application/octet-stream") ||
            raw.startsWith("binary/octet-stream") ||
            raw.startsWith("application/javascript") ||
            raw.startsWith("text/javascript")

        val hasDisguisedExtension = p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png") ||
            p.endsWith(".webp") || p.endsWith(".ico") || p.endsWith(".html") ||
            p.endsWith(".js") || p.endsWith(".css") || p.endsWith(".txt") ||
            uriStr.contains(".jpg?") || uriStr.contains(".jpeg?") || uriStr.contains(".png?") ||
            uriStr.contains(".webp?") || uriStr.contains(".ico?") || uriStr.contains(".html?") ||
            uriStr.contains(".js?") || uriStr.contains(".css?") || uriStr.contains(".txt?")

        if (!isGenericOrDisguised && !hasDisguisedExtension) {
            return ContentTypeDecision.Keep
        }

        // Case A: HLS playlist behind a generic/disguised MIME.
        val isHlsStream = (uriStr.contains(".m3u8") ||
            uriStr.contains(".m3u") ||
            uriStr.contains("format=m3u8") ||
            p.endsWith(".m3u8") ||
            p.endsWith(".m3u")) && !p.endsWith(".ts") && !p.endsWith(".m4s")
        if (isHlsStream) {
            return ContentTypeDecision.Replace("application/vnd.apple.mpegurl")
        }

        // Case A2: DASH MPD manifest.
        if (isDashManifestRequest(uriStr, p)) {
            return ContentTypeDecision.Replace("application/dash+xml")
        }

        // Case B: explicit MPEG-TS segment.
        val isTsSegment = p.endsWith(".ts") || uriStr.contains(".ts?") ||
            p == "/a" || ((p.contains("segment") || uriStr.contains("segment") ||
                p.contains("seg-") || p.contains("seg_")) &&
                !p.endsWith(".m4s") && !p.endsWith(".mp4") && !hasDisguisedExtension)
        if (isTsSegment) {
            return ContentTypeDecision.Replace("video/mp2t")
        }

        // Case C: fragmented MP4 segment.
        val isMp4Segment = p.endsWith(".m4s") || uriStr.contains(".m4s?") ||
            p.endsWith(".mp4") || uriStr.contains(".mp4?") ||
            p == "/b" ||
            uriStr.contains("init-stream") ||
            uriStr.contains("chunk-stream")
        if (isMp4Segment) {
            if (raw.startsWith("audio/")) return ContentTypeDecision.Replace("audio/mp4")
            if (raw.startsWith("video/")) return ContentTypeDecision.Replace("video/mp4")

            val isAudioSegment = uriStr.contains("audio") ||
                uriStr.contains("sound") ||
                uriStr.contains("voice") ||
                uriStr.contains("/a/") ||
                uriStr.contains("_a.") ||
                uriStr.contains("-a.") ||
                AUDIO_SEGMENT_REGEXES.any { it.containsMatchIn(uriStr) }
            if (isAudioSegment) return ContentTypeDecision.Replace("audio/mp4")

            val isVideoSegment = uriStr.contains("video") ||
                uriStr.contains("/v/") ||
                uriStr.contains("_v.") ||
                uriStr.contains("-v.") ||
                p.endsWith(".mp4") ||
                uriStr.contains(".mp4?") ||
                uriStr.contains("init-stream") ||
                uriStr.contains("chunk-stream") ||
                VIDEO_SEGMENT_REGEX.containsMatchIn(uriStr)
            if (isVideoSegment) return ContentTypeDecision.Replace("video/mp4")

            // Ambiguous .m4s: strip and let the extractor sniff moov/moof.
            return ContentTypeDecision.Remove
        }

        // Case D: disguised segment / deceptive MIME — strip for sniffing.
        val isDeceptiveOrGenericMime = raw.startsWith("image/") ||
            raw.startsWith("text/html") ||
            raw.startsWith("text/plain") ||
            raw.startsWith("text/css") ||
            raw.startsWith("application/javascript") ||
            raw.startsWith("text/javascript") ||
            raw.startsWith("application/octet-stream") ||
            raw.startsWith("binary/octet-stream")
        if (isDeceptiveOrGenericMime || hasDisguisedExtension) {
            return ContentTypeDecision.Remove
        }

        return ContentTypeDecision.Keep
    }

    // ------------------------------------------------------------------
    // Disguised HLS (DisguisedHlsDataSource, verbatim decisions)
    // ------------------------------------------------------------------

    /**
     * Header normalisation for disguised HLS segments: non-playlist,
     * non-fMP4 segment behind an image/text extension or MIME is
     * presented as MPEG-TS. Everything else keeps upstream headers.
     */
    fun disguisedHlsContentType(
        url: String,
        path: String,
        rawContentType: String,
    ): ContentTypeDecision {
        val uriStr = url.lowercase()
        val p = path.lowercase()
        val raw = rawContentType.lowercase()

        val isPlaylist = isHlsPlaylist(uriStr, p)
        val isFmp4 = p.endsWith(".m4s") || p.endsWith(".mp4") ||
            uriStr.contains(".m4s?") || uriStr.contains(".mp4?")
        if (isPlaylist || isFmp4) return ContentTypeDecision.Keep

        val isDisguisedExt = p.endsWith(".png") || p.endsWith(".jpg") || p.endsWith(".jpeg") ||
            p.endsWith(".txt") || p.endsWith(".js") || p.endsWith(".css") || p.endsWith(".webp") ||
            uriStr.contains(".png?") || uriStr.contains(".jpg?") || uriStr.contains(".jpeg?") ||
            uriStr.contains(".txt?") || uriStr.contains(".js?")
        val isDisguisedMime = raw.startsWith("image/") ||
            raw.startsWith("text/plain") ||
            raw.startsWith("text/javascript") ||
            raw.startsWith("application/javascript")

        return if (isDisguisedExt || isDisguisedMime) {
            ContentTypeDecision.Replace("video/mp2t")
        } else {
            ContentTypeDecision.Keep
        }
    }

    private val TOKEN_QUERY_KEYS = setOf(
        "token", "sig", "signature", "hdnts", "policy",
        "key-pair-id", "auth", "expires", "h", "wmsauthsign",
    )

    /** True when [query] carries a known CDN token parameter. */
    fun isTokenQuery(query: String?): Boolean {
        if (query.isNullOrBlank()) return false
        return query.split('&').any { param ->
            val key = param.substringBefore('=', "").trim().lowercase()
            key in TOKEN_QUERY_KEYS
        }
    }

    /**
     * Master-playlist query adoption rule (app verbatim): adopt when
     * nothing is stored yet, or when the stored query has no token and
     * the candidate does. A stored token query is never downgraded.
     */
    fun shouldAdoptMasterQuery(existing: String?, candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        return existing.isNullOrBlank() ||
            (!isTokenQuery(existing) && isTokenQuery(candidate))
    }

    /**
     * Append master-query params the target does not already carry
     * (key comparison verbatim, case-sensitive as in :app). Returns the
     * combined encoded query, or null when nothing would be appended —
     * the app's "URI unchanged, do not retry" signal.
     */
    fun appendQueryParameters(targetEncodedQuery: String?, masterQuery: String): String? {
        val targetQuery = targetEncodedQuery ?: ""
        val existingKeys = targetQuery.split('&').mapNotNull { param ->
            val idx = param.indexOf('=')
            val key = if (idx > 0) param.substring(0, idx).trim() else param.trim()
            key.ifEmpty { null }
        }.toSet()

        val paramsToAppend = mutableListOf<String>()
        masterQuery.split('&').forEach { param ->
            val trimmedParam = param.trim()
            if (trimmedParam.isNotEmpty()) {
                val idx = trimmedParam.indexOf('=')
                val key = if (idx > 0) trimmedParam.substring(0, idx).trim() else trimmedParam
                if (key.isNotEmpty() && !existingKeys.contains(key)) {
                    paramsToAppend.add(trimmedParam)
                }
            }
        }
        if (paramsToAppend.isEmpty()) return null
        return if (targetQuery.isEmpty()) {
            paramsToAppend.joinToString("&")
        } else {
            targetQuery + "&" + paramsToAppend.joinToString("&")
        }
    }

    /**
     * Decoy-prefix probe (app verbatim): offset of the first MPEG-TS
     * sync pair (0x47 at i and i+188) inside the probe chunk, 0 when
     * the chunk already starts as TS / playlist / fMP4 or no sync pair
     * is found. [bytesRead] bounds the valid region of [probe].
     */
    fun tsSyncOffset(probe: ByteArray, bytesRead: Int, isExplicitFmp4: Boolean): Int {
        if (bytesRead <= 0) return 0
        val isStandardTs = probe[0] == 0x47.toByte()
        val isPlaylistOrFmp4 = isExplicitFmp4 ||
            (bytesRead >= 7 && probe.asciiStartsWith("#EXTM3U")) ||
            (bytesRead >= 8 && probe.asciiSlice(4, 4) in FMP4_FOURCC)
        if (isStandardTs || isPlaylistOrFmp4 || bytesRead < 188 * 2) return 0
        for (i in 0 until (bytesRead - 188)) {
            if (probe[i] == 0x47.toByte() && probe[i + 188] == 0x47.toByte()) {
                return i
            }
        }
        return 0
    }

    private val FMP4_FOURCC = setOf("ftyp", "styp", "moof", "moov", "sidx", "emsg", "prft")

    private fun ByteArray.asciiStartsWith(prefix: String): Boolean {
        if (size < prefix.length) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i].code.toByte()) return false
        }
        return true
    }

    private fun ByteArray.asciiSlice(offset: Int, length: Int): String {
        if (size < offset + length) return ""
        val chars = CharArray(length)
        for (i in 0 until length) {
            chars[i] = (this[offset + i].toInt() and 0xFF).toChar()
        }
        return buildString(length) { chars.forEach { append(it) } }
    }

    // ------------------------------------------------------------------
    // Header helpers shared by both engines
    // ------------------------------------------------------------------

    /**
     * Case-insensitive header merge mirroring the app's TreeMap
     * (CASE_INSENSITIVE_ORDER) semantics: an override replaces the
     * value but keeps the first-inserted key casing.
     */
    fun mergeHeadersCaseInsensitive(
        base: Map<String, String>,
        overrides: Map<String, String>,
    ): Map<String, String> {
        val merged = LinkedHashMap<String, String>()
        fun put(key: String, value: String) {
            val existingKey = merged.keys.firstOrNull { it.equals(key, ignoreCase = true) }
            merged[existingKey ?: key] = value
        }
        base.forEach { (k, v) -> put(k, v) }
        overrides.forEach { (k, v) -> put(k, v) }
        return merged
    }

    /**
     * MPV `http-header-fields` value for [headers]. Entries containing
     * a comma use MPV's string-list escape (`\%<length>%<entry>`) so a
     * comma inside a header value cannot split into a bogus extra
     * header — the plain join in the current iOS load path cannot
     * represent such values. Empty map -> "" (clears stale headers).
     */
    fun mpvHttpHeaderFields(headers: Map<String, String>): String =
        headers.entries.joinToString(",") { (key, value) ->
            val entry = "$key: $value"
            if (entry.contains(',')) "\\%${entry.length}%$entry" else entry
        }
}
