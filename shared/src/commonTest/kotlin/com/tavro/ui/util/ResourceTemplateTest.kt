package com.tavro.ui.util

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Pins formatResourceTemplate's single-pass substitution: sequential
 * placeholders follow textual order, positional ones may reorder/repeat,
 * %% is a literal percent, and argument values are never rescanned.
 */
class ResourceTemplateTest {

    @Test
    fun sequentialPlaceholdersFollowTextualOrder() {
        assertEquals(
            "3 items for playlist",
            formatResourceTemplate("%d items for %s", 3, "playlist"),
        )
        assertEquals(
            "playlist has 3 items",
            formatResourceTemplate("%s has %d items", "playlist", 3),
        )
    }

    @Test
    fun positionalPlaceholdersReorderAndRepeat() {
        assertEquals(
            "items: 3 of items",
            formatResourceTemplate("%2\$s: %1\$d of %2\$s", 3, "items"),
        )
        assertEquals(
            "c b a",
            formatResourceTemplate("%3\$s %2\$s %1\$s", "a", "b", "c"),
        )
    }

    @Test
    fun positionalDoesNotAdvanceSequentialCounter() {
        assertEquals(
            "b a b",
            formatResourceTemplate("%2\$s %s %s", "a", "b"),
        )
    }

    @Test
    fun percentEscapeIsLiteralAndConsumesNoArgument() {
        assertEquals("50%", formatResourceTemplate("%1\$d%%", 50))
        assertEquals("100%", formatResourceTemplate("100%%"))
        assertEquals("%s", formatResourceTemplate("%%s", "unused"))
        assertEquals("%s x", formatResourceTemplate("%%s %s", "x"))
    }

    @Test
    fun argumentValuesAreInsertedLiterally() {
        assertEquals(
            "%s %d %1\$s %%",
            formatResourceTemplate("%1\$s", "%s %d %1\$s %%"),
        )
        assertEquals(
            "%d %%",
            formatResourceTemplate("%s %s", "%d", "%%"),
        )
    }

    @Test
    fun missingArgumentLeavesPlaceholderUnchanged() {
        assertEquals("a %2\$s", formatResourceTemplate("%1\$s %2\$s", "a"))
        assertEquals("a %d", formatResourceTemplate("%s %d", "a"))
        assertEquals("%s %1\$d", formatResourceTemplate("%s %1\$d"))
        assertEquals("%0\$s", formatResourceTemplate("%0\$s", "a"))
    }

    @Test
    fun extraArgumentsAreIgnored() {
        assertEquals("a", formatResourceTemplate("%1\$s", "a", "b", "c"))
        assertEquals("plain", formatResourceTemplate("plain", "a"))
        assertEquals("%", formatResourceTemplate("%%", "a"))
    }

    @Test
    fun nullArgumentSubstitutesAsEmpty() {
        assertEquals("|", formatResourceTemplate("%s|%d", null, null))
        assertEquals("", formatResourceTemplate("%2\$s", "a", null))
    }

    @Test
    fun strayPercentIsKeptAsIs() {
        assertEquals(
            "100% done %x %",
            formatResourceTemplate("100% done %x %", "a"),
        )
        assertEquals("%1\$x %1", formatResourceTemplate("%1\$x %1", "a"))
    }
}
