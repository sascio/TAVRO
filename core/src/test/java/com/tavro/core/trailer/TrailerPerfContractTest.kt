package com.tavro.core.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the cross-platform timing contract: iOS must emit these exact
 * event names, this exact line shape, and judge against these budgets.
 * Changing a string here is a contract change, not a refactor.
 */
class TrailerPerfContractTest {

    @Test
    fun `event names are pinned`() {
        assertEquals("TavroPerf", TrailerPerfContract.TAG)
        assertEquals("app_on_create", TrailerPerfContract.Event.APP_ON_CREATE)
        assertEquals("startup_snapshot_load", TrailerPerfContract.Event.STARTUP_SNAPSHOT_LOAD)
        assertEquals("startup_font_restore", TrailerPerfContract.Event.STARTUP_FONT_RESTORE)
        assertEquals("home_metadata", TrailerPerfContract.Event.HOME_METADATA)
        assertEquals("watch_config", TrailerPerfContract.Event.WATCH_CONFIG)
        assertEquals("extract", TrailerPerfContract.Event.EXTRACT)
        assertEquals("resolve", TrailerPerfContract.Event.RESOLVE)
        assertEquals("hero_resolve_wait", TrailerPerfContract.Event.HERO_RESOLVE_WAIT)
        assertEquals("player_prebuild", TrailerPerfContract.Event.PLAYER_PREBUILD)
        assertEquals("player_load", TrailerPerfContract.Event.PLAYER_LOAD)
        assertEquals("player_ready", TrailerPerfContract.Event.PLAYER_READY)
        assertEquals("hero_first_frame", TrailerPerfContract.Event.HERO_FIRST_FRAME)
        assertEquals("first_rebuffer", TrailerPerfContract.Event.FIRST_REBUFFER)
        assertEquals("manifest_ready", TrailerPerfContract.Event.MANIFEST_READY)
        assertEquals("audio_ready", TrailerPerfContract.Event.AUDIO_READY)
        assertEquals("unmute_first_audio", TrailerPerfContract.Event.UNMUTE_FIRST_AUDIO)
    }

    @Test
    fun `scenario budgets are pinned`() {
        val expected = listOf(
            Triple("warm_cache_hit", 800L, 1_500L),
            Triple("warm_config_extraction_miss", 1_800L, 3_000L),
            Triple("cold", 3_000L, 5_000L),
            Triple("home_first_slide", 3_500L, 6_000L),
            Triple("home_next_slide", 800L, 1_500L),
        )
        assertEquals(
            expected,
            TrailerPerfContract.Scenario.entries.map {
                Triple(it.logName, it.budgetP50Ms, it.budgetP90Ms)
            },
        )
    }

    @Test
    fun `line shape is pinned`() {
        assertEquals(
            "event=hero_first_frame durationMs=912 instant=true",
            TrailerPerfContract.format(
                TrailerPerfContract.Event.HERO_FIRST_FRAME, 912L, "instant=true",
            ),
        )
        assertEquals(
            "event=resolve durationMs=0",
            TrailerPerfContract.format(TrailerPerfContract.Event.RESOLVE, -5L),
        )
    }

    @Test
    fun `budget detail is self-judging`() {
        val scenario = TrailerPerfContract.Scenario.WARM_CACHE_HIT
        assertEquals(
            "scenario=warm_cache_hit budgetP50Ms=800 budgetP90Ms=1500 overBudget=false",
            TrailerPerfContract.budgetDetail(scenario, 1_500L),
        )
        assertEquals(
            "scenario=warm_cache_hit budgetP50Ms=800 budgetP90Ms=1500 overBudget=true",
            TrailerPerfContract.budgetDetail(scenario, 1_501L),
        )
        assertFalse(TrailerPerfContract.isOverBudget(scenario, 1_500L))
        assertTrue(TrailerPerfContract.isOverBudget(scenario, 1_501L))
    }
}
