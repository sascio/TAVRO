package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType

/**
 * Grouped presentation of search results — the TAVRO equivalent of Nuvio's
 * per-catalog search sections (reference: NuvioMedia/NuvioMobile @9d56d42,
 * SearchRepository "sections" behavior; implemented independently).
 *
 * Ranking itself is untouched ([rankSearchResultsBestMatch] still orders the
 * flat list): grouping only re-presents the already-ranked list so that
 * movies, series, anime and live TV appear under labeled sections.
 *
 * Invariants:
 * - Within a group, rank order is preserved exactly.
 * - Groups are ordered by their best-ranked member (relevance first).
 * - Every item appears exactly once (no drops, no duplicates).
 */
data class SearchResultRow(
    val key: String,
    val type: MediaType? = null, // non-null only for headers
    val title: String? = null,   // header label
    val item: MediaItem? = null, // non-null only for entries
    /** 0-based position among rendered entries (0 = global best match / hero). */
    val entryIndex: Int = -1,
) {
    val isHeader: Boolean get() = type != null
}

/** Section labels for grouped results. */
fun searchSectionTitle(type: MediaType): String = when (type) {
    MediaType.MOVIE -> "Movies"
    MediaType.TV_SERIES -> "Series"
    MediaType.ANIME -> "Anime"
    MediaType.LIVE_TV -> "Live TV"
}

/**
 * Builds the render rows for a ranked result list.
 *
 * When results span multiple media types, each type becomes a labeled section
 * (header + its entries in rank order). Single-type results stay one unlabeled
 * section so the common case renders exactly as before. The first entry
 * (entryIndex == 0) is always the global best match.
 */
fun buildSearchResultRows(items: List<MediaItem>): List<SearchResultRow> {
    if (items.isEmpty()) return emptyList()

    // Preserve first-appearance order of each type (= best member's rank).
    val order = LinkedHashMap<MediaType, MutableList<MediaItem>>()
    for (item in items) {
        order.getOrPut(item.type) { mutableListOf() }.add(item)
    }

    val showHeaders = order.size > 1
    val rows = ArrayList<SearchResultRow>(items.size + order.size)
    var entryIndex = 0
    for ((type, group) in order) {
        if (showHeaders) {
            rows.add(
                SearchResultRow(
                    key = "group_header_$type",
                    type = type,
                    title = searchSectionTitle(type),
                )
            )
        }
        for (item in group) {
            rows.add(
                SearchResultRow(
                    key = "${item.id}_${item.provider ?: "item"}",
                    item = item,
                    entryIndex = entryIndex,
                )
            )
            entryIndex++
        }
    }
    return rows
}
