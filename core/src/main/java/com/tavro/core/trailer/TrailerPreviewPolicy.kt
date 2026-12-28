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

    fun select(candidates: List<TrailerPreviewCandidate>): TrailerPreviewSource? {
        val ranked = candidates.mapNotNull { candidate ->
            val source = directMediaUrl(candidate.url)?.let { TrailerPreviewSource.Direct(it) }
                ?: youtubeId(candidate.url)?.let { TrailerPreviewSource.YouTube(it) }
                ?: return@mapNotNull null
            val label = "${candidate.type.orEmpty()} ${candidate.title.orEmpty()}".lowercase(Locale.US)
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
}
