// TAVRO playlist file repository (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate.
//
// Round 9 core/storage slice, the layer Expert AI named after landing
// the AtomicTextFilePort actuals (Big7 4f37eff): Playlist/Download
// impls over AE's JsonFileStores + U's mutations, still BELOW the
// placeholder PlaylistApi (deleted, not bound — PlaceholderMigration),
// so DI S6a / entry install stay held and nothing is wired.
//
// What this kills: shipped :app PlaylistRepository applies every
// mutation twice — in-memory StateFlow + AtomicJsonStore.update disk
// list, transform copy-pasted at both sites (U's finding). Here the
// transform runs once inside JsonListFileStore.update against the
// on-disk list and the returned, persisted list is published —
// memory == disk by construction, no drift class.
//
// Synchronous on purpose, same contract as AE/AI: the store does
// blocking IO, caller owns Dispatchers.IO + Mutex serialisation.
// Methods must not be called concurrently; StateFlow publication is
// the only thread-safe part. Id/clock injected, no common clock.
//
// Held, respected: no CoreFactories/CoreStores edit, no TavroDi
// install, secret migration OFF (no SecretStore reference), no
// draft_* / sync_token_* identity, GiftModels/StreamModels untouched.
// Name only sascio.
package com.tavro.core

import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import com.tavro.core.sync.supabase.CloudPlaylist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stateful owner of user_playlists.json below the API layer.
 *
 * [playlists] is the RAW list (tombstones included, as persisted);
 * [visiblePlaylists] filters them for display. System playlists are
 * composed elsewhere (SystemPlaylists) and never stored here.
 *
 * Construct via [createPlaylistFileRepository] (platform actual) or
 * directly with a [playlistFileStore] in tests. Construction opens
 * nothing; call [load] once before relying on state. Mutations
 * before [load] are safe: they read-modify-write the disk list, and
 * a later [load] merges disk rows under in-memory rows by id
 * (PlaylistLoadPolicy.mergeLoaded, shipped awaitLoaded rule), so a
 * pre-load create is never clobbered.
 *
 * If a mutation throws (e.g. corrupt-preserve FAILED in the store),
 * nothing was written and [playlists] is left unchanged — publish
 * happens only after the store returns the persisted list.
 */
class PlaylistFileRepository(
    private val store: JsonListFileStore<Playlist>,
) {
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())

    /** Raw persisted list, tombstones included. */
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    /** Non-deleted rows for display, in stored order. */
    val visiblePlaylists: List<Playlist>
        get() = PlaylistLoadPolicy.visible(_playlists.value)

    /**
     * Read-only load: merges disk rows under current in-memory rows
     * and publishes. Returns true when the file was corrupt (state
     * then holds only pre-load in-memory rows; the first mutation
     * preserves the corrupt bytes before overwriting, AE decision).
     * Never writes, never preserves.
     */
    fun load(): Boolean {
        val loaded = store.load()
        _playlists.value = PlaylistLoadPolicy.mergeLoaded(_playlists.value, loaded.items)
        return loaded.corrupt
    }

    /** createPlaylist: blank cleaned title -> "New Playlist",
     *  prepended unless the id already exists. Returns the row as
     *  constructed (if the id existed, the existing row wins in the
     *  list; check [playlists] if that matters). */
    fun create(
        id: String,
        title: String,
        initialItems: List<PlaylistItem> = emptyList(),
        now: Long,
    ): Playlist {
        val playlist = PlaylistMutations.created(id, title, initialItems, now)
        publish(store.update { PlaylistMutations.prependCreated(it, playlist) })
        return playlist
    }

    /** Tombstone, never hard delete (sync must see it). */
    fun softDelete(playlistId: String, now: Long) {
        publish(store.update { PlaylistMutations.softDelete(it, playlistId, now) })
    }

    /** Dedupe by uniqueKey, move to front, resurrects tombstone. */
    fun addItem(playlistId: String, item: PlaylistItem, now: Long) {
        publish(store.update { PlaylistMutations.addItem(it, playlistId, item, now) })
    }

    /** Matches uniqueKey OR raw mediaId; stamp bumps even on no-match,
     *  as shipped. */
    fun removeItem(playlistId: String, itemKey: String, now: Long) {
        publish(store.update { PlaylistMutations.removeItem(it, playlistId, itemKey, now) })
    }

    fun updateLastPlayed(playlistId: String, now: Long) {
        publish(store.update { PlaylistMutations.updateLastPlayed(it, playlistId, now) })
    }

    /** Sync merge: newer wins, tombstone wins timestamp ties. */
    fun mergeRemote(remote: List<CloudPlaylist>) {
        if (remote.isEmpty()) return
        publish(store.update { PlaylistMutations.mergeRemote(it, remote) })
    }

    /** Config-restore merge: incoming forced visible, wins ties. */
    fun restoreMerge(incoming: List<Playlist>, now: Long) {
        if (incoming.isEmpty()) return
        publish(store.update { PlaylistMutations.restoreMerge(it, incoming, now) })
    }

    /**
     * Fill missing artwork across all playlists. Returns whether the
     * list changed; an unchanged list is still rewritten by
     * store.update (same bytes, atomic replace) — skipping that
     * write needs a compare-then-write store API and is deliberately
     * not faked here against possibly-stale in-memory state.
     */
    fun backfillArtwork(
        mediaId: String,
        title: String,
        posterUrl: String,
        backdropUrl: String?,
        year: Int? = null,
    ): Boolean {
        var changed = false
        val next = store.update { current ->
            val updated = PlaylistMutations.backfillArtwork(
                current, mediaId, title, posterUrl, backdropUrl, year,
            )
            changed = updated != current
            updated
        }
        publish(next)
        return changed
    }

    private fun publish(persisted: List<Playlist>) {
        _playlists.value = persisted
    }
}

/** Platform-wired repository over createPlaylistFileStore. Unwired
 *  into DI: the Playlist impl binds this only when S6a is called.
 *  Two owners must never run concurrently at cutover — :app
 *  PlaylistRepository keeps owning the file until its rewire lands
 *  in the same change (AI risk 1). */
fun createPlaylistFileRepository(paths: CorePaths): PlaylistFileRepository =
    PlaylistFileRepository(createPlaylistFileStore(paths))
