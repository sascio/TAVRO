// CI round21 (sascio): TavroLog/TavroLock smoke tests. Compile UNVERIFIED;
// exact-head CI is the gate (android actual runs under android unit tests,
// ios actual under the simulator suite, jvm under jvmTest).
package com.tavro.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TavroLogTest {

    @Test
    fun logLevelsDoNotThrow() {
        TavroLog.d("TavroLogTest", "debug")
        TavroLog.w("TavroLogTest", "warning")
        TavroLog.e("TavroLogTest", "error")
        TavroLog.e("TavroLogTest", "error with throwable", IllegalStateException("boom"))
    }

    @Test
    fun lockIsReentrantAndReturnsValue() {
        val lock = TavroLock()
        val result = lock.withLock {
            lock.withLock { 41 } + 1
        }
        assertEquals(42, result)
    }

    @Test
    fun lockUnlocksOnThrow() {
        val lock = TavroLock()
        assertFailsWith<IllegalStateException> {
            lock.withLock { throw IllegalStateException("boom") }
        }
        // Would deadlock/hang here if the throw path had not unlocked.
        assertEquals("ok", lock.withLock { "ok" })
    }
}
