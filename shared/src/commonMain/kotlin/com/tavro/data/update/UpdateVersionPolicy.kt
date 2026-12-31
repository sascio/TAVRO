// TAVRO update chain slice (sascio, round19 BZ): pure semantic-version policy
// extracted verbatim from the PR77 platform update file (lines 76-138) so
// the UpdateInfoDialog/UpdateSettingsPage seam can land without it.
// Download/install/network/persistence bind NAHI — caller side.
// Compile UNVERIFIED (lead push + CI gate).
package com.tavro.data.update

/**
 * Semantic-version comparison, matching the StreamBridge updater: numeric core
 * first, then prerelease identifiers (beta.2 < beta.11), and a stable release
 * outranks a prerelease of the same core version. Build metadata (+...) is
 * ignored. Unparseable versions are never treated as newer.
 */
internal data class ParsedVersion(
    val core: List<Long>,
    val prerelease: List<String>
) : Comparable<ParsedVersion> {
    override fun compareTo(other: ParsedVersion): Int {
        val maxLen = maxOf(core.size, other.core.size)
        for (i in 0 until maxLen) {
            val cmp = core.getOrElse(i) { 0L }.compareTo(other.core.getOrElse(i) { 0L })
            if (cmp != 0) return cmp
        }
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0
        if (prerelease.isEmpty()) return 1
        if (other.prerelease.isEmpty()) return -1
        val shared = minOf(prerelease.size, other.prerelease.size)
        for (i in 0 until shared) {
            val cmp = comparePrereleaseIdentifier(prerelease[i], other.prerelease[i])
            if (cmp != 0) return cmp
        }
        return prerelease.size.compareTo(other.prerelease.size)
    }

    private fun comparePrereleaseIdentifier(left: String, right: String): Int {
        val leftNumeric = left.all(Char::isDigit)
        val rightNumeric = right.all(Char::isDigit)
        if (leftNumeric && rightNumeric) {
            val l = left.trimStart('0').ifEmpty { "0" }
            val r = right.trimStart('0').ifEmpty { "0" }
            if (l.length != r.length) return l.length.compareTo(r.length)
            return l.compareTo(r)
        }
        if (leftNumeric) return -1
        if (rightNumeric) return 1
        return left.compareTo(right)
    }
}

internal fun parseVersion(raw: String?): ParsedVersion? {
    if (raw.isNullOrBlank()) return null
    val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("+")
    if (clean.isBlank()) return null
    val corePart = clean.substringBefore("-")
    val prereleasePart = clean.substringAfter("-", missingDelimiterValue = "")
    val core = corePart.split(".").map { it.toLongOrNull() ?: return null }
    if (core.isEmpty()) return null
    val prerelease = prereleasePart.split(".").filter { it.isNotBlank() }
    if (prereleasePart.isNotBlank() && prerelease.isEmpty()) return null
    return ParsedVersion(core, prerelease)
}

fun isRemoteVersionNewer(currentVersion: String, remoteTag: String): Boolean {
    val current = parseVersion(currentVersion) ?: return false
    val remote = parseVersion(remoteTag) ?: return false
    return remote > current
}

internal fun isPrereleaseVersion(raw: String?): Boolean =
    parseVersion(raw)?.prerelease?.isNotEmpty() == true
