package com.tavro.core.trailer

import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.asTavroHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit

private const val PROBE_TIMEOUT_MS = 2_000L
private const val PROBE_TIER_TIMEOUT_MS = 3_000L

/**
 * Trailer extraction transport (Wave 8: on the [TavroHttp] seam).
 *
 * `performRequest` (watch page, player API POST, HLS manifest) and the
 * googlevideo host probe (`resolvePlayableUrl`) now run on the seam
 * under the `trailer` / `trailerProbe` profiles, with the same
 * IPv4-first OkHttpClients injected underneath on Android — DNS,
 * timeouts (20s extraction / 2s probe / 3s probe tier), header rules
 * (Accept-Encoding strip, default User-Agent) and the
 * first-reachable-host race are pinned to the pre-migration
 * behaviour. On iOS the same profiles run on Darwin: IPv4-first DNS
 * is part of the accepted custom-DNS feature loss, and whether the
 * Innertube endpoints accept the Darwin TLS fingerprint is a device
 * gate, not assumed here.
 *
 * Transport failure surfaces only as the seam's sanitized exception
 * (host + failure class): extraction URLs can carry credentials in
 * the query (player API key, googlevideo token parameters), so no
 * URL or token may reach a log or caller through an exception
 * message. Cancellation propagates (the old blocking `execute()`
 * swallowed it, and the old probe's `runCatching` swallowed it too —
 * both fixed by the seam, pinned in Wave8ClientsTest).
 */
object TrailerExtractionPlatform {
    // StreamBridge resolves through its IPv4-first DNS wrapper; same
    // behaviour here over the system resolver.
    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    /**
     * Shared client (IPv4-first DNS) also used by the chunked trailer
     * datasource. This leak is Android-only by design: the Media3
     * chunked datasource in :app derives its own client from this one
     * (callTimeout cleared, 15s/15s) and has no seam equivalent —
     * playback bytes are the player field's, not the seam's. It stays
     * exactly as it was; whether the factory keeps deriving from here
     * or gets its own client is for the Programmer/player field to
     * settle, and this slice does not touch that path.
     */
    val httpClient: OkHttpClient by lazy { buildHttpClient() }

    val defaultHeaders: Map<String, String> = mapOf(
        "accept-language" to "en-US,en;q=0.9",
        "user-agent" to
            "Mozilla/5.0 (Linux; Android 12; Android TV) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36",
    )

    private fun buildHttpClient(): OkHttpClient = OkHttpClient.Builder()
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

    // Seam transports over the same two clients above. asTavroHttp
    // caches the wrapper per (client, profile), so resolving per call
    // is cheap and identity-stable.
    private val extractionTransport: TavroHttp
        get() = extractionTransportOverride
            ?: httpClient.asTavroHttp(TavroHttpProfiles.trailer)

    private val probeTransport: TavroHttp
        get() = probeTransportOverride
            ?: probeClient.asTavroHttp(TavroHttpProfiles.trailerProbe)

    // Test seams (Wave8ClientsTest fake transport). Production never
    // sets these; resetForTest restores the real transports.
    @Volatile
    internal var extractionTransportOverride: TavroHttp? = null

    @Volatile
    internal var probeTransportOverride: TavroHttp? = null

    internal fun resetForTest() {
        extractionTransportOverride = null
        probeTransportOverride = null
    }

    internal suspend fun performRequest(
        url: String,
        method: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMillis: Long,
    ): TrailerRequestResponse = withContext(Dispatchers.IO) {
        // Method mapping pinned to the old builder: POST/PUT carry the
        // body (empty when null), DELETE and everything else send no
        // body (an unknown method became a GET before, and still does).
        val normalizedMethod = method.uppercase()
        val hasBody = normalizedMethod == "POST" || normalizedMethod == "PUT"
        val requestHeaders = buildHeaders(headers)
        // Content-Type travels as the seam's contentType (the old
        // header-map entry with a typeless body); Content-Length is
        // transport-owned and never taken from the caller map.
        val contentType = if (hasBody) {
            requestHeaders.entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
        } else {
            null
        }
        val response = extractionTransport.execute(
            TavroHttpRequest(
                method = if (hasBody || normalizedMethod == "DELETE") normalizedMethod else "GET",
                url = url,
                headers = requestHeaders.filterKeys { key ->
                    !key.equals("Content-Type", ignoreCase = true) &&
                        !key.equals("Content-Length", ignoreCase = true)
                },
                body = if (hasBody) (body ?: "").encodeToByteArray() else null,
                contentType = contentType,
                // The old derived-client callTimeout, per request.
                requestTimeoutMs = timeoutMillis,
            ),
        )
        TrailerRequestResponse(
            ok = response.isSuccessful,
            status = response.statusCode,
            statusText = response.statusText,
            url = response.finalUrl ?: url,
            body = response.bodyText(),
        )
    }

    suspend fun resolvePlayableUrl(url: String): String? = withContext(Dispatchers.IO) {
        if (!url.contains("googlevideo.com")) return@withContext url

        val candidates = buildHostCandidates(url)
        if (candidates.size == 1) {
            return@withContext if (isUrlReachable(candidates[0])) candidates[0] else null
        }

        coroutineScope {
            // First reachable host wins; waiting for every probe added the
            // slowest host's latency to trailer start.
            val probes = candidates.map { candidate ->
                async { if (isUrlReachable(candidate)) candidate else null }
            }.toMutableList()
            try {
                withTimeoutOrNull(PROBE_TIER_TIMEOUT_MS) {
                    var winner: String? = null
                    while (winner == null && probes.isNotEmpty()) {
                        val done = select {
                            probes.forEach { probe -> probe.onAwait { probe to it } }
                        }
                        probes.remove(done.first)
                        winner = done.second
                    }
                    winner
                }
            } finally {
                probes.forEach { it.cancel() }
            }
        }
    }

    /**
     * googlevideo host candidates from the `mn` server list: the
     * original URL first, then one candidate per server with the
     * `rr<N>---` index and `sn-...` segment swapped. Pure parser
     * (Wave 8) replacing `android.net.Uri` so this can move to
     * commonMain with the rest of the extractor; behaviour pinned in
     * Wave8ClientsTest, including percent-decoded `mn` values.
     */
    internal fun buildHostCandidates(url: String): List<String> {
        val host = hostOf(url) ?: return listOf(url)
        val mnParam = queryParameter(url, "mn") ?: return listOf(url)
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

    /** Lowercased host of an absolute `scheme://` URL, or null. */
    private fun hostOf(url: String): String? {
        val authority = url.substringAfter("://", "")
            .substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty()) return null
        val hostPort = authority.substringAfterLast('@')
        val host = if (hostPort.startsWith("[")) {
            hostPort.substringBefore(']').removePrefix("[")
        } else {
            hostPort.substringBefore(':')
        }
        return host.lowercase().ifEmpty { null }
    }

    /** First `name` query parameter, percent-decoded, or null. */
    private fun queryParameter(url: String, name: String): String? {
        val query = url.substringBefore('#').substringAfter('?', "")
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val key = percentDecode(pair.substringBefore('='))
            if (key == name) {
                return percentDecode(pair.substringAfter('=', ""))
            }
        }
        return null
    }

    private fun percentDecode(value: String): String {
        if (!value.contains('%')) return value
        val bytes = mutableListOf<Byte>()
        var i = 0
        while (i < value.length) {
            val hex = if (value[i] == '%' && i + 2 < value.length) {
                value.substring(i + 1, i + 3).toIntOrNull(16)
            } else {
                null
            }
            if (hex != null) {
                bytes += hex.toByte()
                i += 3
            } else {
                // Uri.decode leaves a malformed escape as-is; '+' is
                // not a space outside form encoding, so it stays too.
                value[i].toString().encodeToByteArray().forEach { bytes += it }
                i++
            }
        }
        return bytes.toByteArray().decodeToString()
    }

    private suspend fun isUrlReachable(url: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val response = probeTransport.execute(
                TavroHttpRequest(
                    method = "GET",
                    url = url,
                    headers = buildHeaders(defaultHeaders + mapOf("Range" to "bytes=0-0")),
                    // Reachability is the status alone; the old probe
                    // closed the response unread, so discard the body
                    // on headers instead of downloading it.
                    discardBodyIf = { _, _ -> true },
                ),
            )
            response.statusCode in 200..299
        } catch (e: CancellationException) {
            // The old runCatching swallowed cancellation into
            // "unreachable"; a cancelled race must stay cancelled.
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun buildHeaders(source: Map<String, String>): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        source.forEach { (name, value) ->
            if (!name.equals("Accept-Encoding", ignoreCase = true)) {
                headers[name] = value
            }
        }
        if (source.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            headers["User-Agent"] = defaultHeaders.getValue("user-agent")
        }
        return headers
    }
}
