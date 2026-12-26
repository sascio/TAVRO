package com.tavro.core.trailer

object TrailerPlaybackResolver {
    private val extractor by lazy { InAppYouTubeExtractor() }

    suspend fun resolveFromYouTubeUrl(
        youtubeUrl: String,
        maxHeight: Int = 1080,
    ): TrailerPlaybackSource? {
        if (youtubeUrl.isBlank()) return null
        return extractor.extractPlaybackSource(youtubeUrl, maxHeight)
    }

    suspend fun resolveSingleUrlFromYouTubeUrl(youtubeUrl: String): String? {
        if (youtubeUrl.isBlank()) return null
        return extractor.extractSingleUrl(youtubeUrl)
    }

    // The StreamBridge trailer system keeps no extraction cache; these stay
    // as no-ops so existing call sites keep compiling.
    fun clearCache() = Unit

    fun invalidateCache(youtubeUrl: String) = Unit
}
