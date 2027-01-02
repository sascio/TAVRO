// TAVRO platform services — JVM actual (sascio).
// The shared module has a jvm() target (jvmTest), so every common expect
// needs a JVM actual or compileKotlinJvm fails. Desktop/JVM has no share
// sheet, orientation or haptics: fail soft, same contract as the other
// actuals. Prefs are in-memory only (non-secret values; nothing persists).
package com.tavro.ui.platform

actual object PlatformServices {

    actual fun shareText(subject: String?, text: String): Boolean = false

    actual fun setOrientation(orientation: PlatformOrientation): Boolean = false

    actual fun appVersionName(): String = ""

    actual fun performHaptic(haptic: PlatformHaptic) = Unit

    actual fun openUrl(url: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        if (!java.awt.Desktop.isDesktopSupported()) return false
        java.awt.Desktop.getDesktop().browse(uri)
        true
    }.getOrDefault(false)

    actual fun prefs(store: String): PlatformKeyValueStore =
        stores.getOrPut(store) { InMemoryKeyValueStore() }

    actual fun filePicker(): PlatformFilePicker = UnavailableFilePicker

    private val stores = mutableMapOf<String, InMemoryKeyValueStore>()

    private object UnavailableFilePicker : PlatformFilePicker {
        override val isAvailable: Boolean = false
        override fun pickFile(mimeTypes: List<String>, onPicked: (String?) -> Unit) {
            onPicked(null)
        }
    }

    private class InMemoryKeyValueStore : PlatformKeyValueStore {
        private val values = mutableMapOf<String, Any?>()
        override fun getString(key: String, default: String?): String? =
            values[key] as? String ?: default
        override fun putString(key: String, value: String?) {
            if (value == null) values.remove(key) else values[key] = value
        }
        override fun getBoolean(key: String, default: Boolean): Boolean =
            values[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { values[key] = value }
        override fun getInt(key: String, default: Int): Int =
            values[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { values[key] = value }
        override fun getLong(key: String, default: Long): Long =
            values[key] as? Long ?: default
        override fun putLong(key: String, value: Long) { values[key] = value }
        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun remove(key: String) { values.remove(key) }
        override fun clear() { values.clear() }
    }
}
