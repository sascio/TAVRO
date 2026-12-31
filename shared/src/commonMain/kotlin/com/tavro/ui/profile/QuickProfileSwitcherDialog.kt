// Expert GG round49 (sascio, 2026-12-31). Head 5f868de per task.
// Compile UNVERIFIED. UNWIRED staging assembly of shipped :app
// QuickProfileSwitcherDialog.kt (569L, FZ census slice #5) onto landed
// commonMain parts: ProfileAvatarImage/AvatarWithThinRing (sibling
// staging file), ProfileGlassTokens, glass overlay host + Dialog
// fallback, PlatformBackHandler, ApplyWindowBlurEffect, theme
// tokens/motion, haze.
// Caller seams ONLY, identity/opaque ids only: profiles arrive as the
// [QuickProfileItem] projection (opaque id + display fields + lock
// flag) — never UserProfile, so no pin/pinHash/cosmetic key can reach
// this file, and no repository is read or written here. Selection,
// unlock and manage are hoisted callbacks carrying the opaque id;
// shipped unlockProfile+selectProfile ordering is the caller's duty
// inside onSelectProfile (see contract). The PIN unlock UI itself is
// the caller's unlockContent slot (secret side stays caller-owned);
// the shipped banner backdrop is the caller's bannerBackdrop slot,
// pre-resolved to a title + accent flag (held cosmetics untouched).
// Deltas vs shipped: BackHandler -> PlatformBackHandler (landed
// expect); GlassStyle data.preferences -> com.tavro.core (landed);
// HairlineDivider has no landed commonMain decl (landed
// ProfileGlassComponents header claims ui.components, grep finds
// none), so a private wrapper reproduces the shipped body over
// ProfileGlassTokens — delete it when that extraction lands.
// Strings: shipped literals verbatim; shared-key audit in
// PROFILE-AVATAR-SWITCHER-CONTRACT.md (no new keys, disjoint lane).
package com.tavro.ui.profile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tavro.core.GlassStyle
import com.tavro.ui.components.IsolateSeparateWindowOverlayLocals
import com.tavro.ui.components.PlatformBackHandler
import com.tavro.ui.components.RegisterInWindowGlassOverlay
import com.tavro.ui.components.rememberWindowSafeGlassOverlayHost
import com.tavro.ui.components.tvFocusable
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.ApplyWindowBlurEffect
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.LocalGlassStyle
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeDialog
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeL
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroLiquidGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.adaptiveGlassPressable
import com.tavro.ui.theme.adaptiveHorizontalSafePadding
import com.tavro.ui.theme.glassElevationShadow
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.rememberWindowDimensions
import com.tavro.ui.theme.tavroGlassCard
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Identity-minimal switcher row projection. [id] and [avatarId] are
 * opaque; [bannerTitle]/[hasAccentBackdrop] are caller-pre-resolved
 * display facts (no cosmetic key, no entitlement read here);
 * [isPinLocked] is a flag only (no pin/hash ever crosses this seam).
 */
data class QuickProfileItem(
    val id: String,
    val name: String,
    val avatarId: String,
    val typeDisplayName: String,
    val isKids: Boolean = false,
    val isPinLocked: Boolean = false,
    val bannerTitle: String? = null,
    val hasAccentBackdrop: Boolean = false,
    val avatarExternalUnlocked: Boolean = false,
)

/** What tapping a row does (shipped click branch, pure). */
enum class QuickProfileAction {
    /** Already active: dismiss only, no selection callback. */
    DISMISS_ONLY,

    /** Inactive + PIN-locked: unlock first, select only on success. */
    REQUEST_UNLOCK,

    /** Inactive + unlocked: select (caller unlock-then-selects). */
    SELECT,
}

fun quickProfileAction(
    item: QuickProfileItem,
    activeProfileId: String?,
): QuickProfileAction = when {
    item.id == activeProfileId -> QuickProfileAction.DISMISS_ONLY
    item.isPinLocked -> QuickProfileAction.REQUEST_UNLOCK
    else -> QuickProfileAction.SELECT
}

/** Row subtitle source (shipped precedence: banner > kids > type). */
enum class QuickProfileSubtitleKind { BANNER, KIDS, TYPE }

fun quickProfileSubtitleKind(item: QuickProfileItem): QuickProfileSubtitleKind = when {
    !item.bannerTitle.isNullOrBlank() -> QuickProfileSubtitleKind.BANNER
    item.isKids -> QuickProfileSubtitleKind.KIDS
    else -> QuickProfileSubtitleKind.TYPE
}

fun quickProfileSubtitle(item: QuickProfileItem): String =
    when (quickProfileSubtitleKind(item)) {
        QuickProfileSubtitleKind.BANNER -> item.bannerTitle.orEmpty()
        QuickProfileSubtitleKind.KIDS -> "Kids profile"
        QuickProfileSubtitleKind.TYPE -> item.typeDisplayName
    }

/** Avatar ring accent: opaque-prefix check only, no entitlement read. */
fun quickProfileRingIsAccent(avatarId: String): Boolean =
    avatarId.startsWith("gift:")

/** Trailing badges (shipped: lock chip and/or Active pill). */
data class QuickProfileBadges(val showLock: Boolean, val showActive: Boolean)

fun quickProfileBadges(item: QuickProfileItem, isActive: Boolean): QuickProfileBadges =
    QuickProfileBadges(showLock = item.isPinLocked, showActive = isActive)

/** Dialog enter/exit values (shipped formulas verbatim, pure). */
data class QuickProfileDialogMotion(
    val scrimAlpha: Float,
    val cardScale: Float,
    val cardTranslationY: Float,
)

fun quickProfileDialogMotion(
    animVal: Float,
    isLiquidGlass: Boolean,
    reduceMotion: Boolean,
): QuickProfileDialogMotion {
    val targetScrim =
        if (isLiquidGlass) TavroLiquidGlassTokens.DialogScrimAlpha else TavroGlassTokens.ScrimAlpha
    val initialScale =
        if (isLiquidGlass) TavroMotionTokens.LiquidDialogInitialScale else TavroMotionTokens.DialogInitialScale
    return QuickProfileDialogMotion(
        scrimAlpha = if (reduceMotion) targetScrim else (targetScrim * animVal).coerceIn(0f, targetScrim),
        cardScale = if (reduceMotion) 1f else initialScale + (1f - initialScale) * animVal,
        cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * (if (isLiquidGlass) 28f else 24f),
    )
}

/**
 * Quick Profile Switcher Dialog adhering to [TavroGlassTokens] and
 * GPU dialog motion (shipped visual verbatim).
 *
 * @param onSelectProfile opaque id of the chosen profile. Caller must
 *   preserve shipped ordering: unlock-then-select, for both the plain
 *   SELECT path and after a successful unlockContent flow.
 * @param unlockContent caller PIN-unlock slot: (item, onDismiss,
 *   onUnlocked). Shown over the switcher; onUnlocked selects +
 *   dismisses (shipped). If null, locked taps go to [onRequestUnlock]
 *   and the switcher stays open.
 * @param bannerBackdrop caller backdrop slot for rows whose
 *   [QuickProfileItem.hasAccentBackdrop] is true; animate = isActive
 *   is the caller's to derive from the item it is handed plus
 *   [activeProfileId] capture.
 * @param resolveAvatarModel / [externalAvatarContent] forwarded to
 *   [AvatarWithThinRing]/[ProfileAvatarImage] seams.
 */
@Composable
fun QuickProfileSwitcherDialog(
    profiles: List<QuickProfileItem>,
    activeProfileId: String?,
    onDismissRequest: () -> Unit,
    onManageProfilesClick: () -> Unit,
    onSelectProfile: (String) -> Unit,
    hazeState: HazeState? = null,
    onRequestUnlock: (String) -> Unit = {},
    unlockContent: (@Composable (
        item: QuickProfileItem,
        onDismiss: () -> Unit,
        onUnlocked: () -> Unit,
    ) -> Unit)? = null,
    bannerBackdrop: (@Composable (QuickProfileItem) -> Unit)? = null,
    resolveAvatarModel: (AvatarImageRequest) -> Any? = { null },
    externalAvatarContent: (@Composable (AvatarImageRequest) -> Unit)? = null,
) {
    var pendingUnlockProfile by remember { mutableStateOf<QuickProfileItem?>(null) }
    val reduceMotion = LocalReduceMotion.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            dialogAnim.animateTo(
                targetValue = 1f,
                animationSpec = if (isLiquidGlass) {
                    TavroMotionTokens.SpringLiquidDialogEnter
                } else {
                    TavroMotionTokens.SpringDialogScale
                }
            )
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(onFinished: () -> Unit) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            onFinished()
        }
    }

    val animVal = dialogAnim.value
    val scrimTint = if (isLiquidGlass) TavroLiquidGlassTokens.DialogScrimTint else Color.Black
    val motion = quickProfileDialogMotion(animVal, isLiquidGlass, reduceMotion)

    val renderSwitcherBody: @Composable (HazeState?) -> Unit = { activeHaze ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimTint.copy(alpha = motion.scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateDismiss { onDismissRequest() } }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .widthIn(max = if (windowDims.isWideViewport) 480.dp else Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        alpha = animVal.coerceIn(0f, 1f)
                        scaleX = motion.cardScale
                        scaleY = motion.cardScale
                        translationY = motion.cardTranslationY
                    }
                    .glassElevationShadow(
                        cornerRadius = TavroGlassTokens.RadiusDialog,
                        elevationAlpha = if (isLiquidGlass) 0.36f else 0.22f,
                        ambientBlur = 20.dp,
                        ambientDrop = 10.dp
                    )
                    .tavroGlassCard(
                        shape = ShapeDialog,
                        hazeState = activeHaze ?: hazeState,
                        useSpecularBrush = true
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    QuickProfileSwitcherHeader(
                        onClose = { animateDismiss { onDismissRequest() } },
                    )

                    QuickProfileHairlineDivider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing20),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            profiles.forEach { item ->
                                QuickProfileSwitcherRow(
                                    item = item,
                                    isActive = item.id == activeProfileId,
                                    bannerBackdrop = bannerBackdrop,
                                    resolveAvatarModel = resolveAvatarModel,
                                    externalAvatarContent = externalAvatarContent,
                                    onClick = {
                                        when (quickProfileAction(item, activeProfileId)) {
                                            QuickProfileAction.REQUEST_UNLOCK ->
                                                if (unlockContent != null) {
                                                    pendingUnlockProfile = item
                                                } else {
                                                    onRequestUnlock(item.id)
                                                }
                                            QuickProfileAction.SELECT ->
                                                animateDismiss {
                                                    onSelectProfile(item.id)
                                                    onDismissRequest()
                                                }
                                            QuickProfileAction.DISMISS_ONLY ->
                                                animateDismiss { onDismissRequest() }
                                        }
                                    },
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing24))

                        QuickProfileManageButton(
                            isLiquidGlass = isLiquidGlass,
                            onClick = {
                                animateDismiss {
                                    onDismissRequest()
                                    onManageProfilesClick()
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    val overlayHost = rememberWindowSafeGlassOverlayHost()
    val overlayKey = remember { Any() }

    if (overlayHost != null) {
        PlatformBackHandler { animateDismiss { onDismissRequest() } }
        RegisterInWindowGlassOverlay(
            host = overlayHost,
            key = overlayKey,
            visible = true
        ) { hostHaze ->
            renderSwitcherBody(hostHaze)
        }
    } else {
        Dialog(
            onDismissRequest = { animateDismiss { onDismissRequest() } },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            IsolateSeparateWindowOverlayLocals {
                ApplyWindowBlurEffect(dismissing = isClosing)
                renderSwitcherBody(null)
            }
        }
    }

    pendingUnlockProfile?.let { target ->
        unlockContent?.invoke(
            target,
            { pendingUnlockProfile = null },
            {
                onSelectProfile(target.id)
                pendingUnlockProfile = null
                onDismissRequest()
            },
        )
    }
}

@Composable
private fun QuickProfileSwitcherHeader(
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.spacing24, end = Dimens.spacing12, top = Dimens.spacing16, bottom = Dimens.spacing16),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Who's watching?",
                style = AppGlassTypography.sheetTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Dimens.spacing4))
            Text(
                text = "Choose a profile",
                style = AppGlassTypography.sheetSubtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing8))

        Box(
            modifier = Modifier
                .size(Dimens.minTouchTarget)
                .adaptiveGlassPressable(
                    liquidSwellScale = 1.08f,
                    frostedScaleDown = TavroMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = "Close",
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(TavroColors.SurfaceSubtle)
                    .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close",
                    tint = TavroColors.TextWhite72,
                    modifier = Modifier.size(Dimens.iconM),
                )
            }
        }
    }
}

@Composable
private fun QuickProfileSwitcherRow(
    item: QuickProfileItem,
    isActive: Boolean,
    bannerBackdrop: (@Composable (QuickProfileItem) -> Unit)?,
    resolveAvatarModel: (AvatarImageRequest) -> Any?,
    externalAvatarContent: (@Composable (AvatarImageRequest) -> Unit)?,
    onClick: () -> Unit,
) {
    val badges = quickProfileBadges(item, isActive)
    val subtitleKind = quickProfileSubtitleKind(item)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(ShapeL)
            .background(if (isActive) TavroColors.SurfaceHigh else TavroColors.SurfaceSubtle)
            .border(
                width = if (isActive) 1.5.dp else TavroGlassTokens.HairlineWidth,
                color = when {
                    isActive -> Color.White
                    item.hasAccentBackdrop -> GoldAccent.copy(alpha = 0.35f)
                    else -> TavroGlassTokens.HairlineBorder
                },
                shape = ShapeL,
            )
            .pressable(
                scaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                this.role = Role.Tab
                this.selected = isActive
            }
            .tvFocusable(shape = ShapeL),
    ) {
        if (item.hasAccentBackdrop && bannerBackdrop != null) {
            Box(modifier = Modifier.matchParentSize()) {
                bannerBackdrop(item)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarWithThinRing(
                avatarId = item.avatarId,
                avatarSize = 44.dp,
                ringGap = 2.dp,
                ringBorderWidth = if (isActive) 1.5.dp else TavroGlassTokens.HairlineWidth,
                ringColor = if (quickProfileRingIsAccent(item.avatarId)) {
                    GoldAccent.copy(alpha = 0.65f)
                } else {
                    Color.White.copy(alpha = 0.28f)
                },
                isSelected = isActive,
                showSelectedCheck = false,
                externalUnlocked = item.avatarExternalUnlocked,
                resolveModel = resolveAvatarModel,
                externalContent = externalAvatarContent,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = if (isActive) Color.White else TavroColors.TextWhite88,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                if (subtitleKind == QuickProfileSubtitleKind.BANNER) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(GoldAccent),
                        )
                        Text(
                            text = quickProfileSubtitle(item),
                            style = AppGlassTypography.caption.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = TavroColors.TextWhite82,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = quickProfileSubtitle(item),
                        style = AppGlassTypography.caption.copy(
                            fontSize = 11.sp,
                            color = TavroColors.TextWhite54,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (badges.showLock || badges.showActive) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (badges.showLock) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(
                                    TavroGlassTokens.HairlineWidth,
                                    TavroGlassTokens.HairlineBorder,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = "PIN",
                                tint = TavroColors.TextWhite82,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    if (badges.showActive) {
                        Box(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(
                                    TavroGlassTokens.HairlineWidth,
                                    Color.White.copy(alpha = 0.26f),
                                    ShapeFull,
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Active",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = Color.White,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickProfileManageButton(
    isLiquidGlass: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .adaptiveGlassPressable(
                liquidSwellScale = 1.03f,
                frostedScaleDown = TavroMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(if (isLiquidGlass) Color.White.copy(alpha = 0.95f) else Color.White)
            .tvFocusable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                tint = TavroColors.TextDark,
                modifier = Modifier.size(Dimens.iconM)
            )
            Spacer(modifier = Modifier.width(Dimens.spacing8))
            Text(
                text = "Manage Profiles",
                style = AppGlassTypography.primaryButton,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Shipped HairlineDivider body; delete when its extraction lands. */
@Composable
private fun QuickProfileHairlineDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        thickness = ProfileGlassTokens.HairlineWidthDp,
        color = ProfileGlassTokens.HairlineDivider,
        modifier = modifier
    )
}
