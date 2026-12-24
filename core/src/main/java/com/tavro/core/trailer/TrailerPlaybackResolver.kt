package com.tavro.core.trailer

object TrailerPlaybackResolver {
    private val extractor = InAppYouTubeExtractor()

    suspend fun resolveFromYouTubeUrl(
        youtubeUrl: String,
        maxHeight: Int = 1080,
    ): TrailerPlaybackSource? =
        extractor.extractPlaybackSource(youtubeUrl, maxHeight = maxHeight)

    suspend fun resolveSingleUrlFromYouTubeUrl(youtubeUrl: String): String? =
        extractor.extractSingleUrl(youtubeUrl)

    fun clearCache() {
        extractor.clearCache()
    }

    fun invalidateCache(youtubeUrl: String) {
        extractor.invalidateCache(youtubeUrl)
    }
}
