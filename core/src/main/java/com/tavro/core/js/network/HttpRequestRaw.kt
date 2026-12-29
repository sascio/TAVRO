package com.tavro.core.js.network

import com.tavro.core.network.DohDns
import com.tavro.core.security.LocalNetworkAccessSettings
import com.tavro.core.security.PrivateHostPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.coroutines.cancellation.CancellationException

data class RawHttpResponse(
    val status: Int,
    val statusText: String,
    val url: String,
    val body: String,
    val bodyBytes: ByteArray,
    val headers: Map<String, String>
)

private val baseRawClient: okhttp3.OkHttpClient by lazy {
    DohDns.sharedBaseClient.newBuilder()
        .callTimeout(28, java.util.concurrent.TimeUnit.SECONDS)
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(28, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()
}

private val noRedirectClient: okhttp3.OkHttpClient by lazy {
    baseRawClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

/**
 * Raw HTTP for the plugin surface and plugin supply chain.
 *
 * SSRF/LAN block (MEDIUM-2): unless the owner opted in to local-network
 * access ([allowPrivateHosts]), the initial URL and every redirect hop
 * must not point at a private/local host ([PrivateHostPolicy]) — a
 * public URL redirecting into the LAN is blocked at that hop.
 *
 * The opt-in lifts ONLY the private-host block. In both states
 * redirects are followed manually (bounded by
 * [PrivateHostPolicy.MAX_REDIRECTS]) instead of by OkHttp, whose own
 * following would skip the per-hop policy hook
 * ([PrivateHostPolicy.redirectBlockReason] /
 * [PrivateHostPolicy.shouldStripCredentialsOnRedirect]): an
 * HTTPS -> HTTP downgrade hop is always refused, and a cross-host
 * hop always strips the `api_key` query parameter and credential
 * headers so secrets cannot be carried off-host. When [httpsOnly]
 * is set (plugin manifest/script downloads and host-key-carrying
 * TMDB requests) the initial URL must also be HTTPS. An initial
 * cleartext URL otherwise still goes through — public-cleartext
 * plugin fetch is the owner's pending consent decision, not changed
 * here.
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
    allowPrivateHosts: Boolean = LocalNetworkAccessSettings.isAllowed()
): RawHttpResponse {
    if (PrivateHostPolicy.isBlockedUrl(url, allowPrivateHosts)) {
        return RawHttpResponse(
            status = 0,
            statusText = "Blocked local/private network URL",
            url = url,
            body = "",
            bodyBytes = ByteArray(0),
            headers = emptyMap()
        )
    }
    if (httpsOnly && url.toHttpUrlOrNull()?.scheme != "https") {
        return RawHttpResponse(
            status = 0,
            statusText = "Blocked non-HTTPS URL",
            url = url,
            body = "",
            bodyBytes = ByteArray(0),
            headers = emptyMap()
        )
    }
    var currentMethod = method.uppercase()
    var currentUrl = url
    var currentHeaders = headers
    var currentBody = body
    var currentBodyBytes = bodyBytes
    var redirects = 0
    while (true) {
        val response = httpRequestRawOnce(
            currentMethod, currentUrl, currentHeaders, currentBody,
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
        val next = currentUrl.toHttpUrlOrNull()?.resolve(location)
        if (next == null) {
            return response.copy(status = 0, statusText = "Blocked unparseable redirect")
        }
        val crossHost = PrivateHostPolicy.shouldStripCredentialsOnRedirect(currentUrl, location)
        currentUrl = if (crossHost) {
            next.newBuilder().removeAllQueryParameters("api_key").build().toString()
        } else {
            next.toString()
        }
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

/**
 * One hop only: redirects are never followed here, so no caller can
 * bypass the per-hop policy hook in [httpRequestRaw] by flipping a
 * flag. When plugin fetch moves to the `TavroHttp` seam, the seam
 * must keep the same hook (see [PrivateHostPolicy.redirectBlockReason]).
 */
private suspend fun httpRequestRawOnce(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String,
    maxResponseBodyBytes: Int,
    bodyBytes: ByteArray?
): RawHttpResponse = withContext(Dispatchers.IO) {
    val normalizedMethod = method.uppercase()
    val builder = Request.Builder().url(url)
    headers.forEach { (key, value) ->
        if (!key.equals("Accept-Encoding", ignoreCase = true)) {
            builder.header(key, value)
        }
    }
    builder.removeHeader("Accept-Encoding")

    val request = if (normalizedMethod in listOf("POST", "PUT", "PATCH", "DELETE")) {
        val contentType = headers.entries.find { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: if (normalizedMethod == "POST") "application/x-www-form-urlencoded" else "application/json"
        val requestBody = (bodyBytes ?: body.toByteArray(Charsets.UTF_8))
            .toRequestBody(contentType.toMediaType())
        builder.method(normalizedMethod, requestBody)
    } else {
        builder.method(normalizedMethod, null)
    }.build()

    val client = noRedirectClient

    val call = client.newCall(request)
    val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
        if (cause is CancellationException) {
            call.cancel()
        }
    }
    try {
        call.execute().use { response ->
            val headersMap = response.headers.toMultimap().mapValues { (_, values) ->
                values.joinToString(",")
            }.mapKeys { (name, _) -> name.lowercase() }

            val contentType = response.header("Content-Type")?.lowercase() ?: ""
            val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
            val isMpegUrl = contentType.contains("mpegurl") || contentType.contains("application/x-mpegurl")
            val isBinaryVideo = (contentType.startsWith("video/") && !isMpegUrl) || (contentLength > 15 * 1024 * 1024L)

            if (isBinaryVideo) {
                // Binary video stream guard: close body without reading huge payload, return synthetic link
                val finalUrl = response.request.url.toString()
                val syntheticJson = "{\"url\":\"$finalUrl\",\"streamUrl\":\"$finalUrl\",\"synthetic\":true}"
                return@withContext RawHttpResponse(
                    status = response.code,
                    statusText = response.message,
                    url = finalUrl,
                    body = syntheticJson,
                    bodyBytes = syntheticJson.toByteArray(Charsets.UTF_8),
                    headers = headersMap
                )
            }

            val bodyStream = response.body?.byteStream()
            val responseBytes = if (bodyStream != null) {
                val maxBytes = maxResponseBodyBytes.coerceAtLeast(0)
                val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
                val buffer = ByteArray(8 * 1024)
                var remaining = maxBytes
                while (remaining > 0) {
                    val read = bodyStream.read(buffer, 0, minOf(buffer.size, remaining))
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
                out.toByteArray()
            } else ByteArray(0)

            val decoded = String(responseBytes, Charsets.UTF_8)

            RawHttpResponse(
                status = response.code,
                statusText = response.message,
                url = response.request.url.toString(),
                body = decoded,
                bodyBytes = responseBytes,
                headers = headersMap
            )
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        RawHttpResponse(
            status = 0,
            statusText = e.message ?: "Request failed",
            url = url,
            body = "",
            bodyBytes = ByteArray(0),
            headers = emptyMap()
        )
    } finally {
        cancelHandle?.dispose()
    }
}
