// Expert FB round38: shipped-parity pins for CuratedPickModels.
// Compile UNVERIFIED, unwired. kotlin-test only.
package com.tavro.ui.recommender

import com.tavro.core.model.MediaItem
import com.tavro.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class CuratedPickModelsTest {

    private fun identity(id: String, type: MediaType = MediaType.MOVIE) =
        PickMediaIdentity(mediaId = id, type = type, title = "Title $id")

    private fun pick(id: String, index: Int = 0, type: MediaType = MediaType.MOVIE) =
        CuratedPick(
            uid = curatedPickUid(identity(id, type), index),
            identity = identity(id, type),
            reason = "because",
        )

    @Test
    fun uidAndDedupeKeyShippedFormats() {
        val id = identity("42", MediaType.TV_SERIES)
        assertEquals("TV_SERIES_42", id.dedupeKey)
        assertEquals("TV_SERIES_42_3", curatedPickUid(id, 3))
        assertEquals("TV_SERIES_42_tmdb_1", curatedPickTmdbUid(id, 1))
        assertNull(pick("42").accentHex)
    }

    @Test
    fun accentSanitiserShippedRule() {
        assertEquals("#A1B2C3", sanitizedAccentHex(" #A1B2C3 "))
        assertEquals("#FFA1B2C3", sanitizedAccentHex("#FFA1B2C3"))
        assertNull(sanitizedAccentHex("A1B2C3"))
        assertNull(sanitizedAccentHex("#ABC"))
        assertNull(sanitizedAccentHex(null))
        assertNull(sanitizedAccentHex(""))
    }

    @Test
    fun reasonCleaningShippedOrder() {
        assertEquals("main", cleanPickReason(" main ", "fallback"))
        assertEquals("fallback", cleanPickReason("  ", " fallback "))
        assertEquals(
            "A natural fit for tonight's mood.",
            cleanPickReason("", " "),
        )
    }

    @Test
    fun distinctCappedAtSixByIdentityKey() {
        val wave = (1..8).map { pick("$it") } + pick("1", index = 9)
        val capped = wave.distinctPicksCapped()
        assertEquals(6, capped.size)
        assertEquals((1..6).map { "$it" }, capped.map { it.identity.mediaId })
        // Same id, different type is a different shipped key.
        val mixed = listOf(pick("7"), pick("7", type = MediaType.ANIME))
        assertEquals(2, mixed.distinctPicksCapped().size)
    }

    @Test
    fun dismissAndRestoreShippedTransitions() {
        val wave = listOf(pick("1"), pick("2"), pick("3"))
        val dismissal = wave.dismissPick(wave[1])
        assertEquals(listOf("1", "3"), dismissal.remaining.map { it.identity.mediaId })
        assertEquals(1, dismissal.originalIndex)
        assertNull(dismissal.stageAfter)

        val emptied = listOf(wave[0]).dismissPick(wave[0])
        assertEquals(RecommenderStage.COMPOSER, emptied.stageAfter)
        // Unknown uid: originalIndex coerces to 0, list unchanged.
        val unknown = wave.dismissPick(pick("99"))
        assertEquals(0, unknown.originalIndex)
        assertEquals(3, unknown.remaining.size)

        val restored = dismissal.remaining.restorePick(wave[1], dismissal.originalIndex)
        assertEquals(listOf("1", "2", "3"), restored?.map { it.identity.mediaId })
        assertNull(wave.restorePick(wave[0], 0))
        // Out-of-range index coerces to the end.
        assertEquals(
            listOf("1", "3", "2"),
            dismissal.remaining.restorePick(wave[1], 99)?.map { it.identity.mediaId },
        )
    }

    @Test
    fun identitySeamResolvesThroughCallerOnly() {
        val item = MediaItem(
            id = "42",
            title = "Title 42",
            url = "tmdb://42",
            posterUrl = null,
            type = MediaType.MOVIE,
        )
        assertEquals(identity("42"), item.toPickMediaIdentity())
        val resolver = CuratedPickMediaResolver { identity ->
            item.takeIf { it.id == identity.mediaId }
        }
        assertSame(item, resolver.resolve(pick("42")))
        assertNull(resolver.resolve(pick("7")))
        // Callbacks default to no-ops (unwired caller compiles).
        CuratedPickCallbacks().onOpenPick(pick("42"))
    }
}
