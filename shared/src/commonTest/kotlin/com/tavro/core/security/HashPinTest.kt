// TAVRO secrets S1 — hashPin known-answer test (sascio).
// Coordinator-added at S1 cross-check so HashPinVectors actually execute on
// every target (JVM, Android unit, iOS simulator) instead of sitting unused.
package com.tavro.core

import kotlin.test.Test
import kotlin.test.assertEquals

class HashPinTest {
    @Test
    fun emptyPinMatchesVector() {
        assertEquals(HashPinVectors.EMPTY, hashPin(""))
    }

    @Test
    fun pin1234MatchesVector() {
        assertEquals(HashPinVectors.PIN_1234, hashPin("1234"))
    }

    @Test
    fun pin0000MatchesVector() {
        assertEquals(HashPinVectors.PIN_0000, hashPin("0000"))
    }
}
