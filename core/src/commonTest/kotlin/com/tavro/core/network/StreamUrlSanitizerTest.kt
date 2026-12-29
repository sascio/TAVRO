package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals

class StreamUrlSanitizerTest {

    @Test
    fun escapesOnlyAfterTheAuthority() {
        assertEquals(
            "http://[::1]:8080/live%20stream.mkv",
            StreamUrlSanitizer.sanitizeHttpStreamUrl("http://[::1]:8080/live stream.mkv"),
        )
        assertEquals(
            "https://cdn.example/a%5Bb%5D.mkv?x=1%202",
            StreamUrlSanitizer.sanitizeHttpStreamUrl("https://cdn.example/a[b].mkv?x=1 2"),
        )
    }

    @Test
    fun nonHttpInputIsOnlyTrimmed() {
        assertEquals(
            "magnet:?xt=urn:btih:abc&dn=Dune Part Two",
            StreamUrlSanitizer.sanitizeHttpStreamUrl("  magnet:?xt=urn:btih:abc&dn=Dune Part Two  "),
        )
    }

    @Test
    fun authorityOnlyUrlIsTrimmedOnly() {
        // Trailing space is trimmed before the authority check, so an
        // authority-only URL comes back untouched.
        assertEquals(
            "https://cdn.example",
            StreamUrlSanitizer.sanitizeHttpStreamUrl("https://cdn.example "),
        )
    }
}
