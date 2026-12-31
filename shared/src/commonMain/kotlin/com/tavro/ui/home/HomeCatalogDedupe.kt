// Expert W round6 navigation/home (sascio): EXTRACTION of PR77 HomeScreen.kt
// lines 1060-1110 (deduplicateHomeCatalogRows) verbatim except
// lowercase(Locale.US) -> lowercase() (common invariant lowercase; java.util
// not available in commonMain). CatalogRow/MediaItem landed in shared
// core/model. When HomeScreen lands, its duplicate MUST be deleted (canonical
// here). Compile UNVERIFIED (lead push + CI gate).
package com.tavro.ui.home

import com.tavro.core.model.CatalogRow
import com.tavro.core.model.MediaItem

 * Deduplicates content cards sequentially from Top 10 all the way through the bottom catalog row
/**
 * Deduplicates content cards sequentially from Top 10 all the way through the bottom catalog row
 * using canonical IDs and canonical type/title/year keys while dropping empty rows.
 */
internal fun deduplicateHomeCatalogRows(
    topTenItems: List<MediaItem>,
    rows: List<CatalogRow>
): List<CatalogRow> {
    if (rows.isEmpty()) return emptyList()

    val seenIds = HashSet<String>()
    val seenTitleKeys = HashSet<String>()

    fun canonicalIdKey(id: String): String =
        id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase()

    fun normalizeDedupeTitle(t: String): String =
        t.lowercase().filter { it.isLetterOrDigit() }

    fun canonicalTitleKey(item: MediaItem): String {
        val normTitle = normalizeDedupeTitle(item.title)
        if (normTitle.isEmpty()) return ""
        return if (item.year != null) {
            "${item.type.name}|$normTitle|${item.year}"
        } else {
            "${item.type.name}|$normTitle"
        }
    }

    for (item in topTenItems) {
        val idKey = canonicalIdKey(item.id)
        if (idKey.isNotEmpty()) seenIds.add(idKey)
        val titleKey = canonicalTitleKey(item)
        if (titleKey.isNotEmpty()) seenTitleKeys.add(titleKey)
    }

    return rows.mapNotNull { row ->
        val uniqueItems = row.items.filter { item ->
            val idKey = canonicalIdKey(item.id)
            val titleKey = canonicalTitleKey(item)
            val isDuplicate = (idKey.isNotEmpty() && idKey in seenIds) ||
                (titleKey.isNotEmpty() && titleKey in seenTitleKeys)
            if (!isDuplicate) {
                if (idKey.isNotEmpty()) seenIds.add(idKey)
                if (titleKey.isNotEmpty()) seenTitleKeys.add(titleKey)
                true
            } else {
                false
            }
        }
        if (uniqueItems.isEmpty()) null else row.copy(items = uniqueItems)
    }
}
