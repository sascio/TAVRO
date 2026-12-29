package com.tavro.core.util

import com.tavro.core.platform.ioDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppSessionCommonTest {

    @Test
    fun sessionIndexInitializesAndIncrements() {
        AppSessionManager.initialize(41)
        assertEquals(41, AppSessionManager.getSessionIndex())
        assertEquals(42, AppSessionManager.increment())
        assertEquals(42, AppSessionManager.getSessionIndex())
        AppSessionManager.initialize(1)
    }

    @Test
    fun ioDispatcherSeamIsBound() {
        // Android actual is Dispatchers.IO verbatim; iOS actual is
        // Dispatchers.Default. The common contract is only that a
        // dispatcher is bound — parallelMapIsolated behaviour itself
        // stays covered by the Android unit test that already exists.
        assertTrue(ioDispatcher.toString().isNotBlank())
    }
}
