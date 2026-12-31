// Expert DF round27 settings lane (sascio): head e285e93, PR77 68c7dd0.
// Brand marks extracted verbatim from PR77 IntegrationConnectDialogs.kt so
// IntegrationsSettingsPage can land presence-only without the OAuth connect
// dialogs (auth lane, last). No secret/identity here. When the connect
// dialogs land they MUST reuse these and drop their PR77 copies (PR77
// exclusion: IntegrationConnectDialogs wordmark section). Compile UNVERIFIED.
package com.tavro.ui.settings.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import org.jetbrains.compose.resources.painterResource
import tavro.generated.resources.Res
import tavro.generated.resources.ic_simkl_wordmark

/**
 * Vector emblem representing the Trakt checkmark badge.
 */
@Composable
fun TraktBrandEmblem(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = CornerRadius(w * 0.26f, h * 0.26f)

        drawRoundRect(
            color = Color(0xFFED1C24),
            size = this.size,
            cornerRadius = corner
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.02f, h * 0.02f),
            size = Size(w * 0.96f, h * 0.96f),
            cornerRadius = CornerRadius(w * 0.24f, h * 0.24f),
            style = Stroke(width = (w * 0.04f).coerceAtLeast(1f))
        )

        drawCircle(
            color = Color.White,
            radius = w * 0.27f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = w * 0.085f)
        )

        val checkPath = Path().apply {
            moveTo(w * 0.37f, h * 0.51f)
            lineTo(w * 0.47f, h * 0.60f)
            lineTo(w * 0.65f, h * 0.40f)
        }
        drawPath(
            path = checkPath,
            color = Color.White,
            style = Stroke(
                width = w * 0.095f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * Crisp emblem + monochrome wordmark lockup for Trakt.tv cards and dialogs.
 */
@Composable
fun TraktBrandWordmark(
    emblemSize: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        TraktBrandEmblem(size = emblemSize)
        Text(
            text = "Trakt",
            style = AppTypography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.02).em,
                color = TavroColors.TextWhite96
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Crisp monochrome white Simkl wordmark without artificial color gradients.
 */
@Composable
fun SimklGradientWordmark(
    height: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = Res.drawable.ic_simkl_wordmark),
        contentDescription = "Simkl",
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(TavroColors.TextWhite96),
        modifier = modifier
            .height(height)
            .aspectRatio(720f / 176f)
    )
}

