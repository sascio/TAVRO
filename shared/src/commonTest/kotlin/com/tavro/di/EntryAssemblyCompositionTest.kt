// Pins expert CY entry-assembly order (sascio): bind before assemble on
// Android, no bind on iOS, install/load represented but never executed
// by the preparatory prefix, invalid plans run no side effect at all.
// Compile UNVERIFIED; kotlin.test only, no container/store/secret opened.
package com.tavro.di

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class EntryAssemblyCompositionTest {

    @Test
    fun androidPlanIsBindAssembleInstallLoadInExactOrder() {
        assertEquals(
            listOf(
                EntryAssemblyStep.BIND_DOH_DNS_TELEMETRY,
                EntryAssemblyStep.ASSEMBLE_APP_CONTAINER,
                EntryAssemblyStep.INSTALL_APP_CONTAINER,
                EntryAssemblyStep.LOAD_PREFS_AND_PROFILES,
            ),
            EntryAssemblyPlan.android().steps,
        )
    }

    @Test
    fun iosPlanHasNoTelemetryBindAndKeepsInstallBeforeLoad() {
        assertEquals(
            listOf(
                EntryAssemblyStep.ASSEMBLE_APP_CONTAINER,
                EntryAssemblyStep.INSTALL_APP_CONTAINER,
                EntryAssemblyStep.LOAD_PREFS_AND_PROFILES,
            ),
            EntryAssemblyPlan.ios().steps,
        )
    }

    @Test
    fun androidPrepBindsTelemetryBeforeAssemblingAndStopsThere() {
        val calls = mutableListOf<String>()
        val result = prepareEntryAssembly(
            plan = EntryAssemblyPlan.android(),
            bindTelemetry = { calls += "bind" },
            assembleAppContainer = { calls += "assemble"; "container" },
        )
        assertEquals("container", result)
        // Exactly the preparatory prefix: no install, no load step runs.
        assertEquals(listOf("bind", "assemble"), calls)
    }

    @Test
    fun iosPrepAssemblesWithoutAnyBind() {
        val calls = mutableListOf<String>()
        val result = prepareEntryAssembly(
            plan = EntryAssemblyPlan.ios(),
            assembleAppContainer = { calls += "assemble"; "container" },
        )
        assertEquals("container", result)
        assertEquals(listOf("assemble"), calls)
    }

    @Test
    fun reorderedPlanIsRejectedBeforeAnySideEffect() {
        val calls = mutableListOf<String>()
        val reordered = EntryAssemblyPlan(
            EntryPlatform.ANDROID,
            listOf(
                EntryAssemblyStep.ASSEMBLE_APP_CONTAINER,
                EntryAssemblyStep.BIND_DOH_DNS_TELEMETRY,
                EntryAssemblyStep.INSTALL_APP_CONTAINER,
                EntryAssemblyStep.LOAD_PREFS_AND_PROFILES,
            ),
        )
        assertFailsWith<IllegalStateException> {
            prepareEntryAssembly(
                plan = reordered,
                bindTelemetry = { calls += "bind" },
                assembleAppContainer = { calls += "assemble" },
            )
        }
        assertEquals(emptyList(), calls)
    }

    @Test
    fun loadBeforeInstallAndDuplicateStepsAreRejected() {
        val loadFirst = EntryAssemblyPlan(
            EntryPlatform.IOS,
            listOf(
                EntryAssemblyStep.ASSEMBLE_APP_CONTAINER,
                EntryAssemblyStep.LOAD_PREFS_AND_PROFILES,
                EntryAssemblyStep.INSTALL_APP_CONTAINER,
            ),
        )
        assertFailsWith<IllegalStateException> { loadFirst.validate() }
        val duplicated = EntryAssemblyPlan(
            EntryPlatform.ANDROID,
            EntryAssemblyPlan.android().steps + EntryAssemblyStep.BIND_DOH_DNS_TELEMETRY,
        )
        assertFailsWith<IllegalStateException> { duplicated.validate() }
    }

    @Test
    fun androidPrepWithoutBindLambdaRunsNothing() {
        val calls = mutableListOf<String>()
        assertFailsWith<IllegalStateException> {
            prepareEntryAssembly(
                plan = EntryAssemblyPlan.android(),
                assembleAppContainer = { calls += "assemble" },
            )
        }
        assertEquals(emptyList(), calls)
    }

    @Test
    fun iosPrepWithBindLambdaRunsNothing() {
        val calls = mutableListOf<String>()
        assertFailsWith<IllegalStateException> {
            prepareEntryAssembly(
                plan = EntryAssemblyPlan.ios(),
                bindTelemetry = { calls += "bind" },
                assembleAppContainer = { calls += "assemble" },
            )
        }
        assertEquals(emptyList(), calls)
    }
}
