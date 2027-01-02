// TAVRO platform services — Android actual (LOCAL staging, sascio).
// Compile/device UNVERIFIED.
//
// Depends on TavroAndroidPlatform (ui-fix-prep actuals, same package) being
// landed and init(applicationContext, activity) called from the app shell;
// every call fails soft before init. Do not copy that holder here — one
// registration point only.
package com.tavro.ui.platform

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.HapticFeedbackConstants

actual object PlatformServices {

    actual fun shareText(subject: String?, text: String): Boolean {
        val context = TavroAndroidPlatform.activity ?: TavroAndroidPlatform.appContext
            ?: return false
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            if (!subject.isNullOrEmpty()) putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, subject)
        // Non-Activity context (appContext fallback) requires this flag.
        if (context !is android.app.Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(chooser) }.isSuccess
    }

    actual fun setOrientation(orientation: PlatformOrientation): Boolean {
        val activity = TavroAndroidPlatform.activity ?: return false
        activity.requestedOrientation = when (orientation) {
            PlatformOrientation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            PlatformOrientation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            PlatformOrientation.Unspecified -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        return true
    }

    actual fun appVersionName(): String {
        val context = TavroAndroidPlatform.appContext ?: return ""
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        }.getOrDefault("")
    }

    actual fun performHaptic(haptic: PlatformHaptic) {
        // Prefer the activity window's decor view; matches the LocalView-based
        // theme actual (CLOCK_TICK) for Tick.
        val view = TavroAndroidPlatform.activity?.window?.decorView ?: return
        val constant = when (haptic) {
            PlatformHaptic.Tick -> HapticFeedbackConstants.CLOCK_TICK
            PlatformHaptic.Confirm -> HapticFeedbackConstants.CONFIRM
            PlatformHaptic.LongPress -> HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant)
    }

    actual fun openUrl(url: String): Boolean {
        val context = TavroAndroidPlatform.activity ?: TavroAndroidPlatform.appContext
            ?: return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (uri.scheme.isNullOrEmpty()) return false
        val intent = Intent(Intent.ACTION_VIEW, uri)
        if (context !is android.app.Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    actual fun prefs(store: String): PlatformKeyValueStore =
        AndroidKeyValueStore(store)

    actual fun filePicker(): PlatformFilePicker = UnavailableFilePicker

    // Stub: real picking is settings.rememberPlatformFilePicker (composable
    // launcher registration, ui-fix-prep actuals2 SettingsPickers.android).
    // TODO(combine): delegate via a registered launcher holder if a
    // non-composable caller actually needs this; do not add a second picker.
    private object UnavailableFilePicker : PlatformFilePicker {
        override val isAvailable: Boolean = false
        override fun pickFile(mimeTypes: List<String>, onPicked: (String?) -> Unit) {
            onPicked(null)
        }
    }

    private class AndroidKeyValueStore(private val store: String) : PlatformKeyValueStore {
        // Resolved per call so a store obtained before init works after init.
        private fun prefs(): SharedPreferences? =
            TavroAndroidPlatform.appContext
                ?.getSharedPreferences(store, Context.MODE_PRIVATE)

        override fun getString(key: String, default: String?): String? =
            prefs()?.getString(key, default) ?: default

        override fun putString(key: String, value: String?) {
            val editor = prefs()?.edit() ?: return
            if (value == null) editor.remove(key) else editor.putString(key, value)
            editor.apply()
        }

        override fun getBoolean(key: String, default: Boolean): Boolean =
            prefs()?.getBoolean(key, default) ?: default

        override fun putBoolean(key: String, value: Boolean) {
            prefs()?.edit()?.putBoolean(key, value)?.apply()
        }

        override fun getInt(key: String, default: Int): Int =
            prefs()?.getInt(key, default) ?: default

        override fun putInt(key: String, value: Int) {
            prefs()?.edit()?.putInt(key, value)?.apply()
        }

        override fun getLong(key: String, default: Long): Long =
            prefs()?.getLong(key, default) ?: default

        override fun putLong(key: String, value: Long) {
            prefs()?.edit()?.putLong(key, value)?.apply()
        }

        override fun contains(key: String): Boolean = prefs()?.contains(key) ?: false

        override fun remove(key: String) {
            prefs()?.edit()?.remove(key)?.apply()
        }

        override fun clear() {
            prefs()?.edit()?.clear()?.apply()
        }
    }
}
