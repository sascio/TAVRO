package com.tavro.core.sync.supabase

import com.tavro.core.BuildConfig
import com.tavro.core.network.DohDns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class SupabaseAuthClient(
    private val supabaseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY,
    private val httpClient: OkHttpClient = DohDns.createOkHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    var serverClockSkewMs: Long = 0L
        private set

    suspend fun signInWithGoogleIdToken(idToken: String, nonce: String? = null): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        try {
            val reqBody = SupabaseIdTokenRequest(
                provider = "google",
                idToken = idToken,
                nonce = nonce
            )
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=id_token")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Google Sign-In failed [HTTP ${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: ""
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                val session = mapToSession(tokenResp)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithPassword(email: String, password: String): Result<SupabaseSession> =
        emailRequest {
            val body = emailPayload(email, "password" to password)
            val raw = sendEmailRequest("token?grant_type=password", body)
            decodeEmailSession(raw)
        }

    suspend fun signUpWithPassword(email: String, password: String): Result<Unit> =
        emailRequest {
            val result = json.decodeFromString<JsonObject>(
                sendEmailRequest("signup", emailPayload(email, "password" to password))
            )
            // Public TAVRO signup must require email ownership. Do not accept a session
            // from a misconfigured signup endpoint or install it into cloud sync.
            if (result["access_token"]?.jsonPrimitive?.contentOrNull?.isNotBlank() == true) {
                throw EmailAuthFailure("Email verification is not configured for TAVRO.")
            }
        }

    suspend fun verifySignupEmail(email: String, code: String): Result<SupabaseSession> =
        emailRequest {
            decodeEmailSession(sendEmailRequest("verify", emailPayload(email, "token" to code, "type" to "email")))
        }

    suspend fun requestPasswordReset(email: String): Result<Unit> =
        emailRequest {
            sendEmailRequest("recover", emailPayload(email))
            Unit
        }

    suspend fun resetPasswordWithCode(email: String, code: String, password: String): Result<Unit> =
        emailRequest {
            val recovery = decodeEmailSession(
                sendEmailRequest("verify", emailPayload(email, "token" to code, "type" to "recovery"))
            )
            try {
                sendEmailRequest(
                    "user",
                    buildJsonObject { put("password", password) },
                    method = "PUT",
                    accessToken = recovery.accessToken
                )
                Unit
            } finally {
                // This temporary recovery session never enters Preferences or sync.
                try {
                    sendEmailRequest("logout?scope=local", buildJsonObject {}, accessToken = recovery.accessToken)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A best-effort revoke must not hide whether the password update worked.
                }
            }
        }

    private fun emailPayload(email: String, vararg fields: Pair<String, String>) = buildJsonObject {
        put("email", email.trim())
        fields.forEach { (key, value) -> put(key, value) }
    }

    private suspend fun <T> emailRequest(action: () -> T): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(action())
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmailAuthFailure) {
            Result.failure(e)
        } catch (_: IOException) {
            Result.failure(EmailAuthFailure("Could not reach TAVRO Cloud. Try again."))
        } catch (_: Exception) {
            Result.failure(EmailAuthFailure("TAVRO Cloud could not complete this request."))
        }
    }

    private fun decodeEmailSession(body: String): SupabaseSession {
        val session = mapToSession(json.decodeFromString<SupabaseAuthTokenResponse>(body))
        if (session.userId.isBlank() || session.accessToken.isBlank() || session.refreshToken.isBlank()) {
            throw EmailAuthFailure("TAVRO Cloud returned an incomplete session.")
        }
        return session
    }

    private fun sendEmailRequest(
        path: String,
        body: JsonObject,
        method: String = "POST",
        accessToken: String? = null
    ): String {
        if (!supabaseUrl.startsWith("https://") || anonKey.isBlank()) {
            throw EmailAuthFailure("TAVRO Cloud is not configured in this build.")
        }
        val request = Request.Builder()
            .url("${supabaseUrl.trimEnd('/')}/auth/v1/$path")
            .header("apikey", anonKey)
            .apply { if (accessToken != null) header("Authorization", "Bearer $accessToken") }
            .method(method, body.toString().toRequestBody(jsonMediaType))
            .build()
        return httpClient.newCall(request).execute().use { response ->
            updateClockSkew(response.header("Date"))
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val code = runCatching {
                    json.decodeFromString<JsonObject>(raw)["error_code"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                val message = when (code) {
                    "invalid_credentials" -> "Email or password is incorrect."
                    "email_not_confirmed" -> "Verify your email before signing in."
                    "otp_expired", "bad_otp" -> "That code is invalid or expired. Request a new one."
                    "weak_password", "same_password" -> "Choose a stronger, different password."
                    "email_provider_disabled", "signup_disabled", "email_address_not_authorized" ->
                        "This email flow is not available yet."
                    "over_email_send_rate_limit", "over_request_rate_limit" ->
                        "Too many requests. Wait a little before trying again."
                    else -> if (response.code == 429) "Too many requests. Try again later."
                    else "TAVRO Cloud could not complete this request."
                }
                throw EmailAuthFailure(message)
            }
            raw
        }
    }

    private class EmailAuthFailure(message: String) : IOException(message)

    suspend fun refreshSession(refreshToken: String): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        try {
            val reqBody = SupabaseRefreshTokenRequest(refreshToken = refreshToken)
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Session refresh failed [HTTP ${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: ""
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                val session = mapToSession(tokenResp)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/logout")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful && response.code != 401 && response.code != 404) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Sign out failed [HTTP ${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapToSession(resp: SupabaseAuthTokenResponse): SupabaseSession {
        val user = resp.user
        val meta = user?.userMetadata
        val displayName = meta?.get("full_name")?.jsonPrimitive?.content
            ?: meta?.get("name")?.jsonPrimitive?.content
            ?: user?.email?.substringBefore("@")
        val avatarUrl = meta?.get("avatar_url")?.jsonPrimitive?.content
            ?: meta?.get("picture")?.jsonPrimitive?.content
        val now = System.currentTimeMillis()
        val expiresAtMs = now + (resp.expiresIn * 1000L)

        return SupabaseSession(
            accessToken = resp.accessToken,
            refreshToken = resp.refreshToken,
            expiresIn = resp.expiresIn,
            expiresAtMs = expiresAtMs,
            userId = user?.id ?: "",
            email = user?.email,
            displayName = displayName,
            avatarUrl = avatarUrl
        )
    }

    private fun updateClockSkew(dateHeader: String?) {
        if (dateHeader.isNullOrBlank()) return
        try {
            val serverZdt = ZonedDateTime.parse(dateHeader, DateTimeFormatter.RFC_1123_DATE_TIME)
            val serverMillis = serverZdt.toInstant().toEpochMilli()
            serverClockSkewMs = serverMillis - System.currentTimeMillis()
        } catch (_: Exception) {
            // Ignore clock skew parse failure, fallback to 0
        }
    }
}
