package com.tavro.core.aniskip

import com.tavro.core.network.DohDns
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
data class AniSkipResponse(
    val found: Boolean = false,
    val results: List<AniSkipResult> = emptyList()
)

@Serializable
data class AniSkipResult(
    @SerialName("skipType") val skipType: String = "", // "op" or "ed"
    val interval: AniSkipInterval? = null,
    @SerialName("episodeLength") val episodeLength: Double = 0.0
)

@Serializable
data class AniSkipInterval(
    val startTime: Double = 0.0,
    val endTime: Double = 0.0
)

data class SkipTimestamps(
    val introStartSeconds: Double? = null,
    val introEndSeconds: Double? = null,
    val outroStartSeconds: Double? = null,
    val outroEndSeconds: Double? = null
)

/**
 * Wave 1 migration: transport goes through the [TavroHttp] seam. On
 * Android the seam still runs over the same DohDns-configured OkHttpClient
 * this class built for itself before (connect 30s / read 45s via
 * [TavroHttpProfiles.metadata]), so DNS/DoH and timeout behaviour are
 * unchanged. The class itself stays in androidMain until its remaining
 * java.* usages (ConcurrentHashMap, URLEncoder, synchronized singleton)
 * get common equivalents in a later batch.
 */
class AniSkipClient(
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.metadata,
        DohDns.createOkHttpClient(),
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getSkipTimes(malId: Long, episodeNumber: Int): Result<SkipTimestamps> = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.aniskip.com/v2/skip-times/$malId/$episodeNumber?types=op&types=ed&episodeLength=0"
            val response = http.execute(TavroHttpRequest(method = "GET", url = url))
            if (!response.isSuccessful) {
                return@withContext Result.failure(IOException("AniSkip HTTP ${response.statusCode}"))
            }
            val parsed = json.decodeFromString<AniSkipResponse>(response.bodyText())
            if (!parsed.found || parsed.results.isEmpty()) {
                return@withContext Result.failure(IOException("No skip times found"))
            }

            var introStart: Double? = null
            var introEnd: Double? = null
            var outroStart: Double? = null
            var outroEnd: Double? = null

            for (r in parsed.results) {
                if (r.skipType == "op" && r.interval != null) {
                    introStart = r.interval.startTime
                    introEnd = r.interval.endTime
                } else if (r.skipType == "ed" && r.interval != null) {
                    outroStart = r.interval.startTime
                    outroEnd = r.interval.endTime
                }
            }

            Result.success(
                SkipTimestamps(
                    introStartSeconds = introStart,
                    introEndSeconds = introEnd,
                    outroStartSeconds = outroStart,
                    outroEndSeconds = outroEnd
                )
            )
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private val malIdCache = java.util.concurrent.ConcurrentHashMap<String, Long>()

    suspend fun resolveMalId(title: String): Long? = withContext(Dispatchers.IO) {
        var clean = title.replace(Regex("(?i)\\(.*?\\)|\\[.*?\\]"), " ")
        clean = clean.replace(Regex("""(?i)\b(?:season\s*\d+|s\d+|1080p|720p|hevc|dual\s*audio|batch|part\s*\d+)\b"""), " ")
        clean = clean.replace(Regex("[^a-zA-Z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
        val cleanKey = clean.lowercase()
        malIdCache[cleanKey]?.let { return@withContext it }
        try {
            val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
            val url = "https://api.jikan.moe/v4/anime?q=$encoded&limit=1"
            val resp = http.execute(TavroHttpRequest(method = "GET", url = url))
            if (!resp.isSuccessful) return@withContext null
            val malRegex = Regex(""""mal_id"\s*:\s*(\d+)""")
            val found = malRegex.find(resp.bodyText())?.groupValues?.get(1)?.toLongOrNull()
            if (found != null && found > 0) {
                malIdCache[cleanKey] = found
                return@withContext found
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
        null
    }

    suspend fun getSkipTimesByTitle(title: String, episodeNumber: Int): Result<SkipTimestamps> = withContext(Dispatchers.IO) {
        val malId = resolveMalId(title) ?: return@withContext Result.failure(IOException("Could not resolve MAL ID for $title"))
        getSkipTimes(malId, episodeNumber)
    }

    companion object {
        @Volatile
        private var instance: AniSkipClient? = null

        fun getInstance(): AniSkipClient {
            return instance ?: synchronized(this) {
                instance ?: AniSkipClient().also { instance = it }
            }
        }
    }
}
