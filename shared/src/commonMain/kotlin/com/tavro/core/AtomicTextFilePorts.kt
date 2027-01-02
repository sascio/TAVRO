// TAVRO platform actuals for the JSON file stores (sascio). Compile
// UNVERIFIED in staging; CI at the pushed head is the gate.
//
// Round 8 core/platform slice, the follow-up Expert AE named after
// landing JsonFileStores (Big6 570d179): the AtomicTextFilePort had a
// contract and factories but no platform actual, so no file could be
// opened through it. This file adds the expect factory plus the two
// convenience store builders; androidMain/iosMain/jvmMain actuals sit
// beside PlatformStores.*. Following Expert Q (assembly dedupe) and
// Expert U (mutations), everything stays below the API layer.
//
// Held, respected: binds nothing into DI (no CoreFactories/CoreStores
// edit, S6a held, placeholder Library/Playlist/Download APIs
// unreferenced), entry install held (no TavroDi.install, duplicate
// tavro_settings delegates untouched — these actuals need no Context
// and open no DataStore), secret migration OFF (download headers stay
// in download_metadata.json / auth-context as shipped, never logged,
// never moved to SecretStore), no draft_* / sync_token_* identity
// (".corrupt"/".bak"/".tmp" are sibling file suffixes, not store
// keys), GiftModels/StreamModels untouched. Name only sascio.
package com.tavro.core

import com.tavro.data.repository.Playlist
import com.tavro.download.DownloadItem

/**
 * Create the platform [AtomicTextFilePort] for [fileName] under
 * [CorePaths.filesDir]. [fileName] must be one of the two frozen
 * [TavroStorageIdentity] JSON names — the same whitelist shape as
 * [createNamedKeyValueStore] — so this factory can never be pointed
 * at an arbitrary file (settings, secrets, Room db) by a future
 * caller. Creating the port opens nothing; IO happens on
 * read/write/preserve, synchronously, on the caller's thread (impl
 * layer owns Dispatchers.IO + Mutex, per the port contract).
 */
expect fun createAtomicTextFilePort(
    paths: CorePaths,
    fileName: String,
): AtomicTextFilePort

/** Whitelist gate every actual runs before touching the filesystem. */
internal fun requireJsonStoreFileName(fileName: String): String {
    require(
        fileName == TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME ||
            fileName == TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
    ) {
        "AtomicTextFilePort only owns " +
            "${TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME} / " +
            "${TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME}, was $fileName"
    }
    return fileName
}

/**
 * Bare-sibling gate for preserveCorruptCopy's backup name: the store
 * passes "<file>.corrupt", and an actual must never let a backup name
 * escape filesDir (path separator, "..", absolute) or alias the
 * source file itself.
 */
internal fun requireBareSiblingName(
    backupFileName: String,
    sourceFileName: String,
): String {
    require(
        backupFileName.isNotBlank() &&
            '/' !in backupFileName &&
            '\\' !in backupFileName &&
            backupFileName != "." &&
            backupFileName != ".." &&
            backupFileName != sourceFileName,
    ) { "Corrupt backup must be a bare sibling name, was $backupFileName" }
    return backupFileName
}

/** user_playlists.json store on the platform actual. Unwired: the
 *  Playlist impl binds this only when S6a is called. */
fun createPlaylistFileStore(paths: CorePaths): JsonListFileStore<Playlist> =
    playlistFileStore(
        createAtomicTextFilePort(
            paths,
            TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME,
        ),
    )

/** download_metadata.json store on the platform actual. Encoded
 *  metadata may carry auth headers as shipped — never log it. */
fun createDownloadMetadataFileStore(
    paths: CorePaths,
): JsonListFileStore<DownloadItem> =
    downloadMetadataFileStore(
        createAtomicTextFilePort(
            paths,
            TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME,
        ),
    )
