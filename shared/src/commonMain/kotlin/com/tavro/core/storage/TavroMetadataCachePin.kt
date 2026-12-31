// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure metadata disk-cache layout pin (Storage Wave 13).
 *
 * Today the layout lives as literals inside three Android-side owners,
 * all rooted at the platform cache directory and initialised from one
 * startup site with the same cache root:
 *
 * - `TmdbBridge`: [TMDB_DIR] with catalog snapshots
 *   (`home_<presetId>.json`, [ANIME_RELATIVE_PATH],
 *   [PROGRESSIVE_RELATIVE_PATH], [TOP_TEN_RELATIVE_PATH]), the
 *   [IMDB_MAP_RELATIVE_PATH] and [LOGO_MAP_RELATIVE_PATH] maps, and
 *   per-item files under `details/`, `seasons/` and `search/`.
 * - `TmdbMediaExtrasClient`: [EXTRAS_DIR] inside [TMDB_DIR] (not a
 *   sibling root) with [PERSON_NAME_MAP_RELATIVE_PATH] and per-item
 *   files under `branding/`, `seasons/` and `persons/`.
 * - `AniListClient`: the separate [ANILIST_DIR] root, one
 *   `<sha1-of-key>.json` file per entry, no subdirectories.
 *
 * This is cache, not user data: losing it costs a refetch, never a
 * library. It is pinned anyway because the MVP browse/details/hero
 * path reads it disk-first, and the common storage slice must land
 * on exactly these relative paths, TTLs and caps or the iOS build
 * silently changes freshness, quota burn and stale-on-failure
 * behaviour. [ANILIST_DIR] is pinned as a known root in particular:
 * cache accounting today sizes and prunes [TMDB_DIR] but not
 * [ANILIST_DIR], and that gap must be closed deliberately at wiring
 * time, not rediscovered.
 *
 * Deliberately out of scope here, with their owners:
 *
 * - Snapshot decode/leniency and the model types inside the files
 *   stay with their current owners. This pin says where files are
 *   and how long they live, never how they parse.
 * - Cache budget, maintenance and prune policy above these per-dir
 *   caps (hard total versus per-subsystem caps, low-disk behaviour)
 *   is a product decision still open; the caps below are today's
 *   per-directory file counts only and do not settle it.
 * - Hashing stays platform-side for now: search files are named by
 *   SHA-256 of `"<schema>\n<normalizedQuery>"` ([SEARCH_CACHE_SCHEMA]
 *   is part of the filename contract, bumping it orphans old
 *   snapshots on purpose) and AniList files by SHA-1 of the cache
 *   key. This pin validates the resulting digest shape only; the
 *   digest itself is computed by the wiring slice, once, not copied
 *   per platform.
 *
 * Nothing is wired to this object yet: all three owners keep their
 * current literals and behaviour, zero change. Wiring replaces the
 * literals with these constants/functions in the storage slice.
 */
object TavroMetadataCachePin {

    const val TMDB_DIR: String = "tmdb_disk_cache"
    const val ANILIST_DIR: String = "anilist_cache"
    const val EXTRAS_DIR: String = "tmdb_disk_cache/extras"

    const val IMDB_MAP_RELATIVE_PATH: String = "tmdb_disk_cache/imdb_map.json"
    const val LOGO_MAP_RELATIVE_PATH: String = "tmdb_disk_cache/logo_map.json"
    const val ANIME_RELATIVE_PATH: String = "tmdb_disk_cache/anime.json"
    const val PROGRESSIVE_RELATIVE_PATH: String = "tmdb_disk_cache/progressive_global.json"
    const val TOP_TEN_RELATIVE_PATH: String = "tmdb_disk_cache/topten.json"
    const val PERSON_NAME_MAP_RELATIVE_PATH: String =
        "tmdb_disk_cache/extras/person_name_map.json"

    /** Every fixed relative path, catalog first, then maps. */
    val allFixedRelativePaths: List<String> = listOf(
        ANIME_RELATIVE_PATH,
        PROGRESSIVE_RELATIVE_PATH,
        TOP_TEN_RELATIVE_PATH,
        IMDB_MAP_RELATIVE_PATH,
        LOGO_MAP_RELATIVE_PATH,
        PERSON_NAME_MAP_RELATIVE_PATH,
    )

    /**
     * Per-directory roots under the cache root, extras nested inside
     * [TMDB_DIR]. Accounting that walks [TMDB_DIR] already covers
     * extras; [ANILIST_DIR] needs its own walk.
     */
    val allRoots: List<String> = listOf(TMDB_DIR, ANILIST_DIR)

    const val TEMP_SUFFIX: String = ".tmp"

    // TTLs, exactly as today. The same concept deliberately has
    // different values per owner (season snapshots live 3 days in
    // both TMDB owners; person data 14 days; AniList search 24h
    // against TMDB search 12h) — flattening them is a behaviour
    // change, not a cleanup.
    const val CATALOG_TTL_MS: Long = 6L * 60L * 60L * 1000L
    const val SEARCH_TTL_MS: Long = 12L * 60L * 60L * 1000L
    const val DETAILS_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L
    const val SEASON_TTL_MS: Long = 3L * 24L * 60L * 60L * 1000L
    const val LOGO_MAP_TTL_MS: Long = 14L * 24L * 60L * 60L * 1000L
    const val IMDB_MAP_TTL_MS: Long = 30L * 24L * 60L * 60L * 1000L
    const val BRANDING_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L
    const val PERSON_TTL_MS: Long = 14L * 24L * 60L * 60L * 1000L
    const val ANILIST_SEARCH_TTL_MS: Long = 24L * 60L * 60L * 1000L
    const val ANILIST_BY_ID_TTL_MS: Long = 7L * 24L * 60L * 60L * 1000L

    /** Static top-ten bundle freshness window, separate from its TTL. */
    const val STATIC_BUNDLE_MAX_AGE_MS: Long = 48L * 60L * 60L * 1000L
    const val STATIC_BUNDLE_FUTURE_SKEW_MS: Long = 24L * 60L * 60L * 1000L

    /** Mixed into every search snapshot filename; see class doc. */
    const val SEARCH_CACHE_SCHEMA: Int = 2

    // Per-directory file caps, exactly as today. AniList disk files
    // and the person-name map have no cap today; that absence is
    // pinned as [NO_FILE_CAP] so wiring cannot invent one silently.
    const val MAX_DETAILS_FILES: Int = 400
    const val MAX_SEASON_FILES: Int = 300
    const val MAX_SEARCH_FILES: Int = 150
    const val MAX_EXTRAS_FILES_PER_DIR: Int = 220
    const val MAX_LOGO_MAP_ENTRIES: Int = 2500
    const val NO_FILE_CAP: Int = -1

    /**
     * Prune overshoot, exactly as today: when a directory exceeds
     * its cap, oldest files go first and the delete count is the
     * overflow plus this headroom, so pruning does not run on every
     * write. The two owners use different headroom (32 versus 24);
     * pinned separately, not flattened.
     */
    const val TMDB_PRUNE_HEADROOM: Int = 32
    const val EXTRAS_PRUNE_HEADROOM: Int = 24

    /**
     * Write-shape asymmetry, pinned so it is not flattened silently:
     * TMDB and extras writes go through a `<name>.tmp` sibling plus
     * rename (falling back to a direct write when rename fails),
     * AniList writes the file directly. Making AniList atomic is
     * welcome, but as a deliberate change that updates this pin.
     */
    const val TMDB_WRITE_IS_ATOMIC: Boolean = true
    const val EXTRAS_WRITE_IS_ATOMIC: Boolean = true
    const val ANILIST_WRITE_IS_ATOMIC: Boolean = false

    /** `tmdb_disk_cache/home_<presetId>.json` — one file per region preset. */
    fun homeCatalogRelativePath(presetId: String): String {
        require(presetId.isNotEmpty() && presetId.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }) {
            "Invalid region preset id for cache path: $presetId"
        }
        return "$TMDB_DIR/home_$presetId.json"
    }

    /** `tmdb_disk_cache/details/<movie|tv>_<id>.json`. */
    fun detailsRelativePath(endpoint: String, numericId: String): String {
        require(endpoint == "movie" || endpoint == "tv") {
            "Invalid details endpoint for cache path: $endpoint"
        }
        val safeId = sanitizeFileToken(numericId)
        require(safeId.isNotBlank()) { "Blank details id for cache path" }
        return "$TMDB_DIR/details/${endpoint}_$safeId.json"
    }

    /** `tmdb_disk_cache/seasons/<id>_s<season>.json`. */
    fun seasonRelativePath(tmdbId: String, seasonNumber: Int): String {
        val safeId = sanitizeFileToken(tmdbId)
        require(safeId.isNotBlank()) { "Blank season id for cache path" }
        require(seasonNumber > 0) { "Invalid season number for cache path: $seasonNumber" }
        return "$TMDB_DIR/seasons/${safeId}_s$seasonNumber.json"
    }

    /** `tmdb_disk_cache/search/<sha256-hex>.json`. */
    fun searchRelativePath(sha256HexDigest: String): String {
        requireHexDigest(sha256HexDigest, 64, "search")
        return "$TMDB_DIR/search/$sha256HexDigest.json"
    }

    /** `tmdb_disk_cache/extras/branding/<key>.json`. */
    fun brandingRelativePath(key: String): String =
        "$EXTRAS_DIR/branding/${sanitizeFileToken(key)}.json"

    /** `tmdb_disk_cache/extras/seasons/<key>.json`. */
    fun seasonExtrasRelativePath(key: String): String =
        "$EXTRAS_DIR/seasons/${sanitizeFileToken(key)}.json"

    /** `tmdb_disk_cache/extras/persons/<personId>.json`. */
    fun personRelativePath(personId: String): String =
        "$EXTRAS_DIR/persons/${sanitizeFileToken(personId)}.json"

    /** `anilist_cache/<sha1-hex>.json` — flat, no subdirectories. */
    fun anilistRelativePath(sha1HexDigest: String): String {
        requireHexDigest(sha1HexDigest, 40, "AniList")
        return "$ANILIST_DIR/$sha1HexDigest.json"
    }

    /**
     * File-token sanitisation, exactly as both TMDB owners do it
     * today (two identical copies; wiring keeps one): every
     * character outside `[A-Za-z0-9._-]` becomes `_`, nothing is
     * trimmed or case-folded. The result is always a single segment
     * because `/` and `\` cannot survive it.
     */
    fun sanitizeFileToken(raw: String): String =
        raw.map { if (it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' || it == '-') it else '_' }
            .joinToString("")

    /**
     * Freshness for per-item snapshots (details, seasons, search,
     * AniList disk): age must be in `0 until ttl`. A future
     * `savedAtMs` is stale here. [Long.MAX_VALUE] as [ttlMs] is the
     * stale-on-failure read: any past snapshot qualifies.
     */
    fun isItemFresh(savedAtMs: Long, nowMs: Long, ttlMs: Long): Boolean =
        (nowMs - savedAtMs) in 0 until ttlMs

    /**
     * Freshness for whole-file snapshots and maps (catalog, top-ten,
     * imdb/logo/person-name maps, extras items): `now - savedAt < ttl`
     * with no lower bound, so a future `savedAtMs` still counts as
     * fresh. This asymmetry against [isItemFresh] is today's
     * behaviour in both owners, pinned so wiring does not flatten
     * it silently in either direction.
     */
    fun isSnapshotFresh(savedAtMs: Long, nowMs: Long, ttlMs: Long): Boolean =
        nowMs - savedAtMs < ttlMs

    /** Static bundle generated-at window: 24h future skew to 48h old. */
    fun isStaticBundleFresh(generatedAtMs: Long, nowMs: Long): Boolean =
        (nowMs - generatedAtMs) in -STATIC_BUNDLE_FUTURE_SKEW_MS..STATIC_BUNDLE_MAX_AGE_MS

    /**
     * How many oldest files a prune deletes: zero at or under the
     * cap, otherwise overflow plus [headroom], never more than the
     * directory holds. Temp siblings are excluded from [fileCount]
     * by the caller, as today.
     */
    fun pruneDeleteCount(fileCount: Int, maxFiles: Int, headroom: Int): Int {
        require(fileCount >= 0 && maxFiles > 0 && headroom >= 0) {
            "Invalid prune inputs: count=$fileCount max=$maxFiles headroom=$headroom"
        }
        if (fileCount <= maxFiles) return 0
        return (fileCount - maxFiles + headroom).coerceAtMost(fileCount)
    }

    /** Atomic-write sibling: `<relativePath>.tmp`, same directory. */
    fun tempSiblingRelativePath(relativePath: String): String {
        requireRelativePath(relativePath)
        return "$relativePath$TEMP_SUFFIX"
    }

    /**
     * Absolute pinned path under [baseDirectory] (Android `cacheDir`
     * or the iOS caches directory). The base is platform-supplied
     * and trusted; only its trailing separators are normalised.
     */
    fun under(baseDirectory: String, relativePath: String): String {
        require(baseDirectory.isNotBlank()) { "Cache base directory must not be blank" }
        requireRelativePath(relativePath)
        return "${baseDirectory.trimEnd('/')}/$relativePath"
    }

    private fun requireHexDigest(digest: String, length: Int, what: String) {
        require(digest.length == length && digest.all { it in '0'..'9' || it in 'a'..'f' }) {
            "Invalid $what cache digest: $digest"
        }
    }

    private fun requireRelativePath(relativePath: String) {
        require(relativePath.isNotBlank()) { "Cache relative path must not be blank" }
        relativePath.split('/').forEach { segment ->
            require(
                segment.isNotBlank() &&
                    segment == segment.trim() &&
                    segment != "." &&
                    segment != ".." &&
                    segment.none { it == '\\' || it == ':' || it == '\u0000' },
            ) { "Invalid cache path segment: $segment" }
        }
    }
}
