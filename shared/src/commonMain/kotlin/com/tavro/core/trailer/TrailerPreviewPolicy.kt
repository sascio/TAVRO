package com.tavro.core.trailer

/** Independent device-local settings per trailer preview surface. */
data class TrailerPreviewSettings(
    val enabled: Boolean = false,
    val startWithSound: Boolean = false,
    val delaySeconds: Int = 0
) {
    fun normalized() = copy(delaySeconds = delaySeconds.coerceIn(0, 10))
}

/** A source explicitly supplied by catalog metadata. Never derive a raw video URL from an embed. */
sealed interface TrailerPreviewSource {
    data class Direct(
        val url: String,
        /** Remaining explicit direct-media candidates, in priority order. */
        val fallbackUrls: List<String> = emptyList()
    ) : TrailerPreviewSource {
        fun next(): Direct? = fallbackUrls.firstOrNull()?.let { Direct(it, fallbackUrls.drop(1)) }
    }
    data class YouTube(
        val videoId: String,
        /** Next candidates to try when [videoId] turns out unplayable. */
        val fallbackVideoIds: List<String> = emptyList(),
        /** Explicit direct-media candidates to try when every YouTube candidate fails. */
        val fallbackDirectUrls: List<String> = emptyList(),
    ) : TrailerPreviewSource {
        fun directFallback(): Direct? =
            fallbackDirectUrls.firstOrNull()?.let { Direct(it, fallbackDirectUrls.drop(1)) }
    }
}
data class TrailerPreviewCandidate(val url: String?, val type: String? = null, val title: String? = null)

/** Eligibility and exact official video identification for hero trailer sources. */
object TrailerPreviewPolicy {
    private val videoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val youtubeHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com")

    fun youtubeId(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (videoId.matches(raw)) return raw
        val uri = parseHttpsUrl(raw) ?: return null
        val host = uri.host
        val path = uri.path
        val key = when {
            host == "youtu.be" -> path.removePrefix("/").substringBefore("/")
            host in youtubeHosts && path == "/watch" -> {
                val ids = uri.rawQuery.orEmpty().split('&').filter { it.substringBefore('=') == "v" }
                ids.singleOrNull()?.substringAfter('=', "")
            }
            (host in youtubeHosts || host == "www.youtube-nocookie.com") && path.startsWith("/embed/") ->
                path.removePrefix("/embed/").substringBefore("/")
            host in youtubeHosts && path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore("/")
            else -> null
        }
        return key?.takeIf(videoId::matches)
    }

    /** Only supported, explicit HTTPS video/manifest URLs. Never accept platform CDN extraction. */
    fun directMediaUrl(value: String?): String? {
        val raw = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val uri = parseHttpsUrl(raw) ?: return null
        val host = uri.host
        val blocked = listOf("youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com", "ytimg.com")
        if (blocked.any { host == it || host.endsWith(".$it") }) return null
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
            host.all { it.isDigit() || it == '.' } || host.contains(':')) return null
        val extension = uri.path.substringAfterLast('.').lowercase()
        return raw.takeIf { extension in setOf("mp4", "webm", "m3u8", "mpd") }
    }

    fun select(candidates: List<TrailerPreviewCandidate>): TrailerPreviewSource? {
        val ranked = candidates.mapNotNull { candidate ->
            val source = directMediaUrl(candidate.url)?.let { TrailerPreviewSource.Direct(it) }
                ?: youtubeId(candidate.url)?.let { TrailerPreviewSource.YouTube(it) }
                ?: return@mapNotNull null
            val label = "${candidate.type.orEmpty()} ${candidate.title.orEmpty()}".lowercase()
            val score = when {
                listOf("fan-made", "fan made", "fan trailer", "unofficial", "mirror", "concept trailer").any { it in label } -> -20
                Regex("\\bofficial\\b").containsMatchIn(label) && "trailer" in label -> 40
                "trailer" in label -> 30
                "teaser" in label -> 20
                "clip" in label || "featurette" in label -> 0
                else -> 10
            }
            source to score
        }.sortedByDescending { it.second }
        val best = ranked.firstOrNull()?.first ?: return null
        val directUrls = ranked.mapNotNull { (it.first as? TrailerPreviewSource.Direct)?.url }.distinct()
        return when (best) {
            is TrailerPreviewSource.Direct ->
                best.copy(fallbackUrls = directUrls.filterNot { it == best.url })
            is TrailerPreviewSource.YouTube -> best.copy(
                fallbackVideoIds = ranked.mapNotNull { (it.first as? TrailerPreviewSource.YouTube)?.videoId }
                    .filterNot { it == best.videoId }.distinct(),
                fallbackDirectUrls = directUrls,
            )
        }
    }

    /** Device-only opt-in; cellular is allowed when explicitly enabled. */
    fun mayPreview(enabled: Boolean, resumed: Boolean, online: Boolean, powerSaver: Boolean, reduceMotion: Boolean): Boolean =
        enabled && resumed && online && !powerSaver && !reduceMotion

    /** Prevent preview playback while the user is touching, scrolling, or transitioning. */
    fun atSettledArtworkTop(scrollOffsetPx: Float, scrolling: Boolean, touching: Boolean = false): Boolean =
        !scrolling && !touching && scrollOffsetPx in 0f..2f

    fun canMount(eligible: Boolean, focused: Boolean, fullyVisible: Boolean, widthPx: Int, heightPx: Int): Boolean =
        eligible && focused && fullyVisible && widthPx >= 200 && heightPx >= 200

    private data class HttpsUrl(val host: String, val path: String, val rawQuery: String?)

    /**
     * KMP spike: java.net.URI does not exist in common Kotlin. This is a
     * strict hand-rolled replacement for exactly the checks the Android
     * original made: https scheme only, no user-info, port absent or 443,
     * a real host. Anything malformed returns null, same as a URI parse
     * failure did. Percent-escapes are left raw, matching URI.getRawQuery /
     * getPath behaviour closely enough for host/path/extension checks; the
     * conversion phase should swap in a proper KMP URL type.
     */
    private fun parseHttpsUrl(raw: String): HttpsUrl? {
        if (raw.any { it.isWhitespace() || it.code < 0x20 }) return null
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        if (!raw.substring(0, schemeEnd).equals("https", ignoreCase = true)) return null
        val rest = raw.substring(schemeEnd + 3)
        if (rest.isEmpty()) return null
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .let { if (it == -1) rest.length else it }
        val authority = rest.substring(0, authorityEnd)
        if (authority.isEmpty() || '@' in authority) return null // no user-info
        val hostPort = authority
        val host: String
        if (hostPort.startsWith("[")) {
            // IPv6 literal: keep brackets off, no port parsing beyond ']'.
            val close = hostPort.indexOf(']')
            if (close <= 1) return null
            host = hostPort.substring(1, close).lowercase()
            val tail = hostPort.substring(close + 1)
            if (tail.isNotEmpty() && tail != ":443") return null
        } else {
            val colon = hostPort.lastIndexOf(':')
            if (colon >= 0) {
                val port = hostPort.substring(colon + 1)
                if (port != "443") return null
                host = hostPort.substring(0, colon).lowercase()
            } else {
                host = hostPort.lowercase()
            }
        }
        if (host.isEmpty() || host.any { !(it.isLetterOrDigit() || it in ".-_:") }) return null
        val afterAuthority = rest.substring(authorityEnd)
        val pathEnd = afterAuthority.indexOfFirst { it == '?' || it == '#' }
            .let { if (it == -1) afterAuthority.length else it }
        val path = afterAuthority.substring(0, pathEnd)
        val rawQuery = if (pathEnd < afterAuthority.length && afterAuthority[pathEnd] == '?') {
            afterAuthority.substring(pathEnd + 1).substringBefore('#')
        } else {
            null
        }
        return HttpsUrl(host = host, path = path, rawQuery = rawQuery)
    }
}
