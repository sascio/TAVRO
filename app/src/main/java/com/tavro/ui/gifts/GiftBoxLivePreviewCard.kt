package com.tavro.ui.gifts

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.data.gifts.PixelArtCatalog
import com.tavro.ui.profile.GiftedAvatarThumbnail
import com.tavro.ui.settings.components.settingsGlass
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.AppTypography
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.LocalReduceMotion
import com.tavro.ui.theme.Motion
import com.tavro.ui.theme.ShapeCard
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroGlassTokens
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.pressable
import com.tavro.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

private fun AppTypography.captionCompat(sizeSp: Int): TextStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp + 4).sp,
)

/**
 * Creator Gift Box Live Preview — screenshot-parity hero card.
 *
 * Shows the currently selected pixel scene as an animated backdrop with the collector
 * avatar, profile name, an always-free "Full Vault" badge, and a scene/scene-count
 * readout. Tapping the stage advances to the next scene (the parent owns selection
 * state so the collection rows and this card never drift apart).
 *
 * TAVRO free-tier policy: no tiers, no prices, no payment calls-to-action anywhere in
 * this component — every scene and avatar is unlocked on every install.
 */
@Composable
fun GiftBoxLivePreviewCard(
    sceneKey: String,
    sceneTitle: String,
    avatarKey: String?,
    avatarLabel: String,
    profileName: String,
    sceneIndex: Int,
    sceneCount: Int,
    onAdvanceScene: () -> Unit,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val cleanProfileName = remember(profileName) {
        profileName.trim().ifEmpty { "Your Profile" }
    }
    val displayAvatarLabel = remember(avatarLabel) {
        avatarLabel.replace("Premium Avatar ", "Edition ").ifBlank { "Collector Avatar" }
    }
    val counterText = remember(sceneIndex, sceneCount) {
        if (sceneCount > 0) "${(sceneIndex % sceneCount) + 1}/$sceneCount" else "0/0"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .settingsGlass(shape = ShapeCard, hazeState = hazeState),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2.1f)
                .clip(ShapeCard)
                .background(TavroColors.LcdBackground)
                .border(TavroGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.34f), ShapeCard)
                .pressable(
                    scaleDown = TavroMotionTokens.PressScaleCard,
                    role = Role.Button,
                    onClickLabel = "Next Pixel Scene",
                    onClick = onAdvanceScene,
                )
                .semantics {
                    contentDescription =
                        "Live preview. Scene $sceneTitle, position ${sceneIndex + 1} of $sceneCount. Activate to preview the next scene."
                },
        ) {
            Crossfade(
                targetState = sceneKey,
                animationSpec = if (reduceMotion) snap() else tween(220, easing = Motion.EaseOutQuint),
                label = "giftBoxPreviewScene",
            ) { key ->
                PixelArtBannerBackdrop(
                    bannerKey = key,
                    requireEntitlementCheck = false,
                    animate = true,
                    topScrimAlpha = 0.22f,
                    bottomScrimAlpha = 0.80f,
                    horizontalLeftScrimAlpha = 0.56f,
                    showBottomAccentHairline = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // "Live preview" indicator pill (top-start)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(ShapeFull)
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(TavroGlassTokens.HairlineWidth, Color.White.copy(alpha = 0.16f), ShapeFull)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Live preview",
                    style = AppTypography.captionCompat(10).copy(
                        color = TavroColors.TextWhite82,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }

            // Scene index readout with next affordance (top-end)
            if (sceneCount > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(ShapeFull)
                        .background(Color.Black.copy(alpha = 0.54f))
                        .border(TavroGlassTokens.HairlineWidth, Color.White.copy(alpha = 0.18f), ShapeFull)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = counterText,
                        style = AppTypography.captionCompat(10).tabularNumbers().copy(
                            color = TavroColors.TextWhite88,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = TavroColors.TextWhite72,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            // Identity lockup: avatar + profile name + Full Vault + scene · avatar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White, CircleShape)
                        .padding(2.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarKey != null) {
                        Crossfade(
                            targetState = avatarKey,
                            animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
                            label = "giftBoxPreviewAvatar",
                        ) { key ->
                            GiftedAvatarThumbnail(
                                avatarKey = key,
                                label = displayAvatarLabel,
                                artUrl = null,
                                contentDescription = displayAvatarLabel,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = 0.10f), CircleShape),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = cleanProfileName,
                            style = AppTypography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        // Always-free Full Vault badge — no tiers, no purchase.
                        Box(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(GoldAccent.copy(alpha = 0.18f))
                                .border(
                                    TavroGlassTokens.HairlineWidth,
                                    GoldAccent.copy(alpha = 0.50f),
                                    ShapeFull,
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "Full Vault",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    color = GoldAccent,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.size(2.dp))

                    Text(
                        text = buildString {
                            append(sceneTitle)
                            if (displayAvatarLabel.isNotBlank()) {
                                append(" · ")
                                append(displayAvatarLabel)
                            }
                        },
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = TavroColors.TextWhite72,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
