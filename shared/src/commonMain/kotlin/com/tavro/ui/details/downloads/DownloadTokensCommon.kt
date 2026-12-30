package com.tavro.ui.details.downloads

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.Accent
import com.tavro.ui.theme.Background
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroRadii
import com.tavro.ui.theme.TextPrimary
import com.tavro.ui.theme.TextSecondary
import com.tavro.ui.theme.TextTertiary

/**
 * Pure-common extraction of DownloadTokens (sascio): token vals/constants,
 * getHealthTierColor and extractResolution only. StreamItem-bound members
 * (identity/dedup/rank/pills/hierarchy) and editorialPress/indicators stay
 * held with the PR #77 DownloadTokens remainder.
 */
object DownloadTokens {
    // Colors
    val sheetBackground: Color = Background
    val heroSurface: Color = TextPrimary
    val onHero: Color = TavroColors.TextDark
    val textPrimary: Color = TextPrimary
    val textSecondary: Color = TextSecondary
    val textMuted: Color = TextTertiary
    val accentCrimson: Color = Accent
    val hairline: Color = TavroColors.HairlineDivider
    val pressedSurface: Color = TavroColors.SurfaceSubtle
    val heroPressed: Color = TavroColors.SurfaceHigh
    val scrimColor: Color = Color.Black.copy(alpha = TavroGlassTokens.ScrimAlpha)
    val dragHandleColor: Color = Color.White.copy(alpha = 0.28f)

    // Dimensions (aligned to 4dp/8dp grid & TavroRadii)
    val hairlineHeight = Dimens.HairlineWidth
    val sheetCornerRadius = TavroRadii.sheet
    val dragHandleWidth = Dimens.dragHandleWidth
    val dragHandleHeight = Dimens.dragHandleHeight
    val contentPaddingHorizontal = Dimens.spacing20
    val contentPaddingTop = Dimens.spacing20
    val contentPaddingBottom = Dimens.spacing16
    const val sheetMaxHeightRatio = 0.85f

    val heroCornerRadius = TavroRadii.l
    val heroPaddingHorizontal = Dimens.spacing20
    val heroPaddingVertical = Dimens.spacing16
    val heroGapBottom = Dimens.spacing4

    val pillHeight = Dimens.buttonHeight
    val pillCornerRadius = 999.dp

    val rowMinHeight = Dimens.spacing64
    val rowPaddingVertical = Dimens.spacing16

    val tabSpacing = Dimens.spacing20
    val tabPaddingBottom = Dimens.spacing8
    val tabGapAbove = Dimens.spacing16
    val tabGapBelow = Dimens.spacing12
    val tabUnderlineHeight = Dimens.StrokeWidthEmphasized

    // Durations & Tuning Constants
    const val DIRECT_SOURCE_SEED_THRESHOLD = 100
    const val DISMISS_DELAY_MS = 140L
    const val SHIMMER_DURATION_MS = 1200
    const val COUNT_UP_DURATION_MS = 240
    const val ENTRANCE_HEADER_FADE_MS = Motion.DurationEnter
    const val ENTRANCE_TABS_DELAY_MS = 40
    const val ENTRANCE_HERO_DELAY_MS = 80
    const val ENTRANCE_ROW_STAGGER_MS = 20
    const val ENTRANCE_ROW_MAX_STAGGER_INDEX = Motion.MaxStaggerIndex
    const val ENTRANCE_ROW_DURATION_MS = Motion.DurationEnter
    const val TAB_TEXT_COLOR_DURATION_MS = Motion.DurationExit
    const val TAB_CHANGE_OUT_DURATION_MS = Motion.DurationMicro
    const val TAB_CHANGE_IN_DURATION_MS = Motion.DurationPopoverEnter

    /**
     * Seed health tiers:
     * - 100 or more seeds: textPrimary (#FFFFFF)
     * - 10 to 99 seeds: textSecondary (#9A9BA8)
     * - Under 10 seeds: textMuted (#6B6C78)
     * - Direct sources always use textPrimary.
     */
    fun getHealthTierColor(seeds: Int?, isDirect: Boolean): Color {
        if (isDirect) return textPrimary
        val s = seeds ?: 0
        return when {
            s >= 100 -> textPrimary
            s >= 10 -> textSecondary
            else -> textMuted
        }
    }

    /**
     * Extracts resolution from quality or stream title/name (e.g., "4K 2160p", "1080p", "720p", "480p").
     */
    fun extractResolution(quality: String?, fallbackName: String? = null): String? {
        quality?.takeIf { it.isNotBlank() }?.let { extractResolutionFromSingle(it) }?.let { return it }
        fallbackName?.takeIf { it.isNotBlank() }?.let { extractResolutionFromSingle(it) }?.let { return it }
        return quality?.trim()?.takeIf { Regex("""\b\d{3,4}[pP]\b""").containsMatchIn(it) }
    }

    private fun extractResolutionFromSingle(target: String): String? {
        val upper = target.uppercase()
        when {
            Regex("""\b2160P?\b""").containsMatchIn(upper) -> return "4K 2160p"
            Regex("""\b1440P?\b""").containsMatchIn(upper) -> return "1440p"
            Regex("""\b1080P?\b""").containsMatchIn(upper) -> return "1080p"
            Regex("""\b720P?\b""").containsMatchIn(upper) -> return "720p"
            Regex("""\b480P?\b""").containsMatchIn(upper) -> return "480p"
            Regex("""\b360P?\b""").containsMatchIn(upper) -> return "360p"
        }
        val stripped = upper.replace(Regex("""\b(?:4KHDHUB|DS4K|HDRIP|HDTS|HDTV|HDTC|HDCAM)\b"""), " ")
        return when {
            Regex("""\b(?:4K|UHD)\b""").containsMatchIn(stripped) || stripped.contains("4KHDR") -> "4K 2160p"
            Regex("""\b2K\b""").containsMatchIn(stripped) -> "1440p"
            Regex("""\bFHD\b""").containsMatchIn(stripped) -> "1080p"
            Regex("""\bHD\b""").containsMatchIn(stripped) -> "720p"
            Regex("""\bSD\b""").containsMatchIn(stripped) -> "480p"
            else -> null
        }
    }

}

enum class DownloadTab(val title: String) {
    ALL("All"),
    P2P("P2P"),
    DIRECT("Direct")
}

enum class StreamDownloadState {
    IDLE,
    STARTING,
    ADDED
}

/**
 * Common reduce-motion: LocalReduceMotion only. The Android
 * Settings.Global.ANIMATOR_DURATION_SCALE probe from the original is not
 * carried into commonMain (documented delta; platform probe can return as
 * an expect/actual if sascio wants it).
 */
@Composable
fun isReduceMotion(): Boolean = LocalReduceMotion.current
