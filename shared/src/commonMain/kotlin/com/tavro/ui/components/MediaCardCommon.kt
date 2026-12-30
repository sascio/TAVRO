package com.tavro.ui.components

// Slice B extraction (sascio): formatImdbScoreValue + MediaCardTitleAndRatingRow
// verbatim from ui-push MediaCard.kt; java.util.Locale String.format replaced by
// pure one-decimal rounding, painterResource named arg fixed for CMP.
// PR #77: when MediaCard.kt lands, exclude these two decls from it (duplicate-decl break otherwise).
import tavro.generated.resources.Res
import tavro.generated.resources.ic_imdb_logo_badge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.tavro.core.CardScaleMode
import com.tavro.ui.theme.AppHeadingFontFamily
import com.tavro.ui.theme.AppSmallFontFamily
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TextPrimary
import org.jetbrains.compose.resources.painterResource

/**
 * Formats a raw rating string (e.g. "8.4", "8.37", "7.9/10") into a normalized
 * single-decimal score out of 10 (e.g. "8.4"), or null if absent/zero.
 */
fun formatImdbScoreValue(rawRating: String?): String? {
    if (rawRating.isNullOrBlank()) return null
    val cleaned = rawRating.trim()
        .removeSuffix("/10")
        .removePrefix("★")
        .trim()
    val numeric = cleaned.toDoubleOrNull() ?: return null
    if (numeric <= 0.0 || numeric > 10.0) return null
    val rounded = kotlin.math.round(numeric * 10.0) / 10.0
    val whole = rounded.toInt()
    val tenth = kotlin.math.round((rounded - whole) * 10.0).toInt()
    return "$whole.$tenth"
}

/**
 * Approved Split Ledger caption rendered below vertical catalog cards across all 3 sizes:
 *
 *   Title (up to 2 lines,    |  [IMDb]
 *   baseline-aligned)        |   8.4
 *
 * Uses a 0.5dp hairline divider and stacks the real IMDb logo badge cleanly above the
 * tabular-nums score so long titles never get squeezed into illegible fragments like "The Hun...".
 */
@Composable
fun MediaCardTitleAndRatingRow(
    title: String,
    rawRating: String?,
    scaleMode: CardScaleMode,
    modifier: Modifier = Modifier
) {
    val scoreValue = remember(rawRating) { formatImdbScoreValue(rawRating) }
    val titleFontSize = CardDimensions.titleFontSize(scaleMode)
    val titleLineHeight = CardDimensions.titleLineHeight(scaleMode)
    val ratingFontSize = CardDimensions.ratingFontSize(scaleMode)
    val imdbLogoHeight = CardDimensions.imdbLogoHeight(scaleMode)
    val dividerGap = when (scaleMode) {
        CardScaleMode.COMPACT -> 6.dp
        CardScaleMode.BALANCED -> 7.dp
        CardScaleMode.FLAGSHIP -> 8.dp
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppHeadingFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleFontSize,
                lineHeight = titleLineHeight,
                letterSpacing = (-0.015).em,
                color = TextPrimary,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (scoreValue != null) {
            Spacer(modifier = Modifier.width(dividerGap))

            Box(
                modifier = Modifier
                    .width(Dimens.HairlineWidth)
                    .fillMaxHeight()
                    .padding(vertical = 1.dp)
                    .background(TavroColors.HairlineDivider)
            )

            Spacer(modifier = Modifier.width(dividerGap))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxHeight()
            ) {
                Image(
                    painter = painterResource(Res.drawable.ic_imdb_logo_badge),
                    contentDescription = "IMDb",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(imdbLogoHeight)
                        .aspectRatio(256f / 129f)
                        .clip(RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.height(2.5.dp))
                Text(
                    text = scoreValue,
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = ratingFontSize,
                        lineHeight = ratingFontSize,
                        letterSpacing = 0.01.em,
                        color = Color.White.copy(alpha = 0.96f),
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
