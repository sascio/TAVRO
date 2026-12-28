package com.tavro.core.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamModelsCommonTest {

    @Test
    fun magnetUrlBuildsEffectiveMagnetWithEncodedName() {
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val item = StreamItem(
            title = "Dune Part Two",
            infoHash = hash,
            addonName = "Addon",
            addonId = "addon-1",
        )
        assertTrue(item.isTorrentStream)
        assertEquals(
            "magnet:?xt=urn:btih:$hash&dn=Dune+Part+Two",
            item.effectiveMagnetOrHash,
        )
    }

    @Test
    fun directHttpUrlIsPlayableAndNotTorrent() {
        val item = StreamItem(
            name = "Server 1",
            url = "https://cdn.example/movie.mkv",
            addonName = "Addon",
            addonId = "addon-1",
        )
        assertFalse(item.isTorrentStream)
        assertEquals("https://cdn.example/movie.mkv", item.playableDirectUrl)
        assertEquals("Server 1", item.streamLabel)
        assertNull(item.effectiveInfoHash)
    }

    @Test
    fun uiStateFlattensGroups() {
        val state = StreamsUiState(
            groups = listOf(
                AddonStreamGroup(
                    addonName = "A",
                    addonId = "a",
                    streams = listOf(StreamItem(addonName = "A", addonId = "a")),
                ),
                AddonStreamGroup(addonName = "B", addonId = "b"),
            ),
        )
        assertTrue(state.hasAnyStreams)
        assertEquals(1, state.allStreams.size)
    }
}
