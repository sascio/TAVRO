package com.tavro.core.trailer

import java.net.URI
import java.util.Locale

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
    data class Direct(val url: String) : TrailerPreviewSource
    data class YouTube(val videoId: String) : TrailerPreviewSource
}
data class TrailerPreviewCandidate(val url: String?, val type: String? = null, val title: String? = null)

/** Eligibility and exact official video identification; no media URL extraction. */
object TrailerPreviewPolicy {
    private val videoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val youtubeHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com")

    fun youtubeId(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (videoId.matches(raw)) return raw
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val path = uri.path.orEmpty()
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
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        val blocked = listOf("youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com", "ytimg.com")
        if (blocked.any { host == it || host.endsWith(".$it") }) return null
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
            host.all { it.isDigit() || it == '.' } || host.contains(':')) return null
        val extension = uri.path.orEmpty().substringAfterLast('.').lowercase(Locale.US)
        return raw.takeIf { extension in setOf("mp4", "webm", "m3u8", "mpd") }
    }

    fun select(candidates: List<TrailerPreviewCandidate>): TrailerPreviewSource? =
        candidates.mapNotNull { candidate ->
            val source = directMediaUrl(candidate.url)?.let { TrailerPreviewSource.Direct(it) }
                ?: youtubeId(candidate.url)?.let { TrailerPreviewSource.YouTube(it) }
                ?: return@mapNotNull null
            val label = "${candidate.type.orEmpty()} ${candidate.title.orEmpty()}".lowercase(Locale.US)
            val score = when {
                "official" in label && "trailer" in label -> 40
                "trailer" in label -> 30
                "teaser" in label -> 20
                "clip" in label || "featurette" in label -> 0
                else -> 10
            } + if (source is TrailerPreviewSource.Direct) 15 else 0
            source to score
        }.maxByOrNull { it.second }?.first

    /** Device-only opt-in; cellular is allowed when explicitly enabled. */
    fun mayPreview(enabled: Boolean, resumed: Boolean, online: Boolean, powerSaver: Boolean, reduceMotion: Boolean): Boolean =
        enabled && resumed && online && !powerSaver && !reduceMotion

    /** Official embed occupies the entire replacement artwork, at native 16:9 or
     * minimum required viewport, with app navigation and metadata outside it. */
    fun officialArtworkHeight(width: Float, minimumViewportHeight: Float): Float =
        if (width <= 0f) 0f else maxOf(width * 9f / 16f, minimumViewportHeight.coerceAtLeast(0f))

    /** All coordinates use the same units; no poster-only gaps are allocated. */
    data class OfficialArtworkGeometry(val header: Float, val artwork: Float, val footer: Float) {
        val artworkTop get() = header
        val artworkBottom get() = header + artwork
        val totalHeight get() = artworkBottom + footer
    }

    fun officialArtworkGeometry(width: Float, minimumViewportHeight: Float, header: Float, footer: Float) =
        OfficialArtworkGeometry(header.coerceAtLeast(0f), officialArtworkHeight(width, minimumViewportHeight), footer.coerceAtLeast(0f))

    /** Prevent preview playback while the user is touching, scrolling, or transitioning. */
    fun atSettledArtworkTop(scrollOffsetPx: Float, scrolling: Boolean, touching: Boolean = false): Boolean =
        !scrolling && !touching && scrollOffsetPx in 0f..2f

    fun canMount(eligible: Boolean, focused: Boolean, fullyVisible: Boolean, widthPx: Int, heightPx: Int): Boolean =
        eligible && focused && fullyVisible && widthPx >= 200 && heightPx >= 200
}
