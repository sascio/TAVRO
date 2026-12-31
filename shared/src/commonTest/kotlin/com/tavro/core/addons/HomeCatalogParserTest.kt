// CA round19: new pin test for the verbatim HomeCatalogParser move
// (no :core test existed @ab0f8ce); behaviour pinned as-is, unwired.
package com.tavro.core.addons

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeCatalogParserTest {

    @Test
    fun parsesMovieFieldsAndPagination() {
        val payload = """
            {"metas":[
              {"id":"tt123","type":"movie","name":"Film","poster":"p.jpg",
               "background":"bg.jpg","logo":"l.png","releaseInfo":"2021-2022",
               "imdbRating":"8.1","genres":["Drama","Drama"],"genre":"Crime, Drama",
               "ageRating":"PG-13"}
            ]}
        """.trimIndent()
        val result = HomeCatalogParser.parseCatalogResponse(payload, addonName = "AddonX", currentSkip = 100)
        assertEquals(1, result.rawItemCount)
        assertEquals(101, result.nextSkip)
        val item = result.items.single()
        assertEquals("tt123", item.id)
        assertEquals("Film", item.title)
        assertEquals("stremio_type:movie", item.url)
        assertEquals("p.jpg", item.posterUrl)
        assertEquals("bg.jpg", item.backdropUrl)
        assertEquals("l.png", item.logoUrl)
        assertEquals(MediaType.MOVIE, item.type)
        assertEquals(2021, item.year)
        assertEquals("8.1", item.rating)
        assertEquals("AddonX", item.provider)
        assertEquals("PG-13", item.contentRating)
        assertEquals(listOf("Drama", "Crime"), item.genres)
    }

    @Test
    fun classifiesSeriesAnimeAndLive() {
        val payload = """
            {"metas":[
              {"id":"tt1","type":"series","name":"Show"},
              {"id":"kitsu:2","type":"anime","name":"Ani"},
              {"id":"chan1","type":"channel","name":"Chan"},
              {"id":"chan2","type":"tv","name":"LiveTv"},
              {"id":"tt9","type":"tv","name":"VodTv"}
            ]}
        """.trimIndent()
        val items = HomeCatalogParser.parseCatalog(payload)
        assertEquals(
            listOf(MediaType.TV_SERIES, MediaType.ANIME, MediaType.LIVE_TV, MediaType.LIVE_TV, MediaType.TV_SERIES),
            items.map { it.type }
        )
    }

    @Test
    fun skipsBlankNullStringAndDuplicateEntries() {
        val payload = """
            {"metas":[
              {"id":"","type":"movie","name":"NoId"},
              {"id":"tt1","type":"movie","name":"null"},
              {"id":"tt2","type":"movie","name":"Keep"},
              {"id":"tt2","type":"movie","name":"Keep Again"},
              "not-an-object"
            ]}
        """.trimIndent()
        val result = HomeCatalogParser.parseCatalogResponse(payload)
        assertEquals(5, result.rawItemCount)
        assertEquals(listOf("Keep"), result.items.map { it.title })
    }

    @Test
    fun invalidOrEmptyPayloadReturnsEmpty() {
        val bad = HomeCatalogParser.parseCatalogResponse("not json")
        assertTrue(bad.items.isEmpty())
        assertEquals(0, bad.rawItemCount)
        assertNull(bad.nextSkip)
        val empty = HomeCatalogParser.parseCatalogResponse("""{"metas":[]}""")
        assertTrue(empty.items.isEmpty())
        assertNull(empty.nextSkip)
    }

    @Test
    fun maxItemsCapsParsedItemsButNotRawCount() {
        val payload = """
            {"metas":[
              {"id":"tt1","type":"movie","name":"One"},
              {"id":"tt2","type":"movie","name":"Two"},
              {"id":"tt3","type":"movie","name":"Three"}
            ]}
        """.trimIndent()
        val result = HomeCatalogParser.parseCatalogResponse(payload, maxItems = 2)
        assertEquals(3, result.rawItemCount)
        assertEquals(listOf("One", "Two"), result.items.map { it.title })
        assertEquals(3, result.nextSkip)
    }

    @Test
    fun yearAndRatingFallbacks() {
        val payload = """
            {"metas":[
              {"id":"tt1","type":"movie","name":"Old","released":"1999-05-01","rating":"7.0",
               "certification":"R","landscapePoster":"land.jpg"}
            ]}
        """.trimIndent()
        val item = HomeCatalogParser.parseCatalog(payload).single()
        assertEquals(1999, item.year)
        assertEquals("7.0", item.rating)
        assertEquals("R", item.contentRating)
        assertEquals("land.jpg", item.backdropUrl)
    }
}
