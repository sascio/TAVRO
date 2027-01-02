// TAVRO expert AP round10 (sascio): details sections extraction,
// base b663ec4, verbatim from PR77 MediaDetailsScreen.kt ExpandableOverview
// 3734-3773 + EpisodesPaginationButtons 4096-4213 +
// buildDetailRecommendations 4704-4724 + CastGallerySection 4839-4913
// (decls absent at b663ec4; future MediaDetailsScreen landing reuses).
// Deltas only: ExpandableOverview/CastGallerySection private -> internal
// (same-module reuse, bodies unchanged). buildDetailRecommendations was
// already non-composable pure logic in PR77, kept exact.
// Deps landed at b663ec4: mediaDetailsGlassSurface (AL/Big8),
// AppAsyncImage (model/contentDescription/contentScale/titleForFallback),
// pressable, LocalReduceMotion, AppTypography bodyLarge/labelLarge/
// titleMedium/labelSmall, AppFontFamily, TavroMotionTokens
// .SpringAccordionSize, Dimens spacing4/8/12/16/minTouchTarget/
// HairlineWidth, ShapeM, TextPrimary/TextTertiary/TextWhite72,
// CastMember/MediaDetail/MediaItem/MediaType (recommendations +
// anilistRecommendations fields, AniListRecommendationEntry fields
// anilistId/title/posterUrl/bannerUrl/year checked), Res.string
// details_more/less/prev/next_episodes_range/cast_and_crew.
// Delegate check: ExpandableOverview var-by-remember x2 ->
// getValue+setValue imports both present below. Unwired, no new expect.
// Compile UNVERIFIED; lead push + CI gate.
// PR77: exclude these 4 decls from MediaDetailsScreen at combine.
package com.tavro.ui.details

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.core.model.CastMember
import com.tavro.core.model.MediaDetail
import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import com.tavro.ui.components.AppAsyncImage
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextTertiary
import com.tavro.ui.theme.TextWhite72
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import tavro.generated.resources.Res
import tavro.generated.resources.details_cast_and_crew
import tavro.generated.resources.details_less
import tavro.generated.resources.details_more
import tavro.generated.resources.details_next_episodes_range
import tavro.generated.resources.details_prev_episodes_range

@Composable
internal fun ExpandableOverview(overview: String?) {
    if (overview.isNullOrBlank()) return
    val reduceMotion = LocalReduceMotion.current
    var expanded by remember(overview) { mutableStateOf(false) }
    var canExpand by remember(overview) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = overview,
            style = AppTypography.bodyLarge,
            color = TextWhite72,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { textLayoutResult ->
                if (!expanded) {
                    canExpand = textLayoutResult.hasVisualOverflow || textLayoutResult.lineCount > 3
                }
            },
            modifier = Modifier.animateContentSize(
                animationSpec = if (reduceMotion) snap() else TavroMotionTokens.SpringAccordionSize
            )
        )
        if (canExpand) {
            Box(
                modifier = Modifier
                    .heightIn(min = Dimens.minTouchTarget)
                    .pressable { expanded = !expanded },
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(if (expanded) Res.string.details_less else Res.string.details_more),
                    style = AppTypography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
internal fun EpisodesPaginationButtons(
    safeChunkIndex: Int,
    chunkCount: Int,
    chunkSize: Int,
    totalEpisodes: Int,
    hazeState: HazeState? = null,
    onSelectChunk: (Int) -> Unit,
    onScrolled: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chunkCount <= 1) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (safeChunkIndex > 0) {
            val prevStart = (safeChunkIndex - 1) * chunkSize + 1
            val prevEnd = safeChunkIndex * chunkSize
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.minTouchTarget)
                    .mediaDetailsGlassSurface(
                        shape = ShapeM,
                        hazeState = hazeState,
                        alphaFill = 0.08f
                    )
                    .pressable {
                        onSelectChunk(safeChunkIndex - 1)
                        onScrolled()
                    }
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(Res.string.details_prev_episodes_range, prevStart, prevEnd),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (safeChunkIndex < chunkCount - 1) {
            val nextStart = (safeChunkIndex + 1) * chunkSize + 1
            val nextEnd = minOf((safeChunkIndex + 2) * chunkSize, totalEpisodes)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.minTouchTarget)
                    .mediaDetailsGlassSurface(
                        shape = ShapeM,
                        hazeState = hazeState,
                        alphaFill = 0.12f
                    )
                    .border(
                        width = Dimens.HairlineWidth,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.15f)
                            )
                        ),
                        shape = ShapeM
                    )
                    .pressable {
                        onSelectChunk(safeChunkIndex + 1)
                        onScrolled()
                    }
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = stringResource(Res.string.details_next_episodes_range, nextStart, nextEnd),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

internal fun buildDetailRecommendations(detail: MediaDetail): List<MediaItem> {
    val tmdbRecs = detail.recommendations
    val seenTitles = tmdbRecs
        .mapNotNull { it.title.trim().lowercase().takeIf { t -> t.isNotEmpty() } }
        .toSet()
    val anilistRecs = detail.anilistRecommendations.mapNotNull { rec ->
        val key = rec.title.trim().lowercase()
        if (key.isEmpty() || key in seenTitles) return@mapNotNull null
        MediaItem(
            id = "anilist:${rec.anilistId}",
            title = rec.title,
            url = "https://anilist.co/anime/${rec.anilistId}",
            posterUrl = rec.posterUrl,
            backdropUrl = rec.bannerUrl,
            type = MediaType.ANIME,
            year = rec.year,
            provider = "anilist"
        )
    }
    return tmdbRecs + anilistRecs
}

@Composable
internal fun CastGallerySection(
    castMembers: List<CastMember>,
    onCastClick: (CastMember) -> Unit
) {
    if (castMembers.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.details_cast_and_crew),
            style = AppTypography.titleMedium,
            color = TextPrimary,
            modifier = Modifier
                .padding(horizontal = Dimens.spacing16)
                .padding(bottom = Dimens.spacing8)
                .semantics { heading() }
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.spacing16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(castMembers, key = { index, it -> "${it.name}_${it.character}_$index" }) { _, cast ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(80.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .pressable(
                            onClick = { onCastClick(cast) },
                            role = Role.Button,
                            onClickLabel = cast.name
                        )
                        .padding(vertical = 4.dp)
                ) {
                    AppAsyncImage(
                        model = cast.profileUrl,
                        contentDescription = cast.name,
                        contentScale = ContentScale.Crop,
                        titleForFallback = cast.name,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    // Fixed footer height keeps Cast rail height identical whether character text exists or not
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top
                    ) {
                        Text(
                            text = cast.name,
                            style = AppTypography.labelSmall.copy(lineHeight = 14.sp),
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cast.character.orEmpty(),
                            style = AppTypography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
