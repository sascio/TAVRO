// TAVRO file-owning JSON stores (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate.
//
// Round 7 core/storage/DI slice, following Expert M (ports/codecs/
// policies) and Expert U (PlaylistMutations / DownloadListMutations /
// SystemPlaylists, landed Big5 94a72af). This is the layer U named
// next: a text-file port plus playlist / download-metadata stores
// over M's codecs, so the eventual impls apply U's transforms to a
// list that is loaded and persisted in exactly one place instead of
// the shipped memory+disk duplication.
//
// Corrupt-file decision (Expert M risk 3, decided here, flagged for
// lead): shipped behaviour decodes corrupt user_playlists.json /
// download_metadata.json to empty and a later write overwrites the
// corrupt bytes. These stores instead preserve the corrupt bytes to
// "<file>.corrupt" BEFORE the first overwriting write (never on a
// read-only load — reads must not create files), preserve at most
// once (an existing .corrupt copy is the earliest, most valuable
// bytes and is never clobbered), and refuse the write if
// preservation itself fails, rather than destroying the only copy.
// That is a deliberate, small behaviour change from shipped; it only
// triggers on already-unparseable files.
//
// Held, respected: binds nothing (no CoreFactories/CoreStores edit,
// DI S6a held, placeholder Library/Playlist/Download APIs
// unreferenced), entry install held (no TavroDi.install), secret
// migration OFF (download headers stay in metadata/auth-context as
// shipped, never logged, never moved to SecretStore), no draft_* /
// sync_token_* identity (".corrupt" suffix is a sibling file, not a
// store key), GiftModels/StreamModels untouched. File names come
// from TavroStorageIdentity, the landed constants home.
package com.tavro.core

import com.tavro.data.repository.Playlist
import com.tavro.download.DownloadItem

/** Outcome of preserving corrupt bytes before an overwrite. */
enum class CorruptPreserveResult {
    /** Corrupt bytes copied to the .corrupt sibling. */
    PRESERVED,

    /** A .corrupt sibling already exists; left untouched. */
    ALREADY_PRESERVED,

    /** No source file to preserve (treated as empty, not corrupt). */
    NO_SOURCE,

    /** Preservation was attempted and failed; caller must not write. */
    FAILED,
}

/**
 * Synchronous text-file port for one JSON file under filesDir.
 *
 * Synchronous on purpose: commonTest is kotlin-test only with no
 * coroutines harness (Expert Q/U), and the shipped stores are thin
 * suspend+Mutex wrappers over blocking file IO anyway
 * (:app AtomicJsonStore, DownloadRepository.persistMetadata). The
 * platform actual does blocking IO; the impl layer owns dispatch
 * (Dispatchers.IO) and serialisation (Mutex) exactly as shipped.
 * Callers must serialise access — these stores keep no lock, same
 * contract as U's pure transforms.
 *
 * Actual contract (mirrors shipped AtomicFile usage):
 * - [readText] returns null when the file (and any .bak sibling the
 *   platform atomic-write mechanism keeps) does not exist; when a
 *   backup sibling exists it is recovered transparently, as
 *   AtomicFile.readFully / DownloadRepository.loadPersistedMetadata
 *   do today. Throws only on real IO failure, never on bad JSON.
 * - [writeTextAtomically] replaces the file atomically (temp +
 *   rename / AtomicFile startWrite-finishWrite, failWrite on error)
 *   and creates parent dirs, as AtomicJsonStore.writeLocked does.
 * - [preserveCorruptCopy] copies current bytes to [backupFileName]
 *   (bare sibling name, never an absolute path) without modifying
 *   the source; ALREADY_PRESERVED if that sibling exists.
 */
interface AtomicTextFilePort {
    val fileName: String
    fun readText(): String?
    fun writeTextAtomically(text: String)
    fun preserveCorruptCopy(backupFileName: String): CorruptPreserveResult
}

/** Result of loading a JSON list file. [corrupt] is true only for
 *  non-blank content that failed strict decode; [items] is then
 *  empty, mirroring shipped decode-to-empty, but the caller now
 *  knows, and any later write through this store preserves first. */
data class JsonFileLoad<T>(
    val items: List<T>,
    val corrupt: Boolean,
)

/**
 * Shared load/update/write engine for the two JSON list files.
 * [decodeOrNull] is the strict codec twin (blank = empty, corrupt =
 * null); [encode] is the matching codec encode, so each file keeps
 * its shipped Json config (playlists encodeDefaults=true, metadata
 * not — see StorageBindingCodecs; unifying would rewrite files).
 */
class JsonListFileStore<T>(
    private val port: AtomicTextFilePort,
    private val decodeOrNull: (String?) -> List<T>?,
    private val encode: (List<T>) -> String,
) {
    /** Sibling name corrupt bytes are preserved to, e.g.
     *  "user_playlists.json.corrupt". Deterministic, no clock, so
     *  preserve-once falls out of ALREADY_PRESERVED. */
    val corruptBackupFileName: String get() = "${port.fileName}.corrupt"

    /** Read-only: never writes, never preserves. Missing/blank file
     *  is empty + not corrupt; corrupt content is empty + corrupt. */
    fun load(): JsonFileLoad<T> {
        val raw = port.readText()
        val decoded = decodeOrNull(raw)
        return if (decoded == null) {
            JsonFileLoad(items = emptyList(), corrupt = true)
        } else {
            JsonFileLoad(items = decoded, corrupt = false)
        }
    }

    /**
     * Read-modify-write in one place: the transform (typically a
     * U PlaylistMutations/DownloadListMutations call) is applied to
     * the on-disk list and the result persisted, returning it so the
     * impl can publish the same list to its StateFlow — one list,
     * no memory/disk drift. Corrupt on-disk bytes are preserved
     * before the write and the transform starts from empty, as
     * shipped load does. Throws IllegalStateException without
     * writing if preservation fails.
     */
    fun update(transform: (List<T>) -> List<T>): List<T> {
        val raw = port.readText()
        val decoded = decodeOrNull(raw)
        if (decoded == null) preserveCorruptOrThrow()
        val next = transform(decoded ?: emptyList())
        port.writeTextAtomically(encode(next))
        return next
    }

    /** Persist [items] wholesale (e.g. after mergeRemote). If the
     *  current file is corrupt it is preserved first, same as
     *  [update]; a valid current file is simply replaced. */
    fun write(items: List<T>) {
        if (decodeOrNull(port.readText()) == null) preserveCorruptOrThrow()
        port.writeTextAtomically(encode(items))
    }

    private fun preserveCorruptOrThrow() {
        when (port.preserveCorruptCopy(corruptBackupFileName)) {
            CorruptPreserveResult.PRESERVED,
            CorruptPreserveResult.ALREADY_PRESERVED,
            CorruptPreserveResult.NO_SOURCE -> Unit
            CorruptPreserveResult.FAILED -> throw IllegalStateException(
                "Refusing to overwrite corrupt ${port.fileName}: " +
                    "preserving $corruptBackupFileName failed",
            )
        }
    }
}

/** user_playlists.json store. [port] must be bound to
 *  [TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME] under filesDir by
 *  the platform actual; checked here so a swapped port cannot
 *  silently write playlists over download metadata. */
fun playlistFileStore(port: AtomicTextFilePort): JsonListFileStore<Playlist> {
    require(port.fileName == TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME) {
        "playlistFileStore port must be ${TavroStorageIdentity.USER_PLAYLISTS_FILE_NAME}, was ${port.fileName}"
    }
    return JsonListFileStore(
        port = port,
        decodeOrNull = PlaylistsJsonCodec::decodeOrNull,
        encode = PlaylistsJsonCodec::encode,
    )
}

/** download_metadata.json store, same port-name guard. Encoded
 *  metadata may carry auth headers as shipped — never log it. */
fun downloadMetadataFileStore(
    port: AtomicTextFilePort,
): JsonListFileStore<DownloadItem> {
    require(port.fileName == TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME) {
        "downloadMetadataFileStore port must be " +
            "${TavroStorageIdentity.DOWNLOAD_METADATA_FILE_NAME}, was ${port.fileName}"
    }
    return JsonListFileStore(
        port = port,
        decodeOrNull = DownloadMetadataJsonCodec::decodeOrNull,
        encode = DownloadMetadataJsonCodec::encode,
    )
}
