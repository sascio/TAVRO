package com.tavro.glassspike

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlin.math.cos
import kotlin.math.sin

/**
 * Glass parameters copied from the app's own tokens so this spike renders
 * the same recipe the hero uses, not a generic blur:
 * - Crystal (default Liquid style, mute/back orbs): blur 2.8dp, noise 0,
 *   overlay + dark tint stack from `crystalHazeTints`.
 * - Frosted (Apple material THIN): blur 36dp, noise 0.022, THIN tint stack.
 * - Overlay: blur 8dp.
 * The AGSL refraction/highlight shaders are deliberately absent: on iOS
 * there is no AGSL, so this is the Haze-only fallback shape. The edge
 * highlight below is plain Compose drawing, which is portable.
 */
object GlassSpikeTokens {
    val crystalBlurRadius: Dp = 2.8.dp
    const val crystalNoiseFactor: Float = 0f
    val overlayBlurRadius: Dp = 8.dp
    val frostedBlurRadius: Dp = 36.dp
    const val frostedNoiseFactor: Float = 0.022f
    val backdropBaseColor: Color = Color(0xFF0B0B0F)
    val fallbackColor: Color = Color(0xFF0F1219).copy(alpha = 0.95f)
    val orbSize: Dp = 40.dp

    fun crystalTints(): List<HazeTint> = listOf(
        HazeTint(
            color = Color(0xFFC4CEE2).copy(alpha = 0.24f),
            blendMode = BlendMode.Overlay
        ),
        HazeTint(color = Color(0xFF121622).copy(alpha = 0.22f))
    )

    fun frostedThinTints(): List<HazeTint> = listOf(
        HazeTint(
            color = Color(0xFFC4CEE2).copy(alpha = 0.20f),
            blendMode = BlendMode.Overlay
        ),
        HazeTint(color = Color(0xFF151924).copy(alpha = 0.28f))
    )
}

private fun Modifier.spikeGlass(
    hazeState: HazeState,
    shape: Shape,
    blurRadius: Dp,
    tints: List<HazeTint>,
    noiseFactor: Float
): Modifier = this
    .clip(shape)
    .hazeChild(state = hazeState) {
        backgroundColor = GlassSpikeTokens.backdropBaseColor
        this.blurRadius = blurRadius
        this.tints = tints
        this.noiseFactor = noiseFactor
        fallbackTint = HazeTint(GlassSpikeTokens.fallbackColor)
    }
    // Portable edge highlight standing in for the AGSL bevel/highlight pass.
    .border(
        width = 0.85.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f),
                Color.White.copy(alpha = 0.10f)
            )
        ),
        shape = shape
    )

/**
 * Spike screen: an animated, colourful Compose-drawn surface as a stand-in
 * for hero video (there is no video player here — a native video surface
 * is a separate question), with Haze glass orbs/cards over it using the
 * app's glass parameters.
 *
 * Modifier names are the Haze 1.1.1 ones (`haze`/`hazeChild`); they were
 * renamed to `hazeSource`/`hazeEffect` in Haze 1.2.0, which is what the
 * app code uses. The scope properties are identical.
 */
@Composable
fun GlassSpikeScreen(modifier: Modifier = Modifier) {
    val hazeState = remember { HazeState() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GlassSpikeTokens.backdropBaseColor)
    ) {
        // Plane 1: the "video" stand-in, marked as the Haze source exactly
        // like the hero backdrop is marked with heroHazeState in the app
        // (hazeSource in the app's newer Haze).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(state = hazeState)
        ) {
            AnimatedStandInBackdrop()
        }

        // Plane 2: glass over it.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassOrb(hazeState, label = "<")
                GlassOrb(hazeState, label = "M")
            }

            Spacer(modifier = Modifier.height(72.dp))

            GlassCard(
                hazeState = hazeState,
                title = "Frosted card",
                body = "blur 36dp, noise 0.022, THIN tints",
                blurRadius = GlassSpikeTokens.frostedBlurRadius,
                tints = GlassSpikeTokens.frostedThinTints(),
                noiseFactor = GlassSpikeTokens.frostedNoiseFactor
            )

            GlassCard(
                hazeState = hazeState,
                title = "Overlay card",
                body = "blur 8dp, crystal tints",
                blurRadius = GlassSpikeTokens.overlayBlurRadius,
                tints = GlassSpikeTokens.crystalTints(),
                noiseFactor = GlassSpikeTokens.crystalNoiseFactor
            )

            // Control: tint only, no blur — what the fallback looks like.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassSpikeTokens.fallbackColor)
                    .border(0.85.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column {
                    SpikeText("Fallback control", 17, FontWeight.SemiBold)
                    SpikeText("tint only, no blur", 13, FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun GlassOrb(hazeState: HazeState, label: String) {
    Box(
        modifier = Modifier
            .size(GlassSpikeTokens.orbSize)
            .spikeGlass(
                hazeState = hazeState,
                shape = CircleShape,
                blurRadius = GlassSpikeTokens.crystalBlurRadius,
                tints = GlassSpikeTokens.crystalTints(),
                noiseFactor = GlassSpikeTokens.crystalNoiseFactor
            ),
        contentAlignment = Alignment.Center
    ) {
        SpikeText(label, 16, FontWeight.SemiBold)
    }
}

@Composable
private fun GlassCard(
    hazeState: HazeState,
    title: String,
    body: String,
    blurRadius: Dp,
    tints: List<HazeTint>,
    noiseFactor: Float
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .spikeGlass(
                hazeState = hazeState,
                shape = RoundedCornerShape(20.dp),
                blurRadius = blurRadius,
                tints = tints,
                noiseFactor = noiseFactor
            )
            .padding(16.dp)
    ) {
        Column {
            SpikeText(title, 17, FontWeight.SemiBold)
            SpikeText(body, 13, FontWeight.Normal)
        }
    }
}

@Composable
private fun SpikeText(text: String, sizeSp: Int, weight: FontWeight) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color.White.copy(alpha = 0.92f),
            fontSize = sizeSp.sp,
            fontWeight = weight
        )
    )
}

/**
 * Moving saturated shapes + sharp stripes/text, so blur (or its absence)
 * is obvious in a screenshot and the source content changes every frame
 * like video frames do. This is Compose-drawn content; it does not prove
 * anything about capturing a native video surface.
 */
@Composable
private fun AnimatedStandInBackdrop() {
    val transition = rememberInfiniteTransition(label = "standIn")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "phase"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1B2A6B),
                        Color(0xFF6B1B4D),
                        Color(0xFF0E4D4A)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )

            val t = phase * 6.28318f
            val blobs = listOf(
                Triple(Color(0xFFFF2E88), 0.28f, 0.30f),
                Triple(Color(0xFF00C2FF), 0.72f, 0.24f),
                Triple(Color(0xFFFF8A00), 0.62f, 0.62f),
                Triple(Color(0xFF38E05C), 0.24f, 0.74f),
                Triple(Color(0xFF8A2EFF), 0.86f, 0.86f)
            )
            blobs.forEachIndexed { index, (color, fx, fy) ->
                val drift = 0.10f + index * 0.02f
                drawCircle(
                    color = color.copy(alpha = 0.85f),
                    radius = size.minDimension * 0.30f,
                    center = Offset(
                        x = size.width * (fx + drift * sin(t + index * 1.7f)),
                        y = size.height * (fy + drift * cos(t + index * 2.3f))
                    )
                )
            }

            // Sharp stripes: blur must visibly soften these under glass.
            val stripe = 18.dp.toPx()
            var x = 0f
            var stripeIndex = 0
            while (x < size.width) {
                if (stripeIndex % 2 == 0) {
                    drawRect(
                        color = Color.White.copy(alpha = 0.20f),
                        topLeft = Offset(x, 0f),
                        size = Size(stripe, size.height)
                    )
                }
                x += stripe
                stripeIndex++
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 110.dp),
            verticalArrangement = Arrangement.spacedBy(54.dp)
        ) {
            repeat(5) {
                BasicText(
                    text = "VIDEO STAND-IN",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}
