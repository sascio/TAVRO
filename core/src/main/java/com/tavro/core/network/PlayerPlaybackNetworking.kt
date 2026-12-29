package com.tavro.core.network

import com.tavro.core.security.LocalNetworkAccessSettings
import com.tavro.core.security.PrivateHostPolicy
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * High-performance, fault-tolerant networking client designed specifically for media playback.
 *
 * Implements the approved Fix 3 networking architecture:
 * 1. Split-Horizon DNS: Default to native Android System DNS (Dns.SYSTEM) for media CDNs/segments
 *    to preserve carrier-local edge routing and ECS, with in-memory TTL caching (180s floor).
 *    Fallback to DoH (1.1.1.1 / 8.8.8.8) on UnknownHostException or sinkhole IPs.
 * 2. Unified ConnectionPool (20 idle, 5 min keep-alive) shared across probe and ExoPlayer clients.
 * 3. Snappy timeouts: 8s connectTimeout, 10s readTimeout (inactivity between bytes).
 * 4. IPv4-First Interleaving + fastFallback(true) (Happy Eyeballs) to defeat mobile carrier IPv6 blackholes.
 */
object PlayerPlaybackNetworking {

    /**
     * Unified connection pool shared across validation probes and ExoPlayer media sockets.
     * Permits true zero-handshake socket reuse.
     */
    val sharedConnectionPool = ConnectionPool(20, 5, TimeUnit.MINUTES)

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val timestampMs: Long)
    private const val DNS_CACHE_TTL_MS = 180_000L // 3 minutes floor TTL

    /**
     * Domain-Tiered Split-Horizon DNS with IPv4-first interleaving and in-memory TTL cache.
     *
     * SSRF/LAN policy (MEDIUM-2): stream and segment hosts come from
     * plugins/addons, so while the owner local-network opt-in is OFF
     * a private/local hostname is refused before any resolver runs,
     * and private answers for a public name (DNS rebinding through
     * system DNS, which DohDns never sees) are dropped on every exit
     * — fresh, fallback, and cached — so toggling the opt-in takes
     * effect immediately. Mixed answers keep only the public ones;
     * all-private fails closed. The app's own loopback daemon hosts
     * ([PrivateHostPolicy.isAppLoopbackHost]) are exempt in both
     * states. CGNAT/Tailscale answers are private by the same policy
     * as plugin fetch, so they need the opt-in too.
     */
    class SplitHorizonDns(
        private val fallbackDns: Dns = DohDns.DEFAULT,
        private val systemDns: Dns = Dns.SYSTEM,
        private val allowLocalNetwork: () -> Boolean = { LocalNetworkAccessSettings.isAllowed() },
    ) : Dns {
        private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()

        override fun lookup(hostname: String): List<InetAddress> {
            val allowLocal = allowLocalNetwork()
            if (!allowLocal &&
                !PrivateHostPolicy.isAppLoopbackHost(hostname) &&
                PrivateHostPolicy.isPrivateOrLocalHost(hostname)
            ) {
                throw UnknownHostException("Local/private playback host blocked (local-network access is off)")
            }

            val now = System.currentTimeMillis()
            dnsCache[hostname]?.let { cached ->
                if (now - cached.timestampMs < DNS_CACHE_TTL_MS && cached.addresses.isNotEmpty()) {
                    val usable = filterPrivateAnswers(hostname, cached.addresses, allowLocal)
                    if (usable.isNotEmpty()) return usable
                    dnsCache.remove(hostname)
                }
            }

            if (isLoopbackHost(hostname)) {
                val loopbackAddrs = systemDns.lookup(hostname)
                dnsCache[hostname] = CachedDnsEntry(loopbackAddrs, now)
                return loopbackAddrs
            }

            var fallbackResult: List<InetAddress>? = null
            val systemResult: List<InetAddress>? = try {
                systemDns.lookup(hostname)
            } catch (e: UnknownHostException) {
                null
            } catch (t: Throwable) {
                fallbackResult = try {
                    fallbackDns.lookup(hostname)
                } catch (_: Throwable) {
                    throw t
                }
                null
            }
            val resolved: List<InetAddress> = fallbackResult ?: if (
                systemResult.isNullOrEmpty() || isSinkhole(systemResult) ||
                (!allowLocal && systemResult.all { PrivateHostPolicy.isPrivateAddress(it.address) })
            ) {
                // Empty/sinkholed, or system DNS answered only LAN
                // addresses for a public name: give DoH (which
                // filters private answers itself) the chance to
                // return the public answer instead.
                fallbackDns.lookup(hostname)
            } else {
                systemResult
            }

            val ordered = interleaveIpv4First(resolved)
            // Cache the raw answers; the private filter runs on every
            // return, so an opt-in toggle is honoured either way.
            dnsCache[hostname] = CachedDnsEntry(ordered, now)
            val usable = filterPrivateAnswers(hostname, ordered, allowLocal)
            if (usable.isEmpty()) {
                throw UnknownHostException("Local/private playback host blocked (local-network access is off)")
            }
            return usable
        }

        private fun filterPrivateAnswers(
            hostname: String,
            addresses: List<InetAddress>,
            allowLocal: Boolean,
        ): List<InetAddress> =
            if (allowLocal || PrivateHostPolicy.isAppLoopbackHost(hostname)) {
                addresses
            } else {
                addresses.filterNot { PrivateHostPolicy.isPrivateAddress(it.address) }
            }

        private fun isSinkhole(addresses: List<InetAddress>): Boolean =
            addresses.all { it.isLoopbackAddress || it.isAnyLocalAddress }

        private fun interleaveIpv4First(addresses: List<InetAddress>): List<InetAddress> {
            if (addresses.size <= 1) return addresses
            val v4 = ArrayList<InetAddress>(addresses.size)
            val v6 = ArrayList<InetAddress>(addresses.size)
            for (addr in addresses) {
                if (addr is Inet4Address) v4.add(addr) else v6.add(addr)
            }
            return if (v4.isNotEmpty()) v4 + v6 else addresses
        }
    }

    val playbackDns: Dns = SplitHorizonDns()

    data class OriginRequestMetadata(
        val originalOrigin: okhttp3.HttpUrl,
        val referer: String?,
        val origin: String?,
        val authorization: String?,
        val cookie: String?
    )

    fun isLoopbackHost(host: String): Boolean = when (host.lowercase()) {
        "127.0.0.1", "localhost", "::1" -> true
        else -> false
    }

    fun isPreSignedStorageUrl(url: okhttp3.HttpUrl): Boolean {
        val host = url.host.lowercase()
        val fullUrl = url.toString().lowercase()
        val isStorageHost = host.contains("r2.cloudflarestorage.com") ||
                host.contains(".r2.dev") ||
                host.contains("amazonaws.com") ||
                host.contains("storage.googleapis.com") ||
                host.contains("blob.core.windows.net") ||
                host.contains("digitaloceanspaces.com") ||
                host.contains("backblazeb2.com")
        val hasSigParams = url.queryParameterNames.any { name ->
            val lowerName = name.lowercase()
            lowerName.startsWith("x-amz-") ||
                    lowerName == "sig" ||
                    lowerName == "signature" ||
                    lowerName.contains("signature") ||
                    lowerName == "googleaccessid"
        } || fullUrl.contains("x-amz-signature") || fullUrl.contains("signature=")
        return isStorageHost || hasSigParams
    }

    fun shouldStripAuthorization(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull()
        return if (parsed != null) isPreSignedStorageUrl(parsed) else {
            val lower = url.lowercase()
            lower.contains("x-amz-signature") ||
                    lower.contains("signature=") ||
                    lower.contains("r2.cloudflarestorage.com") ||
                    lower.contains("storage.googleapis.com")
        }
    }

    const val NATIVE_PLAYER_USER_AGENT = "libmpv"
    private val nativeUaPreferredHosts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    @androidx.annotation.VisibleForTesting
    fun resetPreferredHostsForTesting() {
        nativeUaPreferredHosts.clear()
    }

    fun requiresNativePlayerUserAgent(host: String): Boolean {
        val h = host.lowercase()
        return h in nativeUaPreferredHosts ||
            h.contains("hakunaymatata.com") ||
            h.contains("aoneroom.com") ||
            h.contains("inmoviebox.com")
    }

    /**
     * Determines the next request in the adaptive fallback chain, or null if no further retry applies.
     * Pure function ensuring monotonic request transformation (accumulates fixes without clobbering).
     */
    fun nextFallbackRequest(request: Request, response: Response): Request? {
        val isUaBlocked = (response.code == 428 || response.code == 403)
        val hasBrowserUa = (request.header("User-Agent") ?: "").startsWith("Mozilla/5.0")
        if (isUaBlocked && hasBrowserUa) {
            return request.newBuilder()
                .header("User-Agent", NATIVE_PLAYER_USER_AGENT)
                .removeHeader("Referer")
                .removeHeader("Origin")
                .build()
        }

        if (response.code == 403) {
            val isPreSigned = isPreSignedStorageUrl(request.url)
            val hasReferer = !request.header("Referer").isNullOrBlank()
            val hasOrigin = !request.header("Origin").isNullOrBlank()
            val hasAuth = !request.header("Authorization").isNullOrBlank()
            val hasCookie = !request.header("Cookie").isNullOrBlank()
            if (isPreSigned && (hasReferer || hasOrigin || hasAuth || hasCookie)) {
                return request.newBuilder()
                    .removeHeader("Referer")
                    .removeHeader("Origin")
                    .removeHeader("Authorization")
                    .removeHeader("Cookie")
                    .build()
            }
        }

        return null
    }

    /**
     * Root foundational OkHttpClient owning the shared ConnectionPool, DNS router, and TLS settings.
     */
    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            // Keep platform trust and OkHttp hostname verification enabled.
            .dns(playbackDns)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .addInterceptor { chain ->
                val originalRequest = chain.request()
                // SSRF/LAN policy (MEDIUM-2): stream/segment hosts come
                // from plugins/addons. Refuse a private/local host
                // before any connection while the owner local-network
                // opt-in is OFF; the app loopback daemon always passes
                // and public cleartext is untouched (owner decision).
                // Derived clients (probe, downloads, cookie-jar) inherit
                // this seam, so no playback caller can bypass it by
                // choosing a different client.
                if (PrivateHostPolicy.shouldBlockPlaybackRequest(
                        originalRequest.url.toString(),
                        LocalNetworkAccessSettings.isAllowed(),
                    )
                ) {
                    throw java.io.IOException(
                        "Blocked playback request to local/private network URL (local-network access is off)"
                    )
                }
                val isLoopback = isLoopbackHost(originalRequest.url.host)
                val requestChain = if (isLoopback) {
                    chain.withConnectTimeout(65, TimeUnit.SECONDS)
                        .withReadTimeout(65, TimeUnit.SECONDS)
                        .withWriteTimeout(65, TimeUnit.SECONDS)
                } else {
                    chain
                }

                val baseRequest = if (originalRequest.tag(OriginRequestMetadata::class.java) == null) {
                    originalRequest.newBuilder().tag(
                        OriginRequestMetadata::class.java,
                        OriginRequestMetadata(
                            originalOrigin = originalRequest.url,
                            referer = originalRequest.header("Referer"),
                            origin = originalRequest.header("Origin"),
                            authorization = originalRequest.header("Authorization"),
                            cookie = originalRequest.header("Cookie")
                        )
                    ).build()
                } else {
                    originalRequest
                }

                // Pre-request normalization: if the target host is known to require native player UA, apply upfront
                val targetHost = baseRequest.url.host.lowercase()
                var currentRequest = if (requiresNativePlayerUserAgent(targetHost)) {
                    val currentUa = baseRequest.header("User-Agent")
                    if (currentUa != null && currentUa.startsWith("Mozilla/5.0")) {
                        baseRequest.newBuilder()
                            .header("User-Agent", NATIVE_PLAYER_USER_AGENT)
                            .removeHeader("Referer")
                            .removeHeader("Origin")
                            .build()
                    } else {
                        baseRequest
                    }
                } else {
                    baseRequest
                }

                var resp = requestChain.proceed(currentRequest)
                var attempts = 0
                val maxAttempts = 2

                while (attempts < maxAttempts && !requestChain.call().isCanceled()) {
                    val nextRequest = nextFallbackRequest(currentRequest, resp) ?: break
                    resp.close()
                    currentRequest = nextRequest
                    resp = requestChain.proceed(currentRequest)
                    attempts++

                    // Commit host to verified cache ONLY after verified success
                    if (resp.isSuccessful) {
                        val successfulHost = resp.request.url.host.lowercase()
                        val usedNativeUa = (currentRequest.header("User-Agent") == NATIVE_PLAYER_USER_AGENT)
                        if (usedNativeUa && !isLoopbackHost(successfulHost)) {
                            nativeUaPreferredHosts.add(successfulHost)
                        }
                    }
                }

                resp
            }
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                // Every redirect hop re-checks the host policy: a public
                // stream/manifest host must not redirect playback into
                // the LAN while the opt-in is OFF. (The connection for
                // this hop may already exist; the request itself, with
                // its headers, is never sent.)
                if (PrivateHostPolicy.shouldBlockPlaybackRequest(
                        request.url.toString(),
                        LocalNetworkAccessSettings.isAllowed(),
                    )
                ) {
                    throw java.io.IOException(
                        "Blocked playback request to local/private network URL (local-network access is off)"
                    )
                }
                val meta = request.tag(OriginRequestMetadata::class.java)
                val isPreSigned = isPreSignedStorageUrl(request.url)
                val isSameOrigin = meta != null && request.url.scheme == meta.originalOrigin.scheme &&
                    request.url.host == meta.originalOrigin.host && request.url.port == meta.originalOrigin.port
                // Never downgrade a previously encrypted request (including signed URL query data).
                if (meta?.originalOrigin?.isHttps == true && !request.url.isHttps) {
                    throw java.io.IOException("Insecure HTTPS-to-HTTP playback redirect rejected")
                }

                val builder = request.newBuilder()
                var modified = false

                if (requiresNativePlayerUserAgent(request.url.host)) {
                    val currentUa = request.header("User-Agent")
                    if (currentUa != null && currentUa.startsWith("Mozilla/5.0")) {
                        builder.header("User-Agent", NATIVE_PLAYER_USER_AGENT)
                        modified = true
                    }
                }

                if (isPreSigned) {
                    if (request.header("Authorization") != null) {
                        builder.removeHeader("Authorization")
                        modified = true
                    }
                    if (request.header("Cookie") != null) {
                        builder.removeHeader("Cookie")
                        modified = true
                    }
                    if (request.header("Referer") != null) {
                        builder.removeHeader("Referer")
                        modified = true
                    }
                    if (request.header("Origin") != null) {
                        builder.removeHeader("Origin")
                        modified = true
                    }
                } else if (isSameOrigin) {
                    if (request.header("Authorization") == null && meta.authorization != null) {
                        builder.header("Authorization", meta.authorization)
                        modified = true
                    }
                    if (request.header("Cookie") == null && meta.cookie != null) {
                        builder.header("Cookie", meta.cookie)
                        modified = true
                    }
                } else if (meta != null) {
                    // Original caller-provided credentials must not cross scheme/host/port.
                    // A cookie jar may add legitimate destination-scoped cookies; do not
                    // forward the original explicit Cookie header on a cross-origin hop.
                    if (request.header("Authorization") != null) {
                        builder.removeHeader("Authorization")
                        modified = true
                    }
                    if (meta.cookie != null && request.header("Cookie") == meta.cookie) {
                        builder.removeHeader("Cookie")
                        modified = true
                    }
                }

                if (modified) {
                    chain.proceed(builder.build())
                } else {
                    chain.proceed(request)
                }
            }
            .build()
    }

    val playbackHttpClient: OkHttpClient get() = baseClient

    /**
     * Specialized lightweight probe client derived from baseClient sharing the exact same
     * ConnectionPool and DNS router for zero-handshake socket handoff to ExoPlayer.
     */
    val probeHttpClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    fun sanitizeHeaders(headers: Map<String, String>): Map<String, String> =
        headers.mapNotNull { (rawKey, rawValue) ->
            val key = rawKey.trim()
            val value = rawValue.trim()
            if (key.isBlank() || value.isBlank() || key.equals("Range", ignoreCase = true)) {
                null
            } else {
                key to value
            }
        }.toMap()

    private fun canonicalHeaderName(name: String): String {
        return when (name.lowercase()) {
            "user-agent" -> "User-Agent"
            "referer" -> "Referer"
            "origin" -> "Origin"
            "cookie" -> "Cookie"
            "authorization" -> "Authorization"
            "accept" -> "Accept"
            "range" -> "Range"
            "content-type" -> "Content-Type"
            else -> name.trim()
        }
    }

    fun sanitizeHttpStreamUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val pathStart = trimmed.indexOf('/', schemeEnd + 3).let { idx ->
            if (idx >= 0) idx else trimmed.indexOf('?', schemeEnd + 3)
        }
        if (pathStart < 0) return trimmed.replace(" ", "%20")
        val prefix = trimmed.substring(0, pathStart)
        val suffix = trimmed.substring(pathStart)
            .replace(" ", "%20")
            .replace("[", "%5B")
            .replace("]", "%5D")
            .replace("\t", "%09")
            .replace("\r", "")
            .replace("\n", "")
        return prefix + suffix
    }

    fun extractUrlAndInlineHeaders(
        rawUrl: String,
        existingHeaders: Map<String, String> = emptyMap()
    ): Pair<String, Map<String, String>> {
        val rawCleanUrl = if (rawUrl.contains('|')) rawUrl.substringBefore('|').trim() else rawUrl.trim()
        val cleanUrl = sanitizeHttpStreamUrl(rawCleanUrl)
        val inlineHeadersString = if (rawUrl.contains('|')) rawUrl.substringAfter('|').trim() else ""

        val normalized = LinkedHashMap<String, Pair<String, String>>()
        for ((k, v) in existingHeaders) {
            val trimmedKey = k.trim()
            if (trimmedKey.isNotBlank() && v.isNotBlank()) {
                val canonicalKey = canonicalHeaderName(trimmedKey)
                normalized[canonicalKey.lowercase()] = canonicalKey to v.trim()
            }
        }

        if (inlineHeadersString.isNotEmpty()) {
            inlineHeadersString.split('&').forEach { param ->
                val idx = param.indexOf('=')
                if (idx > 0) {
                    val rawK = param.substring(0, idx).trim()
                    val rawV = param.substring(idx + 1).trim()
                    val k = try { java.net.URLDecoder.decode(rawK, "UTF-8") } catch (_: Exception) { rawK }
                    val v = try { java.net.URLDecoder.decode(rawV, "UTF-8") } catch (_: Exception) { rawV }
                    if (k.isNotBlank() && v.isNotBlank()) {
                        val canonicalKey = canonicalHeaderName(k)
                        normalized[canonicalKey.lowercase()] = canonicalKey to v
                    }
                }
            }
        }

        val resultHeaders = normalized.values.associate { it.first to it.second }
        return Pair(cleanUrl, resultHeaders)
    }

    fun createClient(cookieJar: CookieJar? = null): OkHttpClient {
        val builder = baseClient.newBuilder()
        if (cookieJar != null) {
            builder.cookieJar(cookieJar)
        }
        return builder.build()
    }

    /**
     * Forcefully cancels all active and queued in-flight calls to loopback hosts (127.0.0.1, localhost).
     * This immediately aborts the active ExoPlayer streaming socket via TCP RST/FIN without touching
     * any external network calls (such as TMDB, Simkl/Trakt, SubDL subtitles, or poster image loading).
     * The local native P2P HTTP daemon detects EOF/RST in <5ms, unblocking stream route teardown instantly.
     */
    fun cancelLoopbackPlaybackCalls() {
        try {
            baseClient.dispatcher.runningCalls()
                .filter { isLoopbackHost(it.request().url.host) }
                .forEach { runCatching { it.cancel() } }
            baseClient.dispatcher.queuedCalls()
                .filter { isLoopbackHost(it.request().url.host) }
                .forEach { runCatching { it.cancel() } }
        } catch (_: Throwable) {}
    }
}
