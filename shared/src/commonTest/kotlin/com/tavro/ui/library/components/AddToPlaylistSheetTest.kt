// Expert GC round47 (sascio). Compile UNVERIFIED; CI gate.
// Pins AddToPlaylistSheet caller-seam builders: shipped parameter
// shape, ADD_TO_PLAYLIST entry screen, callback pass-through.
// No repository/getInstance anywhere in this slice.
package com.tavro.ui.library.components

import com.tavro.ui.details.sheets.SheetScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AddToPlaylistSheetTest {

    @Test
    fun requestPinsAddToPlaylistScreenAndCarriesAllFields() {
        val request = addToPlaylistRequest(
            mediaId = "m1",
            title = "Title",
            posterUrl = "poster",
            backdropUrl = "backdrop",
            isTvSeries = true,
            year = 2024,
            durationMinutes = 50,
            provider = "provider",
            seasonNumber = 2,
            episodeNumber = 3,
            episodeTitle = "Episode",
            episodeData = "m1:2:3"
        )
        assertEquals(SheetScreen.ADD_TO_PLAYLIST, request.initialScreen)
        assertEquals("m1", request.mediaId)
        assertEquals("Title", request.title)
        assertEquals("poster", request.posterUrl)
        assertEquals("backdrop", request.backdropUrl)
        assertTrue(request.isTvSeries)
        assertEquals(2024, request.year)
        // Carried even though shipped host dropped it; host may ignore.
        assertEquals(50, request.durationMinutes)
        assertEquals("provider", request.provider)
        assertEquals(2, request.seasonNumber)
        assertEquals(3, request.episodeNumber)
        assertEquals("Episode", request.episodeTitle)
        assertEquals("m1:2:3", request.episodeData)
    }

    @Test
    fun requestDefaultsMatchShippedSheet() {
        val request = addToPlaylistRequest(mediaId = "m1", title = "Title")
        assertEquals(SheetScreen.ADD_TO_PLAYLIST, request.initialScreen)
        assertNull(request.posterUrl)
        assertNull(request.backdropUrl)
        assertEquals(false, request.isTvSeries)
        assertNull(request.year)
        assertNull(request.durationMinutes)
        assertNull(request.provider)
        assertNull(request.seasonNumber)
        assertNull(request.episodeNumber)
        assertNull(request.episodeTitle)
        assertNull(request.episodeData)
    }

    @Test
    fun inputBundlesRequestAndCallbacksVerbatim() {
        var dismissed = false
        var actionMessage: String? = null
        val onDismiss: () -> Unit = { dismissed = true }
        val onPlaylistAction: (String) -> Unit = { actionMessage = it }
        val input = addToPlaylistSheetInput(
            mediaId = "m1",
            title = "Title",
            onDismiss = onDismiss,
            onPlaylistAction = onPlaylistAction
        )
        assertEquals(SheetScreen.ADD_TO_PLAYLIST, input.request.initialScreen)
        assertSame(onDismiss, input.onDismiss)
        assertSame(onPlaylistAction, input.onPlaylistAction)
        input.onDismiss()
        input.onPlaylistAction?.invoke("added")
        assertTrue(dismissed)
        assertEquals("added", actionMessage)

        val noAction = addToPlaylistSheetInput(
            mediaId = "m1", title = "Title", onDismiss = {}
        )
        assertNull(noAction.onPlaylistAction)
    }
}
