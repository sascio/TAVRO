package com.tavro.core.js.network

import com.tavro.core.network.DohDns
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpException
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import com.tavro.core.security.PrivateHostPolicy
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

data class RawHttpResponse(
    val status: Int,
    val statusText: String,
    val url: String,
    val body: String,
    val bodyBytes: ByteArray,
    val headers: Map<String, String>
)

/**
 * Default plugin-raw transport (Networking Wave 6): the TavroHttp seam
 * over the same derived DohDns shared-base client the raw OkHttp
 * client used — call cap 28s, connect 15s, read 28s, write 15s — via
 * [TavroHttpProfiles.pluginRaw], which also pins engine redirects OFF
 * so the manual loop below owns every hop. Lazy so class loading
 * never builds a client (tests inject a fake transport instead).
 */
private val defaultPluginRawHttp: TavroHttp by lazy {
    createAndroidTavroHttp(
        TavroHttpProfiles.pluginRaw,
        DohDns.sharedBaseClient.newBuilder()
            .callTimeout(28, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(28, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build(),
    )
}

/**
 * Raw HTTP for the plugin surface and plugin supply chain, on the
 * TavroHttp seam (Wave 6). The seam carries one hop; redirects are
 * followed manually here so the Security redirect policy hook
 * ([PrivateHostPolicy.redirectBlockReason] /
 * [PrivateHostPolicy.shouldStripCredentialsOnRedirect] /
 * [PrivateHostPolicy.MAX_REDIRECTS]) runs on EVERY hop — the
 * behaviour the Security local fix (`2f4ee57`) pinned, in both
 * local-network opt-in states:
 *
 * - the owner opt-in ([allowPrivateHosts]) lifts ONLY the
 *   private-host block; public -> private hops proceed with it and
 *   are refused without it, and the initial URL is checked the same
 *   way;
 * - an HTTPS -> HTTP downgrade hop is always refused, even into the
 *   LAN and even when the initial cleartext URL was allowed;
 * - a non-HTTP(S) hop (and a non-HTTP(S) initial URL) is refused;
 * - a cross-host hop strips `Authorization`/`Cookie` headers and the
 *   `api_key` query parameter (subdomain counts as cross-host);
 * - at most [PrivateHostPolicy.MAX_REDIRECTS] hops are followed.
 *
 * When [httpsOnly] is set (host-key-carrying TMDB requests from
 * FetchBridge; plugin manifest/script downloads at Security
 * integration) the initial URL must also be HTTPS. An initial
 * cleartext URL otherwise still goes through — public-cleartext
 * plugin fetch consent is the owner's pending decision and is NOT
 * taken here; the consent check belongs above this function at
 * FetchBridge level, never inside the seam.
 *
 * [allowPrivateHosts] defaults to false (the shipped opt-in default).
 * The Security branch's `LocalNetworkAccessSettings` is the eventual
 * source; wiring its `isAllowed()` as this default is an integration
 * step, noted on the team board — until then LAN plugin fetch stays
 * blocked, which is the safe default, not a silent opening.
 *
 * Transport failures are sanitized: status 0 with a host-only
 * statusText, never the full URL (query strings carry tokens).
 * Cancellation propagates — the seam is cancellable where the old
 * blocking `execute()` was not.
 */
suspend fun httpRequestRaw(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    followRedirects: Boolean,
    maxResponseBodyBytes: Int = 10 * 1024 * 1024,
    bodyBytes: ByteArray? = null,
    httpsOnly: Boolean = false,
    allowPrivateHosts: Boolean = false,
    http: TavroHttp? = null,
): RawHttpResponse {
    if (PrivateHostPolicy.isBlockedUrl(url, allowPrivateHosts)) {
        return blocked(url, "Blocked local/private network URL")
    }
    val initialScheme = PrivateHostPolicy.schemeOf(url)
    if (initialScheme != "http" && initialScheme != "https") {
        return blocked(url, "Blocked non-HTTP URL")
    }
    if (httpsOnly && initialScheme != "https") {
        return blocked(url, "Blocked non-HTTPS URL")
    }
    val transport = http ?: defaultPluginRawHttp
    var currentMethod = method.uppercase()
    var currentUrl = url
    var currentHeaders = headers
    var currentBody = body
    var currentBodyBytes = bodyBytes
    var redirects = 0
    while (true) {
        val response = httpRequestRawOnce(
            transport, currentMethod, currentUrl, currentHeaders, currentBody,
            maxResponseBodyBytes = maxResponseBodyBytes,
            bodyBytes = currentBodyBytes,
        )
        val location = response.headers["location"]
        if (!followRedirects || response.status !in REDIRECT_STATUSES || location.isNullOrBlank()) {
            return response
        }
        if (PrivateHostPolicy.exceedsRedirectLimit(++redirects)) {
            return response.copy(status = 0, statusText = "Too many redirects")
        }
        val blockReason = PrivateHostPolicy.redirectBlockReason(
            currentUrl, location, httpsOnly, allowPrivateHosts
        )
        if (blockReason != null) {
            return response.copy(status = 0, statusText = blockReason)
        }
        val next = PrivateHostPolicy.resolveRedirectLocation(currentUrl, location)
            ?: return response.copy(status = 0, statusText = "Blocked unparseable redirect")
        val crossHost = PrivateHostPolicy.shouldStripCredentialsOnRedirect(currentUrl, location)
        currentUrl = if (crossHost) stripApiKeyQueryParameter(next) else next
        if (crossHost) {
            currentHeaders = currentHeaders.filterKeys { key ->
                !key.equals("Authorization", ignoreCase = true) &&
                    !key.equals("Cookie", ignoreCase = true)
            }
        }
        if (response.status == 303 ||
            ((response.status == 301 || response.status == 302) && currentMethod == "POST")
        ) {
            currentMethod = "GET"
            currentBody = ""
            currentBodyBytes = null
            currentHeaders = currentHeaders.filterKeys { key ->
                !key.equals("Content-Type", ignoreCase = true) &&
                    !key.equals("Content-Length", ignoreCase = true)
            }
        }
    }
}

private val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)

private fun blocked(url: String, reason: String) = RawHttpResponse(
    status = 0,
    statusText = reason,
    url = url,
    body = "",
    bodyBytes = ByteArray(0),
    headers = emptyMap()
)

/**
 * Remove every `api_key` query parameter, preserving the rest of the
 * URL byte for byte (the OkHttp `removeAllQueryParameters` the
 * Security loop used re-encoded the query; preserving it is the
 * smaller delta for signed URLs).
 */
internal fun stripApiKeyQueryParameter(url: String): String {
    val hashIdx = url.indexOf('#')
    val fragment = if (hashIdx >= 0) url.substring(hashIdx) else ""
    val beforeFragment = if (hashIdx >= 0) url.substring(0, hashIdx) else url
    val queryIdx = beforeFragment.indexOf('?')
    if (queryIdx < 0) return url
    val base = beforeFragment.substring(0, queryIdx)
    val kept = beforeFragment.substring(queryIdx + 1)
        .split('&')
        .filter { param ->
            param.isNotEmpty() &&
                !param.substringBefore('=').equals("api_key", ignoreCase = true)
        }
    return if (kept.isEmpty()) base + fragment
    else base + "?" + kept.joinToString("&") + fragment
}

/**
 * One hop only, on the seam: engine redirects stay off
 * ([TavroHttpProfiles.pluginRaw]) so no caller can bypass the
 * per-hop policy hook in [httpRequestRaw] by flipping a flag.
 */
private suspend fun httpRequestRawOnce(
    transport: TavroHttp,
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    maxResponseBodyBytes: Int,
    bodyBytes: ByteArray?
): RawHttpResponse {
    val normalizedMethod = method.uppercase()
    // Accept-Encoding is engine-managed (the old client stripped it
    // so OkHttp's transparent gzip stayed in charge; Darwin manages
    // it on iOS). Content-Type/Content-Length are set from the body
    // by the transport, never taken from the caller map.
    val requestHeaders = headers.filterKeys { key ->
        !key.equals("Accept-Encoding", ignoreCase = true) &&
            !key.equals("Content-Type", ignoreCase = true) &&
            !key.equals("Content-Length", ignoreCase = true)
    }
    val hasBody = normalizedMethod in listOf("POST", "PUT", "PATCH", "DELETE")
    val contentType = if (hasBody) {
        headers.entries.find { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: if (normalizedMethod == "POST") "application/x-www-form-urlencoded"
            else "application/json"
    } else {
        null
    }
    return try {
        val response = transport.execute(
            TavroHttpRequest(
                method = normalizedMethod,
                url = url,
                headers = requestHeaders,
                body = if (hasBody) {
                    bodyBytes ?: body.toByteArray(Charsets.UTF_8)
                } else {
                    null
                },
                contentType = contentType,
                maxResponseBodyBytes = maxResponseBodyBytes,
                // Binary video guard, evaluated by the seam on headers
                // before the body is read: a video stream (not an HLS
                // playlist) or a >15MB payload is discarded unread and
                // answered with the synthetic link below, as before.
                discardBodyIf = { _, responseHeaders ->
                    isBinaryVideoResponse(responseHeaders)
                },
            )
        )
        val headersMap = response.headers
            .mapValues { (_, values) -> values.joinToString(",") }
            .mapKeys { (name, _) -> name.lowercase() }
        val finalUrl = response.finalUrl ?: url
        if (isBinaryVideoResponse(response.headers)) {
            val syntheticJson =
                """{"url":"${escapeJsonString(finalUrl)}","streamUrl":"${escapeJsonString(finalUrl)}","synthetic":true}"""
            return RawHttpResponse(
                status = response.statusCode,
                statusText = response.statusText,
                url = finalUrl,
                body = syntheticJson,
                bodyBytes = syntheticJson.toByteArray(Charsets.UTF_8),
                headers = headersMap
            )
        }
        RawHttpResponse(
            status = response.statusCode,
            statusText = response.statusText,
            url = finalUrl,
            body = String(response.body, Charsets.UTF_8),
            bodyBytes = response.body,
            headers = headersMap
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: TavroHttpException) {
        // Already sanitized by the seam: host + failure class only.
        RawHttpResponse(
            status = 0,
            statusText = e.message ?: "Request failed",
            url = url,
            body = "",
            bodyBytes = ByteArray(0),
            headers = emptyMap()
        )
    } catch (e: Exception) {
        // Never surface e.message: transport exceptions embed the full
        // URL, whose query can carry a token. Host only.
        RawHttpResponse(
            status = 0,
            statusText = "Request to ${PrivateHostPolicy.hostOf(url) ?: "unknown host"} failed: " +
                (e::class.simpleName ?: "transport error"),
            url = url,
            body = "",
            bodyBytes = ByteArray(0),
            headers = emptyMap()
        )
    }
}

private fun isBinaryVideoResponse(headers: Map<String, List<String>>): Boolean {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value?.firstOrNull()
    val contentType = header("Content-Type")?.lowercase() ?: ""
    val contentLength = header("Content-Length")?.toLongOrNull() ?: -1L
    val isMpegUrl = contentType.contains("mpegurl") ||
        contentType.contains("application/x-mpegurl")
    return (contentType.startsWith("video/") && !isMpegUrl) ||
        (contentLength > 15 * 1024 * 1024L)
}

private fun escapeJsonString(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")
