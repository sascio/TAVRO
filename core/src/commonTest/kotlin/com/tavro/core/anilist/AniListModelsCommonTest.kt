package com.tavro.core.anilist

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AniListModelsCommonTest {

    @Test
    fun primaryTitlePrefersEnglishThenRomajiThenNativeThenSynonym() {
        val full = AniListMedia(
            id = 1,
            title = AniListTitle(english = "Frieren", romaji = "Sousou no Frieren", native = "葬送のフリーレン"),
            synonyms = listOf("Frieren: Beyond Journey's End"),
        )
        assertEquals("Frieren", full.primaryTitle())

        val romajiOnly = AniListMedia(
            id = 2,
            title = AniListTitle(english = " ", romaji = "Sousou no Frieren", native = null),
        )
        assertEquals("Sousou no Frieren", romajiOnly.primaryTitle())

        val synonymOnly = AniListMedia(id = 3, synonyms = listOf("", "Frieren"))
        assertEquals("Frieren", synonymOnly.primaryTitle())

        assertNull(AniListMedia(id = 4).primaryTitle())
    }

    @Test
    fun allTitlesDeduplicatesPreservingOrder() {
        val media = AniListMedia(
            id = 5,
            title = AniListTitle(english = "Frieren", romaji = "Frieren", native = "葬送のフリーレン"),
            synonyms = listOf("Sousou no Frieren", "Frieren"),
        )
        assertEquals(
            listOf("Frieren", "葬送のフリーレン", "Sousou no Frieren"),
            media.allTitles(),
        )
    }

    @Test
    fun decodingToleratesNullsAndUnknownKeys() {
        val json = Json { ignoreUnknownKeys = true }
        val media = json.decodeFromString<AniListMedia>(
            """{"id":21,"idMal":21,"format":"TV","episodes":null,"futureField":{"x":1}}""",
        )
        assertEquals(21, media.id)
        assertEquals(21, media.idMal)
        assertNull(media.episodes)
        assertEquals(emptyList(), media.genres)
    }
}
