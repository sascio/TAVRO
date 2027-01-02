// Expert Y round6 (sascio): extraction PR77 LibraryViewModel.kt lines 32-90 (models only;
// AndroidViewModel/repository body held). Destination absent at e428e5c, no decl clash.
// Rebind: LibrarySortOrder labelRes @StringRes Int + com.tavro.Res -> CMP StringResource +
// tavro.generated.resources.Res (SavedWallTab stringResource(it.labelRes) requires it;
// 3/3 sort strings in composeResources). Unlocks SavedWallTab model deps. Compile UNVERIFIED.
package com.tavro.ui.library

import com.tavro.core.model.MediaType
import org.jetbrains.compose.resources.StringResource
import tavro.generated.resources.Res
import tavro.generated.resources.library_sort_recently_added
import tavro.generated.resources.library_sort_release_date
import tavro.generated.resources.library_sort_title

enum class LibrarySection(val label: String) {
    DOWNLOADS("Downloads"),
    SAVED("Saved"),
    PLAYLIST("Playlist")
}

enum class DownloadsSubFilter(val label: String) {
    ALL("All Downloads"),
    MOVIES("Movies"),
    TV_SERIES("TV Series"),
    ACTIVE("Active")
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    WATCHLIST("Watchlist"),
    HISTORY("History"),
    FAVORITES("Favorites"),
    DOWNLOADS("Downloads"),
    WATCHING("Watching"),
    TO_BE_WATCHED("To Be Watched"),
    COMPLETED("Completed")
}

enum class LibrarySortOrder(
    val label: String,
    val labelRes: StringResource
) {
    RECENTLY_ADDED("Recently Added", Res.string.library_sort_recently_added),
    TITLE("Title (A-Z)", Res.string.library_sort_title),
    RELEASE_DATE("Release Date", Res.string.library_sort_release_date)
}

data class LibraryItem(
    val id: String,
    val mediaId: String,
    val title: String,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val posterUrl: String?,
    val backdropUrl: String?,
    val mediaType: MediaType,
    val rating: Double?,
    val year: Int?,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val isWatchlist: Boolean = false,
    val isHistory: Boolean = false,
    val isFavorite: Boolean = false,
    val status: String = "TO_BE_WATCHED", // TO_BE_WATCHED, WATCHING, COMPLETED
    val provider: String? = null,
    val episodeData: String? = null,
    val timestamp: Long = 0L
) {
    val progress: Float
        get() = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
