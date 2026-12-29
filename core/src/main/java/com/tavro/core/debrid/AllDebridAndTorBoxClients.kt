package com.tavro.core.debrid

import com.tavro.core.network.DohDns
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Networking Wave 2: transport via the TavroHttp seam, still over the
 * same DohDns-configured OkHttpClient on Android (connect 30s / read 45s
 * via TavroHttpProfiles.metadata). The api key travels in the query
 * string as before; the seam's sanitized transport exception (host +
 * failure class only) keeps it out of failure results and logs.
 */
class AllDebridClient(
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.metadata,
        DohDns.createOkHttpClient(),
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getUserInfo(apiKey: String): Result<AllDebridUserInfo> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Empty API key"))
        try {
            val request = TavroHttpRequest(
                method = "GET",
                url = "https://api.alldebrid.com/v4/user?agent=tavro&apikey=$apiKey",
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    val raw = response.bodyText()
                    val parsed = json.decodeFromString<AllDebridUserResponse>(raw)
                    val user = parsed.data?.user ?: return@withContext Result.failure(IOException("No user data"))
                    Result.success(user)
                } else {
                    Result.failure(IOException("Failed to fetch AllDebrid user: HTTP ${response.statusCode}"))
                }
            }
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/** Networking Wave 2: TavroHttp seam over the same DohDns client; see AllDebridClient. */
class TorBoxClient(
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.metadata,
        DohDns.createOkHttpClient(),
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getUserInfo(apiKey: String): Result<TorBoxUserData> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("Empty API key"))
        try {
            val request = TavroHttpRequest(
                method = "GET",
                url = "https://api.torbox.app/v1/api/user/me",
                headers = mapOf("Authorization" to "Bearer $apiKey"),
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    val raw = response.bodyText()
                    val parsed = json.decodeFromString<TorBoxUserResponse>(raw)
                    val user = parsed.data ?: return@withContext Result.failure(IOException("No TorBox user data"))
                    Result.success(user)
                } else {
                    Result.failure(IOException("Failed to fetch TorBox user: HTTP ${response.statusCode}"))
                }
            }
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a failure result.
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
