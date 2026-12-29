package com.tavro.core.anilist

import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpRequest
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Official AniList GraphQL API client (https://graphql.anilist.co).
 *
 * Public, credential-free metadata endpoint. Design mirrors the proven
 * TmdbBridge patterns without introducing a competing cache layer:
 *
 * - **Deduplication**: concurrent identical queries coalesce into one
 *   in-flight request (single-flight per cache key).
 * - **Rate limits**: AniList allows ~90 req/min globally — requests are
 *   spaced >= [MIN_REQUEST_INTERVAL_MS] apart, and HTTP 429 honors
 *   `Retry-After` with bounded retries.
 * - **Caching**: in-memory LRU + optional disk persistence (initialized
 *   from TavroApp with the shared cacheDir). Search results live 24h,
 *   by-ID lookups 7d.
 * - **Offline/failure**: any network failure falls back to stale cached
 *   data (any age) before giving up — an API outage never erases what the
 *   user already saw.
 * - **Timeouts**: each attempt is bounded by [REQUEST_TIMEOUT_MS].
 *
 * Pure helpers (query documents, variables, parsing, retry math) are
 * internal so unit tests can verify them without network access.
 *
 * Wave 7 migration: transport goes through the [TavroHttp] seam. On
 * Android the seam runs over the same DohDns metadata OkHttpClient
 * TavroApp always injected (`aniListTavroHttp()`), under the metadata
 * profile, so the real app path is unchanged. The old plain-OkHttpClient
 * fallback (10s defaults, system DNS) is gone: without injection the
 * default is the same metadata transport — a deliberate delta on the
 * early/test path only. The per-attempt 10s cap, rate-limit spacing,
 * 429/Retry-After retries, single-flight coalescing and
 * stale-on-failure behaviour are unchanged and test-pinned.
 */
object AniListClient {

    const val ENDPOINT = "https://graphql.anilist.co"
    const val USER_AGENT = "TAVRO/1.0 (metadata; +https://github.com/sascio/TAVRO)"

    /** AniList global budget is ~90 req/min — keep a safety margin. */
    internal const val MIN_REQUEST_INTERVAL_MS = 650L
    internal const val REQUEST_TIMEOUT_MS = 10_000L
    internal const val MAX_ATTEMPTS = 3
    internal const val GATE_MIN_SIMILARITY = 0.90
    internal const val GATE_MIN_CONTAINMENT = 4

    internal const val SEARCH_TTL_MS = 24L * 60 * 60 * 1000L
    internal const val BY_ID_TTL_MS = 7L * 24 * 60 * 60 * 1000L
    private const val MEMORY_CACHE_MAX = 200
    private const val DISK_DIR_NAME = "anilist_cache"

    /** Lean search projection — enough for matching, ranking, and display. */
    internal val SEARCH_QUERY: String = """
        query TavroSearch(${'$'}search: String, ${'$'}page: Int, ${'$'}perPage: Int) {
          Page(page: ${'$'}page, perPage: ${'$'}perPage) {
            media(search: ${'$'}search, type: ANIME, sort: SEARCH_MATCH) {
              id
              idMal
              format
              status
              season
              seasonYear
              episodes
              duration
              genres
              description(asHtml: false)
              averageScore
              meanScore
              popularity
              countryOfOrigin
              source
              bannerImage
              coverImage { extraLarge large color }
              title { romaji english native }
              synonyms
              startDate { year month day }
              endDate { year month day }
            }
          }
        }
    """.trimIndent()

    /** Full by-ID projection — accepts AniList ID or MAL ID; adds relations (with relationType) and recommendations. */
    internal val BY_ID_QUERY: String = """
        query TavroMediaById(${'$'}id: Int, ${'$'}idMal: Int) {
          Media(id: ${'$'}id, idMal: ${'$'}idMal, type: ANIME) {
            id
            idMal
            format
            status
            season
            seasonYear
            episodes
            duration
            genres
            description(asHtml: false)
            averageScore
            meanScore
            popularity
            countryOfOrigin
            source
            bannerImage
            coverImage { extraLarge large color }
            title { romaji english native }
            synonyms
            startDate { year month day }
            endDate { year month day }
            recommendations(perPage: 8, sort: RATING_DESC) {
              nodes { media { id idMal format seasonYear bannerImage coverImage { extraLarge large } title { romaji english native } } }
            }
            relations {
              edges { relationType node { id idMal format seasonYear bannerImage coverImage { extraLarge large } title { romaji english native } } }
            }
          }
        }
    """.trimIndent()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val dispatchMutex = Mutex()
    @Volatile
    private var lastRequestAtMs = 0L

    private val memoryCache = ConcurrentHashMap<String, CachedEntry>()
    private val inFlight = ConcurrentHashMap<String, Deferred<*>>()

    @Volatile
    private var diskDir: File? = null

    @Serializable
    internal data class CachedEntry(val savedAtMs: Long, val body: String)

    // ------------------------------------------------------------------
    // Pure helpers (unit-tested without network)
    // ------------------------------------------------------------------

    /** Variables JSON for a title search. */
    internal fun searchVariablesJson(query: String, page: Int = 1, perPage: Int = 10): String =
        buildJsonObject {
            put("search", query.trim())
            put("page", page)
            put("perPage", perPage)
        }.toString()

    /** Variables JSON for a by-ID lookup (AniList ID and/or MAL ID). */
    internal fun byIdVariablesJson(id: Int?, idMal: Int? = null): String =
        buildJsonObject {
            if (id != null && id > 0) put("id", id)
            if (idMal != null && idMal > 0) put("idMal", idMal)
        }.toString()

    /** GraphQL request body: {"query": "...", "variables": {...}}. */
    internal fun requestBody(query: String, variablesJson: String): String =
        buildJsonObject {
            put("query", query)
            // variables is embedded as a raw JSON object, not a string
            put("variables", json.parseToJsonElement(variablesJson))
        }.toString()

    /**
     * Parses a GraphQL response body into media nodes. Tolerates missing
     * `data`/`Page` (errors payload) and skips individually malformed nodes
     * so one bad record never discards the whole result set.
     */
    internal fun parseMediaList(body: String): List<AniListMedia> {
        if (body.isBlank()) return emptyList()
        return try {
            val root = json.parseToJsonElement(body).let { it as? JsonObject } ?: return emptyList()
            val page = root["data"]?.let { it as? JsonObject }?.get("Page")
                ?.let { it as? JsonObject } ?: return emptyList()
            val mediaArr = page["media"]?.let { it as? kotlinx.serialization.json.JsonArray }
                ?: return emptyList()
            mediaArr.mapNotNull { element ->
                runCatching { json.decodeFromJsonElement(AniListMedia.serializer(), element) }
                    .getOrNull()
                    ?.takeIf { it.id > 0 }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Parses a by-ID GraphQL response into a single media node (or null). */
    internal fun parseMediaById(body: String): AniListMedia? {
        if (body.isBlank()) return null
        return try {
            val root = json.parseToJsonElement(body).let { it as? JsonObject } ?: return null
            val media = root["data"]?.let { it as? JsonObject }?.get("Media")
                ?.let { it as? JsonObject } ?: return null
            runCatching { json.decodeFromJsonElement(AniListMedia.serializer(), media) }
                .getOrNull()?.takeIf { it.id > 0 }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Retry delay: honors `Retry-After` (seconds) when present (429),
     * otherwise exponential backoff. Bounded by the caller's attempt loop.
     */
    internal fun retryDelayMs(attempt: Int, retryAfterSeconds: Long?): Long {
        if (retryAfterSeconds != null && retryAfterSeconds > 0) {
            return (retryAfterSeconds * 1000L).coerceAtMost(30_000L)
        }
        return (400L * attempt).coerceAtMost(5_000L)
    }

    /**
     * Confidence gate for title-based AniList search results: passes when any
     * of the candidate's titles (english/romaji/native/synonyms) is either a
     * near-exact match (Jaro-Winkler >= [GATE_MIN_SIMILARITY]) against the
     * query, or contains it / is contained by it (>= [GATE_MIN_CONTAINMENT]
     * chars). Prevents silently adopting an unrelated first hit.
     */
    internal fun gatePasses(query: String, candidate: AniListMedia): Boolean {
        val normQuery = com.tavro.core.matcher.MatchScorer.normalize(query)
        if (normQuery.isBlank()) return false
        val variants = candidate.allTitles()
        if (variants.isEmpty()) return false
        for (variant in variants) {
            val normVariant = com.tavro.core.matcher.MatchScorer.normalize(variant)
            if (normVariant.isBlank()) continue
            val jw = com.tavro.core.matcher.MatchScorer.jaroWinkler(normQuery, normVariant)
            if (jw >= GATE_MIN_SIMILARITY) return true
            val shorter = if (normQuery.length <= normVariant.length) normQuery else normVariant
            val longer = if (normQuery.length <= normVariant.length) normVariant else normQuery
            if (shorter.length >= GATE_MIN_CONTAINMENT && longer.contains(shorter)) return true
        }
        return false
    }

    /** Normalized cache key for a search query (dedup + cache sharing). */
    internal fun searchCacheKey(query: String): String =
        "q:" + query.trim().lowercase(java.util.Locale.US).replace(Regex("""\s+"""), " ")

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /** Initialize disk persistence (called from TavroApp with cacheDir). */
    fun initDiskCache(cacheRootDir: File) {
        diskDir = File(cacheRootDir, DISK_DIR_NAME).apply { mkdirs() }
    }

    /**
     * Search AniList by title. Matches romaji/English/native/synonyms via
     * AniList's own `search` argument. Returns an empty list on total
     * failure (never throws to callers).
     */
    suspend fun search(
        client: TavroHttp,
        query: String,
        limit: Int = 10,
    ): List<AniListMedia> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val key = searchCacheKey(clean)

        freshMemory(key, SEARCH_TTL_MS)?.let { return@withContext decodeList(it.body) }

        val result = coalesceInFlight(key) {
            val diskFresh = readDisk(key, SEARCH_TTL_MS)
            if (diskFresh != null) {
                memoryCache[key] = CachedEntry(diskFresh.savedAtMs, diskFresh.body)
                return@coalesceInFlight decodeList(diskFresh.body)
            }
            val body = executeWithRetry(
                requestBody(SEARCH_QUERY, searchVariablesJson(clean, perPage = limit.coerceIn(1, 20))),
                client,
            ) ?: return@coalesceInFlight run {
                // Stale-on-failure: keep serving previously cached
                // searches (any age), as getByIds already did. Before
                // Wave 7 this only warmed the memory cache and still
                // returned empty, so the stale copy was never served.
                readDisk(key, maxAgeMs = Long.MAX_VALUE)?.let { stale ->
                    memoryCache[key] = CachedEntry(stale.savedAtMs, stale.body)
                    decodeList(stale.body)
                } ?: emptyList()
            }
            val media = parseMediaList(body)
            if (media.isNotEmpty()) {
                val entry = CachedEntry(System.currentTimeMillis(), body)
                memoryCache[key] = entry
                evictIfNeeded()
                writeDisk(key, entry)
            }
            media
        }
        result
    }

    /**
     * Fetch a single AniList entry by its AniList ID (with relations and
     * recommendations). Returns null on failure after exhausting stale
     * cache fallbacks.
     */
    suspend fun getById(client: TavroHttp, id: Int): AniListMedia? =
        getByIds(client, anilistId = id, malId = null)

    /** Fetch by AniList ID and/or MAL ID (at least one required). */
    suspend fun getByIds(
        client: TavroHttp,
        anilistId: Int? = null,
        malId: Int? = null,
    ): AniListMedia? = withContext(Dispatchers.IO) {
        if ((anilistId == null || anilistId <= 0) && (malId == null || malId <= 0)) {
            return@withContext null
        }
        val key = if (anilistId != null && anilistId > 0) "id:$anilistId" else "mal:$malId"
            freshMemory(key, BY_ID_TTL_MS)?.let { return@withContext decodeOne(it.body) }

            coalesceInFlight(key) {
                val diskFresh = readDisk(key, BY_ID_TTL_MS)
                if (diskFresh != null) {
                    memoryCache[key] = CachedEntry(diskFresh.savedAtMs, diskFresh.body)
                    return@coalesceInFlight decodeOne(diskFresh.body)
                }
                val body = executeWithRetry(requestBody(BY_ID_QUERY, byIdVariablesJson(anilistId, malId)), client)
                    ?: return@coalesceInFlight run {
                        readDisk(key, maxAgeMs = Long.MAX_VALUE)?.let { stale ->
                            memoryCache[key] = CachedEntry(stale.savedAtMs, stale.body)
                            decodeOne(stale.body)
                        }
                    }
                val media = parseMediaById(body)
                if (media != null) {
                    val entry = CachedEntry(System.currentTimeMillis(), body)
                    memoryCache[key] = entry
                    evictIfNeeded()
                    writeDisk(key, entry)
                }
                media
            }
        }

    /** Drop all in-memory cached responses (disk untouched). */
    fun clearMemoryCache() {
        memoryCache.clear()
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private fun freshMemory(key: String, ttlMs: Long): CachedEntry? {
        val entry = memoryCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.savedAtMs < ttlMs) entry else null
    }

    private fun decodeList(body: String): List<AniListMedia> = parseMediaList(body)

    private fun decodeOne(body: String): AniListMedia? = parseMediaById(body)

    private fun evictIfNeeded() {
        if (memoryCache.size <= MEMORY_CACHE_MAX) return
        // Simple age-based eviction: drop the oldest half.
        val cutoff = System.currentTimeMillis() - SEARCH_TTL_MS
        memoryCache.entries.removeIf { it.value.savedAtMs < cutoff }
        while (memoryCache.size > MEMORY_CACHE_MAX) {
            val oldest = memoryCache.entries.minByOrNull { it.value.savedAtMs } ?: break
            memoryCache.remove(oldest.key, oldest.value)
        }
    }

    private suspend fun <T> coalesceInFlight(key: String, block: suspend () -> T): T {
        val existing = inFlight[key]
        if (existing != null) {
            @Suppress("UNCHECKED_CAST")
            return existing.await() as T
        }
        return coroutineScope {
            val deferred = async(start = CoroutineStart.LAZY) { block() }
            val raced = inFlight.putIfAbsent(key, deferred)
            if (raced != null) {
                // Cancel the unstarted lazy child so coroutineScope does not
                // wait on a coroutine that will never run.
                deferred.cancel()
                @Suppress("UNCHECKED_CAST")
                return@coroutineScope raced.await() as T
            }
            deferred.start()
            try {
                deferred.await()
            } finally {
                inFlight.remove(key, deferred)
            }
        }
    }

    /**
     * Executes the GraphQL POST with spacing, timeout, and bounded retries.
     * Returns the response body, or null when the request failed.
     */
    private suspend fun executeWithRetry(bodyJson: String, client: TavroHttp): String? {
        for (attempt in 1..MAX_ATTEMPTS) {
            throttle()
            val outcome = executeOnce(bodyJson, client)
            when {
                outcome is Attempt.Success -> return outcome.body
                outcome is Attempt.Retryable && attempt < MAX_ATTEMPTS -> {
                    delay(retryDelayMs(attempt, outcome.retryAfterSeconds))
                }
                else -> return null
            }
        }
        return null
    }

    private sealed interface Attempt {
        data class Success(val body: String) : Attempt
        data class Retryable(val retryAfterSeconds: Long?) : Attempt
        object Failed : Attempt
    }

    private suspend fun executeOnce(bodyJson: String, client: TavroHttp): Attempt {
        return try {
            // Fresh client per call would defeat pooling; the shared
            // metadata transport already has sane timeouts, and the
            // per-request cap bounds pathological stalls per attempt,
            // exactly as the old withTimeoutOrNull around execute() did.
            // A cap expiry surfaces from the seam as a sanitized
            // TavroHttpException (host only) and is retryable, matching
            // the old timeout-returns-null path.
            val response = clientForAniList(client).execute(
                TavroHttpRequest(
                    method = "POST",
                    url = ENDPOINT,
                    headers = mapOf(
                        "Content-Type" to "application/json",
                        "Accept" to "application/json",
                        "User-Agent" to USER_AGENT,
                    ),
                    body = bodyJson.encodeToByteArray(),
                    contentType = "application/json; charset=utf-8",
                    requestTimeoutMs = REQUEST_TIMEOUT_MS,
                ),
            )
            val respBody = response.bodyText()
            when {
                response.isSuccessful && respBody.isNotBlank() -> Attempt.Success(respBody)
                response.statusCode == 429 -> Attempt.Retryable(
                    response.header("Retry-After")?.toLongOrNull(),
                )
                response.statusCode in 500..599 -> Attempt.Retryable(null)
                else -> Attempt.Failed // 4xx (bad query etc.) — do not retry
            }
        } catch (e: CancellationException) {
            // The seam is cancellable (OkHttp execute() was not); never
            // convert cancellation into a retryable failure.
            throw e
        } catch (_: Exception) {
            // Transport failure: the seam's exception is already
            // sanitized (host only) and nothing here logs or surfaces
            // it — the caller gets stale cache or empty/null.
            Attempt.Retryable(null)
        }
    }

    private suspend fun throttle() {
        dispatchMutex.withLock {
            val now = System.currentTimeMillis()
            val wait = MIN_REQUEST_INTERVAL_MS - (now - lastRequestAtMs)
            if (wait > 0) {
                withTimeoutOrNull(wait) { kotlinx.coroutines.delay(wait) }
            }
            lastRequestAtMs = System.currentTimeMillis()
        }
    }

    /**
     * Transport precedence, preserving the pre-Wave-7 shape: the shared
     * injected transport wins (TavroApp sets it at startup, so the real
     * app path is exactly what it was); without injection the caller's
     * transport is used (early call / test runtime — the caller passes
     * the metadata seam, so no plain-client fallback exists any more).
     * `aniListTavroHttp()` is what TavroApp injects.
     */
    private fun clientForAniList(callerClient: TavroHttp): TavroHttp =
        sharedClient ?: callerClient

    @Volatile
    private var sharedClient: TavroHttp? = null

    /**
     * Injection point so tests/runtimes can supply the pooled metadata
     * transport. The type is the seam, never an OkHttp type.
     */
    fun setSharedClient(client: TavroHttp) {
        sharedClient = client
    }

    /** Test-only reset of singleton state (shared client, caches, throttle). */
    internal fun resetForTest() {
        sharedClient = null
        memoryCache.clear()
        inFlight.clear()
        diskDir = null
        lastRequestAtMs = 0L
    }

    private fun diskFile(key: String): File? {
        val dir = diskDir ?: return null
        val digest = MessageDigest.getInstance("SHA-1")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$digest.json")
    }

    private fun readDisk(key: String, maxAgeMs: Long): CachedEntry? {
        val file = diskFile(key) ?: return null
        if (!file.exists()) return null
        return try {
            val entry = json.decodeFromString(CachedEntry.serializer(), file.readText())
            val age = System.currentTimeMillis() - entry.savedAtMs
            if (age in 0 until maxAgeMs && entry.body.isNotBlank()) entry else null
        } catch (_: Exception) {
            null
        }
    }

    private fun writeDisk(key: String, entry: CachedEntry) {
        val file = diskFile(key) ?: return
        try {
            file.writeText(json.encodeToString(CachedEntry.serializer(), entry))
        } catch (_: Exception) {
            // Disk full / read-only — memory cache still serves this session.
        }
    }
}
