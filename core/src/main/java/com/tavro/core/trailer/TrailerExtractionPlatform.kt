// Ported from StreamBridge (sascio/MyBridge, GPL-3.0) trailer playback system.
// Adapted to TAVRO package/architecture; see TRAILER_PORT.md.
package com.tavro.core.trailer

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

private const val PROBE_TIMEOUT_MS = 2_000L
private const val PROBE_TIER_TIMEOUT_MS = 3_000L

object TrailerExtractionPlatform {
    val defaultHeaders: Map<String, String> = mapOf(
        "accept-language" to "en-US,en;q=0.9",
        "user-agent" to
            "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
    )

    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return Dns.SYSTEM.lookup(hostname).sortedBy { it !is Inet4Address }
        }
    }

    /** Shared client (IPv4-first DNS) also used by the chunked trailer datasource. */
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(ipv4FirstDns)
        .callTimeout(TRAILER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .connectTimeout(TRAILER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(TRAILER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(TRAILER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .dns(ipv4FirstDns)
        .callTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    internal suspend fun performRequest(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMillis: Long,
    ): TrailerRequestResponse = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(url)
            .headers(buildHeaders(headers))

        when (method.uppercase()) {
            "POST" -> requestBuilder.post((body ?: "").toRequestBody())
            "PUT" -> requestBuilder.put((body ?: "").toRequestBody())
            "DELETE" -> requestBuilder.delete()
            else -> requestBuilder.get()
        }

        httpClient.newBuilder()
            .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .build()
            .newCall(requestBuilder.build())
            .execute().use { response ->
                TrailerRequestResponse(
                    ok = response.isSuccessful,
                    status = response.code,
                    statusText = response.message,
                    url = response.request.url.toString(),
                    body = response.body?.string().orEmpty(),
                )
            }
    }

    /**
     * GET that stops reading as soon as every [markers] string has been seen
     * in the body (or [maxBytes] is reached). The YouTube watch page is
     * megabytes of HTML, but the extractor only needs the Innertube API key
     * and visitor data near the top; downloading the whole page before the
     * player requests can even start was pure hero-trailer latency.
     */
    internal suspend fun performRequestUntilMarkers(
        url: String,
        headers: Map<String, String>,
        timeoutMillis: Long,
        markers: List<String>,
        maxBytes: Int = 1_500_000,
    ): TrailerRequestResponse = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .headers(buildHeaders(headers))
            .get()
            .build()
        httpClient.newBuilder()
            .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .build()
            .newCall(request)
            .execute().use { response ->
                val body = response.body
                if (body == null) {
                    return@use TrailerRequestResponse(
                        ok = response.isSuccessful,
                        status = response.code,
                        statusText = response.message,
                        url = response.request.url.toString(),
                        body = "",
                    )
                }
                val source = body.source()
                val buffer = okio.Buffer()
                val text = StringBuilder()
                var read = 0L
                while (read < maxBytes) {
                    val count = source.read(
                        buffer,
                        minOf(16_384L, (maxBytes - read).coerceAtLeast(1L)),
                    )
                    if (count == -1L) break
                    read += count
                    text.append(buffer.readUtf8())
                    if (markers.all { it in text }) break
                }
                TrailerRequestResponse(
                    ok = response.isSuccessful,
                    status = response.code,
                    statusText = response.message,
                    url = response.request.url.toString(),
                    body = text.toString(),
                )
            }
    }

    suspend fun resolvePlayableUrl(url: String): String? = withContext(Dispatchers.IO) {
        if (!url.contains("googlevideo.com")) return@withContext url

        val candidates = buildHostCandidates(url)
        if (candidates.size == 1) {
            return@withContext if (isUrlReachable(candidates[0])) candidates[0] else null
        }

        // Race the host candidates: first reachable host wins. Waiting for
        // every probe (awaitAll) made the slowest/dead host decide how long
        // the hero trailer took to start, up to the full tier timeout.
        coroutineScope {
            val results = Channel<String?>(Channel.UNLIMITED)
            val jobs = candidates.map { candidate ->
                launch {
                    results.trySend(if (isUrlReachable(candidate)) candidate else null)
                }
            }
            try {
                withTimeoutOrNull(PROBE_TIER_TIMEOUT_MS) {
                    var remaining = candidates.size
                    var winner: String? = null
                    while (remaining > 0 && winner == null) {
                        winner = results.receive()
                        remaining--
                    }
                    winner
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                jobs.forEach { it.cancel() }
                coroutineContext.cancelChildren()
            }
        }
    }

    private fun buildHostCandidates(url: String): List<String> {
        val uri = Uri.parse(url)
        val host = uri.host ?: return listOf(url)
        val mnParam = uri.getQueryParameter("mn") ?: return listOf(url)
        val servers = mnParam.split(',').map { it.trim() }.filter { it.isNotBlank() }
        if (servers.size < 2) return listOf(url)

        val candidates = mutableListOf(url)
        servers.forEachIndexed { index, server ->
            val altHost = host
                .replaceFirst(Regex("^rr\\d+---"), "rr${index + 1}---")
                .replaceFirst(Regex("sn-[a-z0-9]+-[a-z0-9]+"), server)
            if (altHost != host) {
                candidates += url.replace(host, altHost)
            }
        }
        return candidates
    }

    private suspend fun isUrlReachable(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .get()
                .headers(buildHeaders(defaultHeaders + mapOf("Range" to "bytes=0-0")))
                .build()

            probeClient.newCall(request).execute().use { response ->
                response.code in 200..299
            }
        }.getOrDefault(false)
    }

    private fun buildHeaders(source: Map<String, String>): Headers {
        val headers = Headers.Builder()
        source.forEach { (name, value) ->
            if (!name.equals("Accept-Encoding", ignoreCase = true)) {
                headers.add(name, value)
            }
        }
        if (source.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            headers.add("User-Agent", defaultHeaders.getValue("user-agent"))
        }
        return headers.build()
    }
}