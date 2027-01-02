// Expert GC round47 (sascio, 2026-12-31). Head b8e3e73 per task.
// Compile UNVERIFIED. UNWIRED staging assembly of shipped :app
// AddToPlaylistSheet (51L, FZ census slice #3).
// Shipped body is a one-line delegate to MediaDetailsActionSheet
// with initialScreen = ADD_TO_PLAYLIST, but that host is HELD in
// commonMain (Expert X extraction carried SheetScreen + content
// rows only; host resolves PlaylistRepository.getInstance(context)
// internally). Per task seams, NO repository/getInstance here: the
// caller supplies the host composable, this file only builds the
// request/input value and hands it over. When the host lands with
// caller-resolved playlist callbacks, bind it as [host] and the
// shipped call sites (details/home) keep their parameter shape.
// Note: shipped AddToPlaylistSheet accepts durationMinutes but never
// forwards it (host has no such parameter); the request carries it
// so no caller data is lost — host may ignore it, as shipped did.
package com.tavro.ui.library.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tavro.ui.details.sheets.SheetScreen
import dev.chrisbanes.haze.HazeState

/**
 * Everything the add-to-playlist host needs about the title being
 * added. Plain caller-resolved values only; no repository, account
 * or stream field is read or carried here.
 */
data class AddToPlaylistRequest(
    val mediaId: String,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val isTvSeries: Boolean = false,
    val year: Int? = null,
    val durationMinutes: Int? = null,
    val provider: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val episodeData: String? = null,
    val initialScreen: SheetScreen = SheetScreen.ADD_TO_PLAYLIST
)

/** Request plus the sheet callbacks, as handed to the caller host. */
data class AddToPlaylistSheetInput(
    val request: AddToPlaylistRequest,
    val onDismiss: () -> Unit,
    val onPlaylistAction: ((message: String) -> Unit)? = null
)

/** Pure builder pinning the shipped ADD_TO_PLAYLIST entry screen. */
fun addToPlaylistRequest(
    mediaId: String,
    title: String,
    posterUrl: String? = null,
    backdropUrl: String? = null,
    isTvSeries: Boolean = false,
    year: Int? = null,
    durationMinutes: Int? = null,
    provider: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    episodeTitle: String? = null,
    episodeData: String? = null
): AddToPlaylistRequest = AddToPlaylistRequest(
    mediaId = mediaId,
    title = title,
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    isTvSeries = isTvSeries,
    year = year,
    durationMinutes = durationMinutes,
    provider = provider,
    seasonNumber = seasonNumber,
    episodeNumber = episodeNumber,
    episodeTitle = episodeTitle,
    episodeData = episodeData,
    initialScreen = SheetScreen.ADD_TO_PLAYLIST
)

/** Pure builder bundling request + callbacks for the host seam. */
fun addToPlaylistSheetInput(
    mediaId: String,
    title: String,
    posterUrl: String? = null,
    backdropUrl: String? = null,
    isTvSeries: Boolean = false,
    year: Int? = null,
    durationMinutes: Int? = null,
    provider: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    episodeTitle: String? = null,
    episodeData: String? = null,
    onDismiss: () -> Unit,
    onPlaylistAction: ((message: String) -> Unit)? = null
): AddToPlaylistSheetInput = AddToPlaylistSheetInput(
    request = addToPlaylistRequest(
        mediaId = mediaId,
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        isTvSeries = isTvSeries,
        year = year,
        durationMinutes = durationMinutes,
        provider = provider,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle,
        episodeData = episodeData
    ),
    onDismiss = onDismiss,
    onPlaylistAction = onPlaylistAction
)

/**
 * Bottom sheet allowing users to add movies and shows to their
 * custom playlists, or create a new playlist on the fly.
 * Shipped parameter shape verbatim, plus the caller [host] seam
 * that replaces the held MediaDetailsActionSheet delegate: the
 * host receives the built input, modifier and haze state and owns
 * playlist data/actions caller-side.
 */
@Composable
fun AddToPlaylistSheet(
    mediaId: String,
    title: String,
    posterUrl: String? = null,
    backdropUrl: String? = null,
    isTvSeries: Boolean = false,
    year: Int? = null,
    durationMinutes: Int? = null,
    provider: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    episodeTitle: String? = null,
    episodeData: String? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    onDismiss: () -> Unit,
    onPlaylistAction: ((message: String) -> Unit)? = null,
    host: @Composable (AddToPlaylistSheetInput, Modifier, HazeState?) -> Unit
) {
    host(
        addToPlaylistSheetInput(
            mediaId = mediaId,
            title = title,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            isTvSeries = isTvSeries,
            year = year,
            durationMinutes = durationMinutes,
            provider = provider,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            episodeData = episodeData,
            onDismiss = onDismiss,
            onPlaylistAction = onPlaylistAction
        ),
        modifier,
        hazeState
    )
}
