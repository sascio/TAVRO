// TAVRO playlist list mutations (sascio). Compile UNVERIFIED in staging;
// CI at the pushed head is the gate.
//
// Round-5 binding slice above Expert M's ports/codecs/policies, still
// below the placeholder PlaylistApi (MediaRef/PlaylistRef are deleted,
// not bound — PlaceholderMigration.kt), so nothing here references it
// and DI S6a / entry install stay held. Secret migration stays
// disabled; no draft_* / sync_token_* identity is introduced.
//
// Why pure transforms: shipped :app PlaylistRepository applies every
// mutation TWICE — once to the in-memory StateFlow, once inside
// AtomicJsonStore.update on the disk list — with the transform body
// copy-pasted at both sites (create/delete/add/remove/lastPlayed/
// backfill). That duplication is the drift risk: a fix landing on one
// copy makes memory and user_playlists.json disagree until restart.
// These functions are those bodies extracted verbatim, once; the KMP
// impl (and, later, :app if it ever depends on :shared) applies the
// same transform to both lists.
//
// Caller duties kept out, as shipped: id generation (UUID) and clock
// (System.currentTimeMillis) are injected as [id]/[now] — common code
// has neither here, same convention as Expert M's ports. Sync dispatch
// (MediaSyncManager/SupabaseSyncManager notify) stays in the impl.
package com.tavro.core

import com.tavro.core.sync.supabase.CloudPlaylist
import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

object PlaylistMutations {

    /** Shipped title cleaning: '+' (URL-encoded space in some sources)
     *  becomes space, trimmed. Applied to playlist and item titles. */
    fun cleanTitle(title: String): String = title.replace('+', ' ').trim()

    fun cleanItem(item: PlaylistItem): PlaylistItem = item.copy(
        title = cleanTitle(item.title),
        episodeTitle = item.episodeTitle?.replace('+', ' ')?.trim(),
    )

    /** createPlaylist's new row: blank cleaned title falls back to
     *  "New Playlist", initial items cleaned, createdAt and
     *  clientUpdatedAtMs both [now]. */
    fun created(
        id: String,
        title: String,
        initialItems: List<PlaylistItem> = emptyList(),
        now: Long,
    ): Playlist = Playlist(
        id = id,
        title = cleanTitle(title).ifBlank { "New Playlist" },
        items = initialItems.map { cleanItem(it) },
        createdAt = now,
        clientUpdatedAtMs = now,
    )

    /** Prepend unless the id already exists (create's guard at both
     *  the memory and disk sites). */
    fun prependCreated(list: List<Playlist>, playlist: Playlist): List<Playlist> =
        if (list.any { it.id == playlist.id }) list else listOf(playlist) + list

    /** Tombstone, never hard delete: isDeleted = true + monotonic
     *  clientUpdatedAtMs = MAX(now, old + 1). Unknown id = no-op. */
    fun softDelete(list: List<Playlist>, playlistId: String, now: Long): List<Playlist> =
        list.map {
            if (it.id == playlistId) {
                it.copy(isDeleted = true, clientUpdatedAtMs = maxOf(now, it.clientUpdatedAtMs + 1L))
            } else it
        }

    /** addItemToPlaylist: item cleaned, de-duplicated by uniqueKey and
     *  moved to front; re-adding keeps existing artwork when the new
     *  item lacks it; adding to a tombstoned playlist resurrects it
     *  (isDeleted = false) with a monotonic stamp. */
    fun addItem(
        list: List<Playlist>,
        playlistId: String,
        item: PlaylistItem,
        now: Long,
    ): List<Playlist> {
        val cleanItem = cleanItem(item)
        return list.map { pl ->
            if (pl.id == playlistId) {
                val existing = pl.items.find { it.uniqueKey == cleanItem.uniqueKey }
                val mergedItem = if (existing != null) {
                    cleanItem.copy(
                        posterUrl = cleanItem.posterUrl ?: existing.posterUrl,
                        backdropUrl = cleanItem.backdropUrl ?: existing.backdropUrl,
                    )
                } else cleanItem
                val filtered = pl.items.filterNot { it.uniqueKey == cleanItem.uniqueKey }
                pl.copy(
                    items = listOf(mergedItem) + filtered,
                    isDeleted = false,
                    clientUpdatedAtMs = maxOf(now, pl.clientUpdatedAtMs + 1L),
                )
            } else pl
        }
    }

    /** removeItemFromPlaylist: key trimmed, matches uniqueKey OR raw
     *  mediaId (so removing by mediaId drops every episode row of it).
     *  Stamp bumps even when nothing matched, as shipped. */
    fun removeItem(
        list: List<Playlist>,
        playlistId: String,
        itemKey: String,
        now: Long,
    ): List<Playlist> {
        val cleanKey = itemKey.trim()
        return list.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(
                    items = pl.items.filterNot { it.uniqueKey == cleanKey || it.mediaId == cleanKey },
                    clientUpdatedAtMs = maxOf(now, pl.clientUpdatedAtMs + 1L),
                )
            } else pl
        }
    }

    fun updateLastPlayed(list: List<Playlist>, playlistId: String, now: Long): List<Playlist> =
        list.map {
            if (it.id == playlistId) {
                it.copy(lastPlayedAt = now, clientUpdatedAtMs = maxOf(now, it.clientUpdatedAtMs + 1L))
            } else it
        }

    /** mergeRemotePlaylists: remote wins when newer, or on a timestamp
     *  tie when remote is a tombstone and local is not (delete wins
     *  ties, resurrect does not). Corrupt itemsJson decodes to empty
     *  items, as shipped. Result order: local order with remote-only
     *  rows appended (associateBy map semantics, duplicates in local
     *  collapse to the last row). */
    fun mergeRemote(list: List<Playlist>, remote: List<CloudPlaylist>): List<Playlist> {
        if (remote.isEmpty()) return list
        val jsonParser = Json { ignoreUnknownKeys = true }
        val localMap = list.associateBy { it.id }.toMutableMap()
        for (row in remote) {
            val existing = localMap[row.playlistId]
            val remoteWins = existing == null ||
                row.clientUpdatedAtMs > existing.clientUpdatedAtMs ||
                (row.clientUpdatedAtMs == existing.clientUpdatedAtMs && !existing.isDeleted && row.isDeleted)
            if (remoteWins) {
                val parsedItems = runCatching {
                    jsonParser.decodeFromString<List<PlaylistItem>>(row.itemsJson)
                }.getOrElse { emptyList() }
                localMap[row.playlistId] = Playlist(
                    id = row.playlistId,
                    title = row.title,
                    items = parsedItems,
                    createdAt = row.createdAtMs,
                    lastPlayedAt = row.lastPlayedAtMs,
                    isSystem = row.isSystem,
                    isDeleted = row.isDeleted,
                    clientUpdatedAtMs = row.clientUpdatedAtMs,
                )
            }
        }
        return localMap.values.toList()
    }

    /** restorePlaylists (configuration snapshot): incoming rows are
     *  forced visible (isDeleted = false) and re-stamped to at least
     *  [now]; incoming wins ties (>=), unlike mergeRemote. */
    fun restoreMerge(list: List<Playlist>, incoming: List<Playlist>, now: Long): List<Playlist> {
        if (incoming.isEmpty()) return list
        val localMap = list.associateBy { it.id }.toMutableMap()
        for (row in incoming) {
            val existing = localMap[row.id]
            val updatedIncoming = row.copy(
                isDeleted = false,
                clientUpdatedAtMs = if (row.clientUpdatedAtMs > 0L) maxOf(row.clientUpdatedAtMs, now) else now,
            )
            if (existing == null || updatedIncoming.clientUpdatedAtMs >= existing.clientUpdatedAtMs) {
                localMap[row.id] = updatedIncoming
            }
        }
        return localMap.values.toList()
    }

    /** backfillItemArtwork: fills only missing poster/backdrop on
     *  items matching mediaId OR normalised title, across all
     *  playlists (tombstones included, as shipped); backdrop falls
     *  back to the poster; year only fills when absent. No stamp
     *  bump. Blank posterUrl = no-op. Caller detects change by
     *  comparing lists before writing back. */
    fun backfillArtwork(
        list: List<Playlist>,
        mediaId: String,
        title: String,
        posterUrl: String,
        backdropUrl: String?,
        year: Int? = null,
    ): List<Playlist> {
        if (posterUrl.isBlank()) return list
        val normTitle = cleanTitle(title).lowercase()
        return list.map { pl ->
            pl.copy(
                items = pl.items.map { item ->
                    val matches = item.mediaId == mediaId || item.title.trim().lowercase() == normTitle
                    if (matches && (item.posterUrl.isNullOrBlank() || item.backdropUrl.isNullOrBlank())) {
                        item.copy(
                            posterUrl = item.posterUrl?.takeIf { it.isNotBlank() } ?: posterUrl,
                            backdropUrl = item.backdropUrl?.takeIf { it.isNotBlank() } ?: backdropUrl ?: posterUrl,
                            year = item.year ?: year,
                        )
                    } else {
                        item
                    }
                },
            )
        }
    }
}
