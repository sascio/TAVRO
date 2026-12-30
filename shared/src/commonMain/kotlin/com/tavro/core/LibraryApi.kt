// TAVRO canonical API — LOCAL STAGING (sascio, 2026-12-30), compile UNVERIFIED.
// Agent A v1v2-unify: V2 is canonical, V1 deleted (no aliases). See ../../../../REPORT.md
package com.tavro.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class MediaRef(val id: String, val type: String) // placeholder core model
data class PlaylistRef(val id: String, val name: String, val itemCount: Int)

/** Replaces LibraryRepository + TopTenRepository getInstance (home/library/
 *  details/player VMs). Catalog shapes = existing core rail models on landing. */
interface LibraryApi {
    suspend fun load() // canonical addition: LibraryImpl.load() exists, was impl-only
    val continueWatching: StateFlow<List<MediaRef>>
    val saved: StateFlow<List<MediaRef>>
    suspend fun homeCatalog(): Result<List<MediaRef>>
    suspend fun animeCatalog(): Result<List<MediaRef>>
    suspend fun topTen(): Result<List<MediaRef>>
    suspend fun resolveHeroItem(): MediaRef?
    suspend fun resolveLogo(item: MediaRef): String?
    suspend fun toggleSaved(item: MediaRef)
    suspend fun recordProgress(item: MediaRef, positionMs: Long, durationMs: Long)
    suspend fun clearProgress(item: MediaRef)
}

/** Replaces PlaylistRepository.getInstance(context) — 3 calls / 3 files. */
interface PlaylistApi {
    suspend fun load() // canonical addition: PlaylistImpl.load() exists, was impl-only
    val playlists: StateFlow<List<PlaylistRef>>
    fun items(playlistId: String): Flow<List<MediaRef>>
    suspend fun create(name: String): PlaylistRef
    suspend fun rename(id: String, name: String)
    suspend fun delete(id: String)
    suspend fun add(playlistId: String, item: MediaRef)
    suspend fun remove(playlistId: String, item: MediaRef)
}
