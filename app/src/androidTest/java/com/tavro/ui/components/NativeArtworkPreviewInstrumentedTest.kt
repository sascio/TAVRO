package com.tavro.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tavro.core.trailer.TrailerPreviewSource
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real device fixture for the shared artwork player used by Home and Details.
 * The green 16:9 AVC video was generated from a solid-color ffmpeg filter;
 * no online services, raw YouTube URLs, credentials or third-party media.
 */
@RunWith(AndroidJUnit4::class)
class NativeArtworkPreviewInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun homeArtworkFillsOriginalPortraitBounds() = verifyNativeArtwork(475.dp, "native-home.png")
    @Test fun detailArtworkFillsOriginalPortraitBounds() = verifyNativeArtwork(312.dp, "native-details.png")

    private fun verifyNativeArtwork(height: Dp, screenshotName: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val fixture = File(compose.activity.cacheDir, "native-preview-fixture.mp4")
        instrumentation.context.assets.open("native-preview-fixture.mp4").use { input ->
            fixture.outputStream().use { input.copyTo(it) }
        }
        val firstFrame = AtomicBoolean(false)
        val failed = AtomicBoolean(false)
        val artworkBounds = AtomicReference<Rect>()
        val playerBounds = AtomicReference<Rect>()
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Box(Modifier.size(320.dp, height).background(Color.Magenta)
                    .onGloballyPositioned { artworkBounds.set(it.boundsInWindow()) }) {
                    AutomaticTrailerPreview(
                        source = TrailerPreviewSource.Direct(fixture.toURI().toString()),
                        eligible = true,
                        modifier = Modifier.fillMaxSize().onGloballyPositioned { playerBounds.set(it.boundsInWindow()) },
                        onFirstFrame = { firstFrame.set(true) },
                        onFailure = { failed.set(true) }
                    )
                }
            }
        }
        compose.waitUntil(timeoutMillis = 20000) { firstFrame.get() || failed.get() }
        assertTrue("Media3 must emit onRenderedFirstFrame", firstFrame.get() && !failed.get())
        // Let the actual Compose alpha transition and TextureView frame complete.
        SystemClock.sleep(800)
        compose.waitForIdle()
        val artwork = requireNotNull(artworkBounds.get()) { "Artwork layout did not report bounds" }
        val player = requireNotNull(playerBounds.get()) { "Player layout did not report bounds" }
        assertEquals("Trailer must occupy exactly the pre-existing artwork", artwork, player)

        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Device screenshot unavailable" }
        val screenshot = File(compose.activity.filesDir, screenshotName)
        screenshot.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val screenOffset = IntArray(2)
        compose.runOnIdle { compose.activity.window.decorView.getLocationOnScreen(screenOffset) }
        // Whole portrait field should be actual video, including edges far
        // outside a centered 16:9 letterbox. The underlying poster is magenta.
        for (x in listOf(0.10f, 0.5f, 0.90f)) for (y in listOf(0.10f, 0.5f, 0.90f)) {
            val px = (artwork.left + artwork.width * x).toInt() + screenOffset[0]
            val py = (artwork.top + artwork.height * y).toInt() + screenOffset[1]
            val pixel = bitmap.getPixel(px, py)
            assertTrue("Video not covering artwork at ($x,$y): ${Integer.toHexString(pixel)}",
                AndroidColor.green(pixel) > 120 &&
                    AndroidColor.green(pixel) > AndroidColor.red(pixel) + 50 &&
                    AndroidColor.green(pixel) > AndroidColor.blue(pixel) + 50)
        }
    }
}
