package com.tavro.ui.player

import com.tavro.core.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behaviour pins for the Performance duplicate-work slice in
 * PlayerSheets: size parsed once per item (order, including full
 * ties and unknown sizes, matches the old comparator-selector
 * sorts) and lazy category matching (return values unchanged).
 */
class PlayerSheetsPerfPinTest {

    private data class Row(val id: String, val size: String?, val seeders: Int)

    private val rows = listOf(
        Row("a", "1 GB", 10),
        Row("b", "10 GB", 500),
        Row("c", null, 20),
        Row("d", "1 GB", 10),
        Row("e", "500 MB", 500),
        Row("f", "Unknown", 0)
    )

    @Test
    fun sizeDesc_tiesKeepInputOrder_unknownLastByValue() {
        val sorted = rows.sortedBySizeBytesOnce({ it.size }, descending = true)
        assertEquals(listOf("b", "a", "d", "e", "c", "f"), sorted.map { it.id })
    }

    @Test
    fun sizeAsc_unknownSizesGoLast_tiesKeepInputOrder() {
        val sorted = rows.sortedBySizeBytesOnce(
            { it.size }, descending = false, unknownLast = true
        )
        assertEquals(listOf("e", "a", "d", "b", "c", "f"), sorted.map { it.id })
    }

    @Test
    fun seedersThenSize_fullTieKeepsInputOrder() {
        val sorted = rows.sortedBySeedersThenSizeOnce({ it.seeders }, { it.size })
        assertEquals(listOf("b", "e", "c", "a", "d", "f"), sorted.map { it.id })
    }

    private fun server(
        name: String,
        resolution: String = "1080p",
        url: String = "https://example.invalid/stream",
        isTorrent: Boolean = false,
        isCached: Boolean = false,
        seeders: Int? = null
    ) = ServerSourceOption(
        id = name,
        serverName = name,
        resolutionLabel = resolution,
        streamSource = StreamSource(url = url, quality = resolution, seeders = seeders),
        seeders = seeders,
        isCached = isCached,
        isTorrent = isTorrent
    )

    @Test
    fun matchesCategory_allAndQualityIgnoreDebridAndTorrentState() {
        val plain = server("Plain 720p HD", resolution = "720p")
        assertTrue(matchesCategory(plain, StreamCategoryFilter.ALL, hasActiveDebrid = false))
        assertTrue(matchesCategory(plain, StreamCategoryFilter.Q_720P, hasActiveDebrid = false))
        assertFalse(matchesCategory(plain, StreamCategoryFilter.Q_4K, hasActiveDebrid = false))
        assertFalse(matchesCategory(plain, StreamCategoryFilter.DEBRID, hasActiveDebrid = true))
        assertFalse(matchesCategory(plain, StreamCategoryFilter.P2P, hasActiveDebrid = false))
    }

    @Test
    fun matchesCategory_debridAndP2pSemanticsUnchanged() {
        val cachedTorrent = server(
            "Cached Torrent 1080p",
            url = "magnet:?xt=urn:btih:abc",
            isTorrent = true,
            isCached = true,
            seeders = 5
        )
        assertTrue(matchesCategory(cachedTorrent, StreamCategoryFilter.DEBRID, hasActiveDebrid = true))
        // Cached debrid stream is not P2P while debrid is active,
        // but counts as P2P when no debrid is active (old semantics).
        assertFalse(matchesCategory(cachedTorrent, StreamCategoryFilter.P2P, hasActiveDebrid = true))
        assertTrue(matchesCategory(cachedTorrent, StreamCategoryFilter.P2P, hasActiveDebrid = false))
        assertFalse(matchesCategory(cachedTorrent, StreamCategoryFilter.DEBRID, hasActiveDebrid = false))
    }
}
