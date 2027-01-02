// CA round19: verbatim move from :core commonMain @ab0f8ce, unwired; rewire deletes :core original.
package com.tavro.core.storage

/**
 * Pure addon/plugin storage layout pin (Storage Wave 12).
 *
 * Today the layout lives as string literals inside two Android-side
 * owners, both rooted at the platform files directory:
 *
 * - `AddonRepository` (251 lines): [ADDONS_RELATIVE_PATH] only.
 * - `JsPluginStorage` (551 lines): [SCRAPERS_RELATIVE_PATH],
 *   [REPOSITORIES_RELATIVE_PATH], one directory per repository under
 *   [PLUGINS_DIR], one `<cleanPluginId>.js` script file per scraper,
 *   and the legacy [LEGACY_PLUGINS_DIR] tree it migrates from.
 *
 * These relative paths are pinned: when storage moves to common code
 * (okio `FileSystem` plus an injected base path, Android `filesDir`,
 * iOS Application Support), it must read and write exactly these
 * locations or existing installs silently lose their addons, installed
 * plugins and repository list — and removed default addons resurrect.
 * The addon tree and the plugin tree are separate roots on purpose:
 * plugin code and the repository list are backup-excluded on iOS,
 * and that exclusion must not take the addon manifest file with it.
 *
 * Deliberately out of scope here, with their owners:
 *
 * - Decode/leniency of the three JSON files is the QA storage queue
 *   (all-or-nothing today, salvage design already staged there).
 *   This pin says where the files are, never how they parse.
 * - Identifier sanitisation is the Security queue: a traversal-shaped
 *   repository or plugin id must become a hashed single segment
 *   inside its repository folder. The segment check below therefore
 *   rejects separators and dot segments instead of pinning today's
 *   unsanitised join — the Security form wins at integration, and a
 *   normal id is byte-identical under both.
 * - Repository identity (canonical repo id, official-repository
 *   recognition) stays with its current owners; [LOCAL_REPO_ID] is
 *   pinned only because it is a directory name and storage-key part.
 *
 * Nothing is wired to this object yet: both owners keep their current
 * literals and behaviour, zero change. Wiring replaces the literals
 * with these constants/functions in the storage slice, proven by an
 * install-over check that addons, plugins and repositories survive.
 */
object TavroAddonPluginStoragePaths {

    const val ADDONS_DIR: String = "addons"
    const val ADDONS_FILE_NAME: String = "addons.json"
    const val ADDONS_RELATIVE_PATH: String = "addons/addons.json"

    const val PLUGINS_DIR: String = "plugins"
    const val LEGACY_PLUGINS_DIR: String = "js_plugins"
    const val SCRAPERS_FILE_NAME: String = "scrapers.json"
    const val REPOSITORIES_FILE_NAME: String = "repositories.json"
    const val SCRAPERS_RELATIVE_PATH: String = "plugins/scrapers.json"
    const val REPOSITORIES_RELATIVE_PATH: String = "plugins/repositories.json"
    const val LEGACY_SCRAPERS_RELATIVE_PATH: String = "js_plugins/scrapers.json"
    const val LEGACY_REPOSITORIES_RELATIVE_PATH: String = "js_plugins/repositories.json"

    /** Directory and storage-key name for locally installed scripts. */
    const val LOCAL_REPO_ID: String = "local"

    const val SCRIPT_EXTENSION: String = ".js"
    const val TEMP_SUFFIX: String = ".tmp"

    /**
     * Write-shape asymmetry, pinned so it is not flattened silently:
     * plugin metadata/repository/script writes go through a
     * `<name>.tmp` sibling plus rename, addon persistence writes the
     * file directly. Making the addon write atomic is welcome, but
     * as a deliberate change that updates this pin, not a drive-by.
     */
    const val PLUGIN_WRITE_IS_ATOMIC: Boolean = true
    const val ADDON_WRITE_IS_ATOMIC: Boolean = false

    /** Every fixed relative path, addon tree first, then plugin, then legacy. */
    val allFixedRelativePaths: List<String> = listOf(
        ADDONS_RELATIVE_PATH,
        SCRAPERS_RELATIVE_PATH,
        REPOSITORIES_RELATIVE_PATH,
        LEGACY_SCRAPERS_RELATIVE_PATH,
        LEGACY_REPOSITORIES_RELATIVE_PATH,
    )

    /**
     * The scraper id with its repository namespace stripped, exactly
     * as today: everything after the first `:` (the whole id when
     * there is none), no trimming and no case folding. This is a
     * storage-key shape, not yet a path segment — see
     * [scriptRelativePath] for the segment check.
     */
    fun cleanPluginId(pluginId: String): String = pluginId.substringAfter(":")

    /**
     * Storage key `<repoId>:<cleanPluginId>`, exactly as today: a
     * blank repository id means [LOCAL_REPO_ID], nothing is trimmed
     * or case-folded. Both current copies of this logic (instance
     * and companion) agree; wiring keeps one.
     */
    fun storageKey(repoId: String, pluginId: String): String {
        val cleanRepo = repoId.ifBlank { LOCAL_REPO_ID }
        return "$cleanRepo:${cleanPluginId(pluginId)}"
    }

    /** `plugins/<repoId>` — one directory per repository. */
    fun repoDirRelativePath(repoId: String): String =
        "$PLUGINS_DIR/${requireSegment(repoId, "repository id")}"

    /** `plugins/<repoId>/<cleanPluginId>.js` — the namespaced script. */
    fun scriptRelativePath(repoId: String, pluginId: String): String =
        "${repoDirRelativePath(repoId)}/${scriptFileName(pluginId)}"

    /** `js_plugins/<cleanPluginId>.js` — the legacy script location. */
    fun legacyScriptRelativePath(pluginId: String): String =
        "$LEGACY_PLUGINS_DIR/${scriptFileName(pluginId)}"

    /**
     * Which script location today's resolution picks: the namespaced
     * file when it exists, otherwise the legacy file when it exists,
     * otherwise the namespaced path (the creation target). Pinned
     * consequence: a caller that writes through the resolved path
     * writes the legacy file when only the legacy file exists, so
     * the namespaced copy appears only once the legacy file is gone.
     * Changing that is a deliberate behaviour change with its own
     * test at wiring time, not something to fix inside the move.
     */
    fun resolveScriptRelativePath(
        repoId: String,
        pluginId: String,
        namespacedExists: Boolean,
        legacyExists: Boolean,
    ): String = if (!namespacedExists && legacyExists) {
        legacyScriptRelativePath(pluginId)
    } else {
        scriptRelativePath(repoId, pluginId)
    }

    /**
     * Legacy metadata migration rule, applied independently to the
     * scrapers and repositories files: copy the legacy file only
     * when the current file is missing. The legacy file is retained,
     * never deleted by migration.
     */
    fun shouldMigrateLegacyMetadata(currentExists: Boolean, legacyExists: Boolean): Boolean =
        !currentExists && legacyExists

    /** Atomic-write sibling: `<relativePath>.tmp`, same directory. */
    fun tempSiblingRelativePath(relativePath: String): String {
        requireRelativePath(relativePath)
        return "$relativePath$TEMP_SUFFIX"
    }

    /**
     * Absolute pinned path under [baseDirectory] (Android `filesDir`
     * or iOS Application Support). The base is platform-supplied and
     * trusted; only its trailing separators are normalised.
     */
    fun under(baseDirectory: String, relativePath: String): String {
        require(baseDirectory.isNotBlank()) { "Storage base directory must not be blank" }
        requireRelativePath(relativePath)
        return "${baseDirectory.trimEnd('/')}/$relativePath"
    }

    private fun scriptFileName(pluginId: String): String =
        "${requireSegment(cleanPluginId(pluginId), "plugin id")}$SCRIPT_EXTENSION"

    private fun requireRelativePath(relativePath: String) {
        require(relativePath.isNotBlank()) { "Storage relative path must not be blank" }
        relativePath.split('/').forEach { requireSegment(it, "path segment") }
    }

    // Single-segment pin: no separator, colon, NUL, dot segment,
    // blank or padded segment can reach a path. Normal repository
    // ids (`local`, `repo_<hex>`) and normal plugin ids pass
    // unchanged; anything traversal-shaped is refused here and must
    // arrive already sanitised by the Security-owned form.
    private fun requireSegment(segment: String, what: String): String {
        require(
            segment.isNotBlank() &&
                segment == segment.trim() &&
                segment != "." &&
                segment != ".." &&
                segment.none { it == '/' || it == '\\' || it == ':' || it == '\u0000' },
        ) { "Invalid $what for storage path: $segment" }
        return segment
    }
}
