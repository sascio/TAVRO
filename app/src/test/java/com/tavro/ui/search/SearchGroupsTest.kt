package com.tavro.ui.search

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Grouped result presentation (Nuvio-style sections): rank order preserved
 * within groups, groups ordered by their best member, nothing dropped or
 * duplicated, single-type results stay unlabeled.
 */
class SearchGroupsTest {

    private fun item(id: String, type: MediaType, title: String = "T$id") = MediaItem(
        id = id,
        title = title,
        url = "test://$id",
        posterUrl = null,
        type = type,
    )

    @Test
    fun emptyInputProducesNoRows() {
        assertEquals(emptyList<SearchResultRow>(), buildSearchResultRows(emptyList()))
    }

    @Test
    fun singleTypeResultsStayUnlabeledInRankOrder() {
        val rows = buildSearchResultRows(
            listOf(item("1", MediaType.MOVIE), item("2", MediaType.MOVIE)),
        )
        assertTrue(rows.none { it.isHeader })
        assertEquals(listOf("1", "2"), rows.map { it.item!!.id })
        assertEquals(listOf(0, 1), rows.map { it.entryIndex })
    }

    @Test
    fun multiTypeGroupsOrderedByBestMemberAndRankPreservedWithinGroups() {
        val rows = buildSearchResultRows(
            listOf(
                item("m1", MediaType.MOVIE),   // rank 0
                item("t1", MediaType.TV_SERIES), // rank 1
                item("m2", MediaType.MOVIE),   // rank 2
                item("a1", MediaType.ANIME),   // rank 3
            ),
        )
        val rendered = rows.map { if (it.isHeader) it.key else it.item!!.id }
        assertEquals(
            listOf(
                "group_header_MOVIE", "m1", "m2",
                "group_header_TV_SERIES", "t1",
                "group_header_ANIME", "a1",
            ),
            rendered,
        )
        // Hero entry stays the global best match.
        val entries = rows.filter { !it.isHeader }
        assertEquals(0, entries.first().entryIndex)
        assertEquals("m1", entries.first().item!!.id)
        // Within-group rank order preserved.
        val movieEntries = entries.filter { it.item!!.type == MediaType.MOVIE }
        assertEquals(listOf("m1", "m2"), movieEntries.map { it.item!!.id })
    }

    @Test
    fun everyItemAppearsExactlyOnce() {
        val items = listOf(
            item("m1", MediaType.MOVIE),
            item("t1", MediaType.TV_SERIES),
            item("m2", MediaType.MOVIE),
            item("t2", MediaType.TV_SERIES),
            item("a1", MediaType.ANIME),
        )
        val rows = buildSearchResultRows(items)
        val entryIds = rows.filter { !it.isHeader }.map { it.item!!.id }
        assertEquals(items.map { it.id }.sorted(), entryIds.sorted())
        assertEquals(items.size, entryIds.size)
    }

    @Test
    fun sectionTitlesCoverAllMediaTypes() {
        assertEquals("Movies", searchSectionTitle(MediaType.MOVIE))
        assertEquals("Series", searchSectionTitle(MediaType.TV_SERIES))
        assertEquals("Anime", searchSectionTitle(MediaType.ANIME))
        assertEquals("Live TV", searchSectionTitle(MediaType.LIVE_TV))
    }
}
