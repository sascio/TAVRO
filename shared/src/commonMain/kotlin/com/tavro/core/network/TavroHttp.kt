package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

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
    /**
     * Wave 6 (plugin fetch): cap on response body bytes read from the
     * wire. The old raw client streamed at most 10MB and truncated
     * silently; without this the seam would buffer an unbounded body
     * (`bodyAsBytes`) before the caller could truncate. Null = read
     * the whole body, as every pre-Wave-6 client expects.
     */
    val maxResponseBodyBytes: Int? = null,
    /**
     * Wave 6 (plugin fetch): evaluated on status + headers BEFORE the
     * body is read; when it returns true the body is discarded unread
     * (empty [TavroHttpResponse.body]). The raw client's binary-video
     * guard needs this: a video stream or a >15MB payload must not be
     * downloaded just to be thrown away. Null = always read.
     */
    val discardBodyIf: ((statusCode: Int, headers: Map<String, List<String>>) -> Boolean)? = null,
)

/** One HTTP response, transport-neutral. Non-2xx is data, not an exception. */
class TavroHttpResponse(
    val statusCode: Int,
    /** Header names as sent by the server; lookup should be case-insensitive. */
    val headers: Map<String, List<String>>,
    val body: ByteArray,
    /** URL after redirects, when the engine reports it. */
    val finalUrl: String?,
    /**
     * Reason phrase (OkHttp `response.message` equivalent, Wave 6:
     * the plugin fetch surface exposes it as `statusText`). Empty
     * when the transport does not report one.
     */
    val statusText: String = "",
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
 * only, never the path/query. The cause chain is preserved in sanitized
 * form only: each link is a fresh [Exception] whose message is the
 * original failure's class name, so callers/logs can still tell a timeout
 * from a connect failure (and see nested causes) without any original
 * message — hence no URL or credential — riding along. The original
 * throwable itself is never attached.
 */
class TavroHttpException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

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

    /**
     * Plugin raw fetch (`httpRequestRaw`, Wave 6): the old derived
     * DohDns shared-base client — connect 15s, read 28s, call cap
     * 28s (its 15s write timeout has no Ktor equivalent; the socket
     * timeout covers write inactivity). Redirects are NOT followed
     * by the engine: the caller follows manually so the Security
     * redirect policy hook runs on every hop (downgrade refusal,
     * cross-host credential strip, private-host block, hop limit) —
     * a bare followRedirects flag would silently drop those checks.
     * The 28s cap is per hop, matching the manual loop the Security
     * fix put in place.
     */
    val pluginRaw = TavroHttpProfile(
        connectTimeoutMs = 15_000,
        socketTimeoutMs = 28_000,
        requestTimeoutMs = 28_000,
        followRedirects = false,
    )

    /**
     * Trailer extraction (`TrailerExtractionPlatform.performRequest`,
     * Wave 8): the old IPv4-first OkHttpClient — call/connect/read/
     * write all 20s, redirects followed. The per-request cap the
     * caller passes (`timeoutMillis`, 20s at all three call sites)
     * rides on [TavroHttpRequest.requestTimeoutMs], matching the old
     * derived-client callTimeout; connect/socket stay at the profile
     * 20s, so a cap above 20s would still be bounded by them (no
     * caller does that). On Android the same IPv4-first client is
     * injected underneath; on iOS the Darwin system resolver replaces
     * it (IPv4-first is part of the accepted custom-DNS feature loss,
     * and the Innertube TLS fingerprint on Darwin is a device gate).
     */
    val trailer = TavroHttpProfile(
        connectTimeoutMs = 20_000,
        socketTimeoutMs = 20_000,
    )

    /**
     * Trailer host probe (`resolvePlayableUrl` reachability check,
     * Wave 8): the old probe client — call/connect/read all 2s,
     * redirects followed, Range bytes=0-0 GET. The 2s overall cap is
     * the old callTimeout; the 3s tier cap around the whole race
     * stays in the caller.
     */
    val trailerProbe = TavroHttpProfile(
        connectTimeoutMs = 2_000,
        socketTimeoutMs = 2_000,
        requestTimeoutMs = 2_000,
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
            val headers = response.headers.entries().associate { it.key to it.value }
            val discard = request.discardBodyIf?.invoke(response.status.value, headers) == true
            val body = when {
                discard -> {
                    response.bodyAsChannel().cancel(null)
                    ByteArray(0)
                }
                request.maxResponseBodyBytes != null ->
                    readBodyCapped(response, request.maxResponseBodyBytes)
                else -> response.bodyAsBytes()
            }
            return TavroHttpResponse(
                statusCode = response.status.value,
                headers = headers,
                body = body,
                finalUrl = response.call.request.url.toString(),
                statusText = response.status.description,
            )
        } catch (e: CancellationException) {
            // Ktor calls are cancellable (OkHttp execute() was not); never
            // swallow the caller's own cancellation into a transport
            // failure — rethrow the identical instance so structured
            // concurrency (withTimeout/withTimeoutOrNull, parent cancel)
            // keeps working. But a CancellationException reaching here
            // while the caller is still active is not the caller's: it is
            // an internal Ktor timeout (execution context cancelled with
            // e.g. HttpRequestTimeoutException as cause) or a closed
            // client. Folding that into cancellation would silently drop
            // a real failure, so convert it like any transport failure,
            // preserving the cause chain in sanitized form.
            if (!currentCoroutineContext().isActive) throw e
            throw TavroHttpException(
                "HTTP ${request.method} to ${hostOf(request.url)} failed: " +
                    ((e.cause ?: e)::class.simpleName ?: "transport error"),
                cause = sanitizedCause(e),
            )
        } catch (e: Exception) {
            throw TavroHttpException(
                "HTTP ${request.method} to ${hostOf(request.url)} failed: " +
                    (e::class.simpleName ?: "transport error"),
                cause = sanitizedCause(e),
            )
        }
    }

    /**
     * Stream at most [maxBytes] of the body (Wave 6 plugin-fetch cap:
     * the old raw client truncated at 10MB while reading instead of
     * buffering the whole payload first). Truncation is silent, as
     * before; the channel is cancelled once the cap is hit so the
     * rest of the payload is not downloaded.
     */
    private suspend fun readBodyCapped(
        response: io.ktor.client.statement.HttpResponse,
        maxBytes: Int,
    ): ByteArray {
        val cap = maxBytes.coerceAtLeast(0)
        val channel = response.bodyAsChannel()
        if (cap == 0) {
            channel.cancel(null)
            return ByteArray(0)
        }
        val out = mutableListOf<ByteArray>()
        var total = 0
        val buffer = ByteArray(minOf(cap, 8 * 1024))
        try {
            while (total < cap) {
                val read = channel.readAvailable(buffer, 0, minOf(buffer.size, cap - total))
                if (read < 0) break
                if (read == 0) {
                    // readAvailable suspends on the current engines, but a
                    // channel that returns 0 for "nothing yet" (instead of
                    // suspending or -1 at EOF) would busy-spin this loop
                    // and starve the producer. Park until content/EOF.
                    if (!channel.awaitContent()) break
                    continue
                }
                out += buffer.copyOf(read)
                total += read
            }
        } catch (e: Throwable) {
            // Do not leave a half-read body holding the connection until
            // a timeout reaps it.
            channel.cancel(null)
            throw e
        }
        if (total >= cap) channel.cancel(null)
        val result = ByteArray(total)
        var offset = 0
        for (chunk in out) {
            chunk.copyInto(result, offset)
            offset += chunk.size
        }
        return result
    }

    /**
     * Sanitized copy of [e]'s cause chain: class names only, depth-capped,
     * no original messages (which may embed credential-bearing URLs) and
     * never the original throwable instances.
     */
    private fun sanitizedCause(e: Throwable, depth: Int = 0): Throwable =
        Exception(
            e::class.simpleName ?: "transport error",
            if (depth < 4) e.cause?.let { sanitizedCause(it, depth + 1) } else null,
        )

    /** Host only — never path/query, which may carry credentials. */
    private fun hostOf(url: String): String {
        val afterScheme = url.substringAfter("://", url)
        // Wave 6: also drop any user-info — credentials embedded in
        // the authority must not ride into the sanitized message.
        return afterScheme.substringBefore('/').substringBefore('?')
            .substringBefore('#').substringAfterLast('@')
            .ifBlank { "unknown host" }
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
 * Android/JVM actuals: Ktor OkHttp engine, plain by default in :shared
 * (DohDns has not moved yet; inject a preconfigured OkHttpClient via
 * createAndroidTavroHttp/asTavroHttp on Android to keep DoH/cache).
 * iOS actual: Ktor Darwin engine (NSURLSession, system DNS only).
 */
expect fun createTavroHttpClient(profile: TavroHttpProfile = TavroHttpProfile()): HttpClient

fun createTavroHttp(profile: TavroHttpProfile = TavroHttpProfile()): TavroHttp =
    KtorTavroHttp(createTavroHttpClient(profile))
