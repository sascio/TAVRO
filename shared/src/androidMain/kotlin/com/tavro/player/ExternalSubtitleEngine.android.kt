// Expert EG round32 (sascio): ExternalSubtitleEngine orchestration from app
// ExternalSubtitleEngine.kt (429L), androidMain actual, decisions delegated to
// common ExternalSubtitlePolicy. App singletons are NOT bound: DohDns OkHttp
// client, AddonRepository.getInstanceOrNull, TmdbBridge and
// SubDlClient.getInstance are still app/core-only, so each is a REQUIRED
// caller seam below (no defaults: a no-op bind would silently drop a source).
// Wiring round binds fetchText to the DoH client (app timeouts 8s connect /
// 12s read, non-2xx -> null), addons to the registry, TMDB/SubDL to their
// clients. Unwired, compile UNVERIFIED (CI gate lead).
package com.tavro.player

import android.util.Log
import com.tavro.core.addons.ManagedAddon
import com.tavro.core.addons.buildAddonResourceUrl
import com.tavro.core.model.SubtitleTrack
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

class ExternalSubtitleEngine(
    private val fetchText: suspend (url: String, headers: Map<String, String>) -> String?,
    private val enabledSubtitleAddons: (type: String, id: String) -> List<ManagedAddon>,
    private val resolveImdbViaTmdb: suspend (cleanTitle: String, isTv: Boolean) -> String?,
    private val searchSubDl: suspend (
        imdbId: String?,
        season: Int?,
        episode: Int?,
        type: String,
        language: String
    ) -> List<SubtitleTrack>
) {

    suspend fun searchSubtitles(
        title: String,
        season: Int? = null,
        episode: Int? = null,
        year: Int? = null,
        imdbId: String? = null,
        videoHash: String? = null,
        videoSize: Long? = null,
        filename: String? = null,
        preferredLanguage: String = "en"
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val normalizedPref = ExternalSubtitlePolicy.normalizePreferredLanguage(preferredLanguage)
        val results = mutableListOf<SubtitleTrack>()

        val resolvedImdb = resolveImdbId(title, imdbId, season, episode)

        if (!resolvedImdb.isNullOrBlank()) {
            results.addAll(
                queryInstalledSubtitleAddons(
                    imdbId = resolvedImdb,
                    season = season,
                    episode = episode,
                    videoHash = videoHash,
                    videoSize = videoSize,
                    filename = filename
                )
            )
        }

        if (ExternalSubtitlePolicy.needsFallback(results.size)) {
            try {
                results.addAll(queryOpenSubtitlesRest(title, season, episode, year, resolvedImdb))
            } catch (t: Throwable) {
                Log.d(TAG, "OpenSubtitles REST failed: ${t.message}")
            }
        }

        if (ExternalSubtitlePolicy.needsFallback(results.size)) {
            try {
                results.addAll(
                    searchSubDl(
                        resolvedImdb,
                        season,
                        episode,
                        if (season != null && episode != null) "tv" else "movie",
                        normalizedPref
                    )
                )
            } catch (t: Throwable) {
                Log.d(TAG, "SubDL search failed: ${t.message}")
            }
        }

        ExternalSubtitlePolicy.curate(results, normalizedPref)
    }

    private suspend fun queryInstalledSubtitleAddons(
        imdbId: String,
        season: Int?,
        episode: Int?,
        videoHash: String?,
        videoSize: Long?,
        filename: String?
    ): List<SubtitleTrack> = coroutineScope {
        val targetType = ExternalSubtitlePolicy.targetType(season, episode)
        val targetId = ExternalSubtitlePolicy.targetId(imdbId, season, episode)
        val activeAddons = enabledSubtitleAddons(targetType, targetId)
        if (activeAddons.isEmpty()) return@coroutineScope emptyList()

        val extraPathSegment = ExternalSubtitlePolicy.extraPathSegment(
            videoHash, videoSize, filename
        ) { URLEncoder.encode(it, "UTF-8") }

        val deferred = activeAddons.map { addon ->
            async(Dispatchers.IO) {
                try {
                    withTimeoutOrNull(8000L) {
                        val url = buildAddonResourceUrl(
                            manifestUrl = addon.manifestUrl,
                            resource = "subtitles",
                            type = targetType,
                            id = targetId,
                            extraPathSegment = extraPathSegment
                        )
                        val body = fetchText(url, BROWSER_HEADERS)
                            ?: return@withTimeoutOrNull emptyList<SubtitleTrack>()
                        val subsArray = JSONObject(body).optJSONArray("subtitles")
                            ?: return@withTimeoutOrNull emptyList<SubtitleTrack>()

                        val candidates = mutableListOf<Pair<String, String>>()
                        for (i in 0 until subsArray.length()) {
                            val obj = subsArray.optJSONObject(i) ?: continue
                            val subUrl = obj.optString("url").trim()
                            if (!ExternalSubtitlePolicy.isAdmissibleAddonSubtitleUrl(subUrl)) {
                                continue
                            }
                            val rawLang = ExternalSubtitlePolicy.pickRawLanguage(
                                listOf("lang", "language", "languageCode", "locale")
                                    .map { obj.optString(it) }
                            )
                            val langName = ExternalSubtitlePolicy.bcp47ToLanguageName(
                                ExternalSubtitlePolicy.iso6392ToBcp47(rawLang)
                            )
                            candidates.add(subUrl to langName)
                        }
                        ExternalSubtitlePolicy.capPerLanguage(candidates)
                    } ?: emptyList()
                } catch (t: Throwable) {
                    Log.d(TAG, "Subtitle addon query failed for ${addon.displayTitle}: ${t.message}")
                    emptyList()
                }
            }
        }

        deferred.awaitAll().flatten()
    }

    private suspend fun resolveImdbId(
        title: String,
        imdbId: String?,
        season: Int?,
        episode: Int?
    ): String? {
        ExternalSubtitlePolicy.directImdbId(title, imdbId)?.let { return it }

        val cleanTitle = ExternalSubtitlePolicy.cleanSearchTitle(title)
        if (cleanTitle.isBlank()) return null
        val isTv = season != null && episode != null

        try {
            val queryUrl = ExternalSubtitlePolicy.cinemetaSearchUrl(cleanTitle, season, episode) {
                URLEncoder.encode(it, "UTF-8")
            }
            val body = fetchText(queryUrl, BROWSER_HEADERS)
            if (body != null) {
                val metas = JSONObject(body).optJSONArray("metas")
                if (metas != null && metas.length() > 0) {
                    val found = metas.getJSONObject(0).optString("imdb_id")
                        .takeIf { it.startsWith("tt") }
                    if (found != null) return found
                }
            }
        } catch (_: Exception) {
        }

        try {
            val found = resolveImdbViaTmdb(cleanTitle, isTv)
            if (found != null) return found
        } catch (_: Exception) {
        }

        return null
    }

    private suspend fun queryOpenSubtitlesRest(
        title: String,
        season: Int?,
        episode: Int?,
        year: Int?,
        imdbId: String?
    ): List<SubtitleTrack> {
        val cleanTitle = ExternalSubtitlePolicy.cleanSearchTitle(title)
        val path = ExternalSubtitlePolicy.openSubtitlesPath(
            encodedQuery = URLEncoder.encode(cleanTitle, "UTF-8"),
            season = season,
            episode = episode,
            year = year,
            imdbId = imdbId
        )
        val body = fetchText(
            "https://rest.opensubtitles.org/search/$path",
            mapOf(
                "User-Agent" to "TemporaryUserAgent",
                "X-User-Agent" to "TemporaryUserAgent",
                "Accept" to "application/json"
            )
        ) ?: return emptyList()

        val array = JSONArray(body)
        val candidates = mutableListOf<Pair<String, String>>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val downloadLink = obj.optString("SubDownloadLink").trim()
            // App quirk kept: cap counts only admitted (http) links, and the
            // language falls back SubLanguageID -> LanguageName -> "English"
            // only via ifBlank on the first field.
            if (downloadLink.isBlank() || !downloadLink.startsWith("http")) continue
            val rawLang = obj.optString("SubLanguageID", "eng")
                .ifBlank { obj.optString("LanguageName", "English") }
            val language = ExternalSubtitlePolicy.bcp47ToLanguageName(
                ExternalSubtitlePolicy.iso6392ToBcp47(rawLang)
            )
            candidates.add(downloadLink to language)
        }
        return ExternalSubtitlePolicy.capPerLanguage(candidates)
    }

    private companion object {
        const val TAG = "ExternalSubtitleEngine"
        val BROWSER_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
            "Accept" to "application/json"
        )
    }
}
