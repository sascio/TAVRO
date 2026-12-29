package com.tavro.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Behaviour pins for the Performance episode-title slice: the manual parse
 * in EpisodeTitleFormat must reproduce the old number-interpolated Regex
 * (details `^(?:Episode\s+)?N[:.\s\-]+.*`, player the same plus en/em
 * dash, both IGNORE_CASE) branch for branch, including the newline/.*
 * and Java-\s edges. No process cache is involved.
 */
class EpisodeTitleFormatPerfPinTest {

    private fun details(episodeNumber: Int, rawTitle: String, fallback: String = "Fallback") =
        formatEpisodeTitleWithNumber(episodeNumber, rawTitle, fallback, false)

    private fun player(episodeNumber: Int, rawTitle: String) =
        formatEpisodeTitleWithNumber(
            episodeNumber, rawTitle, "Episode $episodeNumber", true
        )

    @Test
    fun alreadyNumberedTitlesStayAsIs() {
        assertEquals("3. Foo", details(3, "3. Foo"))
        assertEquals("3: Foo", details(3, "3: Foo"))
        assertEquals("3 - Foo", details(3, "3 - Foo"))
        assertEquals("3 Foo", details(3, "3 Foo"))
        assertEquals("3.", details(3, "3."))
        assertEquals("3-", details(3, "3-"))
        assertEquals("Episode 3. Foo", details(3, "Episode 3. Foo"))
        assertEquals("EPISODE 3 - Foo", details(3, "EPISODE 3 - Foo"))
        assertEquals("ePiSoDe\t3. Foo", details(3, "ePiSoDe\t3. Foo"))
        assertEquals("12. Foo", details(12, "12. Foo"))
        assertEquals("0. Special", details(0, "0. Special"))
        // Outer whitespace is trimmed first, as before.
        assertEquals("3. Foo", details(3, "  3. Foo  "))
    }

    @Test
    fun unnumberedTitlesGetNumberPrefix() {
        assertEquals("3. Foo", details(3, "Foo"))
        assertEquals("3. 3", details(3, "3"))
        assertEquals("3. 3Foo", details(3, "3Foo"))
        assertEquals("3. Episode 3", details(3, "Episode 3"))
        assertEquals("3. Episode3. Foo", details(3, "Episode3. Foo"))
        assertEquals("3. Episode", details(3, "Episode"))
        // Number must match exactly: leading zero and longer numbers differ.
        assertEquals("3. 03. Foo", details(3, "03. Foo"))
        assertEquals("3. Episode 03. Foo", details(3, "Episode 03. Foo"))
        assertEquals("1. 12. Foo", details(1, "12. Foo"))
        assertEquals("12. 1. Foo", details(12, "1. Foo"))
        // A different episode's number is not this episode's prefix.
        assertEquals("3. 4. Foo", details(3, "4. Foo"))
    }

    @Test
    fun blankTitlesUseFallback() {
        assertEquals("Fallback", details(3, ""))
        assertEquals("Fallback", details(3, "   "))
        assertEquals("Episode 3", player(3, ""))
        assertEquals("Episode 3", player(3, " \t "))
    }

    @Test
    fun enEmDashSeparatorIsPlayerOnly() {
        // Pinned difference, not unified: details did not allow en/em dash.
        assertEquals("3. 3– Foo", details(3, "3– Foo"))
        assertEquals("3. 3— Foo", details(3, "3— Foo"))
        assertEquals("3– Foo", player(3, "3– Foo"))
        assertEquals("3— Foo", player(3, "3— Foo"))
        assertEquals("Episode 3 – Foo", player(3, "Episode 3 – Foo"))
    }

    @Test
    fun newlineEdgesMatchOldDotStar() {
        // Newline inside the separator run: old pattern matched.
        assertEquals("3.\nFoo", details(3, "3.\nFoo"))
        assertEquals("3\nFoo", details(3, "3\nFoo"))
        assertEquals("Episode\n3. Foo", details(3, "Episode\n3. Foo"))
        // Newline after title text: old .* could not cross it, no match.
        assertEquals("3. 3. Foo\nBar", details(3, "3. Foo\nBar"))
        assertEquals("3. Episode 3. Foo\rBar", details(3, "Episode 3. Foo\rBar"))
        // Other Java line terminators behave the same way.
        assertEquals("3. 3. Foo\u2028Bar", details(3, "3. Foo\u2028Bar"))
        assertEquals("3. 3. Foo\u0085Bar", details(3, "3. Foo\u0085Bar"))
        // A line terminator right after the number is not a separator
        // unless it is one of the Java-\s characters.
        assertEquals("3. 3\u2028Foo", details(3, "3\u2028Foo"))
    }

    @Test
    fun javaWhitespaceEdgesMatchOldBackslashS() {
        // Java \s is [ \t\n\x0B\f\r] only: NBSP is not a separator and
        // does not satisfy the "Episode\s+" prefix.
        assertEquals("3. 3\u00A0Foo", details(3, "3\u00A0Foo"))
        assertEquals("3. Episode\u00A03. Foo", details(3, "Episode\u00A03. Foo"))
        // Vertical tab / form feed are Java \s, so they do count.
        assertEquals("3\u000BFoo", details(3, "3\u000BFoo"))
        assertEquals("Episode\u000C3. Foo", details(3, "Episode\u000C3. Foo"))
    }

    @Test
    fun asciiOnlyCaseFoldingMatchesOldIgnoreCase() {
        // IGNORE_CASE without UNICODE_CASE folds ASCII only: the long s
        // in "epiſode" did not match "Episode".
        assertEquals("3. epiſode 3. Foo", details(3, "epiſode 3. Foo"))
    }
}
