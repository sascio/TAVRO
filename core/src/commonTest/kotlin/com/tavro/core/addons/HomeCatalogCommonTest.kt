package com.tavro.core.addons

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeCatalogCommonTest {

    @Test
    fun parseCatalogMapsTypesAndSkipsBlankEntries() {
        val payload = """
            {"metas":[
              {"id":"tt1","type":"movie","name":"Dune","poster":"https://img/p.jpg","releaseInfo":"2021","imdbRating":"8.0","genres":["Sci-Fi"]},
              {"id":"tt2","type":"series","name":"Dark","year":"2017"},
              {"id":"chan1","type":"channel","name":"News Live"},
              {"id":"","type":"movie","name":"No Id"},
              {"id":"tt3","type":"movie","name":"  "},
              {"id":"tt1","type":"movie","name":"Dune Duplicate"}
            ]}
        """.trimIndent()

        val items = HomeCatalogParser.parseCatalog(payload, addonName = "TestAddon")

        assertEquals(3, items.size)
        assertEquals(MediaType.MOVIE, items[0].type)
        assertEquals(2021, items[0].year)
        assertEquals("8.0", items[0].rating)
        assertEquals(listOf("Sci-Fi"), items[0].genres)
        assertEquals("TestAddon", items[0].provider)
        assertEquals(MediaType.TV_SERIES, items[1].type)
        assertEquals(MediaType.LIVE_TV, items[2].type)
    }

    @Test
    fun parseCatalogResponseReportsRawCountAndNextSkip() {
        val payload = """{"metas":[{"id":"tt1","type":"movie","name":"Dune"}]}"""
        val response = HomeCatalogParser.parseCatalogResponse(payload, currentSkip = 100)
        assertEquals(1, response.rawItemCount)
        assertEquals(101, response.nextSkip)

        val broken = HomeCatalogParser.parseCatalogResponse("not json")
        assertTrue(broken.items.isEmpty())
        assertEquals(0, broken.rawItemCount)
        assertNull(broken.nextSkip)
    }

    @Test
    fun formatHomeCatalogTitleAppendsTypeLabelOnlyWhenMissing() {
        assertEquals("Popular (Movies)", formatHomeCatalogTitle("Popular", "movie"))
        assertEquals("Popular Movies", formatHomeCatalogTitle("Popular Movies", "movie"))
        assertEquals("Top Shows", formatHomeCatalogTitle("Top Shows", "series"))
        assertEquals("Seasonal (Anime)", formatHomeCatalogTitle("Seasonal", "anime"))
    }

    @Test
    fun definitionsSkipRequiredExtrasAndBuildEncodedUrls() {
        val addon = ManagedAddon(
            manifestUrl = "https://addon.example/manifest.json",
            manifest = AddonManifest(
                id = "com.example",
                name = "Example",
                catalogs = listOf(
                    AddonCatalog(
                        type = "movie",
                        id = "top",
                        name = "Top",
                        extra = listOf(
                            AddonExtraProperty(name = "skip"),
                            AddonExtraProperty(name = "search"),
                        ),
                    ),
                    AddonCatalog(
                        type = "movie",
                        id = "needs-genre",
                        name = "By Genre",
                        extra = listOf(AddonExtraProperty(name = "genre", isRequired = true)),
                    ),
                ),
            ),
        )

        val home = buildHomeCatalogDefinitions(listOf(addon))
        assertEquals(1, home.size)
        assertEquals("com.example:movie:top", home[0].key)
        assertTrue(home[0].supportsPagination)

        val search = buildSearchCatalogDefinitions(listOf(addon))
        assertEquals(1, search.size)

        val url = home[0].buildCatalogUrl(skip = 50, search = "dune part two")
        assertTrue(url.contains("search=dune%20part%20two"), url)
        assertTrue(url.contains("skip=50"), url)
    }
}
