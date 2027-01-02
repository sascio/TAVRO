// TAVRO system playlist composition (sascio). Compile UNVERIFIED in
// staging; CI at the pushed head is the gate.
//
// Round-5 binding slice: shipped :app PlaylistRepository.allPlaylists
// combine() body extracted as a pure function over the three inputs
// the KMP impl will already hold — watchlist rows (WatchlistStore),
// continue-watching rows (PlaybackHistoryStore) and favorite ids
// (FavoriteMediaIdsCodec over favorite_media_ids) — plus the visible
// user playlists. System playlists are composed, never persisted to
// user_playlists.json; ids/titles below are shipped literals, frozen.
// Nothing here binds the placeholder PlaylistApi, DI S6a or entry
// install; no draft_* identity, secret migration untouched.
package com.tavro.core

import com.tavro.data.local.PlaybackHistoryEntity
import com.tavro.data.local.WatchlistEntity
import com.tavro.data.repository.Playlist
import com.tavro.data.repository.PlaylistItem

object SystemPlaylists {

    const val WATCHLIST_ID: String = "system_watchlist"
    const val CONTINUE_WATCHING_ID: String = "system_continue_watching"
    const val FAVORITES_ID: String = "system_favorites"

    /** allPlaylists verbatim: user playlists first (tombstones
     *  filtered again here even if caller passed raw), then Saved
     *  Watchlist / In Progress / Favorites only when non-empty,
     *  whole list sorted lastPlayedAt DESC then createdAt DESC —
     *  note the sort applies to user rows too, so "user first" only
     *  survives among equal timestamps. Favorites are watchlist rows
     *  whose mediaId is in [favoriteIds] (a favorite not in the
     *  watchlist never surfaces). Continue-watching de-dupes by
     *  mediaId keeping the first (latest) row. */
    fun compose(
        userPlaylists: List<Playlist>,
        watchlist: List<WatchlistEntity>,
        continueWatching: List<PlaybackHistoryEntity>,
        favoriteIds: Set<String>,
    ): List<Playlist> {
        val result = mutableListOf<Playlist>()

        result.addAll(userPlaylists.filterNot { it.isDeleted })

        if (watchlist.isNotEmpty()) {
            result.add(
                Playlist(
                    id = WATCHLIST_ID,
                    title = "Saved Watchlist",
                    items = watchlist.map { watchlistItem(it) },
                    createdAt = watchlist.firstOrNull()?.addedTimestamp ?: 0L,
                    isSystem = true,
                ),
            )
        }

        if (continueWatching.isNotEmpty()) {
            result.add(
                Playlist(
                    id = CONTINUE_WATCHING_ID,
                    title = "In Progress",
                    items = continueWatching.distinctBy { it.mediaId }.map { historyItem(it) },
                    createdAt = continueWatching.firstOrNull()?.lastWatchedTimestamp ?: 0L,
                    lastPlayedAt = continueWatching.firstOrNull()?.lastWatchedTimestamp ?: 0L,
                    isSystem = true,
                ),
            )
        }

        if (favoriteIds.isNotEmpty()) {
            val favItems = watchlist.filter { it.mediaId in favoriteIds }.map { watchlistItem(it) }
            if (favItems.isNotEmpty()) {
                result.add(
                    Playlist(
                        id = FAVORITES_ID,
                        title = "Favorites",
                        items = favItems,
                        isSystem = true,
                    ),
                )
            }
        }

        return result.sortedWith(
            compareByDescending<Playlist> { it.lastPlayedAt }
                .thenByDescending { it.createdAt },
        )
    }

    private fun watchlistItem(w: WatchlistEntity): PlaylistItem = PlaylistItem(
        mediaId = w.mediaId,
        title = PlaylistMutations.cleanTitle(w.title),
        posterUrl = w.posterUrl,
        backdropUrl = w.backdropUrl,
        isTvSeries = w.mediaType.equals("TV_SERIES", ignoreCase = true) ||
            w.mediaType.equals("ANIME", ignoreCase = true),
        year = w.year,
    )

    private fun historyItem(h: PlaybackHistoryEntity): PlaylistItem = PlaylistItem(
        mediaId = h.mediaId,
        title = PlaylistMutations.cleanTitle(h.title),
        posterUrl = h.posterUrl,
        backdropUrl = h.backdropUrl,
        isTvSeries = h.seasonNumber != null || h.episodeNumber != null ||
            h.mediaType?.contains("tv", ignoreCase = true) == true,
        seasonNumber = h.seasonNumber,
        episodeNumber = h.episodeNumber,
        episodeTitle = h.episodeTitle?.replace('+', ' ')?.trim(),
        provider = h.provider,
        episodeData = h.episodeData,
    )
}
