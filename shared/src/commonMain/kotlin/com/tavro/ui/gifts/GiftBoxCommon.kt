// Extracted common subset of excluded GiftBoxScreen.kt (piece1). Main screen stays out (managers + Google sign-in Activity).
// Batch B (sascio, 2026-12-30): TavroGlassTokens.HairlineWidth/HairlineBorder rewritten to
// Dimens.HairlineWidth + TavroColors.HairlineBorder (both landed); glass import dropped.
// Compile/device UNVERIFIED (sascio, local staging).
package com.tavro.ui.gifts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.ui.theme.AppFontFamily
import com.tavro.ui.theme.AppGlassTypography
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.GoldAccent
import com.tavro.ui.theme.ShapeFull
import com.tavro.ui.theme.ShapeM
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroMotionTokens
import com.tavro.ui.theme.pressable


@Composable
internal fun RedeemCodeExpanderBlock(
    rowTitle: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    codeInput: String,
    onCodeInputChange: (String) -> Unit,
    codeStatusMessage: String?,
    codeIsError: Boolean,
    isRedeeming: Boolean,
    onRedeemClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .pressable(
                    scaleDown = TavroMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClick = onToggleExpanded,
                )
                .padding(vertical = Dimens.spacing8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ConfirmationNumber,
                    contentDescription = null,
                    tint = TavroColors.TextWhite72,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = rowTitle,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = Color.White,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = TavroColors.TextWhite54,
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing8),
            ) {
                Text(
                    text = "Enter a gift or drop code (e.g. EUTH-7K9P-M2XQ-4VTR).",
                    style = AppGlassTypography.caption,
                )
                Spacer(modifier = Modifier.height(10.dp))
                GiftMonochromeInputBox(
                    value = codeInput,
                    onValueChange = onCodeInputChange,
                    placeholder = "EUTH-XXXX-XXXX-XXXX",
                    monospace = true,
                )
                AnimatedVisibility(visible = !codeStatusMessage.isNullOrBlank()) {
                    Column {
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = codeStatusMessage.orEmpty(),
                            style = AppGlassTypography.caption.copy(
                                color = if (codeIsError) Color(0xFFFF7A7A) else GoldAccent.copy(alpha = 0.92f),
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Dimens.minTouchTarget)
                        .clip(ShapeFull)
                        .background(if (codeInput.isBlank()) Color.White.copy(alpha = 0.25f) else Color.White)
                        .pressable(
                            scaleDown = TavroMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            onClick = onRedeemClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isRedeeming) "Redeeming..." else "Redeem Code",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = TavroColors.TextDark,
                        ),
                    )
                }
            }
        }
    }
}


@Composable
internal fun GiftMonochromeInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    monospace: Boolean = false,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.buttonHeight)
            .clip(ShapeM)
            .background(TavroColors.SurfaceSubtle)
            .border(Dimens.HairlineWidth, TavroColors.HairlineBorder, ShapeM)
            .padding(horizontal = 14.dp, vertical = Dimens.spacing12),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = TextStyle(
                    fontFamily = if (monospace) FontFamily.Monospace else AppFontFamily,
                    fontSize = 14.sp,
                    color = TavroColors.TextWhite42,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(
                fontFamily = if (monospace) FontFamily.Monospace else AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = Color.White,
                letterSpacing = if (monospace) 0.8.sp else 0.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal fun formatCountNoun(count: Int, singular: String, plural: String): String =
    if (count == 1) "$count $singular" else "$count $plural"
