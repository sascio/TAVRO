// CI round21 (sascio): :core main CatalogMetadataMediator @cadcc6e ported to
// commonMain with caller-resolved seams, unwired, no secret bind.
// Compile UNVERIFIED; exact-head CI is the gate.
// fix-90b-ui (sascio, head 90baecc): Dispatchers.IO in commonMain is the
// kotlinx.coroutines.IO extension property; without that import it resolves
// to the internal common member and does not compile (same shape as
// TavroDatabaseBuilder).
//
// Deltas vs the shipped original (behaviour otherwise identical):
// - java.net.URLEncoder.encode(x,"UTF-8").replace("+","%20") ->
//   encodeFormComponent(x) (landed FormEncoding, CE): same literal set
//   (alphanumerics + `-._*`), space -> %20, everything else UTF-8 %XX.
// - Locale.US lowercase -> common lowercase() (ids/tags/genres are ASCII
//   in every shipped path; title normalisation regexes copied verbatim).
// - synchronized blocks -> TavroLock.withLock (ReentrantLock /
//   NSRecursiveLock actuals, same reentrancy); AtomicInteger/AtomicLong
//   and @Volatile -> plain vars, circuit state guarded by its own lock.
// - Access-order LinkedHashMap LRU -> BoundedLruCache below (common
//   LinkedHashMap is insertion-order only; get() re-inserts to refresh
//   when accessOrder is set, eldest evicted past the same caps).
// - System.currentTimeMillis() -> [nowMsProvider] seam. Default is 0L
//   (repo convention: caller sets the clock); wiring MUST assign a real
//   clock before use or TTL/backoff stay frozen. Nothing assigns it yet.
// - TmdbBridge.recordIdMapping -> [onIdMapping] seam, default null =
//   never fires (secret-adjacent client stays unbound, CE convention).
// - normalizeSearchTitle copied private (ProviderRepository original is
//   internal to :core main and has not moved; delete this copy when it does).
package com.tavro.core.addons

import com.tavro.core.model.CatalogRow
import com.tavro.core.model.ContentRegionPreset
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.network.encodeFormComponent
import com.tavro.core.platform.TavroLock
import com.tavro.core.platform.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

data class AddonHttpResult(
    val statusCode: Int,
    val body: String
)

data class PrimaryAddonSearchResult(
    val items: List<MediaItem>,
    val succeeded: Boolean
)

/**
 * Single gateway mediating catalog search, metadata enrichment, free related picks,
 * and locale/region configuration between app repositories and catalog addons.
 */
object CatalogMetadataMediator {

    private const val NUVIO_HOST = "catalog.nuvio.tv"
    private const val NUVIO_BASE_URL = "https://catalog.nuvio.tv"
    private const val PRIMARY_SEARCH_TIMEOUT_MS = 5_800L
    private const val PRIMARY_META_TIMEOUT_MS = 6_500L
    private const val PRIMARY_BACKOFF_MS = 3L * 60L * 1000L
    private const val META_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_META_CACHE_ENTRIES = 140
    private const val MAX_RELATED_POOL_SIZE = 1_200

    private data class CachedMetaEntry(
        val timestampMs: Long,
        val detail: MediaDetail
    )

    private data class ScoredRelatedCandidate(
        val item: MediaItem,
        val genreOverlap: Int,
        val ratingValue: Double,
        val yearValue: Int
    )

    var activeLanguageTag: String = "en-US"

    var activeRegionCode: String = "US"

    /**
     * Clock seam replacing `System.currentTimeMillis()`. Default 0L keeps
     * the unwired mediator deterministic; the wiring slice must assign a
     * real clock (Android/JVM `System::currentTimeMillis`, iOS NSDate)
     * before any search/meta call, or cache TTL and circuit backoff
     * never advance.
     */
    var nowMsProvider: () -> Long = { 0L }

    /**
     * Id-mapping side effect seam replacing the shipped
     * `TmdbBridge.recordIdMapping` call. Null (default) = never fires;
     * a caller that owns the TMDB bridge assigns it at wiring time.
     */
    var onIdMapping: ((tmdbId: String, imdbId: String, isTv: Boolean) -> Unit)? = null

    private val circuitLock = TavroLock()
    private var consecutiveFailures = 0
    private var primaryBackoffUntilMs = 0L

    private val metaCacheLock = TavroLock()
    private val metaCache = BoundedLruCache<String, CachedMetaEntry>(
        maxEntries = MAX_META_CACHE_ENTRIES,
        accessOrder = true
    )

    private val relatedPoolLock = TavroLock()
    private val relatedPool = BoundedLruCache<String, MediaItem>(
        maxEntries = MAX_RELATED_POOL_SIZE,
        accessOrder = false
    )

    private val logoCacheLock = TavroLock()
    private val logoCache = BoundedLruCache<String, String>(
        maxEntries = MAX_RELATED_POOL_SIZE,
        accessOrder = true
    )

    /**
     * Returns an immediately available cached logo URL from in-memory metadata or catalog pools
     * without touching the network or Cloudflare Workers.
     */
    fun getCachedLogoUrl(rawId: String): String? {
        val cleanId = normalizeMediaIdForCache(rawId)
        if (cleanId.isBlank()) return null

        val nowMs = nowMsProvider()
        val metaLogo = metaCacheLock.withLock {
            var found: String? = null
            for (typeSegment in arrayOf("movie", "series")) {
                val key = "$activeLanguageTag:$activeRegionCode:$typeSegment:$cleanId"
                val cached = metaCache[key]
                if (cached != null) {
                    if (nowMs - cached.timestampMs <= META_CACHE_TTL_MS) {
                        val logo = cached.detail.logoUrl
                        if (!logo.isNullOrBlank()) {
                            found = logo
                            break
                        }
                    } else {
                        metaCache.remove(key)
                    }
                }
            }
            found
        }
        if (metaLogo != null) return metaLogo

        val normLower = cleanId.lowercase()
        val cachedLogo = logoCacheLock.withLock { logoCache[normLower] }
        if (!cachedLogo.isNullOrBlank()) return cachedLogo

        return relatedPoolLock.withLock {
            var found: String? = null
            for (type in arrayOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME)) {
                val poolLogo = relatedPool["${type.name}|$normLower"]?.logoUrl
                if (!poolLogo.isNullOrBlank()) {
                    found = poolLogo
                    break
                }
            }
            found
        }
    }

    fun updateLocaleAndRegion(
        appLanguageTag: String,
        regionPresets: List<ContentRegionPreset>
    ) {
        activeLanguageTag = mapAppLanguageToNuvioTag(appLanguageTag)
        val primaryPreset = regionPresets.firstOrNull() ?: ContentRegionPreset.GLOBAL
        activeRegionCode = mapPresetToIsoRegion(primaryPreset)
    }

    fun isPrimaryCircuitOpen(nowMs: Long = nowMsProvider()): Boolean =
        circuitLock.withLock { nowMs < primaryBackoffUntilMs }

    fun resolvePrimaryCatalogBaseUrl(enabledAddons: List<ManagedAddon>): String {
        val activeAddons = enabledAddons.filter { it.enabled }
        val nuvioAddon = activeAddons.firstOrNull { addon ->
            addon.manifestUrl.contains(NUVIO_HOST, ignoreCase = true)
        }
        if (nuvioAddon != null) {
            val bareCheck = nuvioAddon.manifestUrl.substringBefore("?").trim().removeSuffix("/")
            val isBareNuvio = bareCheck.equals("$NUVIO_BASE_URL/manifest.json", ignoreCase = true) ||
                bareCheck.equals("http://$NUVIO_HOST/manifest.json", ignoreCase = true) ||
                bareCheck.equals(NUVIO_BASE_URL, ignoreCase = true) ||
                bareCheck.equals("http://$NUVIO_HOST", ignoreCase = true)
            if (!isBareNuvio) {
                return addonTransportBaseUrl(nuvioAddon.manifestUrl).trimEnd('/')
            }
        } else {
            val customPrimary = activeAddons.firstOrNull { addon ->
                val manifest = addon.manifest ?: return@firstOrNull false
                !addon.manifestUrl.contains(NUVIO_HOST, ignoreCase = true) &&
                    manifest.catalogs.any { cat -> cat.extra.any { it.name.equals("search", ignoreCase = true) } } &&
                    manifest.supportsResource("meta", "movie", "") &&
                    manifest.supportsResource("meta", "series", "")
            }
            if (customPrimary != null) {
                return addonTransportBaseUrl(customPrimary.manifestUrl).trimEnd('/')
            }
        }

        val lang = activeLanguageTag
        val region = activeRegionCode
        if (lang != "en-US" || region != "US") {
            val configJson = """{"language":"$lang","region":"$region"}"""
            val encoded = encodeFormComponent(configJson)
            return "$NUVIO_BASE_URL/$encoded"
        }
        return NUVIO_BASE_URL
    }

    suspend fun searchPrimaryAddon(
        query: String,
        enabledAddons: List<ManagedAddon>,
        httpGet: suspend (String) -> AddonHttpResult
    ): PrimaryAddonSearchResult {
        val clean = query.trim()
        if (clean.isBlank() || isPrimaryCircuitOpen()) {
            return PrimaryAddonSearchResult(emptyList(), succeeded = false)
        }

        val baseUrl = resolvePrimaryCatalogBaseUrl(enabledAddons).trimEnd('/')
        val (addonName, movieCatId, seriesCatId) = resolvePrimaryAddonMetaDescriptor(enabledAddons, baseUrl)
        val encodedQuery = encodeFormComponent(clean)

        val movieUrl = "$baseUrl/catalog/movie/${movieCatId.encodeAddonPathSegment()}/search=$encodedQuery.json"
        val seriesUrl = "$baseUrl/catalog/series/${seriesCatId.encodeAddonPathSegment()}/search=$encodedQuery.json"

        val (movieOutcome, seriesOutcome) = coroutineScope {
            val movieDeferred = async(Dispatchers.IO) { safeHttpGet(movieUrl, httpGet, PRIMARY_SEARCH_TIMEOUT_MS) }
            val seriesDeferred = async(Dispatchers.IO) { safeHttpGet(seriesUrl, httpGet, PRIMARY_SEARCH_TIMEOUT_MS) }
            movieDeferred.await() to seriesDeferred.await()
        }

        val movieOk = movieOutcome.statusCode in 200..299 && movieOutcome.body.isNotBlank()
        val seriesOk = seriesOutcome.statusCode in 200..299 && seriesOutcome.body.isNotBlank()
        val any2xx = movieOutcome.statusCode in 200..299 || seriesOutcome.statusCode in 200..299

        recordCombinedSearchOutcome(any2xx, movieOutcome.statusCode, seriesOutcome.statusCode)

        val movieItems = if (movieOk) {
            HomeCatalogParser.parseCatalog(movieOutcome.body, addonName = addonName, maxItems = 25)
        } else emptyList()
        val seriesItems = if (seriesOk) {
            HomeCatalogParser.parseCatalog(seriesOutcome.body, addonName = addonName, maxItems = 25)
        } else emptyList()

        return PrimaryAddonSearchResult(
            items = interleaveItems(movieItems, seriesItems),
            succeeded = any2xx
        )
    }

    suspend fun fetchPrimaryAddonMeta(
        baseId: String,
        isTv: Boolean,
        enabledAddons: List<ManagedAddon>,
        httpGet: suspend (String) -> AddonHttpResult
    ): MediaDetail? {
        val cleanBaseId = baseId.trim()
            .removePrefix("tmdb:")
            .removePrefix("tmdb/")
            .substringBefore(':')
            .trim()
        if (cleanBaseId.isBlank()) return null

        val typeSegment = if (isTv) "series" else "movie"
        val cacheKey = "$activeLanguageTag:$activeRegionCode:$typeSegment:$cleanBaseId"
        val nowMs = nowMsProvider()
        val cachedDetail = metaCacheLock.withLock {
            val cached = metaCache[cacheKey]
            when {
                cached == null -> null
                nowMs - cached.timestampMs <= META_CACHE_TTL_MS -> cached.detail
                else -> {
                    metaCache.remove(cacheKey)
                    null
                }
            }
        }
        if (cachedDetail != null) return cachedDetail

        if (isPrimaryCircuitOpen(nowMs)) return null

        val metaId = when {
            cleanBaseId.startsWith("tt", ignoreCase = true) -> cleanBaseId
            cleanBaseId.all { it.isDigit() } -> "tmdb:$cleanBaseId"
            else -> return null
        }

        val baseUrl = resolvePrimaryCatalogBaseUrl(enabledAddons).trimEnd('/')
        val addonName = resolvePrimaryAddonMetaDescriptor(enabledAddons, baseUrl).first
        val metaUrl = "$baseUrl/meta/$typeSegment/${metaId.encodeAddonPathSegment()}.json"

        val response = safeHttpGet(metaUrl, httpGet, PRIMARY_META_TIMEOUT_MS)
        recordSingleOutcome(response.statusCode)

        if (response.statusCode !in 200..299 || response.body.isBlank()) return null

        val parsed = AddonMetaParser.parseMeta(
            payload = response.body,
            addonName = addonName
        ) ?: return null

        if (parsed.title.isBlank()) return null
        if (parsed.posterUrl.isNullOrBlank() && parsed.backdropUrl.isNullOrBlank()) return null
        if (isTv && parsed.episodes.isEmpty()) return null

        val resolvedImdbId = parsed.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: parsed.id.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: cleanBaseId.takeIf { it.startsWith("tt", ignoreCase = true) }

        val preservedId = if (cleanBaseId.all { it.isDigit() }) {
            cleanBaseId
        } else {
            parsed.id.ifBlank { cleanBaseId }
        }

        var detail = parsed.copy(
            id = preservedId,
            imdbId = resolvedImdbId
        )

        if (detail.recommendations.isEmpty()) {
            detail = detail.copy(
                recommendations = buildLocalRelatedItems(detail, limit = 12)
            )
        }

        metaCacheLock.withLock {
            metaCache[cacheKey] = CachedMetaEntry(
                timestampMs = nowMsProvider(),
                detail = detail
            )
        }
        if (cleanBaseId.all { it.isDigit() } && !resolvedImdbId.isNullOrBlank()) {
            val callback = onIdMapping
            if (callback != null) {
                runCatching {
                    callback(cleanBaseId, resolvedImdbId, isTv)
                }
            }
        }

        val detailLogo = detail.logoUrl
        if (!detailLogo.isNullOrBlank()) {
            recordLogoUrl(cleanBaseId, detailLogo)
            recordLogoUrl(detail.id, detailLogo)
            detail.imdbId?.let { recordLogoUrl(it, detailLogo) }
        }
        return detail
    }

    fun registerCatalogItems(rows: List<CatalogRow>) {
        if (rows.isEmpty()) return
        val logosToRecord = mutableListOf<Pair<String, String>>()
        relatedPoolLock.withLock {
            for (row in rows) {
                for (item in row.items) {
                    putItemIntoPoolLocked(item)
                    val logo = item.logoUrl
                    if (!logo.isNullOrBlank()) {
                        logosToRecord.add(item.id to logo)
                    }
                }
            }
        }
        recordLogoUrls(logosToRecord)
    }

    fun registerMediaItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val logosToRecord = mutableListOf<Pair<String, String>>()
        relatedPoolLock.withLock {
            for (item in items) {
                putItemIntoPoolLocked(item)
                val logo = item.logoUrl
                if (!logo.isNullOrBlank()) {
                    logosToRecord.add(item.id to logo)
                }
            }
        }
        recordLogoUrls(logosToRecord)
    }

    fun buildLocalRelatedItems(detail: MediaDetail, limit: Int = 12): List<MediaItem> {
        if (limit <= 0) return emptyList()
        val snapshot = relatedPoolLock.withLock {
            relatedPool.valuesSnapshot()
        }
        if (snapshot.isEmpty()) return emptyList()

        val cleanDetailId = detail.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase()
        val cleanImdb = detail.imdbId?.trim()?.lowercase()
        val normDetailTitle = normalizeSearchTitle(detail.title)
        val detailGenres = detail.genres
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()

        val seenTitleYears = mutableSetOf<String>()
        val candidates = mutableListOf<ScoredRelatedCandidate>()

        for (item in snapshot) {
            if (!isCompatibleMediaType(detail.type, item.type)) continue

            val normItemId = item.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase()
            if (normItemId == cleanDetailId) continue
            if (cleanImdb != null && normItemId == cleanImdb) continue

            val normTitle = normalizeSearchTitle(item.title)
            if (normTitle.isBlank() || normTitle == normDetailTitle) continue

            val dedupKey = "${item.type.name}|$normTitle|${item.year ?: 0}"
            if (!seenTitleYears.add(dedupKey)) continue

            val itemGenres = item.genres.map { it.trim().lowercase() }.filter { it.isNotBlank() }
            val overlap = if (detailGenres.isEmpty() || itemGenres.isEmpty()) {
                0
            } else {
                itemGenres.count { it in detailGenres }
            }
            val ratingNum = item.rating?.toDoubleOrNull() ?: 0.0
            val yearNum = item.year ?: 0

            candidates.add(
                ScoredRelatedCandidate(
                    item = item,
                    genreOverlap = overlap,
                    ratingValue = ratingNum,
                    yearValue = yearNum
                )
            )
        }

        return candidates
            .sortedWith(
                compareByDescending<ScoredRelatedCandidate> { it.genreOverlap }
                    .thenByDescending { it.ratingValue }
                    .thenByDescending { it.yearValue }
            )
            .take(limit)
            .map { it.item }
    }

    fun resetStateForTesting() {
        circuitLock.withLock {
            consecutiveFailures = 0
            primaryBackoffUntilMs = 0L
        }
        activeLanguageTag = "en-US"
        activeRegionCode = "US"
        nowMsProvider = { 0L }
        onIdMapping = null
        metaCacheLock.withLock {
            metaCache.clear()
        }
        relatedPoolLock.withLock {
            relatedPool.clear()
        }
        logoCacheLock.withLock {
            logoCache.clear()
        }
    }

    private fun normalizeMediaIdForCache(rawId: String): String = rawId
        .trim()
        .removePrefix("tmdb:")
        .removePrefix("tmdb/")
        .removePrefix("imdb:")
        .substringBefore(':')
        .trim()

    private fun recordLogoUrl(rawId: String, logoUrl: String) {
        val clean = normalizeMediaIdForCache(rawId).lowercase()
        if (clean.isBlank() || logoUrl.isBlank()) return
        logoCacheLock.withLock {
            logoCache[clean] = logoUrl
        }
    }

    private fun recordLogoUrls(pairs: List<Pair<String, String>>) {
        if (pairs.isEmpty()) return
        logoCacheLock.withLock {
            for ((rawId, logoUrl) in pairs) {
                val clean = normalizeMediaIdForCache(rawId).lowercase()
                if (clean.isNotBlank() && logoUrl.isNotBlank()) {
                    logoCache[clean] = logoUrl
                }
            }
        }
    }

    private fun putItemIntoPoolLocked(item: MediaItem) {
        if (item.type == MediaType.LIVE_TV) return
        if (item.id.isBlank() || item.title.isBlank()) return
        if (item.posterUrl.isNullOrBlank() && item.backdropUrl.isNullOrBlank()) return

        val normId = item.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase()
        val key = "${item.type.name}|$normId"
        val existing = relatedPool[key]
        relatedPool[key] = if (existing == null) {
            item
        } else {
            existing.withEnrichment(
                logoUrl = existing.logoUrl ?: item.logoUrl,
                backdropUrl = existing.backdropUrl ?: item.backdropUrl,
                posterUrl = existing.posterUrl ?: item.posterUrl,
                rating = existing.rating ?: item.rating,
                year = existing.year ?: item.year,
                contentRating = existing.contentRating ?: item.contentRating,
                genres = if (existing.genres.size >= item.genres.size) existing.genres else item.genres
            )
        }
    }

    private suspend fun safeHttpGet(
        url: String,
        httpGet: suspend (String) -> AddonHttpResult,
        timeoutMs: Long = PRIMARY_META_TIMEOUT_MS
    ): AddonHttpResult {
        return try {
            withTimeoutOrNull(timeoutMs) {
                httpGet(url)
            } ?: AddonHttpResult(statusCode = 0, body = "")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            AddonHttpResult(statusCode = 0, body = "")
        }
    }

    private fun recordSingleOutcome(statusCode: Int) {
        circuitLock.withLock {
            when {
                statusCode in 200..299 -> {
                    consecutiveFailures = 0
                    primaryBackoffUntilMs = 0L
                }
                isImmediateTripStatus(statusCode) -> {
                    primaryBackoffUntilMs = nowMsProvider() + PRIMARY_BACKOFF_MS
                }
                statusCode == 404 -> Unit
                else -> {
                    consecutiveFailures++
                    if (consecutiveFailures >= 3) {
                        primaryBackoffUntilMs = nowMsProvider() + PRIMARY_BACKOFF_MS
                    }
                }
            }
        }
    }

    private fun recordCombinedSearchOutcome(
        any2xx: Boolean,
        movieStatus: Int,
        seriesStatus: Int
    ) {
        circuitLock.withLock {
            when {
                any2xx -> {
                    consecutiveFailures = 0
                    primaryBackoffUntilMs = 0L
                }
                isImmediateTripStatus(movieStatus) || isImmediateTripStatus(seriesStatus) -> {
                    primaryBackoffUntilMs = nowMsProvider() + PRIMARY_BACKOFF_MS
                }
                movieStatus == 404 && seriesStatus == 404 -> Unit
                else -> {
                    consecutiveFailures++
                    if (consecutiveFailures >= 3) {
                        primaryBackoffUntilMs = nowMsProvider() + PRIMARY_BACKOFF_MS
                    }
                }
            }
        }
    }

    private fun isImmediateTripStatus(statusCode: Int): Boolean =
        statusCode == 403 || statusCode == 429 || statusCode in 500..599

    private fun resolvePrimaryAddonMetaDescriptor(
        enabledAddons: List<ManagedAddon>,
        resolvedBaseUrl: String
    ): Triple<String, String, String> {
        if (!resolvedBaseUrl.contains(NUVIO_HOST, ignoreCase = true)) {
            val matched = enabledAddons.firstOrNull { addon ->
                addon.enabled && addonTransportBaseUrl(addon.manifestUrl).trimEnd('/').equals(resolvedBaseUrl, ignoreCase = true)
            }
            val manifest = matched?.manifest
            if (manifest != null) {
                val movieCat = manifest.catalogs.firstOrNull { cat ->
                    cat.type.equals("movie", ignoreCase = true) &&
                        cat.extra.any { it.name.equals("search", ignoreCase = true) }
                }?.id ?: "popular-movies"
                val seriesCat = manifest.catalogs.firstOrNull { cat ->
                    (cat.type.equals("series", ignoreCase = true) || cat.type.equals("tv", ignoreCase = true)) &&
                        cat.extra.any { it.name.equals("search", ignoreCase = true) }
                }?.id ?: "popular-series"
                return Triple(matched.displayTitle, movieCat, seriesCat)
            }
        }
        return Triple("Nuvio Catalog", "popular-movies", "popular-series")
    }

    private fun interleaveItems(first: List<MediaItem>, second: List<MediaItem>): List<MediaItem> {
        if (first.isEmpty()) return second
        if (second.isEmpty()) return first
        val maxLen = maxOf(first.size, second.size)
        val merged = mutableListOf<MediaItem>()
        for (i in 0 until maxLen) {
            if (i < first.size) merged.add(first[i])
            if (i < second.size) merged.add(second[i])
        }
        return merged
    }

    private fun isCompatibleMediaType(targetType: MediaType, candidateType: MediaType): Boolean =
        when (targetType) {
            MediaType.MOVIE -> candidateType == MediaType.MOVIE
            MediaType.TV_SERIES, MediaType.ANIME ->
                candidateType == MediaType.TV_SERIES || candidateType == MediaType.ANIME
            MediaType.LIVE_TV -> candidateType == MediaType.LIVE_TV
        }

    private fun mapAppLanguageToNuvioTag(rawTag: String): String {
        val clean = rawTag.trim().replace('_', '-').lowercase()
        return when {
            clean == "hi" || clean.startsWith("hi-") -> "hi-IN"
            clean == "es" || clean.startsWith("es-") -> "es-ES"
            clean == "pt" || clean == "pt-br" || clean.startsWith("pt-") -> "pt-BR"
            clean == "ar" || clean.startsWith("ar-") -> "ar-SA"
            clean == "fr" || clean.startsWith("fr-") -> "fr-FR"
            clean == "id" || clean == "in" || clean.startsWith("id-") || clean.startsWith("in-") -> "id-ID"
            clean == "tr" || clean.startsWith("tr-") -> "tr-TR"
            else -> "en-US"
        }
    }

    private fun mapPresetToIsoRegion(preset: ContentRegionPreset): String = when (preset) {
        ContentRegionPreset.INDIA_ALL,
        ContentRegionPreset.NORTH_INDIA_HINDI,
        ContentRegionPreset.SOUTH_INDIA_ALL,
        ContentRegionPreset.SOUTH_INDIA_TELUGU,
        ContentRegionPreset.SOUTH_INDIA_TAMIL,
        ContentRegionPreset.SOUTH_INDIA_MALAYALAM,
        ContentRegionPreset.SOUTH_INDIA_KANNADA -> "IN"
        ContentRegionPreset.UNITED_STATES -> "US"
        ContentRegionPreset.UNITED_KINGDOM -> "GB"
        ContentRegionPreset.SOUTH_KOREA -> "KR"
        ContentRegionPreset.JAPAN -> "JP"
        ContentRegionPreset.BRAZIL -> "BR"
        ContentRegionPreset.SPAIN -> "ES"
        ContentRegionPreset.SPANISH_LATAM -> "MX"
        ContentRegionPreset.FRANCE -> "FR"
        ContentRegionPreset.GERMANY -> "DE"
        ContentRegionPreset.ITALY -> "IT"
        ContentRegionPreset.NORDIC -> "SE"
        ContentRegionPreset.TURKEY -> "TR"
        ContentRegionPreset.ARABIC_MENA -> "EG"
        ContentRegionPreset.CHINESE -> "CN"
        ContentRegionPreset.THAILAND -> "TH"
        ContentRegionPreset.INDONESIA -> "ID"
        ContentRegionPreset.GLOBAL -> "US"
    }

    private val normalizeTitlePunctRegex = Regex("""[:'’\-.,!?/]+""") // shipped: [:'\u2019\-.,!?/]+
    private val multiSpaceRegex = Regex("""\s+""")

    /** Verbatim copy of ProviderRepository.normalizeSearchTitle (Locale.US dropped). */
    private fun normalizeSearchTitle(title: String): String = title
        .lowercase()
        .replace(normalizeTitlePunctRegex, " ")
        .replace(multiSpaceRegex, " ")
        .trim()
}

/**
 * Bounded map with the shipped `LinkedHashMap(cap, 0.75f, accessOrder)` +
 * `removeEldestEntry { size > max }` semantics. Common LinkedHashMap keeps
 * insertion order only, so access-order refresh is done by re-inserting on
 * [get]. Not thread-safe by itself: every mediator access holds a TavroLock,
 * exactly as the shipped code held its synchronized blocks.
 */
private class BoundedLruCache<K, V>(
    private val maxEntries: Int,
    private val accessOrder: Boolean
) {
    private val entries = LinkedHashMap<K, V>()

    operator fun get(key: K): V? {
        val value = entries[key] ?: return null
        if (accessOrder) {
            entries.remove(key)
            entries[key] = value
        }
        return value
    }

    operator fun set(key: K, value: V) {
        // Java access-order/insertion-order maps keep the original position
        // on re-put of an existing key in insertion-order mode, and move it
        // to the tail in access-order mode.
        if (accessOrder) {
            entries.remove(key)
        }
        entries[key] = value
        while (entries.size > maxEntries) {
            val eldest = entries.keys.firstOrNull() ?: break
            entries.remove(eldest)
        }
    }

    fun remove(key: K) {
        entries.remove(key)
    }

    fun clear() {
        entries.clear()
    }

    fun valuesSnapshot(): List<V> = entries.values.toList()
}
