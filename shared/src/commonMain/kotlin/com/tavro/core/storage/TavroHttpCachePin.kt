// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure HTTP disk-cache layout and force-cache rewrite pin
 * (Storage Wave 14).
 *
 * Today this lives inside the Android-side `DohDns` companion: one
 * OkHttp disk cache under [HTTP_CACHE_DIR] in the platform cache
 * directory, capped at [MAX_SIZE_BYTES], installed once at startup
 * on a derived metadata client, plus a network interceptor that
 * rewrites cache headers on successful GET responses for the
 * metadata endpoints the existing resolver recognises.
 *
 * This is cache, not user data: losing it costs a refetch, never a
 * library. It is pinned anyway because the MVP browse/details/hero
 * path leans on it for freshness and quota, and the iOS storage
 * slice must reproduce exactly this behaviour whichever store it
 * lands on (system URL cache or an owned store — that choice is
 * still open and this pin deliberately does not make it).
 *
 * Deliberately out of scope here, with their owners:
 *
 * - Which hosts/paths are force-cached and for how long stays with
 *   the existing resolver in `DohDns`, already pinned by its own
 *   test. The host list and TTL table are not copied here, so
 *   there is no second copy to drift; this pin takes the resolved
 *   max-age as an input.
 * - Cache budget, maintenance and prune policy above this cap
 *   (hard total versus per-subsystem caps, low-disk behaviour) is
 *   a product decision still open. [MAX_SIZE_BYTES] is today's
 *   store cap only and does not settle it. Accounting today does
 *   count [HTTP_CACHE_DIR] in the metadata total, unlike the
 *   AniList snapshot root pinned in Wave 13.
 * - The rewrite forces `public` and strips the headers in
 *   [REMOVED_RESPONSE_HEADERS] exactly as today, whatever the
 *   upstream sent. If a security review changes how private or
 *   no-store upstream responses are treated, or narrows the host
 *   list, that change wins and this pin is updated with it; the
 *   pin must never be used to widen what gets stored.
 *
 * Nothing is wired to this object yet: the Android owner keeps its
 * current literals and behaviour, zero change. Wiring replaces the
 * literals with these constants/functions in the storage slice.
 */
object TavroHttpCachePin {

    /** Store directory under the platform cache directory. */
    const val HTTP_CACHE_DIR: String = "http_cache"

    /** Store cap, exactly as today (50 MiB). */
    const val MAX_SIZE_BYTES: Long = 50L * 1024L * 1024L

    /**
     * Stale-while-revalidate window written on every rewrite,
     * whatever the resolved max-age is: a 6-hour endpoint and a
     * 30-day endpoint both get the same 24 hours. Pinned as-is,
     * not scaled to the TTL.
     */
    const val STALE_WHILE_REVALIDATE_SECONDS: Int = 86_400

    /** The one response header the rewrite replaces outright. */
    const val REPLACED_RESPONSE_HEADER: String = "Cache-Control"

    /**
     * Response headers the rewrite removes, in today's order, so
     * upstream age/expiry cannot shorten the resolved TTL. Every
     * other header is left exactly as sent.
     */
    val REMOVED_RESPONSE_HEADERS: List<String> = listOf("Pragma", "Age", "Expires")

    /**
     * Scope asymmetry, pinned so it is not flattened silently: only
     * the derived metadata client carries the disk cache and the
     * rewrite interceptor. The shared base client and the
     * per-client factory clients (token, plugin, trailer and
     * extractor traffic) have no disk cache today.
     */
    const val ONLY_METADATA_CLIENT_HAS_DISK_CACHE: Boolean = true

    /**
     * Install asymmetry, pinned as today: installation is
     * once-only (a second call is ignored, whatever directory or
     * size it passes), a construction failure is swallowed and the
     * metadata client silently stays the uncached base client, and
     * startup installs asynchronously, so an early metadata call
     * can still run uncached before installation lands.
     */
    const val INIT_IS_ONCE_ONLY: Boolean = true
    const val INIT_FAILURE_FALLS_BACK_TO_UNCACHED: Boolean = true
    const val EARLY_CALLS_MAY_RUN_UNCACHED: Boolean = true

    /**
     * Eviction goes through the store's own evict-all API, never by
     * deleting files under [HTTP_CACHE_DIR] out from under the live
     * store. Accounting counts the directory in the metadata
     * total.
     */
    const val EVICT_VIA_STORE_API_ONLY: Boolean = true
    const val ACCOUNTED_IN_METADATA_TOTAL: Boolean = true

    /** Outcome of one installation attempt, mirroring today's code. */
    enum class InitOutcome {
        /** Store built and installed on the metadata client. */
        INSTALLED,

        /** Already installed; the attempt changed nothing. */
        ALREADY_INSTALLED_IGNORED,

        /** Construction failed; metadata traffic stays uncached. */
        FAILED_UNCACHED_FALLBACK,
    }

    /**
     * Installation decision, exactly as today: an existing store
     * wins over any later attempt, and a failed first attempt
     * leaves the uncached fallback in place (a later attempt may
     * still succeed, because nothing was installed).
     */
    fun initOutcome(alreadyInstalled: Boolean, constructionSucceeded: Boolean): InitOutcome =
        when {
            alreadyInstalled -> InitOutcome.ALREADY_INSTALLED_IGNORED
            constructionSucceeded -> InitOutcome.INSTALLED
            else -> InitOutcome.FAILED_UNCACHED_FALLBACK
        }

    /** The metadata client uses the disk cache only once installed. */
    fun metadataClientUsesDiskCache(cacheInstalled: Boolean): Boolean = cacheInstalled

    /**
     * Rewrite decision, exactly as today: only a `GET` (exact case;
     * the transport normalises methods before this point), only a
     * successful status (200..299), and only when the existing
     * resolver recognised the endpoint and returned a max-age.
     * Everything else — other methods, error statuses, unrecognised
     * hosts — passes through with its headers untouched.
     */
    fun shouldRewrite(method: String, statusCode: Int, resolvedMaxAgeSeconds: Int?): Boolean =
        method == "GET" && statusCode in 200..299 && resolvedMaxAgeSeconds != null

    /**
     * The exact `Cache-Control` value the rewrite writes for a
     * resolved max-age. The resolver owns the value; this formats
     * it verbatim with the fixed stale-while-revalidate window.
     */
    fun cacheControlValue(resolvedMaxAgeSeconds: Int): String =
        "public, max-age=$resolvedMaxAgeSeconds, " +
            "stale-while-revalidate=$STALE_WHILE_REVALIDATE_SECONDS"

    /**
     * The rewritten `Cache-Control` value, or null when the
     * response must pass through untouched (see [shouldRewrite]).
     */
    fun rewrittenCacheControl(
        method: String,
        statusCode: Int,
        resolvedMaxAgeSeconds: Int?,
    ): String? =
        if (shouldRewrite(method, statusCode, resolvedMaxAgeSeconds)) {
            cacheControlValue(resolvedMaxAgeSeconds!!)
        } else {
            null
        }

    /**
     * Absolute store path under [baseDirectory] (Android `cacheDir`
     * or the iOS caches directory). The base is platform-supplied
     * and trusted; only its trailing separators are normalised.
     */
    fun httpCacheDirUnder(baseDirectory: String): String {
        require(baseDirectory.isNotBlank()) { "Cache base directory must not be blank" }
        return "${baseDirectory.trimEnd('/')}/$HTTP_CACHE_DIR"
    }
}
