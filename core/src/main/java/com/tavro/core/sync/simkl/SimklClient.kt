package com.tavro.core.sync.simkl

import com.tavro.core.config.TavroConfig
import com.tavro.core.network.DohDns
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

class SimklClient(
    private val clientId: String = DEFAULT_CLIENT_ID,
    // Networking Wave 2: transport via the TavroHttp seam, still over the
    // same DohDns-configured OkHttpClient on Android (connect 30s / read
    // 45s via TavroHttpProfiles.metadata), so behaviour is unchanged. The
    // class stays in androidMain until its java.* PKCE helpers get common
    // equivalents; BuildConfig already moved behind TavroConfig.
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.metadata,
        DohDns.createOkHttpClient(),
    )
) {
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val historyJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    suspend fun getUserProfile(token: String): Result<SimklUserDetails> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("No token"))
        try {
            val request = TavroHttpRequest(
                method = "GET",
                url = "$BASE_URL/users/settings",
                headers = mapOf("simkl-api-key" to clientId, "Authorization" to "Bearer $token"),
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    val raw = response.bodyText()
                    val parsed = json.decodeFromString<SimklUser>(raw)
                    val user = parsed.user ?: SimklUserDetails(name = "Simkl User")
                    Result.success(user)
                } else {
                    Result.failure(IOException("Failed to fetch Simkl profile: HTTP ${response.statusCode}"))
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

    suspend fun scrobble(
        action: String,
        token: String,
        payload: SimklScrobblePayload
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("No token"))
        val safeAction = when (action.lowercase()) {
            "start", "pause", "stop" -> action.lowercase()
            else -> "stop"
        }
        try {
            val request = TavroHttpRequest(
                method = "POST",
                url = "$BASE_URL/scrobble/$safeAction",
                headers = mapOf("simkl-api-key" to clientId, "Authorization" to "Bearer $token"),
                body = json.encodeToString(payload).encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    Result.failure(IOException("Simkl scrobble $safeAction failed: HTTP ${response.statusCode}"))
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

    suspend fun scrobble(
        token: String,
        payload: SimklScrobblePayload
    ): Result<Boolean> = scrobble("stop", token, payload)

    /**
     * Adds movies and episode-granular shows to Simkl watch history.
     * Endpoint: POST /sync/history
     */
    suspend fun addHistoryItems(token: String, payload: SimklHistoryPayload): Result<Boolean> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("No token"))
        try {
            val encoded = historyJson.encodeToString(payload)
            val request = TavroHttpRequest(
                method = "POST",
                url = "$BASE_URL/sync/history",
                headers = mapOf("simkl-api-key" to clientId, "Authorization" to "Bearer $token"),
                body = encoded.encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    Result.failure(IOException("Simkl history update failed: HTTP ${response.statusCode}"))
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

    /**
     * Fetches all items in the user's Simkl watchlist/library for given status:
     * "plantowatch", "watching", "completed", "hold", "dropped"
     * Endpoint: GET /sync/all-items/all/{status}
     */
    suspend fun getAllItems(token: String, status: String = "plantowatch"): Result<SimklAllItemsResponse> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("No token"))
        try {
            val request = TavroHttpRequest(
                method = "GET",
                url = "$BASE_URL/sync/all-items/all/$status",
                headers = mapOf("Content-Type" to "application/json", "simkl-api-key" to clientId, "Authorization" to "Bearer $token"),
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    val raw = response.bodyText()
                    val parsed = json.decodeFromString<SimklAllItemsResponse>(raw)
                    Result.success(parsed)
                } else {
                    Result.failure(IOException("Failed to fetch Simkl items: HTTP ${response.statusCode}"))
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

    /**
     * Adds items to Simkl library/watchlist.
     * Endpoint: POST /sync/add-to-list
     */
    suspend fun addToLibrary(token: String, payload: SimklSyncPayload): Result<Boolean> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("No token"))
        try {
            val request = TavroHttpRequest(
                method = "POST",
                url = "$BASE_URL/sync/add-to-list",
                headers = mapOf("simkl-api-key" to clientId, "Authorization" to "Bearer $token"),
                body = json.encodeToString(payload).encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    Result.failure(IOException("Simkl add to list failed: HTTP ${response.statusCode}"))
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

    /**
     * Removes items from Simkl library.
     * Endpoint: POST /sync/delete
     */
    suspend fun removeFromLibrary(token: String, payload: SimklSyncPayload): Result<Boolean> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("No token"))
        try {
            val request = TavroHttpRequest(
                method = "POST",
                url = "$BASE_URL/sync/delete",
                headers = mapOf("simkl-api-key" to clientId, "Authorization" to "Bearer $token"),
                body = json.encodeToString(payload).encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            )

            http.execute(request).let { response ->
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    Result.failure(IOException("Simkl remove failed: HTTP ${response.statusCode}"))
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

    @Volatile
    var pendingCodeVerifier: String? = null
        private set

    @Volatile
    var pendingState: String? = null
        private set

    /**
     * Constructs the Simkl OAuth 2.0 (Auth V2) authorization URL with mandatory PKCE (S256).
     * Endpoint: https://simkl.com/oauth2/authorize
     * Default redirect URI is "Tavro://auth/simkl".
     */
    fun getAuthorizationUrl(
        redirectUri: String = REDIRECT_URI,
        state: String? = null
    ): String {
        val randomBytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val verifier = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
        pendingCodeVerifier = verifier

        val actualState = state ?: run {
            val stateBytes = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(stateBytes)
        }
        pendingState = actualState

        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(hash)

        val encodedRedirect = java.net.URLEncoder.encode(redirectUri, "UTF-8")
        val encodedChallenge = java.net.URLEncoder.encode(challenge, "UTF-8")
        val encodedState = java.net.URLEncoder.encode(actualState, "UTF-8")

        return "$OAUTH_AUTHORIZE_URL?response_type=code&client_id=$clientId&redirect_uri=$encodedRedirect&code_challenge=$encodedChallenge&code_challenge_method=S256&state=$encodedState"
    }

    /**
     * Exchanges an OAuth 2.0 authorization code for an access token via Auth V2 (/oauth2/token) using PKCE code_verifier.
     */
    suspend fun exchangeCodeForToken(
        code: String,
        redirectUri: String = REDIRECT_URI,
        codeVerifier: String? = null
    ): Result<SimklTokenResponse> = withContext(Dispatchers.IO) {
        if (code.isBlank()) return@withContext Result.failure(IllegalArgumentException("Code cannot be blank"))
        try {
            val verifier = codeVerifier ?: pendingCodeVerifier
            val body = mutableMapOf<String, String>(
                "grant_type" to "authorization_code",
                "client_id" to clientId,
                "redirect_uri" to redirectUri,
                "code" to code
            )
            if (!verifier.isNullOrBlank()) {
                body["code_verifier"] = verifier
            }

            val request = TavroHttpRequest(
                method = "POST",
                url = "$BASE_URL/oauth2/token",
                headers = mapOf("simkl-api-key" to clientId),
                body = json.encodeToString(body).encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            )

            http.execute(request).let { response ->
                val raw = response.bodyText()
                if (response.isSuccessful) {
                    val token = json.decodeFromString<SimklTokenResponse>(raw)
                    pendingCodeVerifier = null
                    pendingState = null
                    Result.success(token)
                } else {
                    Result.failure(IOException("Simkl token exchange failed: HTTP ${response.statusCode} ($raw)"))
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

    companion object {
        const val BASE_URL = "https://api.simkl.com"
        const val OAUTH_AUTHORIZE_URL = "https://simkl.com/oauth2/authorize"
        const val REDIRECT_URI = "Tavro://auth/simkl"
        val DEFAULT_CLIENT_ID: String = TavroConfig.simklClientId

        @Volatile
        private var instance: SimklClient? = null

        fun getInstance(): SimklClient {
            return instance ?: synchronized(this) {
                instance ?: SimklClient().also { instance = it }
            }
        }
    }
}
