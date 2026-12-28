package com.tavro.glassspike

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Offscreen render of the exact common spike screen through Skia on JVM.
 * This proves the Haze glass recipe renders over the animated stand-in
 * through the Skiko path (the same renderer family iOS uses); it is not
 * an iOS render proof. The PNG is written under build/ so CI can upload
 * it as an artifact for visual inspection.
 */
class GlassSpikeRenderTest {

    @Test
    fun rendersGlassOverStandInToPng() {
        val scene = ImageComposeScene(
            width = 780,
            height = 1688,
            density = Density(2f)
        ) {
            GlassSpikeScreen()
        }
        try {
            // Haze captures its source during draw; render a few frames at
            // advancing times so the blur has captured content to sample.
            var image = scene.render(0L)
            image = scene.render(16_000_000L)
            image = scene.render(500_000_000L)

            val png = image.encodeToData(EncodedImageFormat.PNG)
            assertTrue(png != null && png.size > 10_000, "rendered PNG too small: ${png?.size}")

            val out = File("build/glass-spike-render.png")
            out.parentFile.mkdirs()
            out.writeBytes(png.bytes)
            println("Glass spike render written to ${out.absolutePath} (${png.size} bytes)")
        } finally {
            scene.close()
        }
    }
}
