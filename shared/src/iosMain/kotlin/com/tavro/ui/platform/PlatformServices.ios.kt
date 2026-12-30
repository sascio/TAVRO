// TAVRO platform services — iOS actual (LOCAL staging, sascio).
// Compile/device UNVERIFIED. All UIKit calls assume the main thread.
//
// Depends on tavroTopViewController() (ui-fix-prep actuals2
// TavroIosPicker.kt, same package) being landed; it resolves the topmost
// presented view controller from the key window. Do not copy it here.
package com.tavro.ui.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.setValue
import platform.UIKit.popoverPresentationController
import platform.UIKit.setNeedsUpdateOfSupportedInterfaceOrientations
import platform.Foundation.NSBundle
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UIInterfaceOrientationMaskAll
import platform.UIKit.UIInterfaceOrientationMaskLandscape
import platform.UIKit.UIInterfaceOrientationMaskPortrait
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UIWindowScene
import platform.UIKit.UIWindowSceneGeometryPreferencesIOS

actual object PlatformServices {

    actual fun shareText(subject: String?, text: String): Boolean {
        val root = tavroTopViewController() ?: return false
        val controller = UIActivityViewController(
            activityItems = listOf(text),
            applicationActivities = null,
        )
        if (!subject.isNullOrEmpty()) controller.setValue(subject, forKey = "subject")
        // iPad popover anchor (required, else crash on iPad) — same as the
        // existing components/chunk8 iOS share actuals.
        controller.popoverPresentationController?.sourceView = root.view
        root.presentViewController(controller, animated = true, completion = null)
        return true
    }

    // Scene geometry update (iOS 16+ API, same as Chunk7Player2.ios actual);
    // the shell must allow the orientations in Info.plist /
    // supportedInterfaceOrientations or the request is silently ignored.
    // Unspecified requests MaskAll, which only restores freedom if the shell
    // mask also allows all — verify on device.
    @OptIn(ExperimentalForeignApi::class)
    actual fun setOrientation(orientation: PlatformOrientation): Boolean {
        val scene = UIApplication.sharedApplication.connectedScenes
            .firstOrNull() as? UIWindowScene ?: return false
        val mask = when (orientation) {
            PlatformOrientation.Landscape -> UIInterfaceOrientationMaskLandscape
            PlatformOrientation.Portrait -> UIInterfaceOrientationMaskPortrait
            PlatformOrientation.Unspecified -> UIInterfaceOrientationMaskAll
        }
        scene.requestGeometryUpdateWithPreferences(
            UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = mask),
            errorHandler = null,
        )
        tavroTopViewController()?.setNeedsUpdateOfSupportedInterfaceOrientations()
        return true
    }

    actual fun appVersionName(): String =
        NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString")
            as? String ?: ""

    actual fun performHaptic(haptic: PlatformHaptic) {
        when (haptic) {
            PlatformHaptic.Tick -> impact(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight)
            PlatformHaptic.Confirm ->
                UINotificationFeedbackGenerator().notificationOccurred(
                    UINotificationFeedbackType.UINotificationFeedbackTypeSuccess,
                )
            PlatformHaptic.LongPress -> impact(UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy)
        }
    }

    private fun impact(style: UIImpactFeedbackStyle) {
        val generator = UIImpactFeedbackGenerator(style = style)
        generator.prepare()
        generator.impactOccurred()
    }

    actual fun openUrl(url: String): Boolean {
        val nsUrl = NSURL.URLWithString(url) ?: return false
        if (nsUrl.scheme.isNullOrEmpty()) return false
        // Completion is async; true here means "accepted for opening", not
        // "a handler definitely opened it" (canOpenURL would need the scheme
        // declared in LSApplicationQueriesSchemes — not assumed).
        UIApplication.sharedApplication.openURL(
            nsUrl,
            options = emptyMap<Any?, Any?>(),
            completionHandler = null,
        )
        return true
    }

    actual fun prefs(store: String): PlatformKeyValueStore = IosKeyValueStore(store)

    actual fun filePicker(): PlatformFilePicker = UnavailableFilePicker

    // Stub: real picking is settings.rememberPlatformFilePicker
    // (UIDocumentPicker + retained delegate, ui-fix-prep actuals2
    // SettingsPickers.ios / TavroIosPicker). TODO(combine): delegate if a
    // non-composable caller actually needs this; no second picker here.
    private object UnavailableFilePicker : PlatformFilePicker {
        override val isAvailable: Boolean = false
        override fun pickFile(mimeTypes: List<String>, onPicked: (String?) -> Unit) {
            onPicked(null)
        }
    }

    // NSUserDefaults suite per store — same mapping as platformAuthPrefs*
    // iOS actual. PLAINTEXT: non-secret values only (see common interface).
    // Note: bool/integer getters cannot distinguish "absent" from
    // false/0, so presence is checked via objectForKey to honour defaults.
    private class IosKeyValueStore(store: String) : PlatformKeyValueStore {
        private val defaults = NSUserDefaults(suiteName = store)

        override fun getString(key: String, default: String?): String? =
            defaults.stringForKey(key) ?: default

        override fun putString(key: String, value: String?) {
            if (value == null) defaults.removeObjectForKey(key)
            else defaults.setObject(value, forKey = key)
        }

        override fun getBoolean(key: String, default: Boolean): Boolean =
            if (defaults.objectForKey(key) == null) default else defaults.boolForKey(key)

        override fun putBoolean(key: String, value: Boolean) {
            defaults.setBool(value, forKey = key)
        }

        override fun getInt(key: String, default: Int): Int =
            (defaults.objectForKey(key) as? NSNumber)?.intValue ?: default

        override fun putInt(key: String, value: Int) {
            defaults.setInteger(value.toLong(), forKey = key)
        }

        override fun getLong(key: String, default: Long): Long =
            if (defaults.objectForKey(key) == null) default
            else defaults.integerForKey(key)

        override fun putLong(key: String, value: Long) {
            defaults.setInteger(value, forKey = key)
        }

        override fun contains(key: String): Boolean = defaults.objectForKey(key) != null

        override fun remove(key: String) {
            defaults.removeObjectForKey(key)
        }

        override fun clear() {
            defaults.dictionaryRepresentation().keys.forEach { key ->
                (key as? String)?.let { defaults.removeObjectForKey(it) }
            }
        }
    }
}
