package com.tavro.data.badges

import android.content.Context
import com.tavro.core.badges.BadgeConfig
import com.tavro.core.badges.BadgeMatcher
import java.io.File

/**
 * Loads the dynamic badge configuration.
 *
 * Resolution order:
 * 1. `[filesDir]/badge_config.json` — owner-supplied override
 *    (exact path: `/data/data/com.tavro.app/files/badge_config.json`).
 * 2. Built-in starter config from [BadgeMatcher.defaultConfig].
 *
 * See docs/BADGE_CONFIG.md for the expected schema. The built-in starter
 * is NOT the owner's badge JSON — supplying the file replaces it wholesale.
 * Loading never throws: malformed override files fall back to the starter.
 */
object BadgeConfigRepository {

    const val OVERRIDE_FILE_NAME = "badge_config.json"

    @Volatile
    private var cached: BadgeConfig? = null

    fun get(context: Context): BadgeConfig {
        cached?.let { return it }
        val loaded = loadFromDisk(context) ?: BadgeMatcher.defaultConfig()
        cached = loaded
        return loaded
    }

    /** Reload from disk (call after the owner drops in a new JSON file). */
    fun reload(context: Context): BadgeConfig {
        cached = null
        return get(context)
    }

    /** Test seam: inject a parsed config without touching disk. */
    fun prime(config: BadgeConfig?) {
        cached = config
    }

    private fun loadFromDisk(context: Context): BadgeConfig? {
        return try {
            val file = File(context.filesDir, OVERRIDE_FILE_NAME)
            if (!file.exists() || !file.isFile) return null
            val text = file.readText()
            if (text.isBlank()) return null
            BadgeMatcher.parse(text).takeIf { it.badges.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}
