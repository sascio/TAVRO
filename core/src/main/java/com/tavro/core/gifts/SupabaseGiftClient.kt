package com.tavro.core.gifts

import com.tavro.core.config.TavroConfig
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.TavroHttpResponse
import com.tavro.core.network.createAndroidTavroHttp
import com.tavro.core.sync.supabase.SupabaseTokenAuthenticator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class GiftApiException(
    val code: String,
    val httpStatus: Int,
    override val message: String,
) : IOException(message) {
    val isBackendUnavailable: Boolean
        get() = httpStatus == 404 || code == "PGRST202" || code == "GIFT_SERVER_NOT_CONFIGURED" || code == "RECEIPT_SIGNER_NOT_CONFIGURED"
}

@Serializable
private data class AccountVersionRow(
    val entitlement_version: Int = 0,
)

class SupabaseGiftClient(
    supabaseUrl: String = TavroConfig.supabaseUrl,
    private val anonKey: String = TavroConfig.supabaseAnonKey,
    private val tokenAuthenticator: SupabaseTokenAuthenticator,
    // Networking Wave 3: transport via the TavroHttp seam, still over
    // this exact plain OkHttpClient on Android (connect 15s / read 20s
    // via TavroHttpProfiles.gift). Deliberately NOT the DohDns client —
    // this client never used DoH — and deliberately no 401-refresh
    // retry: unlike SupabaseRestClient it never had the OkHttp
    // authenticator attached, so adding one here would change
    // behaviour. A 401 still surfaces as GOOGLE_SIGNIN_REQUIRED via
    // parseApiException. BuildConfig reads moved behind TavroConfig
    // (constructor defaults). The class stays in androidMain until
    // URLEncoder/SimpleDateFormat get common equivalents.
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.gift,
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build(),
    ),
) {
    private val cleanUrl = supabaseUrl.trim().trimEnd('/')
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Volatile
    var serverClockSkewMs: Long = 0L
        private set

    fun estimatedServerNowMs(): Long = System.currentTimeMillis() + serverClockSkewMs

    /** Returns the user's current auto-refreshed Supabase JWT for authenticated vault requests. */
    suspend fun getValidAccessToken(): String? = tokenAuthenticator.getValidAccessToken()

    suspend fun fetchAccountEntitlementVersion(userId: String): Result<Int?> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            val encodedUid = URLEncoder.encode(userId, Charsets.UTF_8.name())
            executeAuthorized(method = "GET", url = "$cleanUrl/rest/v1/user_accounts?user_id=eq.$encodedUid&select=entitlement_version&limit=1").let { response ->
                updateClockSkew(response)
                val raw = response.bodyText()
                if (!response.isSuccessful) {
                    // Gracefully degrade if migration 006 hasn't been applied on backend yet.
                    if (response.statusCode == 400 && raw.contains("PGRST204") && raw.contains("entitlement_version")) {
                        return@withContext Result.success(null)
                    }
                    return@withContext Result.failure(parseApiException(response.statusCode, raw))
                }
                val rows = json.decodeFromString<List<AccountVersionRow>>(raw.ifBlank { "[]" })
                Result.success(rows.firstOrNull()?.entitlement_version)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncMyGifts(): Result<GiftSyncResponse> =
        postRpc("rpc_sync_my_gifts", JsonObject(emptyMap()))

    suspend fun redeemGiftCode(rawCode: String): Result<GiftGrantRecord> =
        postRpc(
            "rpc_redeem_gift_code",
            buildJsonObject { put("p_raw_code", rawCode.trim()) }
        )

    suspend fun unboxGift(grantId: String): Result<GiftGrantRecord> =
        postRpc(
            "rpc_unbox_gift",
            buildJsonObject { put("p_grant_id", grantId.trim()) }
        )

    suspend fun finalizeGrantChoices(
        grantId: String,
        selectedBySlot: Map<String, List<String>>,
    ): Result<GiftGrantRecord> =
        postRpc(
            "rpc_finalize_grant_choices",
            buildJsonObject {
                put("p_grant_id", grantId.trim())
                put(
                    "p_selected_cosmetics",
                    buildJsonObject {
                        selectedBySlot.forEach { (slot, keys) ->
                            putJsonArray(slot) {
                                keys.distinct().forEach { add(JsonPrimitive(it)) }
                            }
                        }
                    }
                )
            }
        )

    suspend fun fetchCosmeticCatalog(): Result<List<CosmeticCatalogEntry>> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            executeAuthorized(method = "GET", url = "$cleanUrl/rest/v1/cosmetic_catalog_items?is_active=eq.true&select=slot,cosmetic_key,label,art_url,thumbnail_url,exclusive_per_profile").let { response ->
                updateClockSkew(response)
                val raw = response.bodyText()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.statusCode, raw))
                }
                Result.success(json.decodeFromString<List<CosmeticCatalogEntry>>(raw.ifBlank { "[]" }))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun mintGiftReceipt(): Result<MintGiftReceiptEnvelope> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            executeAuthorized(method = "POST", url = "$cleanUrl/functions/v1/mint-gift-receipt", body = "{}").let { response ->
                updateClockSkew(response)
                val raw = response.bodyText()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.statusCode, raw))
                }
                Result.success(json.decodeFromString<MintGiftReceiptEnvelope>(raw))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend inline fun <reified T> postRpc(
        rpcName: String,
        payload: JsonObject,
    ): Result<T> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            executeAuthorized(method = "POST", url = "$cleanUrl/rest/v1/rpc/$rpcName", body = payload.toString()).let { response ->
                updateClockSkew(response)
                val raw = response.bodyText()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.statusCode, raw))
                }
                Result.success(json.decodeFromString<T>(raw))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * One authorized gift request through the seam. A missing token is
     * the same GOOGLE_SIGNIN_REQUIRED failure as before; there is no
     * 401 retry here (see the constructor note).
     */
    private suspend fun executeAuthorized(
        method: String,
        url: String,
        body: String? = null,
    ): TavroHttpResponse {
        val token = tokenAuthenticator.getValidAccessToken()
            ?: throw GiftApiException("GOOGLE_SIGNIN_REQUIRED", 401, "Google sign-in required")
        return http.execute(
            TavroHttpRequest(
                method = method,
                url = url,
                headers = mapOf(
                    "apikey" to anonKey,
                    "Authorization" to "Bearer $token",
                ),
                body = body?.encodeToByteArray(),
                contentType = body?.let { "application/json; charset=utf-8" },
            )
        )
    }

    private fun updateClockSkew(response: TavroHttpResponse) {
        val dateHeader = response.header("Date") ?: return
        val serverMs = parseHttpDateMs(dateHeader) ?: return
        serverClockSkewMs = serverMs - System.currentTimeMillis()
    }

    private fun parseHttpDateMs(dateStr: String): Long? = runCatching {
        val sdf = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("GMT")
        sdf.parse(dateStr)?.time
    }.getOrNull()

    private fun parseApiException(httpStatus: Int, rawBody: String): GiftApiException {
        val obj = runCatching { json.parseToJsonElement(rawBody) as? JsonObject }.getOrNull()
        val rawMessage = (obj?.get("message") as? JsonPrimitive)?.content
            ?: (obj?.get("msg") as? JsonPrimitive)?.content
            ?: (obj?.get("error") as? JsonPrimitive)?.content
            ?: rawBody.ifBlank { "HTTP $httpStatus" }
        val explicitCode = (obj?.get("code") as? JsonPrimitive)?.content.orEmpty()
        val rawErrorCode = (obj?.get("error") as? JsonPrimitive)?.content.orEmpty()

        val matchedKnown = KNOWN_ERROR_CODES.firstOrNull { known ->
            rawMessage.contains(known, ignoreCase = true) ||
                explicitCode.equals(known, ignoreCase = true) ||
                rawErrorCode.equals(known, ignoreCase = true)
        }
        val code = when {
            matchedKnown != null -> matchedKnown
            explicitCode.isNotBlank() -> explicitCode
            rawErrorCode.isNotBlank() -> rawErrorCode
            httpStatus == 404 -> "PGRST202"
            httpStatus == 401 -> "GOOGLE_SIGNIN_REQUIRED"
            else -> "GIFT_API_ERROR"
        }
        return GiftApiException(code = code, httpStatus = httpStatus, message = rawMessage)
    }

    companion object {
        private val KNOWN_ERROR_CODES = listOf(
            "GOOGLE_SIGNIN_REQUIRED",
            "RATE_LIMITED",
            "INVALID_OR_UNAVAILABLE_CODE",
            "INVALID_OR_EXPIRED_CODE",
            "CODE_ALREADY_USED",
            "CODE_RESERVED_FOR_ANOTHER_EMAIL",
            "ALREADY_REDEEMED_BY_YOU",
            "ALREADY_REDEEMED",
            "CAMPAIGN_ALREADY_CLAIMED",
            "LIFETIME_GIFT_ALREADY_OWNED",
            "GIFT_NOT_FOUND",
            "GIFT_REVOKED",
            "INVALID_OR_UNAVAILABLE_CLAIM",
            "CLAIM_ALREADY_USED",
            "ALREADY_CLAIMED_ON_THIS_ACCOUNT",
            "CLAIM_OWNED_BY_OTHER_ACCOUNT",
            "TRANSFER_COOLDOWN_ACTIVE",
            "CHOICES_REQUIRED",
            "NO_PENDING_CHOICES",
            "INVALID_CHOICE_PAYLOAD",
            "INVALID_CHOICE_COUNT",
            "INVALID_COSMETIC_SELECTION",
            "COSMETIC_ALREADY_OWNED",
            "GIFT_NOT_FOUND_OR_REVOKED",
            "GIFT_SERVER_NOT_CONFIGURED",
            "RECEIPT_SIGNER_NOT_CONFIGURED",
            "RECEIPT_SIGNER_MISCONFIGURED",
            "RECEIPT_SIGNER_ERROR",
            "PGRST202",
        )
    }
}
