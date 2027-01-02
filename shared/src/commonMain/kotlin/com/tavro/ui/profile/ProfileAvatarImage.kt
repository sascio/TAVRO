// Expert GG round49 (sascio, 2026-12-31). Head 5f868de per task.
// Compile UNVERIFIED. UNWIRED staging assembly of shipped :app
// ProfileAvatarImage.kt (362L, FZ census slice #5) onto landed
// commonMain parts: core normalizeProfileAvatarId/DEFAULT_AVATAR_ID,
// ProfileGlassTokens, theme tokens/motion, coil3 (LocalPlatformContext
// precedent: ui.components.AppAsyncImage).
// Caller seams ONLY, identity/opaque ids only: this file never reads a
// repository, a file, an entitlement, or a cosmetic catalog. The caller
// maps the opaque [AvatarImageRequest] to a coil model via
// [ProfileAvatarImage]'s resolveModel (preset asset / custom file /
// uri / absolute path existence + default fallback are caller/platform
// duties, exactly where shipped LocalContext + CustomAvatarRepository
// lived), and renders any externally-owned avatar (shipped gift:
// branch) via externalContent after deciding unlocked-ness itself.
// Held respected: gifts/entitlements/pixel-art catalog/vault, secret
// side, entry/DI untouched — shipped GiftedAvatarThumbnail +
// AnimatedPixelAvatarImage (~190L) are NOT ported; only their
// locked->default1 / unlocked->external decision is preserved as the
// pure [avatarImageRequest] derivation. AvatarWithThinRing (shipped
// ProfileGlassComponents.kt:557, held in landed extraction only
// because it needs this file) is included verbatim-plus-seams;
// integrator may relocate it into ProfileGlassComponents.kt.
// Strings: shipped literals verbatim; shared-key audit in
// PROFILE-AVATAR-SWITCHER-CONTRACT.md (no new keys, disjoint lane).
package com.tavro.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.tavro.core.DEFAULT_AVATAR_ID
import com.tavro.core.normalizeProfileAvatarId
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.pressable

/** How an opaque avatar id must be resolved by the caller. */
enum class AvatarImageKind {
    /** Blank id: shipped placeholder, never a default preset. */
    BLANK,

    /** default1..default8 preset; caller owns the asset/model. */
    PRESET,

    /** custom:<fileName>; caller owns the file lookup + fallback. */
    CUSTOM,

    /** file:// or content:// uri, passed through opaque. */
    URI,

    /** Leading-/ absolute path; caller owns existence + fallback. */
    ABSOLUTE_PATH,

    /**
     * Externally-owned avatar (shipped gift: prefix) that the caller
     * has already decided is unlocked. Rendered only via the
     * externalContent slot; no entitlement/catalog read here.
     */
    OPAQUE_EXTERNAL,
}

/**
 * Identity-free resolution request. [avatarId] is the opaque id to
 * resolve (preset id for [AvatarImageKind.PRESET], verbatim opaque id
 * otherwise); it carries no profile id, name, or credential.
 */
data class AvatarImageRequest(
    val kind: AvatarImageKind,
    val avatarId: String,
)

/**
 * Shipped decision, pure: blank -> placeholder; gift: + locked ->
 * default preset (shipped effectiveAvatarId fallback); gift: +
 * unlocked -> opaque external; custom:/file://content:///leading-/
 * preserved; anything else normalized to a preset (landed core
 * normalizeProfileAvatarId, default1 for unknown ids).
 * [externalUnlocked] is the caller's entitlement verdict — this file
 * must never compute it.
 */
fun avatarImageRequest(
    rawAvatarId: String,
    externalUnlocked: Boolean = false,
): AvatarImageRequest = when {
    rawAvatarId.isBlank() ->
        AvatarImageRequest(AvatarImageKind.BLANK, rawAvatarId)
    rawAvatarId.startsWith("gift:") ->
        if (externalUnlocked) {
            AvatarImageRequest(AvatarImageKind.OPAQUE_EXTERNAL, rawAvatarId)
        } else {
            AvatarImageRequest(AvatarImageKind.PRESET, DEFAULT_AVATAR_ID)
        }
    rawAvatarId.startsWith("custom:") ->
        AvatarImageRequest(AvatarImageKind.CUSTOM, rawAvatarId)
    rawAvatarId.startsWith("file://") || rawAvatarId.startsWith("content://") ->
        AvatarImageRequest(AvatarImageKind.URI, rawAvatarId)
    rawAvatarId.startsWith("/") ->
        AvatarImageRequest(AvatarImageKind.ABSOLUTE_PATH, rawAvatarId)
    else ->
        AvatarImageRequest(
            AvatarImageKind.PRESET,
            normalizeProfileAvatarId(rawAvatarId),
        )
}

/** What the avatar box renders, given caller seam availability. */
enum class AvatarRenderDecision { PLACEHOLDER, EXTERNAL, MODEL }

/**
 * Shipped branch order, pure: blank placeholder first, then unlocked
 * external, then resolved model, else placeholder. A model load error
 * also lands on placeholder (shipped onError), handled in composition.
 */
fun avatarRenderDecision(
    request: AvatarImageRequest,
    hasExternalContent: Boolean,
    hasModel: Boolean,
): AvatarRenderDecision = when {
    request.kind == AvatarImageKind.BLANK -> AvatarRenderDecision.PLACEHOLDER
    request.kind == AvatarImageKind.OPAQUE_EXTERNAL && hasExternalContent ->
        AvatarRenderDecision.EXTERNAL
    hasModel -> AvatarRenderDecision.MODEL
    else -> AvatarRenderDecision.PLACEHOLDER
}

/**
 * Universal circular profile avatar (shipped visual verbatim).
 *
 * @param resolveModel caller seam: opaque request -> coil model, or
 *   null for placeholder. Preset asset path, custom-file existence and
 *   the shipped default1 fallback all live behind this seam.
 * @param externalContent caller seam for an unlocked externally-owned
 *   avatar; receives the opaque request. Only invoked when
 *   [externalUnlocked] is true.
 * @param animate forwarded to [externalContent] callers via capture;
 *   kept for shipped signature parity (model avatars never animated).
 */
@Composable
fun ProfileAvatarImage(
    avatarId: String,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.spacing48,
    borderColor: Color? = null,
    borderWidth: Dp = 2.dp,
    contentDescription: String? = "Profile Avatar",
    animate: Boolean = true,
    externalUnlocked: Boolean = false,
    resolveModel: (AvatarImageRequest) -> Any? = { null },
    externalContent: (@Composable (AvatarImageRequest) -> Unit)? = null,
) {
    val request = remember(avatarId, externalUnlocked) {
        avatarImageRequest(avatarId, externalUnlocked)
    }
    val imageModel: Any? = remember(request) {
        if (request.kind == AvatarImageKind.OPAQUE_EXTERNAL ||
            request.kind == AvatarImageKind.BLANK
        ) {
            null
        } else {
            resolveModel(request)
        }
    }
    val decision = avatarRenderDecision(
        request = request,
        hasExternalContent = externalContent != null,
        hasModel = imageModel != null,
    )

    Box(
        modifier = modifier
            .size(size)
            .aspectRatio(1f)
            .clip(CircleShape)
            .then(
                if (borderColor != null && borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, CircleShape)
                } else {
                    Modifier
                }
            )
            .background(TavroColors.SurfaceLow),
        contentAlignment = Alignment.Center,
    ) {
        when (decision) {
            AvatarRenderDecision.EXTERNAL -> {
                // animate is the caller's to honor inside the slot.
                Box(modifier = Modifier.fillMaxSize()) {
                    externalContent?.invoke(request)
                }
            }
            AvatarRenderDecision.MODEL -> {
                var isLoadError by remember(imageModel) { mutableStateOf(false) }
                if (isLoadError) {
                    AvatarPlaceholderBox(size = size, contentDescription = contentDescription)
                } else {
                    val context = LocalPlatformContext.current
                    AsyncImage(
                        model = remember(imageModel, context) {
                            ImageRequest.Builder(context)
                                .data(imageModel)
                                .build()
                        },
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        onError = { isLoadError = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            AvatarRenderDecision.PLACEHOLDER ->
                AvatarPlaceholderBox(size = size, contentDescription = contentDescription)
        }
    }
}

/**
 * Shipped ProfileGlassComponents AvatarWithThinRing verbatim, plus the
 * avatar caller seams forwarded to [ProfileAvatarImage]. Held in the
 * landed ProfileGlassComponents extraction only for want of this file.
 */
@Composable
fun AvatarWithThinRing(
    avatarId: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp = Dimens.spacing48,
    ringGap: Dp = Dimens.spacing4,
    ringBorderWidth: Dp = TavroGlassTokens.HairlineWidth,
    ringColor: Color = Color.White.copy(alpha = 0.30f),
    isSelected: Boolean = false,
    showSelectedCheck: Boolean = false,
    isAvatarOption: Boolean = false,
    onClick: (() -> Unit)? = null,
    externalUnlocked: Boolean = false,
    resolveModel: (AvatarImageRequest) -> Any? = { null },
    externalContent: (@Composable (AvatarImageRequest) -> Unit)? = null,
) {
    val reduceMotion = LocalReduceMotion.current
    val outerSize = avatarSize + (ringGap * 2)

    val targetRingColor = if (isSelected) Color.White else ringColor
    val animatedRingColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "ringColor"
    )
    val activeRingWidth = if (isSelected) Dimens.spacing2 else ringBorderWidth

    val baseMod = modifier
        .size(outerSize)
        .aspectRatio(1f)
        .then(
            if (isAvatarOption) {
                Modifier.semantics {
                    this.role = Role.RadioButton
                    this.selected = isSelected
                    this.contentDescription = if (isSelected) "Avatar option, selected" else "Avatar option, not selected"
                }
            } else Modifier
        )
        .then(
            if (onClick != null) {
                Modifier.pressable(
                    scaleDown = TavroMotionTokens.PressScaleLarge,
                    role = if (isAvatarOption) Role.RadioButton else Role.Button,
                    onClick = onClick
                )
            } else Modifier
        )

    Box(
        modifier = baseMod,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(outerSize)
                .aspectRatio(1f)
                .clip(CircleShape)
                .border(
                    width = activeRingWidth,
                    color = animatedRingColor,
                    shape = CircleShape
                )
        )

        ProfileAvatarImage(
            avatarId = avatarId,
            size = avatarSize,
            modifier = Modifier
                .size(avatarSize)
                .aspectRatio(1f),
            borderColor = Color.Transparent,
            borderWidth = 0.dp,
            externalUnlocked = externalUnlocked,
            resolveModel = resolveModel,
            externalContent = externalContent,
        )

        AnimatedVisibility(
            visible = showSelectedCheck && isSelected,
            modifier = Modifier.align(Alignment.BottomEnd),
            enter = if (reduceMotion) fadeIn(snap()) else (scaleIn(tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint), initialScale = 0.85f) + fadeIn(tween(Motion.DurationPopoverEnter))),
            exit = if (reduceMotion) fadeOut(snap()) else (scaleOut(tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint), targetScale = 0.85f) + fadeOut(tween(Motion.DurationPopoverExit)))
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(Dimens.StrokeWidth, ProfileGlassTokens.TextDarkButton, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = ProfileGlassTokens.TextDarkButton,
                    modifier = Modifier.size(Dimens.iconXS)
                )
            }
        }
    }
}

@Composable
private fun AvatarPlaceholderBox(
    size: Dp,
    contentDescription: String?
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TavroColors.SurfaceSubtle)
            .border(TavroGlassTokens.HairlineWidth, TavroGlassTokens.HairlineBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = contentDescription,
            tint = TavroColors.TextWhite54,
            modifier = Modifier.size(size * 0.5f)
        )
    }
}
