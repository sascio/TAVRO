package com.tavro.core.trailer

/**
 * Pinned trailer-start timing contract, shared by Android and iOS.
 *
 * This file is deliberately free of platform imports so it can move to
 * commonMain verbatim when `:core` conversion reaches the trailer
 * package. Both platforms must emit the same event names with the same
 * line shape, otherwise cold/warm and home/details numbers cannot be
 * compared across platforms (QA requirement, team board 2026-12-29).
 *
 * Line shape (one line per timing point, no URLs, ids, or titles):
 *
 *     event=<name> durationMs=<non-negative long>[ <detail>]
 *
 * `detail` is space-separated `key=value` pairs. When the caller knows
 * which budget scenario a duration belongs to, it appends
 * [budgetDetail] so a log line is self-judging:
 *
 *     event=hero_first_frame durationMs=912 scenario=warm_cache_hit
 *         budgetP50Ms=800 budgetP90Ms=1500 overBudget=true
 *
 * Budgets are targets, not measurements: they were set from the stage
 * analysis in the performance plan before any device session, and must
 * be revised once real p50/p90 numbers exist. A duration over the p90
 * budget is a defect to investigate, not proof of a slow device.
 */
object TrailerPerfContract {

    /** Log tag on Android; iOS uses the same subsystem/category name. */
    const val TAG = "TavroPerf"

    /**
     * Timing point names. Wired on Android today unless marked reserved.
     * Reserved names are pinned now so the iOS player and the main
     * player emit identical names from their first build instead of
     * inventing their own.
     */
    object Event {
        /** Synchronous app startup work (Android `Application.onCreate`). */
        const val APP_ON_CREATE = "app_on_create"

        /**
         * Async startup disk-snapshot load (off the main thread);
         * detail carries `source=` and merged entry counts. This is
         * the work `app_on_create` no longer pays for synchronously.
         */
        const val STARTUP_SNAPSHOT_LOAD = "startup_snapshot_load"

        /**
         * Synchronous font restore in `onCreate` (docs/STARTUP_PERF.md
         * #2); detail carries `custom=true|false` (no font id/name).
         * Load-bearing before first frame, so this measures its cost
         * instead of deferring it.
         */
        const val STARTUP_FONT_RESTORE = "startup_font_restore"

        /** Home hero metadata wait (S0): slide active to trailer known. */
        const val HOME_METADATA = "home_metadata"

        /** Watch-config fetch (S1); detail carries `cache=hit|miss`. */
        const val WATCH_CONFIG = "watch_config"

        /** Extraction race total (S2). */
        const val EXTRACT = "extract"

        /** Resolver total (S1+S2, or resolved-source cache hit). */
        const val RESOLVE = "resolve"

        /** Hero wait for a resolved source, start delay included. */
        const val HERO_RESOLVE_WAIT = "hero_resolve_wait"

        /**
         * Player construction only (S3 build), overlapping extraction
         * when pre-built; detail carries `instant=` and the candidate.
         */
        const val PLAYER_PREBUILD = "player_prebuild"

        /**
         * Set-media + prepare/load call duration (S3 remainder after
         * resolve); detail carries `prebuilt=true|false` so a load
         * that also paid construction is visible in the logs.
         */
        const val PLAYER_LOAD = "player_load"

        /** Surface mount to player ready-to-play state. */
        const val PLAYER_READY = "player_ready"

        /** Surface mount to first rendered frame (S3+S4). */
        const val HERO_FIRST_FRAME = "hero_first_frame"

        /**
         * First rebuffer after the first frame; duration is time from
         * first frame to that rebuffer, so fast-start tuning is judged
         * on stable playback too, not only on the first frame.
         */
        const val FIRST_REBUFFER = "first_rebuffer"

        /** Reserved: main-player load call to manifest parsed. */
        const val MANIFEST_READY = "manifest_ready"

        /** Reserved: separate audio stream ready to play in sync. */
        const val AUDIO_READY = "audio_ready"

        /** Reserved: unmute tap to first audible audio. */
        const val UNMUTE_FIRST_AUDIO = "unmute_first_audio"
    }

    /**
     * Budget scenarios for T0 (hero surface active) to T1 (first frame
     * rendered), good Wi-Fi. Slow-network first-chunk time is physics:
     * it stays visible in the logs but is not judged against these.
     */
    enum class Scenario(
        val logName: String,
        val budgetP50Ms: Long,
        val budgetP90Ms: Long,
    ) {
        /** Resolved-source cache hit: only player build + first chunk. */
        WARM_CACHE_HIT("warm_cache_hit", 800L, 1_500L),

        /** Watch-config warm, extraction miss: extraction dominates. */
        WARM_CONFIG_EXTRACTION_MISS("warm_config_extraction_miss", 1_800L, 3_000L),

        /** App fresh, first trailer: config fetch + extraction + codec. */
        COLD("cold", 3_000L, 5_000L),

        /** Home first slide, metadata miss: S0 is serial today. */
        HOME_FIRST_SLIDE("home_first_slide", 3_500L, 6_000L),

        /** Home next slide after prefetch: must look warm. */
        HOME_NEXT_SLIDE("home_next_slide", 800L, 1_500L),
    }

    /** True when [durationMs] exceeds the scenario p90 budget. */
    fun isOverBudget(scenario: Scenario, durationMs: Long): Boolean =
        durationMs > scenario.budgetP90Ms

    /** Self-judging detail suffix for a duration in a known scenario. */
    fun budgetDetail(scenario: Scenario, durationMs: Long): String =
        "scenario=${scenario.logName} budgetP50Ms=${scenario.budgetP50Ms} " +
            "budgetP90Ms=${scenario.budgetP90Ms} " +
            "overBudget=${isOverBudget(scenario, durationMs)}"

    /** The one line shape both platforms emit. */
    fun format(event: String, durationMs: Long, detail: String = ""): String {
        val safeDuration = durationMs.coerceAtLeast(0L)
        return if (detail.isBlank()) {
            "event=$event durationMs=$safeDuration"
        } else {
            "event=$event durationMs=$safeDuration $detail"
        }
    }
}
