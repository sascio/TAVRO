// TAVRO download-metadata file repository (sascio). Compile
// UNVERIFIED in staging; CI at the pushed head is the gate.
//
// Round 9 core/storage slice, sibling of PlaylistFileRepository:
// the stateful owner of download_metadata.json below the placeholder
// DownloadApi (DownloadRef/DownloadStatus deleted, not bound —
// PlaceholderMigration), so DI S6a / entry install stay held and
// nothing is wired. Engine/service dispatch, auth-context Room
// writes and file cleanup stay in the platform impl — this class
// owns only the metadata list, exactly the seam U's
// DownloadListMutations + M's DownloadRecoveryPolicy were cut for.
//
// One list, no drift: every mutation runs once inside
// JsonListFileStore.update against the on-disk list and the
// returned, persisted list is published to [downloads]. Shipped
// :app DownloadRepository instead mutates _downloads then calls
// persistMetadata() separately, so a crash between the two (or a
// missed persist call) desyncs memory from the zombie-resume file.
//
// Synchronous on purpose, same contract as AE/AI: blocking IO in
// the store, caller owns Dispatchers.IO + Mutex serialisation and
// must not call concurrently. Headers inside DownloadItem are
// persisted as shipped — never logged, never moved to SecretStore
// (secret migration OFF; moving them would orphan resumes).
// No draft_* / sync_token_* identity. GiftModels/StreamModels
// untouched. Name only sascio.
package com.tavro.core

import com.tavro.download.DownloadItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Outcome of [DownloadMetadataRepository.load]. Ids only — the
 * caller resolves rows from [DownloadMetadataRepository.downloads]
 * if it needs them, and no header value ever rides a result object
 * that might get logged.
 */
data class DownloadMetadataLoad(
    /** File was non-blank but unparseable; state started empty and
     *  the first mutation preserves the corrupt bytes (AE decision). */
    val corrupt: Boolean,
    /** Rows to auto-resume (zombie DOWNLOADING/QUEUED + network/
     *  Wi-Fi-waiting PAUSED), after completed-file verification.
     *  Dispatch is the platform impl's job, held. */
    val autoResumeIds: List<String>,
)

/**
 * Stateful owner of download_metadata.json below the API layer.
 *
 * Construct via [createDownloadMetadataRepository] (platform
 * actual) or directly with a [downloadMetadataFileStore] in tests.
 * Construction opens nothing; call [load] once at startup. If a
 * mutation throws (corrupt-preserve FAILED), nothing was written
 * and [downloads] is unchanged.
 */
class DownloadMetadataRepository(
    private val store: JsonListFileStore<DownloadItem>,
) {
    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())

    /** Persisted metadata list, newest first (upsert prepends). */
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    /**
     * Startup load, shipped loadPersistedMetadata order: decode,
     * verify COMPLETED rows against [fileExists] (missing file ->
     * FAILED "File removed from storage"; null path stays
     * COMPLETED, shipped quirk), publish, report auto-resume ids.
     *
     * Read-only against the file: the verified list is published
     * but not written back here, so a corrupt file is never
     * overwritten by a load and the FAILED flip persists on the
     * next mutation. (If lead wants shipped-exact write-back, it is
     * a one-line store.write after publish — flagged in REPORT.)
     */
    fun load(fileExists: (String) -> Boolean): DownloadMetadataLoad {
        val loaded = store.load()
        val verified = DownloadRecoveryPolicy.verifyCompletedFiles(loaded.items, fileExists)
        _downloads.value = verified
        return DownloadMetadataLoad(
            corrupt = loaded.corrupt,
            autoResumeIds = DownloadRecoveryPolicy.autoResumeCandidates(verified).map { it.id },
        )
    }

    /** Enqueue/replace: existing row with the same id is dropped and
     *  the new row prepended (shipped startDownload list write).
     *  Engine start + auth-context write stay in the impl. */
    fun upsertPrepend(item: DownloadItem) {
        publish(store.update { list -> listOf(item) + list.filterNot { it.id == item.id } })
    }

    /** Stream refresh / restored auth headers. Never log [newHeaders]. */
    fun updateUrl(id: String, newUrl: String, newHeaders: Map<String, String>) {
        publish(store.update { DownloadListMutations.updateUrl(it, id, newUrl, newHeaders) })
    }

    /** User pause: reason cleared, so the row stays out of
     *  auto-resume. COMPLETED rows never pause. */
    fun pauseUser(id: String) {
        publish(store.update { DownloadListMutations.pauseUser(it, id) })
    }

    /** Network/Wi-Fi pause with [reason] stamped (auto-resumable).
     *  Null [id] = bulk active rows; set [id] = single-row gate. */
    fun pauseForNetwork(reason: String, id: String? = null) {
        publish(store.update { DownloadListMutations.pauseForNetwork(it, reason, id) })
    }

    /** Resume state write. Guards (already downloading, wifi gate)
     *  stay in the impl before calling this. */
    fun markDownloading(id: String) {
        publish(store.update { DownloadListMutations.markDownloading(it, id) })
    }

    fun markCompleted(id: String, finalFilePath: String, totalBytes: Long) {
        publish(
            store.update {
                DownloadListMutations.markCompleted(it, id, finalFilePath, totalBytes)
            },
        )
    }

    /**
     * Error classification write. Returns true when the error was
     * recoverable (row PAUSED awaiting network; impl keeps the job)
     * and false when it FAILED (impl cancels the job) — the shipped
     * handleDownloadError decision, returned instead of re-derived.
     */
    fun markError(id: String, errorMessage: String): Boolean {
        var recoverable = false
        val next = store.update { current ->
            val (updated, wasRecoverable) =
                DownloadListMutations.markError(current, id, errorMessage)
            recoverable = wasRecoverable
            updated
        }
        publish(next)
        return recoverable
    }

    /** Metadata row removal only; file/engine/auth-context cleanup
     *  stays in the impl, as shipped. */
    fun remove(id: String) {
        publish(store.update { DownloadListMutations.remove(it, id) })
    }

    fun anyActive(): Boolean = DownloadListMutations.anyActive(_downloads.value)

    /** First COMPLETED row matching media/episode whose file is
     *  still valid ([fileValid] injected; no IO in common code). */
    fun downloadedItem(
        mediaId: String,
        episodeId: String? = null,
        fileValid: (DownloadItem) -> Boolean,
    ): DownloadItem? =
        DownloadListMutations.downloadedItem(_downloads.value, mediaId, episodeId, fileValid)

    private fun publish(persisted: List<DownloadItem>) {
        _downloads.value = persisted
    }
}

/** Platform-wired repository over createDownloadMetadataFileStore.
 *  Unwired into DI (S6a held). Two owners must never run
 *  concurrently at cutover — :app DownloadRepository keeps owning
 *  the file until its rewire lands in the same change (AI risk 1). */
fun createDownloadMetadataRepository(paths: CorePaths): DownloadMetadataRepository =
    DownloadMetadataRepository(createDownloadMetadataFileStore(paths))
