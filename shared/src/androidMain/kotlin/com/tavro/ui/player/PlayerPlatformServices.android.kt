// Expert DI round28 (sascio): player platform seams, Android actual.
// Base head d390a7a. Compile/device UNVERIFIED; CI gate lead ke paas.
//
// App mirror verbatim: PlayerBrightnessHelper system reading,
// PlayerGestures AudioManager STREAM_MUSIC + window brightness,
// PlayerScreen immersive DisposableEffect, MainActivity PiP
// params/actions (broadcast action strings + request codes wahi,
// taaki host Activity ka registered receiver hi jawab de; receiver
// registration aur onPictureInPictureModeChanged host ka kaam
// rehta hai, PipController wahi se feed hota hai).
//
// Activity/context landed TavroAndroidPlatform holder se aata hai
// (init app shell karta hai); init se pehle sab fail soft.
// Ek farq: app volume IPC ko IO dispatcher par bhejta tha; yahan
// applyVolume sync hai (rate limiter gesture matrix me pehle se
// hai) — wiring round me jank dikhe to dispatch yahin jodo,
// seam signature nahi badlega.
package com.tavro.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tavro.ui.platform.TavroAndroidPlatform

actual object PlayerPlatformServices {

    // MainActivity companion ke verbatim strings (receiver wahi hai).
    private const val ACTION_PIP_PLAY_PAUSE = "com.tavro.PIP_PLAY_PAUSE"
    private const val ACTION_PIP_REWIND = "com.tavro.PIP_REWIND"
    private const val ACTION_PIP_FAST_FORWARD = "com.tavro.PIP_FAST_FORWARD"

    // Immersive capture (PlayerScreen locals ka actual-side ghar).
    private var immersiveActive = false
    private var originalOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var originalWindowBg: Drawable? = null
    private var originalCutoutMode = 0

    actual fun capabilities(): PlayerPlatformCapabilities =
        PlayerPlatformCapabilities(
            volumeWritable = true,
            pipSupported = isPipSupported(),
            immersiveHidesSystemBars = true,
            brightnessIsWindowOverride = true,
        )

    actual fun nowMs(): Long = System.currentTimeMillis()

    // --- Brightness -------------------------------------------------

    actual fun readBrightnessFraction(): Float {
        val activity = TavroAndroidPlatform.activity
        val override = activity?.window?.attributes?.screenBrightness ?: -1f
        if (override >= 0f) return PlayerGestureBrightness.clamp(override)
        val context = activity ?: TavroAndroidPlatform.appContext ?: return 0.5f
        return readSystemBrightnessFraction(context)
    }

    actual fun applyBrightness(fraction: Float): Boolean {
        val window = TavroAndroidPlatform.activity?.window ?: return false
        val lp = window.attributes
        lp.screenBrightness = PlayerGestureBrightness.clamp(fraction)
        window.attributes = lp
        return true
    }

    actual fun clearBrightnessOverride(): Boolean {
        val window = TavroAndroidPlatform.activity?.window ?: return false
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
        return true
    }

    /** App PlayerBrightnessHelper.readCurrentSystemBrightnessFraction. */
    private fun readSystemBrightnessFraction(context: Context): Float {
        val resolver = context.contentResolver
        val floatReading = runCatching {
            Settings.System.getFloat(resolver, "screen_brightness_float", -1f)
        }.getOrDefault(-1f)
        if (floatReading.isFinite() && floatReading in 0.001f..1.0f) {
            return PlayerGestureBrightness.clamp(floatReading)
        }
        val rawInt = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        }.getOrDefault(-1)
        if (rawInt < 0) return 0.5f
        val oemMax = runCatching {
            val res = Resources.getSystem()
            val id = res.getIdentifier(
                "config_screenBrightnessSettingMaximum", "integer", "android",
            )
            if (id != 0) res.getInteger(id) else 255
        }.getOrDefault(255)
        return PlayerBrightnessPolicy.normalizeSystemBrightnessInt(rawInt, oemMax)
    }

    // --- Volume -----------------------------------------------------

    private fun audioManager(): AudioManager? {
        val context = TavroAndroidPlatform.appContext
            ?: TavroAndroidPlatform.activity ?: return null
        return context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    actual fun maxVolume(): Int =
        runCatching {
            audioManager()?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }.getOrNull()?.coerceAtLeast(1) ?: 1

    actual fun readVolume(): Int =
        runCatching {
            audioManager()?.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrNull()?.coerceIn(0, maxVolume()) ?: 0

    actual fun applyVolume(volume: Int): Boolean {
        val manager = audioManager() ?: return false
        return runCatching {
            manager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                volume.coerceIn(0, maxVolume()),
                0,
            )
        }.isSuccess
    }

    // --- PiP --------------------------------------------------------

    actual fun isPipSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val context = TavroAndroidPlatform.appContext
            ?: TavroAndroidPlatform.activity ?: return false
        return context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_PICTURE_IN_PICTURE,
        )
    }

    actual fun isInPip(): Boolean =
        TavroAndroidPlatform.activity?.isInPictureInPictureMode
            ?: PipController.isInPipMode()

    actual fun enterPip(): Boolean {
        val activity = TavroAndroidPlatform.activity ?: return false
        if (!isPipSupported()) return false
        return runCatching {
            activity.enterPictureInPictureMode(
                buildPipParams(activity, PipController.isPlaying()),
            )
        }.isSuccess
    }

    actual fun updatePipActions(isPlaying: Boolean): Boolean {
        val activity = TavroAndroidPlatform.activity ?: return false
        if (!isPipSupported()) return false
        return runCatching {
            activity.setPictureInPictureParams(buildPipParams(activity, isPlaying))
        }.isSuccess
    }

    actual fun disableAutoPip(): Boolean {
        val activity = TavroAndroidPlatform.activity ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return Api31PipHelper.disableAutoPip(activity)
    }

    /** MainActivity.buildPipParams verbatim (16:9, 3 actions). */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(
        activity: Activity,
        isPlaying: Boolean,
    ): PictureInPictureParams {
        fun action(
            requestCode: Int,
            intentAction: String,
            iconRes: Int,
            title: String,
            description: String,
        ): RemoteAction {
            val pending = PendingIntent.getBroadcast(
                activity,
                requestCode,
                Intent(intentAction).setPackage(activity.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteAction(
                Icon.createWithResource(activity, iconRes),
                title,
                description,
                pending,
            )
        }
        val playPauseIcon =
            if (isPlaying) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Pause" else "Play"
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(
                listOf(
                    action(
                        1, ACTION_PIP_REWIND,
                        android.R.drawable.ic_media_rew,
                        "Rewind", "Rewind 10 seconds",
                    ),
                    action(
                        2, ACTION_PIP_PLAY_PAUSE,
                        playPauseIcon, playPauseTitle, playPauseTitle,
                    ),
                    action(
                        3, ACTION_PIP_FAST_FORWARD,
                        android.R.drawable.ic_media_ff,
                        "Fast Forward", "Forward 10 seconds",
                    ),
                ),
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31PipHelper.configureAutoEnter(builder)
        }
        return builder.build()
    }

    // --- Immersive --------------------------------------------------

    actual fun enterImmersive(): Boolean {
        val activity = TavroAndroidPlatform.activity ?: return false
        val window = activity.window
        if (!immersiveActive) {
            originalOrientation = activity.requestedOrientation
            originalWindowBg = window?.decorView?.background
            originalCutoutMode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && window != null) {
                    window.attributes.layoutInDisplayCutoutMode
                } else {
                    0
                }
            immersiveActive = true
        }
        activity.requestedOrientation =
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = lp
            }
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        return true
    }

    actual fun exitImmersive(): Boolean {
        val activity = TavroAndroidPlatform.activity ?: return false
        val window = activity.window
        activity.requestedOrientation = originalOrientation
        window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode = originalCutoutMode
            }
            window.attributes = lp
            originalWindowBg?.let { window.setBackgroundDrawable(it) }
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        immersiveActive = false
        originalWindowBg = null
        return true
    }

    actual fun isImmersiveActive(): Boolean = immersiveActive
}

/** MainActivity Api31PipHelper verbatim. */
@RequiresApi(Build.VERSION_CODES.S)
private object Api31PipHelper {
    fun disableAutoPip(activity: Activity): Boolean = runCatching {
        activity.setPictureInPictureParams(
            PictureInPictureParams.Builder()
                .setAutoEnterEnabled(false)
                .build(),
        )
    }.isSuccess

    fun configureAutoEnter(builder: PictureInPictureParams.Builder) {
        builder.setAutoEnterEnabled(true)
        builder.setSeamlessResizeEnabled(true)
    }
}
