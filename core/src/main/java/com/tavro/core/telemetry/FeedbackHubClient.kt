package com.tavro.core.telemetry

import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

enum class FeedbackKind(val wireName: String) {
    BUG("bug"),
    FEATURE("feature"),
    TICKET("ticket"),
}

@Serializable
data class FeedbackSubmitRequest(
    val kind: String,
    val title: String,
    val body: String,
    @SerialName("steps_to_reproduce") val stepsToReproduce: String? = null,
    @SerialName("contact_handle") val contactHandle: String? = null,
    val platform: String = "mobile",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("version_code") val versionCode: Int? = null,
    @SerialName("device_model") val deviceModel: String = "",
    @SerialName("android_sdk") val androidSdk: Int? = null,
    @SerialName("active_plugins") val activePlugins: List<String> = emptyList(),
    val breadcrumbs: List<String> = emptyList(),
    @SerialName("install_hash") val installHash: String = "",
)

@Serializable
data class FeedbackSubmitResponse(
    val ok: Boolean = false,
    val id: String = "",
    @SerialName("short_code") val shortCode: String = "",
    val kind: String = "",
    val status: String = "open",
    @SerialName("linked_to_account") val linkedToAccount: Boolean = false,
    val error: String? = null,
)

@Serializable
data class TicketReplyItem(
    val id: String = "",
    @SerialName("item_id") val itemId: String = "",
    @SerialName("sender_role") val senderRole: String = "admin",
    @SerialName("sender_label") val senderLabel: String = "Tavro Support",
    val message: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class UserSupportTicket(
    val id: String = "",
    @SerialName("short_code") val shortCode: String = "",
    val kind: String = "ticket",
    val status: String = "open",
    val title: String = "",
    val body: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val replies: List<TicketReplyItem> = emptyList(),
)

@Serializable
private data class MyTicketsEnvelope(
    val ok: Boolean = false,
    val items: List<UserSupportTicket> = emptyList(),
    val error: String? = null,
)

@Serializable
private data class TicketReplyRequest(val message: String)

@Serializable
private data class TicketReplyEnvelope(
    val ok: Boolean = false,
    val reply: TicketReplyItem? = null,
    val error: String? = null,
)

@Serializable
private data class EcosystemConfigEnvelope(
    val links: EcosystemLinksNode? = null,
    val community: EcosystemCommunityNode? = null,
)

@Serializable
private data class EcosystemLinksNode(
    val discord: String? = null,
    val telegram: String? = null,
    val x: String? = null,
    val website: String? = null,
    @SerialName("github_profile") val githubProfile: String? = null,
)

@Serializable
private data class EcosystemCommunityNode(
    val discord: String? = null,
    val telegram: String? = null,
    @SerialName("bug_report_url") val bugReportUrl: String? = null,
    @SerialName("feature_request_url") val featureRequestUrl: String? = null,
)

data class EcosystemLinks(
    val discord: String = DEFAULT_DISCORD_URL,
    val telegram: String = DEFAULT_TELEGRAM_URL,
    val githubIssues: String = DEFAULT_GITHUB_ISSUES_URL,
    val website: String = DEFAULT_WEBSITE_URL,
) {
    companion object {
        const val DEFAULT_DISCORD_URL = "https://github.com/sascio/TAVRO"
        const val DEFAULT_TELEGRAM_URL = "https://github.com/sascio/TAVRO"
        const val DEFAULT_GITHUB_ISSUES_URL = "https://github.com/sascio/TAVRO/issues/new/choose"
        const val DEFAULT_WEBSITE_URL = "https://sascio.github.io/TAVRO/"
    }
}

/**
 * HTTP client for Tavro's Cloudflare Worker telemetry, feedback, 2-way tickets, and ecosystem config.
 */
object FeedbackHubClient {
    // A first-party support worker has not been configured. Never send account credentials to an upstream host.
    const val WORKER_BASE_URL = ""
    private const val LINKS_CACHE_TTL_MS = 30L * 60L * 1000L
    private const val JSON_MEDIA = "application/json; charset=utf-8"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    // Wave 1: transport via the TavroHttp seam, still over this exact
    // plain OkHttpClient on Android. Deliberately NOT the DohDns client:
    // this client never used DoH or the telemetry interceptor, and the
    // migration must not silently add either. Timeouts match via
    // TavroHttpProfiles.support (connect 8s / socket 12s; the separate
    // 10s write timeout has no Ktor equivalent).
    private val http = createAndroidTavroHttp(
        TavroHttpProfiles.support,
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build(),
    )

    @Volatile
    private var cachedLinks: EcosystemLinks? = null

    @Volatile
    private var cachedLinksAtMs: Long = 0L

    suspend fun uploadCrash(report: PendingCrashReport): Boolean = withContext(Dispatchers.IO) {
        if (WORKER_BASE_URL.isBlank()) return@withContext false
        runCatchingUnlessCancelled {
            val payload = json.encodeToString(report)
            val resp = http.execute(
                TavroHttpRequest(
                    method = "POST",
                    url = "$WORKER_BASE_URL/telemetry/crash",
                    headers = mapOf(
                        "User-Agent" to "Tavro-Android/${report.appVersion.ifBlank { "1.0" }}",
                    ),
                    body = payload.encodeToByteArray(),
                    contentType = JSON_MEDIA,
                ),
            )
            resp.isSuccessful || resp.statusCode == 400 || resp.statusCode == 413
        }.getOrDefault(false)
    }

    suspend fun submitFeedback(
        requestPayload: FeedbackSubmitRequest,
        accessToken: String? = null,
    ): Result<FeedbackSubmitResponse> = withContext(Dispatchers.IO) {
        if (WORKER_BASE_URL.isBlank()) return@withContext Result.failure(IllegalStateException("In-app support is not configured."))
        runCatchingUnlessCancelled {
            val bodyStr = json.encodeToString(requestPayload)
            val headers = mutableMapOf(
                "User-Agent" to "Tavro-Android/${requestPayload.appVersion.ifBlank { "1.0" }}",
            )
            if (!accessToken.isNullOrBlank()) {
                headers["Authorization"] = "Bearer $accessToken"
            }
            val resp = http.execute(
                TavroHttpRequest(
                    method = "POST",
                    url = "$WORKER_BASE_URL/feedback/submit",
                    headers = headers,
                    body = bodyStr.encodeToByteArray(),
                    contentType = JSON_MEDIA,
                ),
            )
            val parsed = runCatching {
                json.decodeFromString<FeedbackSubmitResponse>(resp.bodyText())
            }.getOrNull()
            if (!resp.isSuccessful || parsed == null || !parsed.ok) {
                val msg = parsed?.error
                    ?: "Could not submit right now (HTTP ${resp.statusCode}). Please try again."
                error(msg)
            }
            parsed
        }
    }

    suspend fun fetchMyTickets(accessToken: String): Result<List<UserSupportTicket>> = withContext(Dispatchers.IO) {
        if (WORKER_BASE_URL.isBlank()) return@withContext Result.failure(IllegalStateException("In-app support is not configured."))
        runCatchingUnlessCancelled {
            val resp = http.execute(
                TavroHttpRequest(
                    method = "GET",
                    url = "$WORKER_BASE_URL/feedback/my-tickets",
                    headers = mapOf(
                        "User-Agent" to "Tavro-Android",
                        "Authorization" to "Bearer $accessToken",
                    ),
                ),
            )
            val parsed = runCatching {
                json.decodeFromString<MyTicketsEnvelope>(resp.bodyText())
            }.getOrNull()
            if (!resp.isSuccessful || parsed == null || !parsed.ok) {
                error(parsed?.error ?: "Could not load your tickets (HTTP ${resp.statusCode}).")
            }
            parsed.items
        }
    }

    suspend fun replyToTicket(
        ticketId: String,
        message: String,
        accessToken: String,
    ): Result<TicketReplyItem> = withContext(Dispatchers.IO) {
        if (WORKER_BASE_URL.isBlank()) return@withContext Result.failure(IllegalStateException("In-app support is not configured."))
        runCatchingUnlessCancelled {
            val payload = json.encodeToString(TicketReplyRequest(message = message.trim()))
            val resp = http.execute(
                TavroHttpRequest(
                    method = "POST",
                    url = "$WORKER_BASE_URL/feedback/my-tickets/$ticketId/reply",
                    headers = mapOf(
                        "User-Agent" to "Tavro-Android",
                        "Authorization" to "Bearer $accessToken",
                    ),
                    body = payload.encodeToByteArray(),
                    contentType = JSON_MEDIA,
                ),
            )
            val parsed = runCatching {
                json.decodeFromString<TicketReplyEnvelope>(resp.bodyText())
            }.getOrNull()
            if (!resp.isSuccessful || parsed == null || !parsed.ok || parsed.reply == null) {
                error(parsed?.error ?: "Failed to send reply (HTTP ${resp.statusCode}).")
            }
            parsed.reply
        }
    }

    suspend fun fetchEcosystemLinks(forceRefresh: Boolean = false): EcosystemLinks {
        if (WORKER_BASE_URL.isBlank()) return EcosystemLinks()
        val now = System.currentTimeMillis()
        val existing = cachedLinks
        if (!forceRefresh && existing != null && (now - cachedLinksAtMs) in 0 until LINKS_CACHE_TTL_MS) {
            return existing
        }
        return withContext(Dispatchers.IO) {
            runCatchingUnlessCancelled {
                val resp = http.execute(
                    TavroHttpRequest(
                        method = "GET",
                        url = "$WORKER_BASE_URL/ecosystem/config",
                        headers = mapOf("User-Agent" to "Tavro-Android"),
                    ),
                )
                if (!resp.isSuccessful) return@withContext existing ?: EcosystemLinks()
                val parsed = json.decodeFromString<EcosystemConfigEnvelope>(resp.bodyText())
                val resolved = EcosystemLinks(
                    discord = safeHttps(parsed.community?.discord ?: parsed.links?.discord, EcosystemLinks.DEFAULT_DISCORD_URL),
                    telegram = safeHttps(parsed.community?.telegram ?: parsed.links?.telegram, EcosystemLinks.DEFAULT_TELEGRAM_URL),
                    githubIssues = safeHttps(parsed.community?.bugReportUrl, EcosystemLinks.DEFAULT_GITHUB_ISSUES_URL),
                    website = safeHttps(parsed.links?.website, EcosystemLinks.DEFAULT_WEBSITE_URL),
                )
                cachedLinks = resolved
                cachedLinksAtMs = System.currentTimeMillis()
                resolved
            }.getOrElse { existing ?: EcosystemLinks() }
        }
    }

    /**
     * runCatching that never swallows cancellation. The TavroHttp seam is
     * cancellable (the old blocking OkHttp execute() was not), so a
     * cancelled caller must see CancellationException propagate instead of
     * a failure result / default value.
     */
    private suspend inline fun <T> runCatchingUnlessCancelled(
        block: suspend () -> T,
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

    private fun safeHttps(candidate: String?, fallback: String): String {
        val trimmed = candidate?.trim().orEmpty()
        return if (trimmed.startsWith("https://")) trimmed else fallback
    }
}
