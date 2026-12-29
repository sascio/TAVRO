package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import kotlinx.coroutines.CancellationException

/**
 * Networking seam for the KMP conversion (Wave 1).
 *
 * Call sites depend on [TavroHttp] only — never on OkHttp or Ktor types — so
 * the transport can move platform by platform without touching feature
 * logic. On Android the Ktor client runs on the OkHttp engine with the
 * existing preconfigured OkHttpClient injected (see the Android actual),
 * which keeps the current DNS/DoH, connection pool, cache and interceptors
 * alive under the common API. On iOS the Darwin engine (NSURLSession) is
 * used; custom DNS/DoH has no hook there and is an accepted iOS feature
 * loss (system resolver only).
 *
 * This seam first proved itself in the :shared spike (draft PR #38); Wave 1
 * moves it into :core commonMain and migrates the first clients
 * (AniSkipClient, SubDlClient, FeedbackHubClient) onto it. Those clients
 * still live in androidMain for now — only their transport changed.
 */

/** One HTTP request, transport-neutral. Body is raw bytes; callers encode. */
data class TavroHttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    /** e.g. "application/json; charset=utf-8". Null = no Content-Type. */
    val contentType: String? = null,
    /**
     * Per-request overall cap (the old OkHttp `callTimeout` on a derived
     * client, Wave 4: static catalog 9s, AniZip/Jikan probes 2.5s).
     * Null = no cap beyond the profile's connect/socket timeouts, which
     * is what the pre-migration clients had.
     */
    val requestTimeoutMs: Long? = null,
)

/** One HTTP response, transport-neutral. Non-2xx is data, not an exception. */
class TavroHttpResponse(
    val statusCode: Int,
    /** Header names as sent by the server; lookup should be case-insensitive. */
    val headers: Map<String, List<String>>,
    val body: ByteArray,
    /** URL after redirects, when the engine reports it. */
    val finalUrl: String?,
) {
    /** OkHttp's `isSuccessful` equivalent: 200..299. */
    val isSuccessful: Boolean get() = statusCode in 200..299

    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value?.firstOrNull()

    /**
     * Body decoded as UTF-8. The migrated clients all speak JSON (UTF-8 by
     * definition); the old OkHttp `body.string()` honoured the response
     * charset, so a future non-UTF-8 client must not use this blindly.
     */
    fun bodyText(): String = body.decodeToString()
}

interface TavroHttp {
    suspend fun execute(request: TavroHttpRequest): TavroHttpResponse
}

/**
 * Transport failure with a sanitized message.
 *
 * Ktor timeout/IO exceptions embed the full request URL in their message,
 * and some of our URLs carry credentials in the query string (e.g. the
 * SubDL api_key). Letting those exceptions escape into Result.failure,
 * logs or crash reports would leak the credential, so [KtorTavroHttp]
 * converts every transport failure to this type: host + failure class
 * only, never the path/query, and no cause chain carrying the original
 * message.
 */
class TavroHttpException(message: String) : Exception(message)

/**
 * Timeout/redirect profile. The existing Android clients use ~6 variants
 * (metadata / playback / trailer / probe / raw / no-redirect); each becomes
 * one profile here instead of a hand-built OkHttpClient per call site.
 *
 * A null timeout means "do not override": the engine/preconfigured client
 * value stands. That matters for behaviour preservation — the old clients
 * had no overall request cap, so [requestTimeoutMs] stays null for them
 * instead of silently gaining one. There is no write-timeout equivalent
 * in Ktor/Darwin; socket timeout (read+write inactivity) is the closest
 * mapping.
 */
data class TavroHttpProfile(
    val connectTimeoutMs: Long? = null,
    val socketTimeoutMs: Long? = null,
    val requestTimeoutMs: Long? = null,
    val followRedirects: Boolean = true,
)

/** Profiles matching the pre-migration Android clients, value for value. */
object TavroHttpProfiles {
    /**
     * DohDns.createOkHttpClient() defaults: connect 30s, read 45s.
     * Used by AniSkipClient and SubDlClient before Wave 1.
     */
    val metadata = TavroHttpProfile(
        connectTimeoutMs = 30_000,
        socketTimeoutMs = 45_000,
    )

    /**
     * FeedbackHubClient's plain OkHttpClient: connect 8s, read 12s
     * (its separate 10s write timeout has no Ktor equivalent; the socket
     * timeout covers write inactivity at 12s instead).
     */
    val support = TavroHttpProfile(
        connectTimeoutMs = 8_000,
        socketTimeoutMs = 12_000,
    )

    /**
     * SupabaseGiftClient's plain OkHttpClient: connect 15s, read 20s
     * (its separate 15s write timeout has no Ktor equivalent; the socket
     * timeout covers write inactivity at 20s instead). Deliberately not
     * the DohDns/metadata profile — the gift client never used DoH.
     */
    val gift = TavroHttpProfile(
        connectTimeoutMs = 15_000,
        socketTimeoutMs = 20_000,
    )

    /**
     * DohDns.metadataClient (the shared base client): connect 15s,
     * read 25s, plus its disk cache / ForceCacheInterceptor / telemetry
     * underneath on Android. Wave 4: TmdbBridge and ProviderRepository's
     * mediator GET. Deliberately NOT [metadata] (30s/45s is
     * createOkHttpClient(), a different client).
     */
    val tmdbMetadata = TavroHttpProfile(
        connectTimeoutMs = 15_000,
        socketTimeoutMs = 25_000,
    )

    /**
     * TmdbMediaExtrasClient's derived metadata client: connect 8s,
     * read 10s over the same DohDns base (cache/interceptors shared).
     */
    val tmdbExtras = TavroHttpProfile(
        connectTimeoutMs = 8_000,
        socketTimeoutMs = 10_000,
    )

    /**
     * AudioLanguageDiscovery's plain probe client: connect 5s, read 8s,
     * redirects followed, deliberately no DohDns/DoH (stream hosts are
     * probed as-is, exactly as before Wave 4).
     */
    val audioProbe = TavroHttpProfile(
        connectTimeoutMs = 5_000,
        socketTimeoutMs = 8_000,
    )

    /**
     * FilemoonExtractor / StreamTapeExtractor plain OkHttpClient:
     * connect 10s, read 10s, redirects followed, deliberately no
     * DohDns/DoH (embed hosts are fetched as-is, exactly as before
     * Wave 5). No write timeout was set, so OkHttp's 10s write default
     * applied; the socket timeout covers write inactivity at 10s.
     */
    val extractor = TavroHttpProfile(
        connectTimeoutMs = 10_000,
        socketTimeoutMs = 10_000,
    )
}

/** Ktor-backed [TavroHttp]. The engine is chosen by the platform factory. */
class KtorTavroHttp(private val client: HttpClient) : TavroHttp {
    override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
        try {
            val response = client.request(request.url) {
                method = HttpMethod.parse(request.method)
                request.headers.forEach { (name, value) -> headers.append(name, value) }
                request.requestTimeoutMs?.let { capMs ->
                    timeout { requestTimeoutMillis = capMs }
                }
                val body = request.body
                if (body != null) {
                    setBody(
                        ByteArrayContent(
                            body,
                            contentType = request.contentType?.let { ContentType.parse(it) },
                        ),
                    )
                }
            }
            return TavroHttpResponse(
                statusCode = response.status.value,
                headers = response.headers.entries().associate { it.key to it.value },
                body = response.bodyAsBytes(),
                finalUrl = response.call.request.url.toString(),
            )
        } catch (e: CancellationException) {
            // Ktor calls are cancellable (OkHttp execute() was not); never
            // swallow cancellation into a transport failure.
            throw e
        } catch (e: Exception) {
            throw TavroHttpException(
                "HTTP ${request.method} to ${hostOf(request.url)} failed: " +
                    (e::class.simpleName ?: "transport error"),
            )
        }
    }

    /** Host only — never path/query, which may carry credentials. */
    private fun hostOf(url: String): String {
        val afterScheme = url.substringAfter("://", url)
        return afterScheme.substringBefore('/').substringBefore('?')
            .substringBefore('#').ifBlank { "unknown host" }
    }
}

/** Shared client configuration so Android/iOS behave the same above the engine. */
internal fun HttpClient.configured(profile: TavroHttpProfile): HttpClient = config {
    expectSuccess = false
    install(HttpTimeout) {
        // Null = leave the engine/preconfigured value untouched.
        connectTimeoutMillis = profile.connectTimeoutMs
        socketTimeoutMillis = profile.socketTimeoutMs
        requestTimeoutMillis = profile.requestTimeoutMs
    }
    followRedirects = profile.followRedirects
    if (profile.followRedirects) {
        install(HttpRedirect) {
            // Redirects are followed for non-GET too, matching OkHttp.
            checkHttpMethod = false
            // Deliberate hardening delta vs the old OkHttp clients, which
            // followed https -> http downgrades (followSslRedirects=true):
            // a downgrade redirect is no longer followed silently. None of
            // the Wave 1 endpoints is expected to downgrade; if one ever
            // does, this fails visibly instead of leaking the request
            // (and any query-string credential) over cleartext.
            allowHttpsDowngrade = false
        }
    }
}

/**
 * Platform client factory.
 * Android actual: Ktor OkHttp engine over the preconfigured DohDns client.
 * iOS actual: Ktor Darwin engine (NSURLSession, system DNS only).
 */
expect fun createTavroHttpClient(profile: TavroHttpProfile = TavroHttpProfile()): HttpClient

fun createTavroHttp(profile: TavroHttpProfile = TavroHttpProfile()): TavroHttp =
    KtorTavroHttp(createTavroHttpClient(profile))
