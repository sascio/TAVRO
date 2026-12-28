package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent

/**
 * Networking seam for the KMP conversion (spike).
 *
 * Call sites will depend on [TavroHttp] only — never on OkHttp or Ktor types —
 * so the transport can move platform by platform without touching feature
 * logic. On Android the Ktor client runs on the OkHttp engine with a
 * preconfigured OkHttpClient, which keeps the existing DNS/DoH, connection
 * pool, cache and interceptors alive under the common API. On iOS the Darwin
 * engine (NSURLSession) is used; custom DNS/DoH has no hook there and is an
 * accepted iOS feature loss (system resolver only).
 *
 * Nothing in :app/:core calls this yet. Migration order and the per-client
 * plan live in the networking/storage plan doc.
 */

/** One HTTP request, transport-neutral. Body is raw bytes; callers encode. */
class TavroHttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    /** e.g. "application/json; charset=utf-8". Null = no Content-Type. */
    val contentType: String? = null,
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
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value?.firstOrNull()

    fun bodyText(): String = body.decodeToString()
}

interface TavroHttp {
    suspend fun execute(request: TavroHttpRequest): TavroHttpResponse
}

/**
 * Timeout/redirect profile. The existing Android clients use ~6 variants
 * (metadata / playback / trailer / probe / raw / no-redirect); each becomes
 * one profile here instead of a hand-built OkHttpClient per call site.
 * There is no write-timeout equivalent in Ktor/Darwin — socket timeout is
 * the closest mapping.
 */
data class TavroHttpProfile(
    val connectTimeoutMs: Long = 15_000,
    val socketTimeoutMs: Long = 30_000,
    val requestTimeoutMs: Long = 60_000,
    val followRedirects: Boolean = true,
)

/** Ktor-backed [TavroHttp]. The engine is chosen by the platform factory. */
class KtorTavroHttp(private val client: HttpClient) : TavroHttp {
    override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
        val response = client.request(request.url) {
            method = HttpMethod.parse(request.method)
            request.headers.forEach { (name, value) -> headers.append(name, value) }
            val body = request.body
            if (body != null) {
                setBody(
                    ByteArrayContent(
                        body,
                        contentType = request.contentType?.let { io.ktor.http.ContentType.parse(it) },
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
    }
}

/** Shared client configuration so Android/iOS behave the same above the engine. */
internal fun HttpClient.configured(profile: TavroHttpProfile): HttpClient = config {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = profile.connectTimeoutMs
        socketTimeoutMillis = profile.socketTimeoutMs
        requestTimeoutMillis = profile.requestTimeoutMs
    }
    followRedirects = profile.followRedirects
    if (profile.followRedirects) {
        install(HttpRedirect) {
            // Match OkHttp: redirects are followed for non-GET too, but an
            // https -> http downgrade is never followed silently.
            checkHttpMethod = false
            allowHttpsDowngrade = false
        }
    }
}

/**
 * Platform client factory.
 * Android actual: Ktor OkHttp engine (preconfigured client injection point
 * for the existing DohDns/pool/cache during migration).
 * iOS actual: Ktor Darwin engine (NSURLSession, system DNS only).
 */
expect fun createTavroHttpClient(profile: TavroHttpProfile = TavroHttpProfile()): HttpClient

fun createTavroHttp(profile: TavroHttpProfile = TavroHttpProfile()): TavroHttp =
    KtorTavroHttp(createTavroHttpClient(profile))
