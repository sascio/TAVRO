package com.tavro.core.model

import com.tavro.core.extractor.ExtractorApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StreamEmissionExtractorCommonTest {

    @Test
    fun emissionsCarryTheirPayloads() {
        val source = StreamSource(
            url = "https://cdn.example/dune.m3u8",
            serverName = "Server 1",
            resolutionLabel = "1080p",
            isM3u8 = true,
        )
        val found = StreamEmission.SourceFound(source)
        assertEquals(source, found.source)

        val status = StreamEmission.StatusUpdate("Server 1", "timed out")
        assertEquals("Server 1", status.serverName)
        assertEquals("timed out", status.message)
    }

    @Test
    fun extractorApiDefaultsRequireReferer() {
        val extractor = object : ExtractorApi {
            override val name = "Example"
            override val mainUrl = "https://example.com"
            override fun isHostFor(url: String): Boolean = url.startsWith(mainUrl)
            override suspend fun extract(
                embedUrl: String,
                referer: String?,
                headers: Map<String, String>,
            ): List<StreamSource> = emptyList()
        }
        assertTrue(extractor.requiresReferer)
        assertTrue(extractor.isHostFor("https://example.com/embed/1"))
        assertFalse(extractor.isHostFor("https://other.example/embed/1"))
    }
}
