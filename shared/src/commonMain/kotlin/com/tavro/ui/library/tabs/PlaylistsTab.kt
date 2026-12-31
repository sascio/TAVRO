// Expert V round5 (sascio): PR77 kmp/ui-conversion@68c7dd0 whole-file verbatim, destination absent at e428e5c.
// Deps landed: LibraryGlassIconTile/Pill (H extraction), PlaylistMosaic, TavroGlassDialog, Playlist, sanitizeTitle,
// theme tokens member-checked, 12/12 string resources present in composeResources. Unwired, compile UNVERIFIED.
package com.tavro.ui.library.tabs

import tavro.generated.resources.Res
import tavro.generated.resources.action_cancel
import tavro.generated.resources.library_action_delete
import tavro.generated.resources.library_create_collection
import tavro.generated.resources.library_create_playlist
import tavro.generated.resources.library_delete_playlist_message
import tavro.generated.resources.library_delete_playlist_title
import tavro.generated.resources.library_new_playlist
import tavro.generated.resources.library_new_playlist_desc
import tavro.generated.resources.library_playlists_empty_subtitle
import tavro.generated.resources.library_playlists_empty_title
import tavro.generated.resources.library_titles_many
import tavro.generated.resources.library_titles_one

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavro.data.repository.Playlist
import com.tavro.ui.components.TavroGlassDialog
import com.tavro.ui.library.LibraryColors
import com.tavro.ui.library.LibraryTypography
import com.tavro.ui.library.components.LibraryGlassIconTile
import com.tavro.ui.library.components.LibraryGlassPill
import com.tavro.ui.library.components.PlaylistMosaic
import com.tavro.ui.library.sanitizeTitle
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.LocalNavigationLayout
import com.tavro.ui.theme.LocalWindowDimensions
import com.tavro.ui.theme.ShapeCard
import com.tavro.ui.theme.gpuStaggeredEntrance
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberAdaptiveHorizontalPadding
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

@Composable
fun PlaylistsTab(
    playlists: List<Playlist>,
    onSelectPlaylist: (Playlist) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    gridState: LazyGridState,
    onDeletePlaylist: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }
    val revealedKeys = remember { mutableSetOf<Any>() }

    if (playlistToDelete != null) {
        val target = playlistToDelete!!
        TavroGlassDialog(
            onDismissRequest = { playlistToDelete = null },
            title = stringResource(Res.string.library_delete_playlist_title),
            message = stringResource(Res.string.library_delete_playlist_message, sanitizeTitle(target.title)),
            confirmText = stringResource(Res.string.library_action_delete),
            dismissText = stringResource(Res.string.action_cancel),
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                val id = target.id
                playlistToDelete = null
                onDeletePlaylist?.invoke(id)
            },
            onDismiss = { playlistToDelete = null }
        )
    }

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    val gridColumns = windowDimensions.posterGridColumns(
        minItemWidth = 165.dp,
        gap = Dimens.spacing16,
        minCols = 2,
        maxCols = 5,
        reservedStartDp = navLayout.sideRailStartClearance
    )

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(gridColumns),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        contentPadding = rememberAdaptiveHorizontalPadding(
            baseStart = windowDimensions.horizontalMargin,
            baseEnd = windowDimensions.horizontalMargin,
            top = Dimens.spacing12,
            bottom = navLayout.recommendedBottomContentPadding
        ),
        modifier = modifier.fillMaxSize()
    ) {
        if (playlists.isEmpty()) {
            item(
                key = "empty_playlists_state",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LibraryGlassIconTile(
                        icon = Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        size = Dimens.spacing48,
                        radius = 16.dp,
                        iconSize = Dimens.iconL,
                        hazeState = hazeState
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                    Text(
                        text = stringResource(Res.string.library_playlists_empty_title),
                        style = LibraryTypography.title15,
                        color = LibraryColors.TextWhite
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Text(
                        text = stringResource(Res.string.library_playlists_empty_subtitle),
                        style = LibraryTypography.metadata11,
                        color = TavroColors.TextWhite54,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Dimens.spacing24)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing20))
                    LibraryGlassPill(
                        text = stringResource(Res.string.library_create_playlist),
                        icon = Icons.Outlined.Add,
                        isPrimary = true,
                        onClick = onCreatePlaylistClick,
                        hazeState = hazeState
                    )
                }
            }
        }

        itemsIndexed(
            items = playlists,
            key = { _, pl -> "playlist_${pl.id}" }
        ) { index, playlist ->
            StaggeredPlaylistTile(
                index = index,
                playlist = playlist,
                revealedKeys = revealedKeys,
                onClick = { onSelectPlaylist(playlist) },
                onLongClick = if (!playlist.isSystem && onDeletePlaylist != null) {
                    { playlistToDelete = playlist }
                } else null
            )
        }

        if (playlists.isNotEmpty()) {
            item(key = "new_playlist_tile") {
                NewPlaylistTile(
                    onClick = onCreatePlaylistClick,
                    hazeState = null
                )
            }
        }
    }
}

/**
 * Uniform Square Playlist tile:
 * - Square cover with 16dp radius and 0.5dp hairline border (clean artwork, no redundant badge duplicate)
 * - 2x2 collage of first 4 posters
 * - Title 15sp Medium white
 * - Subline 12sp tabular muted white
 */
@Composable
private fun StaggeredPlaylistTile(
    index: Int,
    playlist: Playlist,
    revealedKeys: MutableSet<Any>,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val posters = remember(playlist.items) {
        playlist.items.mapNotNull { it.posterUrl ?: it.backdropUrl }.take(4)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(
                key = "pl_${playlist.id}",
                index = index,
                revealedKeys = revealedKeys
            )
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(ShapeCard)
                .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, ShapeCard)
                .background(LibraryColors.Surface)
        ) {
            PlaylistMosaic(
                posters = posters,
                cornerRadius = 0.dp,
                overlayAlpha = 0.28f,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Text(
            text = sanitizeTitle(playlist.title),
            style = LibraryTypography.title15,
            color = LibraryColors.TextWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing2))

        val countLabel = if (playlist.items.size == 1) {
            stringResource(Res.string.library_titles_one)
        } else {
            stringResource(Res.string.library_titles_many, playlist.items.size)
        }
        Text(
            text = countLabel,
            style = LibraryTypography.rowSubline.copy(color = TavroColors.TextWhite54).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Trailing "New playlist" tile with dashed 0.5dp hairline border.
 */
@Composable
private fun NewPlaylistTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val createPlaylistLabel = stringResource(Res.string.library_new_playlist_desc)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClickLabel = createPlaylistLabel,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(ShapeCard)
                .background(Color.White.copy(alpha = 0.05f))
                .drawBehind {
                    val strokeWidth = TavroGlassTokens.HairlineWidth.toPx()
                    val cornerRadiusPx = 16.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.25f),
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        ),
                        cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            LibraryGlassIconTile(
                icon = Icons.Outlined.Add,
                contentDescription = null,
                size = Dimens.spacing40,
                radius = 12.dp,
                iconSize = Dimens.iconM,
                hazeState = hazeState
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Text(
            text = stringResource(Res.string.library_new_playlist),
            style = LibraryTypography.title15,
            color = LibraryColors.TextWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing2))

        Text(
            text = stringResource(Res.string.library_create_collection),
            style = LibraryTypography.rowSubline.copy(color = TavroColors.TextWhite54),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
