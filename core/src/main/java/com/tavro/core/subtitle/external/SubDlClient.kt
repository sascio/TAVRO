package com.tavro.core.subtitle.external

import com.tavro.core.config.TavroConfig

import com.tavro.core.model.SubtitleTrack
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
data class SubDlResponse(
    val status: Boolean = false,
    val subtitles: List<SubDlSubtitleItem> = emptyList()
)

@Serializable
data class SubDlSubtitleItem(
    val release_name: String = "",
    val name: String = "",
    val lang: String = "",
    val author: String = "",
    val url: String = "",
    val hearing_impaired: Boolean = false
)

class SubDlClient(
    private val apiKey: String = DEFAULT_API_KEY,
    // Wave 1: transport via the TavroHttp seam, still over the same
    // DohDns-configured OkHttpClient on Android (connect 30s / read 45s
    // via TavroHttpProfiles.metadata), so behaviour is unchanged. The
    // class stays in androidMain for now; its BuildConfig read moved
    // behind the common TavroConfig expect/actual in Wave 2.
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.metadata,
        DohDns.createOkHttpClient(),
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun searchSubtitles(
        tmdbId: String? = null,
        imdbId: String? = null,
        type: String = "movie", // "movie" or "tv"
        season: Int? = null,
        episode: Int? = null,
        language: String = "en"
    ): Result<List<SubtitleTrack>> = withContext(Dispatchers.IO) {
        try {
            val urlBuilder = StringBuilder("https://api.subdl.com/api/v1/subtitles?api_key=$apiKey")
            if (!tmdbId.isNullOrBlank()) urlBuilder.append("&tmdb_id=$tmdbId")
            if (!imdbId.isNullOrBlank()) urlBuilder.append("&imdb_id=$imdbId")
            urlBuilder.append("&type=$type")
            if (season != null && season > 0) urlBuilder.append("&season_number=$season")
            if (episode != null && episode > 0) urlBuilder.append("&episode_number=$episode")
            urlBuilder.append("&languages=$language")

            val response = http.execute(
                TavroHttpRequest(method = "GET", url = urlBuilder.toString())
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(IOException("SubDL HTTP ${response.statusCode}"))
            }
            val parsed = json.decodeFromString<SubDlResponse>(response.bodyText())
            val tracks = parsed.subtitles.map { sub ->
                val fullUrl = if (sub.url.startsWith("http")) sub.url else "https://dl.subdl.com${sub.url}"
                val label = if (sub.release_name.isNotBlank()) {
                    "${sub.lang.uppercase()} - ${sub.release_name.take(24)}"
                } else {
                    "${sub.lang.uppercase()} (SubDL)"
                }
                SubtitleTrack(
                    url = fullUrl,
                    language = label
                )
            }
            Result.success(tracks)
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result. Transport
            // failures arrive sanitized (TavroHttpException) so the
            // api_key in the request URL cannot leak via an exception
            // message into logs or crash reports.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        val DEFAULT_API_KEY: String = TavroConfig.subDlApiKey

        @Volatile
        private var instance: SubDlClient? = null

        fun getInstance(): SubDlClient {
            return instance ?: synchronized(this) {
                instance ?: SubDlClient().also { instance = it }
            }
        }
    }
}
