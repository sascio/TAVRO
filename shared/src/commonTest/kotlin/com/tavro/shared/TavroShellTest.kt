package com.tavro.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TavroShellTest {

    @Test
    fun placeholderSurfaceIsStable() {
        assertEquals("TAVRO", TavroShell.title())
        assertTrue(TavroShell.statusLine().isNotBlank())
        assertTrue(TavroShell.sharedAreaCount() > 0)
    }
}
