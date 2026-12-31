package com.tavro.ui.player

import android.content.Context
import android.graphics.Matrix
import android.view.TextureView
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.VideoSize
import com.tavro.player.AndroidTavroPlayer
import com.tavro.player.TavroPlayer

// Android player slice 1 (sascio). Compile/device UNVERIFIED — staging draft.
// Replaces the honest black placeholder (67dfcf1) with a real Media3
// TextureView surface. TextureView (not SurfaceView/PlayerView) because
// Haze / liquid-glass overlays must capture video frames — same contract
// as :app TrailerPlayerSurface / AmbientBackdropPlayer / PlayerScreen.
// Centre-crop transform mirrors :app TrailerTextureContainer.
// Downcast failure = black surface + log, never crash (iOS actual parity).
//
// Lifecycle contract:
// - AndroidView factory runs during composition apply, before
//   HeroTrailerPlayer's DisposableEffect load() — attach-before-load.
//   ExoPlayer tolerates setVideoTextureView after prepare too, so the
//   ordering risk is lower than iOS wid pre-init, but keep the order.
// - onRelease detaches this exact TextureView; the player instance is
//   owned/released by rememberTavroPlayer, not by this surface.
// - key(player): a swapped player instance re-creates the view binding.

@Composable
actual fun PlayerSurface(player: TavroPlayer, modifier: Modifier) {
    val androidPlayer = player as? AndroidTavroPlayer
    if (androidPlayer == null) {
        remember(player) {
            println(
                "TAVRO PlayerSurface.android: expected AndroidTavroPlayer, got " +
                    "${player::class.simpleName}; rendering black surface"
            )
        }
        AndroidView(
            factory = { context ->
                FrameLayout(context).apply { setBackgroundColor(android.graphics.Color.BLACK) }
            },
            modifier = modifier,
        )
        return
    }

    key(androidPlayer) {
        AndroidView(
            factory = { context ->
                PlayerTextureContainer(context).also { container ->
                    container.setBackgroundColor(android.graphics.Color.BLACK)
                    val callback: (VideoSize) -> Unit = { size ->
                        container.setVideoSize(size)
                    }
                    container.sizeCallback = callback
                    androidPlayer.onVideoSizeChangedCallback = callback
                    // Surface may attach after the size was reported
                    // (recomposition / player swap): replay it so the
                    // crop is right from the first frame, not 16:9.
                    androidPlayer.currentVideoSize()?.let { container.setVideoSize(it) }
                    androidPlayer.attachTextureView(container.textureView)
                }
            },
            modifier = modifier,
            onRelease = { container ->
                androidPlayer.detachTextureView(container.textureView)
                // Only clear if still ours: a replacement surface may
                // have installed its callback before this release runs.
                if (androidPlayer.onVideoSizeChangedCallback === container.sizeCallback) {
                    androidPlayer.onVideoSizeChangedCallback = null
                }
            },
        )
    }
}

/**
 * FrameLayout + TextureView with centre-crop matrix transform.
 * Ported from :app TrailerTextureContainer (TrailerPlayerSurface.kt);
 * keep behaviour identical so hero framing does not change at rebind.
 */
private class PlayerTextureContainer(context: Context) : FrameLayout(context) {
    val textureView = TextureView(context)
    var sizeCallback: ((VideoSize) -> Unit)? = null
    private val textureTransform = Matrix()
    private var videoAspectRatio = 16f / 9f

    init {
        clipChildren = true
        clipToPadding = true
        isFocusable = false
        addView(textureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        textureView.isFocusable = false
        textureView.isClickable = false
    }

    fun setVideoSize(videoSize: VideoSize) {
        if (videoSize.width <= 0 || videoSize.height <= 0) return
        videoAspectRatio =
            videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        updateTextureTransform()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        updateTextureTransform()
    }

    private fun updateTextureTransform() {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f || videoAspectRatio <= 0f) return
        val viewAspectRatio = viewWidth / viewHeight
        textureTransform.reset()
        if (viewAspectRatio > videoAspectRatio) {
            val scaleY = viewAspectRatio / videoAspectRatio
            textureTransform.setScale(1f, scaleY, viewWidth / 2f, viewHeight / 2f)
        } else {
            val scaleX = videoAspectRatio / viewAspectRatio
            textureTransform.setScale(scaleX, 1f, viewWidth / 2f, viewHeight / 2f)
        }
        textureView.setTransform(textureTransform)
    }
}
