// TAVRO UI batch C extraction (sascio): PosterGlowColors verbatim from
// ui/util/PosterColorExtractor.kt lines 19-23 (ui-push / PR #77 copy).
// The rest of that file is platform-bound and stays out.
// DUPLICATE-DECL RISK: when PosterColorExtractor lands, its PosterGlowColors
// decl MUST be excluded (or this file deleted in the same push).
package com.tavro.ui.util

import androidx.compose.ui.graphics.Color

data class PosterGlowColors(
    val color1: Color,
    val color2: Color,
    val color3: Color
)
