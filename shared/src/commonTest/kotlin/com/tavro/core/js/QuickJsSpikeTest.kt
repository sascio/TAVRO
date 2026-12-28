package com.tavro.core.js

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class QuickJsSpikeTest {

    @Test
    fun quickJsEvaluatesTrivialExpression() = runTest {
        assertEquals("3", evaluateQuickJsSpikeExpression())
    }
}
