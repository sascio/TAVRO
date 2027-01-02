package com.tavro.ui.longpress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Hero rebind round4 (sascio, 2026-12-31). Compile/device UNVERIFIED.
// Verbatim extraction from app ui/longpress/SharedParts.kt so the
// common TrailerPlayerSurface (and later TrailerCardSheet) can use
// it; the :app copy stays until the sheet lands in shared.

/**
 * 40 dp gradient scrim at the very top of sheets that start with an image (A and D),
 * black at 35% fading to transparent, so the handle never vanishes into the picture (Rule 1.3).
 */
@Composable
fun ImageTopScrim(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.35f),
                        Color.Transparent
                    )
                )
            )
    )
}
