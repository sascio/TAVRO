package com.tavro.core.trailer

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val TRAILER_EXTRACTOR_TAG = "InAppYouTubeExtractor"
internal const val TRAILER_REQUEST_TIMEOUT_MS = 20_000L

private const val EXTRACTOR_TIMEOUT_MS = 30_000L
private const val WATCH_CONFIG_TTL_MS = 30 * 60_000L

private val TOKEN_FREE_CLIENTS = listOf("visionos", "android_vr")

private const val TOKEN_FREE_PROGRESSIVE_ITAG = 18

private const val MAX_VIDEO_HEIGHT = 1080
private const val MAX_ADAPTIVE_PROBES = 2
private const val MAX_PROBES_PER_TIER = 4

private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
private val API_KEY_REGEX = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"")
private val VISITOR_DATA_REGEX = Regex("\"VISITOR_DATA\":\"([^\"]+)\"")
private val QUALITY_LABEL_REGEX = Regex("(\\d{2,4})p")

private data class YouTubeClient(
    val key: String,
    val id: String,
    val version: String,
    val userAgent: String,
    val context: JsonObject,
    val priority: Int,
)

internal data class WatchConfig(
    val apiKey: String?,
    val visitorData: String?,
)

internal data class StreamCandidate(
    val client: String,
    val priority: Int,
    val itag: Int,
    val url: String,
    val score: Double,
    val hasN: Boolean,
    val height: Int,
    val fps: Int,
    val ext: String,
    // Only meaningful for audio candidates: false means this format is an
    // alternate-language dub track, not the video's original/default audio.
    // Always true for video/progressive candidates, so it never affects them.
    val isDefaultAudioTrack: Boolean = true,
)

private data class ManifestBestVariant(
    val url: String,
    val width: Int,
    val height: Int,
    val bandwidth: Long,
)

internal data class ManifestCandidate(
    val client: String,
    val priority: Int,
    val manifestUrl: String,
    val selectedVariantUrl: String,
    val height: Int,
    val bandwidth: Long,
)

internal data class TrailerRequestResponse(
    val ok: Boolean,
    val status: Int,
    val statusText: String,
    val url: String,
    val body: String,
)

private val JSON = Json { ignoreUnknownKeys = true }

private val CLIENTS = listOf(
    YouTubeClient(
        key = "visionos",
        id = "101",
        version = "1.02",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/26.0 Safari/605.1.15",
        context = jsonObjectOf(
            "clientName" to "VISIONOS",
            "clientVersion" to "1.02",
            "deviceMake" to "Apple",
            "deviceModel" to "RealityDevice17,1",
            "osName" to "visionOS",
            "osVersion" to "26.5.23O471",
            "hl" to "en",
            "gl" to "US",
        ),
        priority = 0,
    ),
    YouTubeClient(
        key = "android_vr",
        id = "28",
        version = "1.65.10",
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
            "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        context = jsonObjectOf(
            "clientName" to "ANDROID_VR",
            "clientVersion" to "1.65.10",
            "deviceMake" to "Oculus",
            "deviceModel" to "Quest 3",
            "osName" to "Android",
            "osVersion" to "12L",
            "platform" to "MOBILE",
            "androidSdkVersion" to 32,
            "hl" to "en",
            "gl" to "US",
        ),
        priority = 1,
    ),
    YouTubeClient(
        key = "android",
        id = "3",
        version = "20.10.35",
        userAgent = "com.google.android.youtube/20.10.35 (Linux; U; Android 14; en_US) gzip",
        context = jsonObjectOf(
            "clientName" to "ANDROID",
            "clientVersion" to "20.10.35",
            "osName" to "Android",
            "osVersion" to "14",
            "platform" to "MOBILE",
            "androidSdkVersion" to 34,
            "hl" to "en",
            "gl" to "US",
        ),
        priority = 2,
    ),
    YouTubeClient(
        key = "ios",
        id = "5",
        version = "20.10.1",
        userAgent = "com.google.ios.youtube/20.10.1 (iPhone16,2; U; CPU iOS 17_4 like Mac OS X)",
        context = jsonObjectOf(
            "clientName" to "IOS",
            "clientVersion" to "20.10.1",
            "deviceModel" to "iPhone16,2",
            "osName" to "iPhone",
            "osVersion" to "17.4.0.21E219",
            "platform" to "MOBILE",
            "hl" to "en",
            "gl" to "US",
        ),
        priority = 3,
    ),
)

private data class ClientFormats(
    val client: String,
    val progressive: List<StreamCandidate> = emptyList(),
    val adaptiveVideo: List<StreamCandidate> = emptyList(),
    val adaptiveAudio: List<StreamCandidate> = emptyList(),
    val manifestUrls: List<Triple<String, Int, String>> = emptyList(),
) {
    val hasAdaptivePair: Boolean get() = adaptiveVideo.isNotEmpty() && adaptiveAudio.isNotEmpty()
    val isEmpty: Boolean
        get() = progressive.isEmpty() && adaptiveVideo.isEmpty() &&
            adaptiveAudio.isEmpty() && manifestUrls.isEmpty()
}

class InAppYouTubeExtractor {

    // The watch page only supplies the InnerTube API key + visitor data,
    // which stay valid across videos. Caching them removes one full
    // (large) HTML fetch from every trailer start after the first.
    @Volatile private var cachedWatchConfig: WatchConfig? = null
    @Volatile private var cachedWatchConfigAtMs: Long = 0L

    /**
     * Test seam: replaces the page fetch used for watch-config (watch
     * page and warm-up page). Null in production.
     */
    internal var pageFetchOverride: (suspend (String) -> TrailerRequestResponse)? = null

    private suspend fun fetchPage(url: String): TrailerRequestResponse =
        pageFetchOverride?.invoke(url) ?: TrailerExtractionPlatform.performRequest(
            url = url,
            method = "GET",
            headers = TrailerExtractionPlatform.defaultHeaders,
            body = null,
            timeoutMillis = TRAILER_REQUEST_TIMEOUT_MS,
        )

    private fun freshCachedWatchConfig(): WatchConfig? {
        val cached = cachedWatchConfig
        return if (cached?.apiKey != null &&
            System.currentTimeMillis() - cachedWatchConfigAtMs < WATCH_CONFIG_TTL_MS
        ) cached else null
    }

    private fun cacheWatchConfig(config: WatchConfig) {
        if (config.apiKey != null) {
            cachedWatchConfig = config
            cachedWatchConfigAtMs = System.currentTimeMillis()
        }
    }

    // Warm-up runs in its own supervisor scope, never in a caller's
    // coroutine: the home hero starts it next to the metadata fetch and
    // may be cancelled (swipe away) while extraction still wants the
    // result. Guarded so concurrent warm calls share one fetch.
    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val warmLock = Any()
    @Volatile private var warmInFlight: Deferred<WatchConfig?>? = null

    /**
     * Overlap slice for the home hero's serial metadata wait: the
     * watch-config (InnerTube key + visitor data) does not depend on
     * which trailer metadata will name, so fetch and cache it while
     * metadata is still loading instead of serially after it.
     *
     * Best-effort only. The warm page is the site root, whose markup
     * carries the same config keys as a watch page; if it ever stops
     * doing so, [watchConfig] falls back to the watch-page fetch
     * exactly as before and the `outcome=no_key` log line shows it.
     * A fresh cache makes this a no-op. Failures are swallowed here;
     * extraction surfaces its own errors as before.
     */
    suspend fun warmWatchConfig() {
        if (freshCachedWatchConfig() != null) {
            TrailerPerfLog.log(TrailerPerfContract.Event.WATCH_CONFIG, 0L, "cache=hit warm=true")
            return
        }
        val warm = synchronized(warmLock) {
            warmInFlight?.takeIf { it.isActive } ?: warmScope.async {
                val startedMs = TrailerPerfLog.nowMs()
                val config = try {
                    val response = fetchPage("https://www.youtube.com/?hl=en")
                    if (response.ok) getWatchConfig(response.body) else null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (config != null) cacheWatchConfig(config)
                TrailerPerfLog.log(
                    TrailerPerfContract.Event.WATCH_CONFIG,
                    TrailerPerfLog.nowMs() - startedMs,
                    "cache=miss warm=true outcome=" +
                        if (config?.apiKey != null) "ok" else "no_key",
                )
                config
            }.also { started ->
                warmInFlight = started
                started.invokeOnCompletion {
                    synchronized(warmLock) {
                        if (warmInFlight === started) warmInFlight = null
                    }
                }
            }
        }
        try {
            warm.await()
        } catch (e: CancellationException) {
            // The caller went away; the warm fetch itself keeps running
            // in warmScope for whoever extracts next.
            throw e
        } catch (_: Exception) {
            // Best-effort: extraction will fetch the watch page itself.
        }
    }

    // Internal so unit tests can pin the warm-up join/fallback behaviour.
    internal suspend fun watchConfig(videoId: String, forceRefresh: Boolean = false): WatchConfig {
        if (!forceRefresh) {
            freshCachedWatchConfig()?.let { cached ->
                TrailerPerfLog.log(TrailerPerfContract.Event.WATCH_CONFIG, 0L, "cache=hit")
                return cached
            }
            // Join a warm-up started next to the metadata fetch instead
            // of fetching a second large page in parallel with it.
            warmInFlight?.takeIf { it.isActive }?.let { warm ->
                try {
                    warm.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Warm failed; fall through to the watch-page fetch.
                }
                freshCachedWatchConfig()?.let { cached ->
                    TrailerPerfLog.log(
                        TrailerPerfContract.Event.WATCH_CONFIG, 0L, "cache=hit warm=true",
                    )
                    return cached
                }
            }
        }
        val watchConfigStartedMs = TrailerPerfLog.nowMs()
        val response = fetchPage("https://www.youtube.com/watch?v=$videoId&hl=en")
        if (!response.ok) {
            throw IllegalStateException("Failed to fetch watch page (${response.status})")
        }
        val config = getWatchConfig(response.body)
        TrailerPerfLog.log(
            TrailerPerfContract.Event.WATCH_CONFIG, TrailerPerfLog.nowMs() - watchConfigStartedMs,
            "cache=miss forceRefresh=$forceRefresh outcome=${if (config.apiKey != null) "ok" else "no_key"}",
        )
        cacheWatchConfig(config)
        return config
    }

    suspend fun extractPlaybackSource(
        youtubeUrl: String,
        maxHeight: Int = MAX_VIDEO_HEIGHT,
    ): TrailerPlaybackSource? = extract(youtubeUrl, singleUrl = false, maxHeight = maxHeight)

    /**
     * Returns one URL that carries both video and audio, for players that take a
     * single source: the HLS master playlist (every quality, audio as a
     * rendition), or a progressive file when there is no playlist. The adaptive
     * formats are skipped because their audio is a separate file.
     */
    suspend fun extractSingleUrl(youtubeUrl: String): String? =
        extract(youtubeUrl, singleUrl = true)?.videoUrl

    private suspend fun extract(
        youtubeUrl: String,
        singleUrl: Boolean,
        maxHeight: Int = MAX_VIDEO_HEIGHT,
    ): TrailerPlaybackSource? = withContext(Dispatchers.Default) {
        if (youtubeUrl.isBlank()) return@withContext null

        val startedMs = TrailerPerfLog.nowMs()
        val result = runCatching {
            withTimeout(EXTRACTOR_TIMEOUT_MS) {
                extractPlaybackSourceInternal(youtubeUrl, singleUrl, maxHeight)
            }
        }.onFailure {
            Log.w(TRAILER_EXTRACTOR_TAG, "Trailer extractor failed for $youtubeUrl: ${it.message}")
        }.getOrNull()
        TrailerPerfLog.log(
            TrailerPerfContract.Event.EXTRACT, TrailerPerfLog.nowMs() - startedMs,
            "singleUrl=$singleUrl maxHeight=$maxHeight outcome=${if (result != null) "ok" else "null"}",
        )
        result
    }

    private suspend fun extractPlaybackSourceInternal(
        youtubeUrl: String,
        singleUrl: Boolean,
        maxHeight: Int = MAX_VIDEO_HEIGHT,
    ): TrailerPlaybackSource? {
        val videoId = extractVideoId(youtubeUrl) ?: return null

        var usedCachedConfig = cachedWatchConfig?.apiKey != null &&
            System.currentTimeMillis() - cachedWatchConfigAtMs < WATCH_CONFIG_TTL_MS
        var watchConfig = watchConfig(videoId)
        var apiKey = watchConfig.apiKey
            ?: throw IllegalStateException("Unable to extract INNERTUBE_API_KEY")

        var (collected, early) = fetchClientFormats(videoId, apiKey, watchConfig.visitorData, singleUrl, maxHeight)
        if (collected.all { it.isEmpty } && usedCachedConfig) {
            // Stale cached key/visitor pair: refresh once and retry.
            Log.i(TRAILER_EXTRACTOR_TAG, "cached watch config yielded no formats, refreshing")
            watchConfig = watchConfig(videoId, forceRefresh = true)
            apiKey = watchConfig.apiKey
                ?: throw IllegalStateException("Unable to extract INNERTUBE_API_KEY")
            usedCachedConfig = false
            val retry = fetchClientFormats(videoId, apiKey, watchConfig.visitorData, singleUrl, maxHeight)
            collected = retry.first
            early = retry.second
        }
        if (early != null) return early

        val progressive = collected.flatMap { it.progressive }
        val adaptiveVideo = collected.flatMap { it.adaptiveVideo }
        val adaptiveAudio = collected.flatMap { it.adaptiveAudio }
        val manifestUrls = collected.flatMap { it.manifestUrls }

        if (manifestUrls.isEmpty() && progressive.isEmpty() && adaptiveVideo.isEmpty() && adaptiveAudio.isEmpty()) {
            Log.w(TRAILER_EXTRACTOR_TAG, "No playable formats returned by any client")
            return null
        }

        val rejectedClients = mutableSetOf<String>()
        if (singleUrl) {
            // Single-source players (upstream's YouTube stream resolver) need one URL that
            // carries both video and audio: the HLS master playlist first, then a muxed
            // progressive file. Adaptive formats are skipped because their audio is separate.
            resolveHls(manifestUrls, rejectedClients)?.let { return it }
            resolveProgressive(progressive, rejectedClients)?.let { return it }
            Log.w(TRAILER_EXTRACTOR_TAG, "single-url: no playable HLS or progressive candidate")
            return null
        }
        resolveAdaptive(adaptiveVideo, adaptiveAudio, rejectedClients, maxHeight)?.let { return it }
        resolveProgressive(progressive, rejectedClients)?.let { return it }
        resolveHls(manifestUrls, rejectedClients)?.let { return it }

        // Last resort: probes use an HTTP Range header, but playback uses
        // the chunked &range= parameter, which googlevideo honours even
        // when the probe is rejected (403 / PO-token gating). Returning
        // null here left heroes blank and manual play unavailable even
        // though a playable stream existed, so hand the best unprobed
        // candidate to the player instead of giving up.
        unprobedFallback(adaptiveVideo, adaptiveAudio, progressive, maxHeight)?.let { return it }

        Log.w(TRAILER_EXTRACTOR_TAG, "All candidates rejected - googlevideo likely requires a GVS PO token for every client")
        return null
    }


    /**
     * All clients race in parallel and the first token-free client that
     * returns a usable adaptive video+audio pair wins immediately: the
     * hero no longer waits for the slowest of the four InnerTube calls.
     * If that early pair fails its probes, the remaining clients are
     * awaited and the normal tiered fallback runs over everything.
     * Single-url mode keeps waiting for every client (HLS preference).
     */
    private suspend fun fetchClientFormats(
        videoId: String,
        apiKey: String,
        visitorData: String?,
        singleUrl: Boolean,
        maxHeight: Int,
    ): Pair<List<ClientFormats>, TrailerPlaybackSource?> = coroutineScope {
        val pending = CLIENTS.map { client ->
            async(Dispatchers.IO) { fetchOneClient(videoId, apiKey, visitorData, client) }
        }.toMutableList()
        val collected = mutableListOf<ClientFormats>()
        try {
            while (pending.isNotEmpty()) {
                val winner: Pair<Deferred<ClientFormats>, ClientFormats> = select {
                    pending.forEach { deferred -> deferred.onAwait { deferred to it } }
                }
                pending.remove(winner.first)
                collected += winner.second
                val earlyPair = !singleUrl && collected.any {
                    it.client in TOKEN_FREE_CLIENTS && it.hasAdaptivePair
                }
                if (earlyPair && pending.isNotEmpty()) {
                    val rejected = mutableSetOf<String>()
                    val early = resolveAdaptive(
                        collected.flatMap { it.adaptiveVideo },
                        collected.flatMap { it.adaptiveAudio },
                        rejected,
                        maxHeight,
                    )
                    if (early != null) {
                        pending.forEach { it.cancel() }
                        return@coroutineScope collected to early
                    }
                    // Early pair unplayable: fall through and await the rest.
                }
            }
        } finally {
            pending.forEach { it.cancel() }
        }
        collected to null
    }

    private suspend fun fetchOneClient(
        videoId: String,
        apiKey: String,
        visitorData: String?,
        client: YouTubeClient,
    ): ClientFormats = runCatching {
        val playerResponse = fetchPlayerResponse(apiKey, videoId, client, visitorData)
        val playability = playerResponse.objectValue("playabilityStatus")
        val playabilityStatus = playability?.stringValue("status") ?: "unknown"
        val playabilityReason = playability?.stringValue("reason").orEmpty()
        Log.i(TRAILER_EXTRACTOR_TAG,
            "client=" + client.key + " playability=" + playabilityStatus +
                (if (playabilityReason.isBlank()) "" else " reason=" + playabilityReason))
        val streamingData = playerResponse.objectValue("streamingData")
        if (streamingData == null) {
            Log.w(TRAILER_EXTRACTOR_TAG, "client=" + client.key + " returned no streamingData")
            return@runCatching ClientFormats(client.key)
        }
        val manifests = streamingData.stringValue("hlsManifestUrl")
            ?.takeIf { it.isNotBlank() }
            ?.let { listOf(Triple(client.key, client.priority, it)) }
            .orEmpty()
        val progressive = mutableListOf<StreamCandidate>()
        val adaptiveVideo = mutableListOf<StreamCandidate>()
        val adaptiveAudio = mutableListOf<StreamCandidate>()
        for (format in streamingData.listObjectValue("formats")) {
            val url = format.stringValue("url") ?: continue
            val mimeType = format.stringValue("mimeType").orEmpty()
            if (!mimeType.contains("video/") && mimeType.isNotBlank()) continue
            val height = (format.numberValue("height")
                ?: parseQualityLabel(format.stringValue("qualityLabel"))?.toDouble()
                ?: 0.0).toInt()
            val fps = (format.numberValue("fps") ?: 0.0).toInt()
            val bitrate = format.numberValue("bitrate") ?: format.numberValue("averageBitrate") ?: 0.0
            progressive += StreamCandidate(
                client = client.key, priority = client.priority,
                itag = (format.numberValue("itag") ?: 0.0).toInt(), url = url,
                score = videoScore(height, fps, bitrate), hasN = hasNParam(url),
                height = height, fps = fps,
                ext = if (mimeType.contains("webm")) "webm" else "mp4",
            )
        }
        for (format in streamingData.listObjectValue("adaptiveFormats")) {
            val url = format.stringValue("url") ?: continue
            val mimeType = format.stringValue("mimeType").orEmpty()
            val hasVideo = mimeType.contains("video/")
            val hasAudio = mimeType.contains("audio/") || mimeType.startsWith("audio/")
            if (hasVideo) {
                val height = (format.numberValue("height")
                    ?: parseQualityLabel(format.stringValue("qualityLabel"))?.toDouble()
                    ?: 0.0).toInt()
                val fps = (format.numberValue("fps") ?: 0.0).toInt()
                val bitrate = format.numberValue("bitrate") ?: format.numberValue("averageBitrate") ?: 0.0
                adaptiveVideo += StreamCandidate(
                    client = client.key, priority = client.priority,
                    itag = (format.numberValue("itag") ?: 0.0).toInt(), url = url,
                    score = videoScore(height, fps, bitrate), hasN = hasNParam(url),
                    height = height, fps = fps,
                    ext = if (mimeType.contains("webm")) "webm" else "mp4",
                )
            } else if (hasAudio) {
                val bitrate = format.numberValue("bitrate") ?: format.numberValue("averageBitrate") ?: 0.0
                val audioSampleRate = format.numberValue("audioSampleRate") ?: 0.0
                val isDefaultAudioTrack = format.objectValue("audioTrack")
                    ?.booleanValue("audioIsDefault") ?: true
                adaptiveAudio += StreamCandidate(
                    client = client.key, priority = client.priority,
                    itag = (format.numberValue("itag") ?: 0.0).toInt(), url = url,
                    score = audioScore(bitrate, audioSampleRate), hasN = hasNParam(url),
                    height = 0, fps = 0,
                    ext = if (mimeType.contains("webm")) "webm" else "m4a",
                    isDefaultAudioTrack = isDefaultAudioTrack,
                )
            }
        }
        ClientFormats(client.key, progressive, adaptiveVideo, adaptiveAudio, manifests)
    }.onFailure { error ->
        Log.w(TRAILER_EXTRACTOR_TAG, "client=" + client.key + " failed: " + (error.message ?: "unknown"))
    }.getOrElse { ClientFormats(client.key) }

    private suspend fun resolveAdaptive(
        video: List<StreamCandidate>,
        audio: List<StreamCandidate>,
        rejectedClients: MutableSet<String>,
        maxHeight: Int = MAX_VIDEO_HEIGHT,
    ): TrailerPlaybackSource? {
        var probes = 0
        for (clientKey in clientOrder(video.map { it.client })) {
            if (probes >= MAX_ADAPTIVE_PROBES) break
            if (clientKey !in TOKEN_FREE_CLIENTS) continue
            if (clientKey in rejectedClients) continue
            val bestVideo = sortCandidates(video.filter { it.client == clientKey }, maxHeight).firstOrNull() ?: continue
            val bestAudio = sortCandidates(audio.filter { it.client == clientKey }).firstOrNull()
            if (bestAudio == null) {
                Log.w(TRAILER_EXTRACTOR_TAG, "adaptive client=" + clientKey + " has no audio track")
                continue
            }

            probes++
            // Video and audio probes run together: one round-trip of
            // latency instead of two sequential ones before first frame.
            val (videoUrl, audioUrl) = coroutineScope {
                val videoProbe = async(Dispatchers.IO) {
                    TrailerExtractionPlatform.resolvePlayableUrl(bestVideo.url)
                }
                val audioProbe = async(Dispatchers.IO) {
                    TrailerExtractionPlatform.resolvePlayableUrl(bestAudio.url)
                }
                videoProbe.await() to audioProbe.await()
            }
            if (videoUrl == null) {
                rejectedClients += clientKey
                Log.i(TRAILER_EXTRACTOR_TAG,
                    "adaptive rejected client=" + clientKey + " itag=" + bestVideo.itag +
                        " height=" + bestVideo.height
                )
                continue
            }
            if (audioUrl == null) {
                rejectedClients += clientKey
                Log.i(TRAILER_EXTRACTOR_TAG, "adaptive audio rejected client=" + clientKey + " itag=" + bestAudio.itag)
                continue
            }

            Log.i(TRAILER_EXTRACTOR_TAG,
                "using adaptive client=" + clientKey + " video=" + bestVideo.itag +
                    " height=" + bestVideo.height + " audio=" + bestAudio.itag
            )
            return TrailerPlaybackSource(videoUrl = videoUrl, audioUrl = audioUrl)
        }
        return null
    }

    private suspend fun resolveProgressive(
        progressive: List<StreamCandidate>,
        rejectedClients: MutableSet<String>,
    ): TrailerPlaybackSource? {
        val ordered = progressive.sortedWith(
            compareBy<StreamCandidate> { clientRank(it.client) }
                .thenBy { if (it.itag == TOKEN_FREE_PROGRESSIVE_ITAG) 0 else 1 }
                .thenByDescending { it.score },
        )

        var probes = 0
        var lastClient: String? = null
        for (candidate in ordered) {
            if (probes >= MAX_PROBES_PER_TIER) break
            if (candidate.client in rejectedClients && candidate.itag != TOKEN_FREE_PROGRESSIVE_ITAG) continue
            if (candidate.client == lastClient && candidate.itag != TOKEN_FREE_PROGRESSIVE_ITAG) continue
            lastClient = candidate.client

            probes++
            val url = TrailerExtractionPlatform.resolvePlayableUrl(candidate.url)
            if (url == null) {
                rejectedClients += candidate.client
                Log.i(TRAILER_EXTRACTOR_TAG, "progressive rejected client=" + candidate.client + " itag=" + candidate.itag)
                continue
            }

            Log.i(TRAILER_EXTRACTOR_TAG,
                "using progressive muxed client=" + candidate.client + " itag=" + candidate.itag +
                    " height=" + candidate.height
            )
            return TrailerPlaybackSource(videoUrl = url, audioUrl = null)
        }
        return null
    }

    private suspend fun resolveHls(
        manifestUrls: List<Triple<String, Int, String>>,
        rejectedClients: Set<String>,
    ): TrailerPlaybackSource? {
        val ordered = manifestUrls
            .filterNot { it.first in rejectedClients }
            .sortedBy { clientRank(it.first) }
        for ((clientKey, _, manifestUrl) in ordered) {
            val variant = runCatching { parseHlsManifest(manifestUrl) }
                .onFailure { error ->
                    Log.i(TRAILER_EXTRACTOR_TAG, "HLS manifest unreadable client=" + clientKey + ": " + (error.message ?: "unknown"))
                }
                .getOrNull() ?: continue

            if (TrailerExtractionPlatform.resolvePlayableUrl(variant.url) == null) {
                Log.i(TRAILER_EXTRACTOR_TAG, "HLS variant rejected client=" + clientKey + " height=" + variant.height)
                continue
            }

            Log.i(TRAILER_EXTRACTOR_TAG, "using HLS client=" + clientKey + " height=" + variant.height)
            return TrailerPlaybackSource(videoUrl = manifestUrl, audioUrl = null)
        }
        return null
    }

    internal fun unprobedFallback(
        video: List<StreamCandidate>,
        audio: List<StreamCandidate>,
        progressive: List<StreamCandidate>,
        maxHeight: Int = MAX_VIDEO_HEIGHT,
    ): TrailerPlaybackSource? {
        for (clientKey in clientOrder(video.map { it.client })) {
            if (clientKey !in TOKEN_FREE_CLIENTS) continue
            val bestVideo = sortCandidates(video.filter { it.client == clientKey }, maxHeight)
                .firstOrNull() ?: continue
            val bestAudio = sortCandidates(audio.filter { it.client == clientKey }).firstOrNull()
                ?: continue
            Log.i(TRAILER_EXTRACTOR_TAG,
                "using unprobed adaptive client=" + clientKey + " video=" + bestVideo.itag +
                    " height=" + bestVideo.height + " audio=" + bestAudio.itag)
            return TrailerPlaybackSource(videoUrl = bestVideo.url, audioUrl = bestAudio.url)
        }
        val muxed = progressive
            .sortedWith(
                compareBy<StreamCandidate> { clientRank(it.client) }
                    .thenBy { if (it.itag == TOKEN_FREE_PROGRESSIVE_ITAG) 0 else 1 }
                    .thenByDescending { it.score },
            )
            .firstOrNull()
        if (muxed != null) {
            Log.i(TRAILER_EXTRACTOR_TAG,
                "using unprobed progressive client=" + muxed.client + " itag=" + muxed.itag)
            return TrailerPlaybackSource(videoUrl = muxed.url, audioUrl = null)
        }
        return null
    }

    private fun clientRank(client: String): Int {
        val tokenFreeIndex = TOKEN_FREE_CLIENTS.indexOf(client)
        if (tokenFreeIndex >= 0) return tokenFreeIndex

        val declaredIndex = CLIENTS.indexOfFirst { it.key == client }
        return TOKEN_FREE_CLIENTS.size + (if (declaredIndex >= 0) declaredIndex else CLIENTS.size)
    }

    private fun clientOrder(present: Collection<String>): List<String> {
        return present.distinct().sortedBy { clientRank(it) }
    }

    /**
     * The master playlist rather than the best variant: YouTube's variant
     * playlists carry video only, with audio as a separate rendition that only
     * the master playlist links.
     */
    internal fun selectSingleUrlManifest(bestManifest: ManifestCandidate?): String? =
        bestManifest?.manifestUrl?.takeIf { it.isNotBlank() }

    private suspend fun fetchPlayerResponse(
        apiKey: String,
        videoId: String,
        client: YouTubeClient,
        visitorData: String?,
    ): JsonObject {
        val endpoint = "https://www.youtube.com/youtubei/v1/player?key=${encodeUrlComponent(apiKey)}"

        val headers = buildMap {
            putAll(TrailerExtractionPlatform.defaultHeaders)
            put("content-type", "application/json")
            put("origin", "https://www.youtube.com")
            put("x-youtube-client-name", client.id)
            put("x-youtube-client-version", client.version)
            put("user-agent", client.userAgent)
            if (!visitorData.isNullOrBlank()) put("x-goog-visitor-id", visitorData)
        }

        val payload = jsonObjectOf(
            "videoId" to videoId,
            "contentCheckOk" to true,
            "racyCheckOk" to true,
            "context" to jsonObjectOf("client" to client.context),
            "playbackContext" to jsonObjectOf(
                "contentPlaybackContext" to jsonObjectOf("html5Preference" to "HTML5_PREF_WANTS"),
            ),
        )

        val response = TrailerExtractionPlatform.performRequest(
            url = endpoint,
            method = "POST",
            headers = headers,
            body = payload.toString(),
            timeoutMillis = TRAILER_REQUEST_TIMEOUT_MS,
        )

        if (!response.ok) {
            val preview = response.body.take(200)
            throw IllegalStateException("player API ${client.key} failed (${response.status}): $preview")
        }

        val parsed = JSON.parseToJsonElement(response.body)
        return parsed as? JsonObject ?: JsonObject(emptyMap())
    }

    private suspend fun parseHlsManifest(manifestUrl: String): ManifestBestVariant? {
        val response = TrailerExtractionPlatform.performRequest(
            url = manifestUrl,
            method = "GET",
            headers = TrailerExtractionPlatform.defaultHeaders,
            body = null,
            timeoutMillis = TRAILER_REQUEST_TIMEOUT_MS,
        )
        if (!response.ok) {
            throw IllegalStateException("Failed to fetch HLS manifest (${response.status})")
        }

        val lines = response.body
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()

        var bestVariant: ManifestBestVariant? = null
        for (index in lines.indices) {
            val line = lines[index]
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue

            val attrs = parseHlsAttributeList(line)
            val nextLine = lines.getOrNull(index + 1) ?: continue
            if (nextLine.startsWith("#")) continue

            val resolution = attrs["RESOLUTION"].orEmpty()
            val (width, height) = parseResolution(resolution)
            val bandwidth = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L

            val candidate = ManifestBestVariant(
                url = absolutizeUrl(manifestUrl, nextLine),
                width = width,
                height = height,
                bandwidth = bandwidth,
            )

            if (isBetterVariant(candidate, bestVariant)) {
                bestVariant = candidate
            }
        }

        return bestVariant
    }

    private fun isBetterVariant(candidate: ManifestBestVariant, best: ManifestBestVariant?): Boolean {
        if (best == null) return true

        val candidateOverCap = candidate.height > MAX_VIDEO_HEIGHT
        val bestOverCap = best.height > MAX_VIDEO_HEIGHT
        if (candidateOverCap != bestOverCap) return bestOverCap
        if (candidateOverCap) return candidate.height < best.height

        if (candidate.height != best.height) return candidate.height > best.height
        if (candidate.bandwidth != best.bandwidth) return candidate.bandwidth > best.bandwidth
        return candidate.width > best.width
    }

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (VIDEO_ID_REGEX.matches(trimmed)) return trimmed

        val parsed = parseUrl(trimmed) ?: return null

        if (parsed.host.endsWith("youtu.be")) {
            val id = parsed.pathSegments.firstOrNull()
            if (!id.isNullOrBlank() && VIDEO_ID_REGEX.matches(id)) {
                return id
            }
        }

        val queryId = parsed.query["v"]?.firstOrNull()
        if (!queryId.isNullOrBlank() && VIDEO_ID_REGEX.matches(queryId)) {
            return queryId
        }

        if (parsed.pathSegments.size >= 2) {
            val first = parsed.pathSegments[0]
            val second = parsed.pathSegments[1]
            if ((first == "embed" || first == "shorts" || first == "live") && VIDEO_ID_REGEX.matches(second)) {
                return second
            }
        }

        return null
    }

    private fun getWatchConfig(html: String): WatchConfig {
        val apiKey = API_KEY_REGEX.find(html)?.groupValues?.getOrNull(1)
        val visitorData = VISITOR_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)
        return WatchConfig(apiKey = apiKey, visitorData = visitorData)
    }

    private fun parseHlsAttributeList(line: String): Map<String, String> {
        val index = line.indexOf(':')
        if (index == -1) return emptyMap()

        val raw = line.substring(index + 1)
        val out = LinkedHashMap<String, String>()
        val key = StringBuilder()
        val value = StringBuilder()
        var inKey = true
        var inQuote = false

        for (ch in raw) {
            if (inKey) {
                if (ch == '=') {
                    inKey = false
                } else {
                    key.append(ch)
                }
                continue
            }

            if (ch == '"') {
                inQuote = !inQuote
                continue
            }

            if (ch == ',' && !inQuote) {
                val parsedKey = key.toString().trim()
                if (parsedKey.isNotEmpty()) {
                    out[parsedKey] = value.toString().trim()
                }
                key.clear()
                value.clear()
                inKey = true
                continue
            }

            value.append(ch)
        }

        val lastKey = key.toString().trim()
        if (lastKey.isNotEmpty()) {
            out[lastKey] = value.toString().trim()
        }

        return out
    }

    private fun parseResolution(raw: String): Pair<Int, Int> {
        val parts = raw.split('x')
        if (parts.size != 2) return 0 to 0
        val width = parts[0].toIntOrNull() ?: 0
        val height = parts[1].toIntOrNull() ?: 0
        return width to height
    }

    private fun parseQualityLabel(label: String?): Int? {
        if (label.isNullOrBlank()) return null
        return QUALITY_LABEL_REGEX.find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun hasNParam(url: String): Boolean {
        return parseUrl(url)?.query?.get("n")?.firstOrNull()?.isNotBlank() == true
    }

    private fun videoScore(height: Int, fps: Int, bitrate: Double): Double {
        return height * 1_000_000_000.0 + fps * 1_000_000.0 + bitrate
    }

    private fun audioScore(bitrate: Double, audioSampleRate: Double): Double {
        return bitrate * 1_000_000.0 + audioSampleRate
    }

    internal fun sortCandidates(items: List<StreamCandidate>, maxHeight: Int = MAX_VIDEO_HEIGHT): List<StreamCandidate> {
        return items.sortedWith(
            compareBy<StreamCandidate> { if (it.isDefaultAudioTrack) 0 else 1 }
                .thenBy { if (it.height > maxHeight) 1 else 0 }
                .thenBy { if (it.height > maxHeight) it.height else 0 }
                .thenByDescending { it.score }
                .thenBy { if (it.hasN) 1 else 0 }
                .thenBy { containerPreference(it.ext) }
                .thenBy { it.priority },
        )
    }

    private fun containerPreference(ext: String): Int {
        return when (ext.lowercase()) {
            "mp4", "m4a" -> 0
            "webm" -> 1
            else -> 2
        }
    }

    private fun absolutizeUrl(baseUrl: String, maybeRelative: String): String {
        if (maybeRelative.startsWith("http://") || maybeRelative.startsWith("https://")) {
            return maybeRelative
        }
        if (maybeRelative.startsWith('/')) {
            val scheme = baseUrl.substringBefore("://", "https")
            val host = baseUrl.substringAfter("://", "").substringBefore('/')
            return if (host.isNotBlank()) "$scheme://$host$maybeRelative" else maybeRelative
        }
        val baseDir = baseUrl.substringBeforeLast('/', missingDelimiterValue = baseUrl)
        return "$baseDir/$maybeRelative"
    }

    private fun encodeUrlComponent(value: String): String {
        return value
            .replace("%", "%25")
            .replace("+", "%2B")
            .replace(" ", "%20")
            .replace("&", "%26")
            .replace("=", "%3D")
    }
}

private data class ParsedUrl(
    val host: String,
    val pathSegments: List<String>,
    val query: Map<String, List<String>>,
)

private fun parseUrl(input: String): ParsedUrl? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return null

    val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
    } else {
        "https://$trimmed"
    }

    val withoutFragment = normalized.substringBefore('#')
    val withoutScheme = withoutFragment.substringAfter("://", withoutFragment)
    val host = withoutScheme.substringBefore('/').substringBefore('?').lowercase()
    if (host.isBlank()) return null

    val pathAndQuery = withoutScheme.removePrefix(host)
    val path = when {
        pathAndQuery.startsWith("/") -> pathAndQuery.substringBefore('?')
        pathAndQuery.startsWith("?") || pathAndQuery.isBlank() -> "/"
        else -> "/${pathAndQuery.substringBefore('?')}"
    }
    val queryString = withoutFragment.substringAfter('?', "")
    val query = LinkedHashMap<String, MutableList<String>>()
    queryString.split('&')
        .filter { it.isNotBlank() }
        .forEach { pair ->
            val key = pair.substringBefore('=').trim()
            if (key.isBlank()) return@forEach
            val value = pair.substringAfter('=', "")
            query.getOrPut(key) { mutableListOf() }.add(value)
        }

    return ParsedUrl(
        host = host,
        pathSegments = path.trim('/').split('/').filter { it.isNotBlank() },
        query = query,
    )
}

private fun JsonObject.objectValue(key: String): JsonObject? {
    return this[key] as? JsonObject
}

private fun JsonObject.listObjectValue(key: String): List<JsonObject> {
    return (this[key] as? JsonArray)
        ?.mapNotNull { it as? JsonObject }
        .orEmpty()
}

private fun JsonObject.stringValue(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return if (primitive.isString) primitive.content else primitive.toString().trim('"')
}

private fun JsonObject.numberValue(key: String): Double? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return primitive.toString().trim('"').toDoubleOrNull()
}

private fun JsonObject.booleanValue(key: String): Boolean? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return primitive.content.toBooleanStrictOrNull()
}

private fun jsonObjectOf(vararg pairs: Pair<String, Any?>): JsonObject {
    val mapped = LinkedHashMap<String, JsonElement>()
    pairs.forEach { (key, value) ->
        value?.let { mapped[key] = toJsonElement(it) }
    }
    return JsonObject(mapped)
}

private fun toJsonElement(value: Any): JsonElement {
    return when (value) {
        is JsonElement -> value
        is JsonObject -> value
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value)
        is Long -> JsonPrimitive(value)
        is Double -> JsonPrimitive(value)
        is Float -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value.toDouble())
        is Map<*, *> -> {
            val map = LinkedHashMap<String, JsonElement>()
            value.forEach { (key, nestedValue) ->
                val parsedKey = key?.toString() ?: return@forEach
                if (nestedValue != null) {
                    map[parsedKey] = toJsonElement(nestedValue)
                }
            }
            JsonObject(map)
        }
        is List<*> -> JsonArray(value.mapNotNull { it?.let(::toJsonElement) })
        else -> JsonPrimitive(value.toString())
    }
}