// TAVRO library/download storage codecs (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate.
//
// Pure encode/decode for the three non-Room persisted shapes the
// Library/Playlist/Download binding must read and write byte-compatibly
// with the shipped Android app. No file, store or key is opened here;
// platform actuals own filesDir paths and atomic writes. Identities
// (Expert I TavroStorageIdentity constants, queued separately — not
// referenced here so this batch is order-independent):
// - "favorite_media_ids" key inside tavro_settings
// - "user_playlists.json" bare file name under filesDir
// - "download_metadata.json" bare file name under filesDir, paired
//   with the Room "download_auth_context" table (headersJson)
// No draft_* / sync_token_* identity is introduced. Secret migration
// stays disabled; auth headers stay where they ship today.
package com.tavro.core

import com.tavro.data.repository.Playlist
import com.tavro.download.DownloadItem
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * favorite_media_ids value codec, exact mirror of PreferencesImpl:
 * decode = split(",").filter { isNotBlank }.toSet(), encode =
 * joinToString(","). Plain comma-joined String, NEVER a stringSet —
 * wrong DataStore type on Android is a crash/data-loss class bug
 * (KeyValueStore contract note).
 *
 * Shipped quirk preserved on purpose: ids are not trimmed, so a stored
 * " a " decodes to the id " a ". Trimming here would change identity
 * matching against watchlist mediaIds; fix it in the writer if ever,
 * not silently in the reader.
 */
object FavoriteMediaIdsCodec {
    fun decode(raw: String?): Set<String> =
        raw?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

    fun encode(ids: Set<String>): String = ids.joinToString(",")
}

/**
 * user_playlists.json codec. Json config mirrors :app AtomicJsonStore's
 * default (ignoreUnknownKeys + encodeDefaults), which PlaylistRepository
 * uses via ListSerializer(Playlist.serializer()) with default
 * emptyList. encodeDefaults matters: fields equal to their defaults
 * (isDeleted = false, items = []) are written explicitly today, and
 * dropping them would still decode the same but churn every file on
 * first KMP write.
 *
 * decodeOrEmpty mirrors AtomicJsonStore.readLocked: missing file is
 * the caller's empty default, corrupt content resets to empty. Caller
 * duty (shipped behaviour, flagged not fixed): a corrupt file decoded
 * to empty and then written back loses the original bytes — the
 * binding slice that owns the file should decide whether to preserve
 * a corrupt copy before first write.
 */
object PlaylistsJsonCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(playlists: List<Playlist>): String = json.encodeToString(playlists)

    fun decodeOrEmpty(raw: String?): List<Playlist> =
        decodeOrNull(raw) ?: emptyList()

    /** Strict twin of [decodeOrEmpty] for the file-owning layer
     *  (JsonFileStores): null/blank is a legitimate empty file
     *  (emptyList), non-blank content that fails to parse is null so
     *  the caller can preserve the corrupt bytes before any overwrite
     *  instead of silently resetting them (Expert M risk 3). Same Json
     *  config, so strict and lenient can never disagree on validity. */
    fun decodeOrNull(raw: String?): List<Playlist>? {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<Playlist>>(raw) }
            .getOrNull()
    }
}

/**
 * download_metadata.json codec. Json config mirrors :app
 * DownloadRepository's own Json (ignoreUnknownKeys, prettyPrint off,
 * encodeDefaults NOT set) — deliberately different from the playlists
 * codec above; unifying them would rewrite every metadata file.
 *
 * decodeOrEmpty mirrors loadPersistedMetadata: blank content leaves
 * downloads empty, a parse failure is caught and leaves them empty.
 * Legacy state names are not normalised: DownloadState has no DONE
 * (DONE -> COMPLETED lives in downloadStateFromLegacyName for name
 * lookups), and no shipped build persisted DONE, so a "DONE" row here
 * fails the whole decode exactly as it does today. Do not add string
 * preprocessing to rescue it — that risks rewriting titles.
 *
 * Persisted DownloadItem.headers may carry auth values as shipped;
 * never log encoded metadata.
 */
object DownloadMetadataJsonCodec {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    fun encode(items: List<DownloadItem>): String = json.encodeToString(items)

    fun decodeOrEmpty(raw: String?): List<DownloadItem> =
        decodeOrNull(raw) ?: emptyList()

    /** Strict twin of [decodeOrEmpty], same contract as
     *  [PlaylistsJsonCodec.decodeOrNull]: blank = emptyList, corrupt
     *  non-blank = null for corrupt-preservation before overwrite.
     *  A persisted legacy "DONE" state therefore reports corrupt
     *  here exactly as it fails decode today — preserved, not
     *  rescued by string preprocessing. */
    fun decodeOrNull(raw: String?): List<DownloadItem>? {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<DownloadItem>>(raw) }
            .getOrNull()
    }
}

/**
 * headersJson codec for the Room download_auth_context row, same Json
 * config as DownloadMetadataJsonCodec (:app DownloadRepository encodes
 * item.headers on start and decodes the row on resume). Decode failure
 * mirrors the resume path: headers restore to empty and the download
 * proceeds without them rather than failing. Never log the encoded
 * form — values may be Authorization tokens.
 */
object DownloadAuthHeadersCodec {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    fun encode(headers: Map<String, String>): String = json.encodeToString(headers)

    fun decodeOrEmpty(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }
            .getOrElse { emptyMap() }
    }
}
