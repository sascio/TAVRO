package com.tavro.core.streams

import com.tavro.core.js.PluginRuntimeResult
import com.tavro.core.js.PluginScraper
import com.tavro.core.model.StreamContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StreamFetchSupportCommonTest {

    private val scraper = PluginScraper(id = "demo", name = "Demo", filename = "demo.js")

    @Test
    fun qualityParsingIgnoresBrandNoise() {
        assertEquals("1080p FHD", parseNormalizedStreamQuality(null, "Movie 4KHDHub 1080p"))
        assertEquals("4K 2160p", parseNormalizedStreamQuality("2160p", "Movie"))
        assertEquals(null, parseNormalizedStreamQuality("Auto", "Movie WEB-DL"))
    }

    @Test
    fun toStreamItemExtractsInlineHeadersAndLanguages() {
        val item = PluginRuntimeResult(
            title = "Movie 2024 1080p HIN",
            url = "https://cdn.example/movie.mkv|Referer=https://ref.example",
            quality = "1080p",
            seeders = 7
        ).toStreamItem(scraper)
        assertEquals("https://cdn.example/movie.mkv", item.url)
        assertEquals("https://ref.example", item.headers["Referer"])
        assertEquals(StreamContainer.MKV, item.container)
        assertTrue(item.audioLanguages.contains("HIN"))
        assertEquals("plugin:demo", item.addonId)
    }

    @Test
    fun groupedSortPuts4kFirst() {
        fun item(quality: String, seeders: Int) = StreamItem(
            name = quality, addonName = "A", addonId = "a",
            quality = quality, seeders = seeders, sourceName = "A"
        )
        val sorted = listOf(item("720p HD", 99), item("4K 2160p", 1), item("1080p FHD", 5))
            .sortedForGroupedDisplay()
        assertEquals(listOf("4K 2160p", "1080p FHD", "720p HD"), sorted.map { it.quality })
    }
}
