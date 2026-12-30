package com.tavro.ui.components
// formatImdbScoreValue + MediaCardTitleAndRatingRow live in MediaCardCommon.kt (same package); do not redeclare here.

import tavro.generated.resources.Res
import tavro.generated.resources.media_card_imdb_a11y
import tavro.generated.resources.media_type_anime
import tavro.generated.resources.media_type_live_tv
import tavro.generated.resources.media_type_movie
import tavro.generated.resources.media_type_series

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.core.CardScaleMode
import com.tavro.ui.library.sanitizeTitle
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.SurfaceLow
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.LocalWindowDimensions

/**
 * Artwork-first vertical 2:3 catalog card with phone-width normalization, subtle top
 * catchlight rim illumination, tactile GPU press feedback, and the Split Ledger caption.
 */
@Composable
fun MediaCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val scaleMode = LocalCardScaleMode.current
    val windowDimensions = LocalWindowDimensions.current
    val cardWidth = CardDimensions.verticalWidth(scaleMode, windowDimensions.widthDp)
    val cardShape = RoundedCornerShape(CardDimensions.posterCornerRadius(scaleMode))
    val titleTopGap = CardDimensions.titleTopSpacing(scaleMode)
    val badgePadding = if (scaleMode == CardScaleMode.COMPACT) 6.dp else Dimens.spacing8

    val typeLabel = when (item.type) {
        MediaType.MOVIE -> stringResource(Res.string.media_type_movie)
        MediaType.TV_SERIES -> stringResource(Res.string.media_type_series)
        MediaType.ANIME -> stringResource(Res.string.media_type_anime)
        MediaType.LIVE_TV -> stringResource(Res.string.media_type_live_tv)
    }
    val cleanTitle = remember(item.title) { sanitizeTitle(item.title) }
    val formattedScore = remember(item.rating) { formatImdbScoreValue(item.rating) }
    val imdbA11y = formattedScore?.let { stringResource(Res.string.media_card_imdb_a11y, it) }
    val a11yDescription = buildList {
        add(cleanTitle)
        imdbA11y?.let { add(it) }
        item.year?.let { add(it.toString()) }
        add(typeLabel)
    }.joinToString(", ")

    Column(
        modifier = modifier
            .width(cardWidth)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            }
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleCard,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .tvFocusable(shape = cardShape)
    ) {
        // 2:3 Poster with subtle top catchlight rim matching PosterCard.kt
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(Dimens.posterAspectRatio)
                .clip(cardShape)
                .background(SurfaceLow)
                .border(Dimens.HairlineWidth, TavroColors.HairlineDividerSubtle, cardShape)
                .drawWithCache {
                    val outline = cardShape.createOutline(size, layoutDirection, this)
                    val path = Path().apply { addOutline(outline) }
                    val strokePx = 0.85.dp.toPx()
                    val topCatchlight = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.14f),
                        0.26f to Color.White.copy(alpha = 0.02f),
                        1.0f to Color.Transparent
                    )
                    onDrawWithContent {
                        drawContent()
                        clipPath(path) {
                            drawPath(
                                path = path,
                                brush = topCatchlight,
                                style = Stroke(width = strokePx * 2f)
                            )
                        }
                    }
                }
        ) {
            AppAsyncImage(
                model = item.posterUrl ?: item.backdropUrl,
                contentDescription = null, // decorative - merged in parent semantics
                contentScale = ContentScale.Crop,
                titleForFallback = cleanTitle,
                modifier = Modifier.fillMaxSize()
            )

            ReleaseStatusBadge(
                status = item.releaseStatus,
                releaseDate = item.releaseDate,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(badgePadding)
            )
        }

        Spacer(modifier = Modifier.height(titleTopGap))

        // Split Ledger caption with real IMDb badge tag
        MediaCardTitleAndRatingRow(
            title = cleanTitle,
            rawRating = item.rating,
            scaleMode = scaleMode
        )
    }
}
