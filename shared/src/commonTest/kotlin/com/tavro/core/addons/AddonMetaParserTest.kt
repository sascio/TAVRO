// CE round20: :core JUnit test @84cce23 converted to kotlin.test + seam tests, unwired.
package com.tavro.core.addons

import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AddonMetaParserTest {

    @Test
    fun testParseMovieMeta() {
        val json = """
            {
                "meta": {
                    "id": "tt1375666",
                    "type": "movie",
                    "name": "Inception",
                    "poster": "https://image.tmdb.org/t/p/w500/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg",
                    "background": "https://image.tmdb.org/t/p/original/s3TBrRGB1iav7gFOCNx3H31MoES.jpg",
                    "logo": "https://image.tmdb.org/t/p/original/inception_logo.png",
                    "description": "A thief who steals corporate secrets through dream-sharing technology.",
                    "releaseInfo": "2010",
                    "imdbRating": "8.8",
                    "genres": ["Action", "Sci-Fi", "Adventure"],
                    "runtime": "148 min",
                    "cast": ["Leonardo DiCaprio", "Joseph Gordon-Levitt", "Elliot Page"],
                    "director": ["Christopher Nolan"],
                    "trailers": [
                        { "source": "YoHD9XEInc0", "type": "Trailer" }
                    ]
                }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parse(json, "tt1375666", "movie", "Cinemeta")
        assertNotNull(detail)
        assertEquals("tt1375666", detail!!.id)
        assertEquals("Inception", detail.title)
        assertEquals(MediaType.MOVIE, detail.type)
        assertEquals(2010, detail.year)
        assertEquals("8.8", detail.rating)
        assertEquals(listOf("Action", "Sci-Fi", "Adventure"), detail.genres)
        assertEquals("148 min", detail.duration)
        assertEquals("https://www.youtube.com/watch?v=YoHD9XEInc0", detail.trailerUrl)
        assertEquals(listOf("Leonardo DiCaprio", "Joseph Gordon-Levitt", "Elliot Page"), detail.cast.map { it.name })
        assertEquals(listOf("Christopher Nolan"), detail.directors)
        // Movie fallback single episode for instant playback
        assertEquals(1, detail.episodes.size)
        assertEquals("tt1375666", detail.episodes.first().data)
    }

    @Test
    fun testParseSeriesMetaWithVideos() {
        val json = """
            {
                "meta": {
                    "id": "tt0944947",
                    "type": "series",
                    "name": "Game of Thrones",
                    "poster": "https://example.com/got_poster.jpg",
                    "background": "https://example.com/got_bg.jpg",
                    "description": "Nine noble families fight for control over the lands of Westeros.",
                    "releaseInfo": "2011-2019",
                    "imdbRating": "9.2",
                    "genres": ["Action", "Adventure", "Drama"],
                    "videos": [
                        {
                            "id": "tt0944947:1:1",
                            "title": "Winter Is Coming",
                            "season": 1,
                            "episode": 1,
                            "released": "2011-04-17",
                            "overview": "Ned Stark is torn between his family and an old friend.",
                            "thumbnail": "https://example.com/s1e1.jpg"
                        },
                        {
                            "id": "tt0944947:1:2",
                            "title": "The Kingsroad",
                            "season": 1,
                            "episode": 2,
                            "released": "2011-04-24",
                            "overview": "Bran's fate remains in doubt.",
                            "thumbnail": "https://example.com/s1e2.jpg"
                        }
                    ]
                }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parse(json, "tt0944947", "series", "Cinemeta")
        assertNotNull(detail)
        assertEquals("Game of Thrones", detail!!.title)
        assertEquals(MediaType.TV_SERIES, detail.type)
        assertEquals(2011, detail.year)
        assertEquals(2, detail.episodes.size)

        val ep1 = detail.episodes[0]
        assertEquals("tt0944947:1:1", ep1.id)
        assertEquals("tt0944947:1:1", ep1.data)
        assertEquals("Winter Is Coming", ep1.title)
        assertEquals(1, ep1.seasonNumber)
        assertEquals(1, ep1.episodeNumber)
        assertEquals("https://example.com/s1e1.jpg", ep1.thumbnail)

        val ep2 = detail.episodes[1]
        assertEquals("tt0944947:1:2", ep2.id)
        assertEquals(1, ep2.seasonNumber)
        assertEquals(2, ep2.episodeNumber)
    }

    @Test
    fun testParseLiveTvChannelMetaWithDefaultVideoId() {
        val json = """
            {
                "meta": {
                    "id": "ustv:hbo",
                    "type": "channel",
                    "name": "HBO East",
                    "poster": "https://example.com/hbo_logo.png",
                    "description": "HBO Live TV feed",
                    "behaviorHints": {
                        "defaultVideoId": "ustv:hbo:live"
                    }
                }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parse(json, "ustv:hbo", "channel", "LiveAddon")
        assertNotNull(detail)
        assertEquals("HBO East", detail!!.title)
        assertEquals(MediaType.LIVE_TV, detail.type)
        assertEquals(1, detail.episodes.size)
        assertEquals("ustv:hbo:live", detail.episodes.first().data)
        assertEquals("ustv:hbo:live", detail.episodes.first().id)
    }

    @Test
    fun testParseTvvooLiveTvChannelMeta() {
        val json = """
            {
                "meta": {
                    "id": "vavoo_SKY%201|group:uk",
                    "type": "tv",
                    "name": "SKY 1",
                    "poster": "https://images.vavoo.to/logos/sky1.png",
                    "genre": "Entertainment",
                    "behaviorHints": {
                        "isLive": true
                    }
                }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parse(json, "vavoo_SKY%201|group:uk", "tv", "tvvoo")
        assertNotNull(detail)
        assertEquals("SKY 1", detail!!.title)
        assertEquals(MediaType.LIVE_TV, detail.type)
        assertEquals(listOf("Entertainment"), detail.genres)
        assertEquals(1, detail.episodes.size)
        val ep = detail.episodes.first()
        assertEquals("vavoo_SKY%201|group:uk", ep.id)
        assertEquals("vavoo_SKY%201|group:uk", ep.data)
        assertEquals(0, ep.seasonNumber)
        assertEquals(1, ep.episodeNumber)
    }

    @Test
    fun testParseMalformedAndNullMetaFields() {
        val json = """
            {
                "meta": {
                    "id": "broken:1",
                    "type": null,
                    "name": null,
                    "title": "Broken Title",
                    "imdbRating": null,
                    "year": "null",
                    "genres": null,
                    "runtime": null,
                    "cast": null,
                    "videos": null,
                    "behaviorHints": null
                }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parse(json, "broken:1", "movie", "BrokenAddon")
        assertNotNull(detail)
        assertEquals("Broken Title", detail!!.title)
        assertNull(detail.year)
        assertEquals(emptyList<String>(), detail.genres)
        assertEquals(1, detail.episodes.size)
    }
    @Test
    fun explicitNativeTrailerIsRetainedAlongsideOriginalManualTrailer() {
        val result = AddonMetaParser.parse(
            """{"meta":{"id":"tt1375666","name":"Inception","type":"movie","trailerStreams":[{"ytId":"YoHD9XEInc0","url":"https://media.example.org/official.mp4","type":"Trailer"}]}}""",
            "tt1375666", "movie", "Fixture"
        )!!
        assertEquals("https://www.youtube.com/watch?v=YoHD9XEInc0", result.trailerUrl)
        assertEquals(listOf("https://www.youtube.com/watch?v=YoHD9XEInc0", "https://media.example.org/official.mp4"),
            result.trailers.map { it.url })
    }

    @Test
    fun idMappingSeamIsCallerResolvedAndUnwiredByDefault() {
        val json = """{"meta":{"id":"tt1375666","type":"movie","name":"Inception","links":[{"url":"https://www.themoviedb.org/movie/27205"}]}}"""
        // Default: no seam supplied, parse still succeeds, nothing recorded anywhere.
        assertNotNull(AddonMetaParser.parse(json))
        val recorded = mutableListOf<Triple<String, String, Boolean>>()
        val detail = AddonMetaParser.parse(json, onIdMapping = { tmdb, imdb, isTv ->
            recorded.add(Triple(tmdb, imdb, isTv))
        })
        assertNotNull(detail)
        assertEquals(listOf(Triple("27205", "tt1375666", false)), recorded)
    }

    @Test
    fun youtubeThumbnailDefaultMatchesClientUrlAndIsOverridable() {
        val json = """{"meta":{"id":"tt1","type":"movie","name":"X","trailers":[{"source":"YoHD9XEInc0","type":"Trailer"}]}}"""
        assertEquals(
            "https://img.youtube.com/vi/YoHD9XEInc0/hqdefault.jpg",
            AddonMetaParser.parse(json)!!.trailers.first().thumbnailUrl
        )
        assertEquals(
            "thumb:YoHD9XEInc0",
            AddonMetaParser.parse(json, youtubeThumbnailUrl = { "thumb:$it" })!!.trailers.first().thumbnailUrl
        )
    }

    @Test
    fun episodeRatingFormatsOneDecimalHalfUpAndDropsOutOfRange() {
        val json = """{"meta":{"id":"tt2","type":"series","name":"S","videos":[
            {"id":"tt2:1:1","season":1,"episode":1,"rating":"8.75"},
            {"id":"tt2:1:2","season":1,"episode":2,"rating":"8.74"},
            {"id":"tt2:1:3","season":1,"episode":3,"rating":"11.0"}
        ]}}"""
        val detail = AddonMetaParser.parse(json)!!
        assertEquals(listOf("8.8", "8.7", null), detail.episodes.map { it.rating })
    }

    @Test
    fun invalidPayloadAndMissingMetaReturnNull() {
        assertNull(AddonMetaParser.parse("not json"))
        assertNull(AddonMetaParser.parse("""{"other":{}}"""))
        assertNull(AddonMetaParser.parse("""{"meta":{"type":"movie"}}"""))
    }
}
