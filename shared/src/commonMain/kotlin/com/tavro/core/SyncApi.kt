// TAVRO canonical API — LOCAL STAGING (sascio, 2026-12-30), compile UNVERIFIED.
// Agent A v1v2-unify: V2 is canonical, V1 deleted (no aliases). See ../../../../REPORT.md
// HOLD: SyncAccount placeholder (agentB); SyncImpl invented sync_token_*
// + unfetched SyncConfig — do not bind (core-combine agentB).
package com.tavro.core

import kotlinx.coroutines.flow.StateFlow

enum class SyncService { SUPABASE, TRAKT, SIMKL }
data class SyncAccount(val service: SyncService, val connected: Boolean, val label: String? = null)

/** Replaces SupabaseSyncManager (12/8), TraktClient+SimklClient (6+6),
 *  MediaSyncManager (2). OAuth browser launch stays platform expect
 *  (settings/chunk8); core only builds URLs + exchanges codes. */
interface SyncApi {
    suspend fun load() // canonical addition: SyncImpl.load() exists, was impl-only
    val accounts: StateFlow<List<SyncAccount>>
    fun authorizationUrl(service: SyncService): String
    suspend fun completeAuthorization(service: SyncService, code: String): Result<Unit>
    suspend fun disconnect(service: SyncService)
    suspend fun syncNow(service: SyncService): Result<Unit>
    suspend fun scrobble(service: SyncService, media: MediaRef, progressFraction: Float)
    suspend fun repairMissingLocalPosters()
}
