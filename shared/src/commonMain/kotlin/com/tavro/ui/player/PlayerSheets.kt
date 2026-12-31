// Expert CG round21 (sascio): PlayerSheets whole-file common migration,
// verbatim from :app PlayerSheets.kt (head cadcc6e) minus the four
// quality/debrid logic functions, which stay caller-side (see seams).
// Deltas only (caller/platform seams):
// - Quality filter logic is a CALLER PARAM, not copied here:
//   [SourcesListContent] takes matchesStreamCategory; the :app
//   matchesCategory/isDebridStream/formatResolutionBadge/
//   getDebridStatusLabel (incl. every 4K/1080p/720p label rule) stay
//   platform-side and the screen caller adapts them in. No resolution
//   cap or label semantics are invented in common: the null default is
//   a compile-bridge only (filter pills inert, every count = total),
//   caller MUST supply the real predicate or filtering silently does
//   nothing. Same for [PlayerSheetsBadgeSeams]: dynamic config badges
//   (BadgeConfigRepository/BadgeMatcher), resolution badge, debrid
//   badge label and the p2p-request probe are caller-resolved; defaults
//   are degraded (no dynamic/debrid pills, resolution label verbatim,
//   torrent check minus the :core extractP2pStreamRequest clause).
// - LocalContext.isLowEndHardware -> platformIsLowEndDevice() (CC
//   precedent), GlassStyle -> com.tavro.core, java.util.Locale dropped
//   (uppercase()/lowercase() on ASCII tags, same result).
// Fits shell sheets slot (Layer 14) via PlayerGlassModalSheet +
// SourcesListContent, and closes the already-landed common
// PlayerSidePanel SOURCES tab call to SourcesListContent.
// PR #77 combine: exclude whole PlayerSheets.kt copy except the four
// caller-side logic functions named above, which remain :app-owned.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.tavro.core.GlassStyle
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.details.downloads.DownloadTokens
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.ApplyWindowBlurEffect
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.HairlineWidth
import com.tavro.ui.theme.LocalAmoledMode
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.LocalUiBlurEnabled
import com.tavro.ui.theme.ShapeS
import com.tavro.ui.theme.ShapeXS
import com.tavro.ui.theme.SignalFair
import com.tavro.ui.theme.SignalGood
import com.tavro.ui.theme.SignalPoor
import com.tavro.ui.theme.platformIsLowEndDevice
import com.tavro.ui.theme.originPopoverReveal
import com.tavro.ui.theme.tabularNumbers

enum class SourceSortOption(val label: String) {
    BEST_MATCH("Best Match"),
    SIZE_DESC("Size (Largest)"),
    SIZE_ASC("Size (Smallest)"),
    SEEDERS("Seeders"),
    LATENCY("Latency")
}

enum class StreamCategoryFilter(val label: String) {
    ALL("All"),
    DEBRID("Debrid"),
    P2P("P2P"),
    Q_4K("4K"),
    Q_1080P("1080p"),
    Q_720P("720p")
}

fun cleanReleaseTitle(title: String): String {
    if (title.isBlank()) return title
    var cleaned = title
    // Strip trailing container extensions
    cleaned = cleaned.replace(Regex("""\.(mkv|mp4|avi|webm|ts)$""", RegexOption.IGNORE_CASE), "")
    // Strip tracker tags
    cleaned = cleaned.replace(Regex("""\[(?:eztv|rarbg|tgx|yts[.\w]*|torrentgalaxy|psa|qxr)\]""", RegexOption.IGNORE_CASE), "")
    // Strip 32..64 char hex infohashes
    cleaned = cleaned.replace(Regex("""\[[a-f0-9]{32,64}\]""", RegexOption.IGNORE_CASE), "")
    cleaned = cleaned.replace(Regex("""\b[a-f0-9]{40}\b""", RegexOption.IGNORE_CASE), "")
    // Strip trailing provider mode indicators like (Debrid/P2P) or (P2P)
    cleaned = cleaned.replace(Regex("""\((?:Debrid/P2P|P2P)\)""", RegexOption.IGNORE_CASE), "")
    // Preserve audio channels like 5.1, 7.1, 2.0 before replacing dots
    cleaned = cleaned
        .replace("5.1", "AUDIO5X1")
        .replace("7.1", "AUDIO7X1")
        .replace("2.0", "AUDIO2X0")
    cleaned = cleaned
        .replace('.', ' ')
        .replace('_', ' ')
        .replace("AUDIO5X1", "5.1")
        .replace("AUDIO7X1", "7.1")
        .replace("AUDIO2X0", "2.0")
    cleaned = cleaned.replace(Regex("""\s+"""), " ").trim()
    return cleaned.ifBlank { title }
}

fun parseSizeToBytes(sizeStr: String?): Long {
    if (sizeStr.isNullOrBlank()) return 0L
    val cleaned = sizeStr.replace(",", "").replace("~", "").trim().uppercase()
        .replace("GIB", "GB").replace("MIB", "MB").replace("TIB", "TB").replace("KIB", "KB")
    val regex = Regex("""([\d.]+)\s*(TB|GB|MB|KB|BYTES|B)?""")
    val match = regex.find(cleaned) ?: return 0L
    val value = match.groupValues[1].toDoubleOrNull() ?: return 0L
    val unit = match.groupValues[2]
    return when (unit) {
        "TB" -> (value * 1024.0 * 1024.0 * 1024.0 * 1024.0).toLong()
        "GB" -> (value * 1024.0 * 1024.0 * 1024.0).toLong()
        "MB" -> (value * 1024.0 * 1024.0).toLong()
        "KB" -> (value * 1024.0).toLong()
        else -> value.toLong()
    }
}

/**
 * Caller-resolved badge seams for the sources sheets. The :app logic
 * (dynamic badge config/matcher, resolution-badge mapping, debrid
 * detection + status label, p2p-request probe) stays platform-side;
 * defaults here are degraded compile-bridges, see file header.
 */
data class PlayerSheetsBadgeSeams(
    /** Dynamic config badge labels for a server (caller: BadgeMatcher). */
    val resolveDynamicBadgeLabels: (ServerSourceOption) -> List<String> = { emptyList() },
    /** Resolution pill text; default is the raw label verbatim. */
    val resolveResolutionBadge: (ServerSourceOption) -> String? = { server ->
        server.resolutionLabel.takeIf { it.isNotBlank() && !it.equals("Auto", ignoreCase = true) }
    },
    /** Non-null = debrid pill with this label (caller: isDebridStream + getDebridStatusLabel). */
    val resolveDebridBadgeLabel: (ServerSourceOption) -> String? = { null },
    /** Torrent/p2p seeds-pill gate; default is the verbatim metadata check
     *  minus the :core extractP2pStreamRequest clause, caller may OR it in. */
    val isP2pStream: (ServerSourceOption) -> Boolean = { server ->
        server.isTorrent || server.streamSource.infoHash != null ||
            server.streamSource.url.startsWith("magnet:", ignoreCase = true) ||
            server.streamSource.url.startsWith("torrent:", ignoreCase = true) ||
            server.streamSource.url.startsWith("torrent://", ignoreCase = true) ||
            (server.seeders ?: 0) > 0 || (server.streamSource.seeders ?: 0) > 0
    }
)

@Composable
fun StreamBadgePill(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = TavroColors.TextWhite88,
    backgroundColor: Color = PlayerTokens.VideoOverlayGlassBase,
    borderColor: Color = PlayerTokens.VideoOverlayGlassBorder,
    leadingDotColor: Color? = null
) {
    Box(
        modifier = modifier
            .clip(ShapeS)
            .background(backgroundColor)
            .border(HairlineWidth, borderColor, ShapeS)
            .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor)
                )
            }
            Text(
                text = text,
                style = PlayerTokens.TooltipLabel.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ).tabularNumbers(),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SourceSortDropdown(
    selectedSort: SourceSortOption,
    onSelectSort: (SourceSortOption) -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current
    val chevronAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = PlayerTokens.EaseOut),
        label = "sortChevronAngle"
    )

    Box(modifier = modifier.wrapContentSize()) {
        Box(
            modifier = Modifier
                .wrapContentWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .tvFocusable(shape = PlayerTokens.RadiusSmall)
                .playerPressable(
                    role = Role.DropdownList,
                    onClickLabel = "Sort sources: ${selectedSort.label}",
                    onClick = { isExpanded = !isExpanded }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .wrapContentWidth()
                    .height(Dimens.chipHeight)
                    .sheetGlass(shape = PlayerTokens.RadiusSmall)
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    modifier = Modifier.wrapContentWidth()
                ) {
                    Text(
                        text = "Sort: ${selectedSort.label}",
                        color = Color.White,
                        style = PlayerTokens.PillText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = TavroColors.TextWhite72,
                        modifier = Modifier
                            .size(Dimens.iconS)
                            .graphicsLayer { rotationZ = chevronAngle }
                    )
                }
            }
        }

        if (isExpanded) {
            val density = LocalDensity.current
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, with(density) { Dimens.spacing48.roundToPx() }),
                onDismissRequest = { isExpanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Box(
                    modifier = Modifier
                        .originPopoverReveal(visible = true, pivotFractionX = 1f, pivotFractionY = 0f)
                        .widthIn(min = 176.dp, max = 232.dp)
                        .sheetGlass(PlayerTokens.RadiusMedium)
                        .padding(Dimens.spacing4)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)) {
                        SourceSortOption.values().forEach { sortOpt ->
                            val isSelected = sortOpt == selectedSort
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Dimens.minTouchTarget)
                                    .clip(PlayerTokens.RadiusSmall)
                                    .background(if (isSelected) TavroColors.SurfacePressed else Color.Transparent)
                                    .tvFocusable(shape = PlayerTokens.RadiusSmall)
                                    .playerPressable(
                                        role = Role.Button,
                                        onClickLabel = sortOpt.label
                                    ) {
                                        onSelectSort(sortOpt)
                                        isExpanded = false
                                    }
                                    .padding(horizontal = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = sortOpt.label,
                                    color = Color.White,
                                    style = PlayerTokens.RowTitle.copy(fontSize = 13.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.iconS)
                                            .clip(PlayerTokens.RadiusCircle)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = PlayerTokens.LabelDark,
                                            modifier = Modifier.size(Dimens.iconXS)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hero Card for the highest-ranked stream recommendation.
 */
@Composable
fun StreamHeroCard(
    server: ServerSourceOption,
    isSelected: Boolean,
    badgeLabel: String = "Recommended",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeSeams: PlayerSheetsBadgeSeams = PlayerSheetsBadgeSeams()
) {
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember { platformIsLowEndDevice() }
    val containerBg = when {
        isSelected -> Color.White.copy(alpha = 0.10f)
        !uiBlurEnabled || isLowEnd -> TavroGlassTokens.fallbackFill(isAmoled)
        else -> TavroGlassTokens.cardFill(isAmoled)
    }
    val containerBorder = if (isSelected) Color.White.copy(alpha = 0.45f) else TavroColors.HairlineBorder

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PlayerTokens.RadiusMedium)
            .background(containerBg)
            .border(HairlineWidth, containerBorder, PlayerTokens.RadiusMedium)
            .tvFocusable(shape = PlayerTokens.RadiusMedium, onClick = onClick)
            .playerPressable(
                role = Role.Button,
                onClickLabel = "Select recommended source: ${server.serverName}",
                onClick = onClick
            )
            .padding(Dimens.spacing16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                modifier = Modifier.weight(1f)
            ) {
                val badgeBrush = if (isSelected) {
                    SolidColor(Color.White)
                } else {
                    SolidColor(TavroColors.SurfaceElevated)
                }
                Box(
                    modifier = Modifier
                        .clip(ShapeS)
                        .background(badgeBrush)
                        .border(
                            HairlineWidth,
                            if (isSelected) Color.White else TavroColors.HairlineBorder,
                            ShapeS
                        )
                        .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4)
                ) {
                    Text(
                        text = badgeLabel,
                        style = AppTypography.badge,
                        color = if (isSelected) PlayerTokens.LabelDark else TavroColors.TextWhite88,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .clip(ShapeS)
                            .background(TavroColors.SurfaceSelected)
                            .border(HairlineWidth, TavroColors.HairlineBorderActive, ShapeS)
                            .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4)
                    ) {
                        Text(
                            text = "Now playing",
                            style = AppTypography.badge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeCheckCircle)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = PlayerTokens.LabelDark,
                        modifier = Modifier.size(PlayerTokens.IconCheck)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing12))

        Text(
            text = formatServerPrimaryTitle(server),
            style = PlayerTokens.RowTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        StreamSourceBadgeGroup(
            server = server,
            resolutionAlpha = 0.16f,
            resolutionBorderAlpha = 0.30f,
            maxAddons = Int.MAX_VALUE,
            badgeSeams = badgeSeams
        )
    }
}

private fun formatServerPrimaryTitle(server: ServerSourceOption): String {
    val fallback = cleanReleaseTitle(server.serverName).ifBlank { server.serverName }
    return com.tavro.ui.components.formatServerHierarchyTitle(
        primaryServer = server.primaryServer,
        subServer = server.subServer,
        fallbackName = fallback
    )
}

@Composable
private fun StreamSourceBadgeGroup(
    server: ServerSourceOption,
    resolutionAlpha: Float,
    resolutionBorderAlpha: Float,
    maxAddons: Int,
    badgeSeams: PlayerSheetsBadgeSeams = PlayerSheetsBadgeSeams()
) {
    // Dynamic, config-driven badges (docs/BADGE_CONFIG.md) are
    // caller-resolved via badgeSeams; legacy pills below are
    // deduplicated against these labels.
    val dynamicBadges = remember(server, badgeSeams) {
        badgeSeams.resolveDynamicBadgeLabels(server).take(6)
    }
    val dynamicLabels = remember(dynamicBadges) {
        dynamicBadges.map { it.lowercase() }.toSet()
    }
    fun alreadyShown(text: String?): Boolean =
        text != null && dynamicLabels.contains(text.lowercase())

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        modifier = Modifier.fillMaxWidth()
    ) {
        dynamicBadges.forEach { label ->
            val isHdrVisual = label.contains("HDR", ignoreCase = true) ||
                label.contains("Vision", ignoreCase = true) ||
                label.contains("Atmos", ignoreCase = true)
            if (isHdrVisual) {
                StreamBadgePill(
                    text = label,
                    textColor = GoldAccent,
                    borderColor = GoldAccent.copy(alpha = 0.35f),
                )
            } else {
                StreamBadgePill(
                    text = label,
                    textColor = Color.White,
                    backgroundColor = Color.White.copy(alpha = resolutionAlpha),
                    borderColor = Color.White.copy(alpha = resolutionBorderAlpha),
                )
            }
        }
        badgeSeams.resolveResolutionBadge(server)?.takeIf { !alreadyShown(it) }?.let { res ->
            StreamBadgePill(
                text = res,
                textColor = Color.White,
                backgroundColor = Color.White.copy(alpha = resolutionAlpha),
                borderColor = Color.White.copy(alpha = resolutionBorderAlpha)
            )
        }
        server.streamTypeBadge?.takeIf { it.isNotBlank() }?.let { st ->
            StreamBadgePill(text = st)
        }
        server.languageBadge?.takeIf { it.isNotBlank() }?.let { lang ->
            StreamBadgePill(text = lang)
        }
        server.sourceType?.takeIf { it.isNotBlank() }?.let { srcType ->
            StreamBadgePill(text = srcType)
        }
        if (!server.hdrType.isNullOrBlank() && !alreadyShown(server.hdrType)) {
            StreamBadgePill(
                text = server.hdrType,
                textColor = GoldAccent,
                borderColor = GoldAccent.copy(alpha = 0.35f)
            )
        }
        if (!server.codec.isNullOrBlank() && !alreadyShown(server.codec)) {
            StreamBadgePill(text = server.codec)
        }
        val audioText = server.audioFormat?.takeIf { it.isNotBlank() }
            ?: if (server.languageBadge.isNullOrBlank()) server.audioBadge else null
        if (!audioText.isNullOrBlank() && !alreadyShown(audioText)) {
            StreamBadgePill(text = audioText)
        }
        server.technicalTags.take(2).filter { !alreadyShown(it) }.forEach { tag ->
            StreamBadgePill(text = tag)
        }
        if (!server.size.isNullOrBlank()) {
            StreamBadgePill(text = server.size)
        }
        val debridBadgeLabel = badgeSeams.resolveDebridBadgeLabel(server)
        if (debridBadgeLabel != null) {
            StreamBadgePill(
                text = debridBadgeLabel,
                textColor = Color.White,
                backgroundColor = TavroColors.SurfaceElevated,
                borderColor = TavroColors.HairlineBorderActive
            )
        } else if (badgeSeams.isP2pStream(server)) {
            val seeds = server.seeders ?: server.streamSource.seeders ?: 0
            val seedColor = DownloadTokens.getHealthTierColor(seeds, isDirect = false)
            StreamBadgePill(
                text = "$seeds seeds",
                textColor = seedColor,
                borderColor = seedColor.copy(alpha = 0.30f)
            )
        }
        server.addonNames.take(maxAddons).forEach { addon ->
            StreamBadgePill(
                text = addon,
                textColor = TavroColors.TextWhite82,
                backgroundColor = TavroColors.SurfaceSubtle,
                borderColor = TavroColors.HairlineDivider
            )
        }
        server.latencyMs?.let { latency ->
            if (latency > 0) {
                val dotColor = when {
                    latency < 100L -> SignalGood
                    latency < 300L -> SignalFair
                    else -> SignalPoor
                }
                StreamBadgePill(
                    text = "${latency}ms",
                    textColor = TavroColors.TextWhite88,
                    backgroundColor = PlayerTokens.VideoOverlayGlassBase,
                    borderColor = PlayerTokens.VideoOverlayGlassBorder,
                    leadingDotColor = dotColor
                )
            }
        }
    }
}

/**
 * Single Source Item Row.
 * Unboxed, discrete badges, solid white check circle on active, TV focusable.
 */
@Composable
fun SourceItemRow(
    server: ServerSourceOption,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeSeams: PlayerSheetsBadgeSeams = PlayerSheetsBadgeSeams()
) {
    val rowShape = PlayerTokens.RadiusSmall
    val rowBg = if (isSelected) Color.White.copy(alpha = 0.08f) else Color.Transparent
    val rowBorder = if (isSelected) Color.White.copy(alpha = 0.30f) else Color.Transparent

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(rowShape)
            .background(rowBg)
            .border(if (isSelected) HairlineWidth else 0.dp, rowBorder, rowShape)
            .tvFocusable(shape = rowShape, onClick = onClick)
            .playerPressable(
                role = Role.Button,
                onClickLabel = server.serverName,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = formatServerPrimaryTitle(server),
                        style = PlayerTokens.RowTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .clip(ShapeXS)
                                .background(TavroColors.SurfaceSelected)
                                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                        ) {
                            Text(
                                text = "Now playing",
                                style = AppTypography.badge,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                StreamSourceBadgeGroup(
                    server = server,
                    resolutionAlpha = 0.12f,
                    resolutionBorderAlpha = 0.25f,
                    maxAddons = 2,
                    badgeSeams = badgeSeams
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier.size(PlayerTokens.SizeCheckCircle),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(PlayerTokens.SizeCheckCircle)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = PlayerTokens.LabelDark,
                            modifier = Modifier.size(PlayerTokens.IconCheck)
                        )
                    }
                }
            }
        }

        if (!isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(HairlineWidth)
                    .background(Color.White.copy(alpha = 0.10f))
            )
        }
    }
}

/**
 * Tiered Sources List Content with Category Filter Pills, Sort Dropdown, and Hero Card.
 */
@Composable
fun SourcesListContent(
    servers: List<ServerSourceOption>,
    selectedServer: ServerSourceOption?,
    isSearching: Boolean = false,
    contentTitle: String = "",
    onSelectServer: (ServerSourceOption) -> Unit,
    modifier: Modifier = Modifier,
    // Caller-resolved quality/category filter (:app matchesCategory
    // adapter, closing over hasActiveDebrid). Null = compile-bridge
    // only: pills inert, no label semantics invented here. See header.
    matchesStreamCategory: ((ServerSourceOption, StreamCategoryFilter) -> Boolean)? = null,
    badgeSeams: PlayerSheetsBadgeSeams = PlayerSheetsBadgeSeams()
) {
    var selectedCategory by remember { mutableStateOf(StreamCategoryFilter.ALL) }
    var selectedSort by remember { mutableStateOf(SourceSortOption.BEST_MATCH) }

    val categoryCounts = remember(servers, matchesStreamCategory) {
        StreamCategoryFilter.values().associateWith { filter ->
            if (matchesStreamCategory == null) servers.size
            else servers.count { matchesStreamCategory(it, filter) }
        }
    }

    val filteredServers = remember(servers, selectedCategory, matchesStreamCategory) {
        if (selectedCategory == StreamCategoryFilter.ALL || matchesStreamCategory == null) {
            servers
        } else {
            servers.filter { matchesStreamCategory(it, selectedCategory) }
        }
    }

    val sortedServers = remember(filteredServers, selectedSort) {
        when (selectedSort) {
            SourceSortOption.BEST_MATCH -> filteredServers
            SourceSortOption.SIZE_DESC -> filteredServers.sortedByDescending { parseSizeToBytes(it.size) }
            SourceSortOption.SIZE_ASC -> filteredServers.sortedWith(
                compareBy<ServerSourceOption> {
                    val b = parseSizeToBytes(it.size)
                    if (b <= 0L) Long.MAX_VALUE else b
                }
            )
            SourceSortOption.SEEDERS -> filteredServers.sortedWith(
                compareByDescending<ServerSourceOption> { it.seeders ?: it.streamSource.seeders ?: 0 }
                    .thenByDescending { parseSizeToBytes(it.size) }
            )
            SourceSortOption.LATENCY -> filteredServers.sortedWith(
                compareBy<ServerSourceOption> {
                    val lat = it.latencyMs
                    if (lat != null && lat > 0L) lat else Long.MAX_VALUE
                }.thenByDescending { it.seeders ?: it.streamSource.seeders ?: 0 }
            )
        }
    }

    val heroServer = sortedServers.firstOrNull()
    val remainingServers = remember(sortedServers) {
        if (sortedServers.size > 1) sortedServers.drop(1).distinctBy { it.id } else emptyList()
    }

    val reduceMotion = LocalReduceMotion.current

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
    ) {
        // Category Pills (All, Debrid, P2P, 4K, 1080p, 720p) with live counts
        item(key = "category_filter_row") {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                items(StreamCategoryFilter.values()) { filter ->
                    val isSelected = filter == selectedCategory
                    val count = categoryCounts[filter] ?: 0
                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .tvFocusable(shape = PlayerTokens.RadiusPill)
                            .playerPressable(
                                isWhiteElement = isSelected,
                                onClick = { selectedCategory = filter }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.chipHeight)
                                .clip(PlayerTokens.RadiusPill)
                                .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                .border(HairlineWidth, if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill)
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${filter.label} ($count)",
                                style = PlayerTokens.PillText,
                                color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Header with count & Sort Dropdown
        item(key = "sort_header_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val countText = if (sortedServers.size == 1) "1 source" else "${sortedServers.size} sources"
                Text(
                    text = countText,
                    style = AppGlassTypography.sectionLabel.tabularNumbers(),
                    color = TavroColors.TextWhite72,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                SourceSortDropdown(
                    selectedSort = selectedSort,
                    onSelectSort = { selectedSort = it }
                )
            }
        }

        // Empty state
        if (sortedServers.isEmpty()) {
            item(key = "empty_sources_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing40, horizontal = Dimens.spacing24),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No sources found for ${selectedCategory.label}",
                        style = PlayerTokens.SheetSubtitle,
                        color = TavroColors.TextWhite72
                    )
                }
            }
        } else {
            // Hero / Recommended Stream Card at top
            if (heroServer != null) {
                item(key = "hero_stream_${heroServer.id}") {
                    val isSelected = heroServer.id == selectedServer?.id
                    Box(modifier = Modifier.padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4)) {
                        StreamHeroCard(
                            server = heroServer,
                            isSelected = isSelected,
                            badgeLabel = if (selectedSort == SourceSortOption.BEST_MATCH) "Recommended" else "Top match",
                            onClick = { onSelectServer(heroServer) },
                            badgeSeams = badgeSeams
                        )
                    }
                }
            }

            // Remaining Streams
            items(remainingServers, key = { it.id }) { server ->
                val isSelected = server.id == selectedServer?.id
                SourceItemRow(
                    server = server,
                    isSelected = isSelected,
                    onClick = { onSelectServer(server) },
                    badgeSeams = badgeSeams
                )
            }
        }

        // STILL SEARCHING Footer
        item(key = "searching_footer") {
            AnimatedVisibility(
                visible = isSearching,
                enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else 150)),
                exit = if (reduceMotion) {
                    fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
                } else {
                    fadeOut(tween(PlayerTokens.SourcesFooterFadeMs)) +
                        shrinkVertically(tween(PlayerTokens.SourcesFooterCollapseMs, easing = PlayerTokens.EaseIn))
                }
            ) {
                SearchingFooter(count = servers.size)
            }
        }
    }
}


/**
 * "STILL SEARCHING" Footer (Section 4.2).
 * Three 4 dp dots pulsing in a wave (static when Reduce Motion is enabled).
 */
@Composable
fun SearchingFooter(count: Int) {
    val reduceMotion = LocalReduceMotion.current
    val waveProgress = if (reduceMotion) {
        0.25f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "searchWave")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(PlayerTokens.SourcesFooterWaveCycleMs.toInt(), easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveProgress"
        )
        anim
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.minTouchTarget)
            .padding(horizontal = Dimens.spacing16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            modifier = Modifier.weight(1f)
        ) {
            repeat(3) { idx ->
                val alpha = if (reduceMotion) {
                    0.60f
                } else {
                    val offset = (waveProgress - (idx * 0.166f)).let { if (it < 0f) it + 1f else it }
                    (0.30f + 0.70f * (0.5f + 0.5f * kotlin.math.sin(offset * 2 * kotlin.math.PI.toFloat()))).coerceIn(0.3f, 1f)
                }
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeActiveDot)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = alpha))
                )
            }
            Spacer(modifier = Modifier.width(Dimens.spacing4))
            Text(
                text = "Finding more sources",
                style = PlayerTokens.SheetSubtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing8))
        Text(
            text = "$count found",
            style = PlayerTokens.Timecode.copy(fontSize = 12.sp),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Dedicated Portrait/Modal Glass Bottom Sheet.
 * 28dp top corners, 0.5dp top-edge hairline, 36x4dp handle, 60% scrim.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerGlassModalSheet(
    onDismissRequest: () -> Unit,
    sheetState: androidx.compose.material3.SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = remember { platformIsLowEndDevice() }
    val effectiveBlur = uiBlurEnabled && !isLowEnd
    val containerBg = TavroGlassTokens.resolveSheetContainerColor(
        isLiquidGlass = isLiquidGlass,
        isAmoled = isAmoled,
        blurEnabled = effectiveBlur
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        sheetMaxWidth = Dimens.maxSheetWidth,
        shape = PlayerTokens.RadiusBottomSheet,
        containerColor = containerBg,
        tonalElevation = 0.dp,
        scrimColor = if (isLiquidGlass) Color.Black.copy(alpha = 0.42f) else PlayerTokens.SheetScrim,
        dragHandle = {
            com.tavro.ui.components.TavroSheetDragHandle(
                isLiquidGlass = isLiquidGlass,
                isAmoled = isAmoled
            )
        }
    ) {
        CompositionLocalProvider(
            LocalPlayerHazeState provides null
        ) {
            com.tavro.ui.components.IsolateSeparateWindowOverlayLocals {
                val isDismissingSheet = com.tavro.ui.theme.rememberIsSheetDismissing(sheetState)
                ApplyWindowBlurEffect(enabled = effectiveBlur, dismissing = isDismissingSheet)
                content()
            }
        }
    }
}
