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

    /** Device-only opt-in; cellular is allowed when explicitly enabled. */
    fun mayPreview(enabled: Boolean, resumed: Boolean, online: Boolean, powerSaver: Boolean, reduceMotion: Boolean): Boolean =
        enabled && resumed && online && !powerSaver && !reduceMotion

    fun canMount(eligible: Boolean, focused: Boolean, fullyVisible: Boolean, widthPx: Int, heightPx: Int): Boolean =
        eligible && focused && fullyVisible && widthPx >= 200 && heightPx >= 200
}
