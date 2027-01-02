package com.tavro.core.dsl

import com.tavro.core.model.AudioReleaseType
import com.tavro.core.model.AudioTrackDescriptor
import com.tavro.core.model.CastMember
import com.tavro.core.model.CatalogRow
import com.tavro.core.model.DownloadOption
import com.tavro.core.model.EpisodeItem
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.model.StreamEmission
import com.tavro.core.model.StreamResult
import com.tavro.core.model.StreamSource
import com.tavro.core.model.SubtitleTrack
import com.tavro.core.model.UniversalPlugin
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.TavroHttpResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

val DefaultScraperJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

// ============================================================================
// 1. HTTP Networking DSL Extensions
// ============================================================================

// Networking Wave 5: the DSL transport is the TavroHttp seam, not an
// OkHttpClient. There were no production callers of these extensions
// (only ScraperDslTest), so the receiver/return types change cleanly:
// responses are transport-neutral data, bodies are raw bytes the caller
// encodes, and cancellation propagates from the seam instead of being
// hidden behind a blocking execute() on Dispatchers.IO.

suspend fun TavroHttp.httpGet(
    url: String,
    headers: Map<String, String> = emptyMap()
): TavroHttpResponse = execute(TavroHttpRequest(method = "GET", url = url, headers = headers))

suspend fun TavroHttp.httpPost(
    url: String,
    body: ByteArray,
    contentType: String? = null,
    headers: Map<String, String> = emptyMap()
): TavroHttpResponse = execute(
    TavroHttpRequest(method = "POST", url = url, headers = headers, body = body, contentType = contentType)
)

suspend fun TavroHttp.getString(
    url: String,
    headers: Map<String, String> = emptyMap()
): String {
    val resp = httpGet(url, headers)
    if (!resp.isSuccessful) {
        // Host only, never the full URL: scraper URLs can carry tokens in
        // the query string and this message can reach logs. The old
        // message embedded the whole URL — deliberate Wave 5 hardening.
        throw IllegalStateException("HTTP ${resp.statusCode} for ${hostOf(url)}")
    }
    // UTF-8 decode (seam bodyText); the old OkHttp body.string() honoured
    // the response charset. JSON is UTF-8 by definition; HTML scraping
    // of a non-UTF-8 page is the one place this could differ.
    return resp.bodyText()
}

suspend fun TavroHttp.getJson(
    url: String,
    headers: Map<String, String> = emptyMap(),
    json: Json = DefaultScraperJson
): JsonElement {
    val text = getString(url, headers)
    return json.parseToJsonElement(text)
}

suspend fun TavroHttp.getHtml(
    url: String,
    headers: Map<String, String> = emptyMap()
): Document {
    val html = getString(url, headers)
    return Jsoup.parse(html, url)
}

/** Host only — never path/query, which may carry credentials. */
private fun hostOf(url: String): String {
    val afterScheme = url.substringAfter("://", url)
    return afterScheme.substringBefore('/').substringBefore('?')
        .substringBefore('#').ifBlank { "unknown host" }
}

// ============================================================================
// 2. Safe JSON Extraction Extensions
// ============================================================================

fun JsonElement?.str(key: String): String? =
    this?.jsonObject?.get(key)?.jsonPrimitive?.contentOrNull

fun JsonElement?.int(key: String): Int? =
    this?.jsonObject?.get(key)?.jsonPrimitive?.intOrNull

fun JsonElement?.long(key: String): Long? =
    this?.jsonObject?.get(key)?.jsonPrimitive?.longOrNull

fun JsonElement?.double(key: String): Double? =
    this?.jsonObject?.get(key)?.jsonPrimitive?.doubleOrNull

fun JsonElement?.bool(key: String): Boolean? =
    this?.jsonObject?.get(key)?.jsonPrimitive?.booleanOrNull

fun JsonElement?.arr(key: String): JsonArray? =
    this?.jsonObject?.get(key)?.jsonArray

fun JsonElement?.obj(key: String): JsonObject? =
    this?.jsonObject?.get(key)?.jsonObject

// ============================================================================
// 3. Jsoup DOM Query Extensions
// ============================================================================

fun Element.textOrNull(selector: String): String? =
    selectFirst(selector)?.text()?.trim()?.ifBlank { null }

fun Element.attrOrNull(selector: String, attribute: String): String? =
    selectFirst(selector)?.attr(attribute)?.trim()?.ifBlank { null }

fun Element.href(selector: String = "a"): String? =
    attrOrNull(selector, "href")

fun Element.src(selector: String = "img"): String? =
    attrOrNull(selector, "src")

// ============================================================================
// 4. Declarative Domain Model Builders
// ============================================================================

class MediaItemBuilder {
    var id: String = ""
    var title: String = ""
    var url: String = ""
    var posterUrl: String? = null
    var backdropUrl: String? = null
    var type: MediaType = MediaType.MOVIE
    var year: Int? = null
    var rating: String? = null
    var quality: String? = null
    var provider: String? = null
    var logoUrl: String? = null
    var contentRating: String? = null
    var rottenTomatoesRating: String? = null
    var genres: List<String> = emptyList()

    fun build(): MediaItem {
        return MediaItem(
            id = id,
            title = title,
            url = url,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            type = type,
            year = year,
            rating = rating,
            quality = quality,
            provider = provider,
            logoUrl = logoUrl,
            contentRating = contentRating,
            rottenTomatoesRating = rottenTomatoesRating,
            genres = genres
        )
    }
}

fun mediaItem(block: MediaItemBuilder.() -> Unit): MediaItem =
    MediaItemBuilder().apply(block).build()

class CatalogRowBuilder(val title: String) {
    private val items = mutableListOf<MediaItem>()

    fun item(block: MediaItemBuilder.() -> Unit) {
        items.add(MediaItemBuilder().apply(block).build())
    }

    fun addAll(newItems: Collection<MediaItem>) {
        items.addAll(newItems)
    }

    fun build(): CatalogRow = CatalogRow(title = title, items = items)
}

fun catalogRow(title: String, block: CatalogRowBuilder.() -> Unit): CatalogRow =
    CatalogRowBuilder(title).apply(block).build()

class StreamResultBuilder {
    private val streams = mutableListOf<StreamSource>()
    private val subtitles = mutableListOf<SubtitleTrack>()

    fun stream(
        url: String,
        serverName: String = "Default",
        resolutionLabel: String = "Auto",
        quality: String = resolutionLabel,
        isM3u8: Boolean = url.contains(".m3u8", ignoreCase = true),
        releaseType: AudioReleaseType = AudioReleaseType.ORIGINAL,
        audioTracks: List<AudioTrackDescriptor> = emptyList(),
        headers: Map<String, String> = emptyMap()
    ) {
        streams.add(
            StreamSource(
                url = url,
                serverName = serverName,
                resolutionLabel = resolutionLabel,
                quality = quality,
                isM3u8 = isM3u8,
                releaseType = releaseType,
                audioTracks = audioTracks,
                headers = headers
            )
        )
    }

    fun subtitle(url: String, language: String) {
        subtitles.add(SubtitleTrack(url = url, language = language))
    }

    fun build(): StreamResult = StreamResult(streams = streams, subtitles = subtitles)
}

fun streamResult(block: StreamResultBuilder.() -> Unit): StreamResult =
    StreamResultBuilder().apply(block).build()

class MediaDetailBuilder(val mediaItem: MediaItem) {
    var synopsis: String? = null
    var genres: List<String> = emptyList()
    var duration: String? = null
    var rating: String? = null
    var contentRating: String? = null
    var logoUrl: String? = null
    var imdbId: String? = null
    var availableAudioTypes: Set<AudioReleaseType> = setOf(AudioReleaseType.SUB)

    private val episodes = mutableListOf<EpisodeItem>()
    private val cast = mutableListOf<CastMember>()

    fun episode(
        id: String,
        title: String,
        seasonNumber: Int,
        episodeNumber: Int,
        data: String,
        thumbnail: String? = null,
        description: String? = null,
        duration: String? = null,
        audioType: AudioReleaseType = AudioReleaseType.SUB,
        availableLanguages: List<String> = emptyList()
    ) {
        episodes.add(
            EpisodeItem(
                id = id,
                title = title,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                data = data,
                thumbnail = thumbnail,
                description = description,
                duration = duration,
                audioType = audioType,
                availableLanguages = availableLanguages
            )
        )
    }

    fun addEpisodes(items: Collection<EpisodeItem>) {
        episodes.addAll(items)
    }

    fun castMember(name: String, character: String? = null, profileUrl: String? = null, id: String = name) {
        cast.add(CastMember(id = id, name = name, character = character, profileUrl = profileUrl))
    }

    fun addCast(members: Collection<CastMember>) {
        cast.addAll(members)
    }

    fun build(): MediaDetail = MediaDetail(
        id = mediaItem.id,
        title = mediaItem.title,
        url = mediaItem.url,
        posterUrl = mediaItem.posterUrl,
        backdropUrl = mediaItem.backdropUrl,
        type = mediaItem.type,
        year = mediaItem.year,
        synopsis = synopsis,
        genres = genres,
        duration = duration,
        episodes = episodes,
        rating = rating,
        contentRating = contentRating,
        provider = mediaItem.provider,
        cast = cast,
        logoUrl = logoUrl,
        imdbId = imdbId,
        availableAudioTypes = availableAudioTypes
    )
}

fun mediaDetail(mediaItem: MediaItem, block: MediaDetailBuilder.() -> Unit): MediaDetail =
    MediaDetailBuilder(mediaItem).apply(block).build()

// ============================================================================
// 5. Declarative Scraper Base Class
// ============================================================================

abstract class DeclarativePlugin(
    override val name: String,
    override val mainUrl: String,
    protected val client: TavroHttp
) : UniversalPlugin {

    protected suspend fun fetchString(url: String, headers: Map<String, String> = emptyMap()): String =
        client.getString(url, headers)

    protected suspend fun fetchJson(url: String, headers: Map<String, String> = emptyMap()): JsonElement =
        client.getJson(url, headers)

    protected suspend fun fetchHtml(url: String, headers: Map<String, String> = emptyMap()): Document =
        client.getHtml(url, headers)
}
