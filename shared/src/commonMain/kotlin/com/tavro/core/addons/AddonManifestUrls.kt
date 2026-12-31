// Addon/plugin metadata policy (sascio, 2026-12-31, expert BW round18). Compile UNVERIFIED; exact-head CI is gate.
// Verbatim move from :core commonMain @8946019, unwired: :app/:core stay sole owners until rewire deletes originals. No secret handling.
package com.tavro.core.addons

/**
 * Pure addon manifest URL rules, extracted to commonMain (expert AA, round 6)
 * from `AddonRepository`'s companion, which stays Context/File-bound in
 * androidMain and now delegates here. Logic is verbatim; existing callers
 * keep using `AddonRepository.normalizeAddonUrl` / the DEFAULT_* constants.
 * iOS catalogue/install work binds this object directly.
 */
object AddonManifestUrls {

    const val DEFAULT_CATALOG_MANIFEST_URL = "https://catalog.nuvio.tv/manifest.json"
    const val DEFAULT_OPENSUBTITLES_MANIFEST_URL = "https://opensubtitles-v3.strem.io/manifest.json"

    fun normalizeAddonUrl(url: String): String {
        var clean = url.trim()
        if (clean.startsWith("stremio://", ignoreCase = true)) {
            clean = "https://" + clean.substring("stremio://".length)
        } else if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            clean = "https://$clean"
        }
        val query = clean.substringAfter("?", "")
        var path = clean.substringBefore("?").trimEnd('/')
        if (!path.endsWith("/manifest.json") && path != "manifest.json") {
            path = "$path/manifest.json"
        }
        return if (query.isNotBlank()) "$path?$query" else path
    }
}
