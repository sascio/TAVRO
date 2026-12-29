# Trailer performance contract — timing points and budgets

One contract for Android and iOS. The code pin is
`core/src/main/java/com/tavro/core/trailer/TrailerPerfContract.kt`
(platform-free, moves to commonMain verbatim) with golden tests in
`TrailerPerfContractTest`. Changing an event name, the line shape, or
a budget is a contract change: update code, tests, and this file
together, on both platforms.

## Line shape

One line per timing point, tag/subsystem `TavroPerf`, no URLs, video
ids, or titles:

```
event=<name> durationMs=<non-negative long>[ <key=value> ...]
```

When the caller knows the budget scenario, append the self-judging
suffix from `TrailerPerfContract.budgetDetail`:

```
event=hero_first_frame durationMs=912 scenario=warm_cache_hit budgetP50Ms=800 budgetP90Ms=1500 overBudget=true
```

## Timing points

| Event | Meaning | Android | iOS |
|---|---|---|---|
| `app_on_create` | Synchronous startup work | wired | shell equivalent |
| `home_metadata` | Home hero metadata wait (S0) | wired | same point |
| `watch_config` | Extraction config fetch (S1), `cache=hit\|miss`, `warm=true` when from warm-up | wired | same point |
| `extract` | Extraction race total (S2) | wired | same point |
| `resolve` | Resolver total, cache hit/miss | wired | same point |
| `hero_resolve_wait` | Hero wait for resolved source, delay included | wired | same point |
| `player_load` | Player build + prepare/load call (S3) | wired | engine create + load call |
| `player_ready` | Surface mount to ready-to-play | wired | first ready state |
| `hero_first_frame` | Surface mount to first rendered frame (S3+S4) | wired | same point |
| `first_rebuffer` | First rebuffer after first frame; duration since first frame | wired | same point |
| `manifest_ready` | Main-player load call to manifest parsed | reserved | reserved |
| `audio_ready` | Separate audio stream ready in sync | reserved | reserved |
| `unmute_first_audio` | Unmute tap to first audible audio | reserved | reserved |

Reserved names are pinned now so the main player and the iOS engine
emit identical names from their first build.

## Budgets (T0 hero active to T1 first frame, good Wi-Fi)

Targets set from stage analysis before device numbers existed;
revise once a device session produces real p50/p90. Over p90 is a
defect to investigate. Slow-network first-chunk time stays in the
logs but is not judged against these.

| Scenario | p50 | p90 |
|---|---|---|
| `warm_cache_hit` | 800ms | 1.5s |
| `warm_config_extraction_miss` | 1.8s | 3s |
| `cold` | 3s | 5s |
| `home_first_slide` | 3.5s | 6s |
| `home_next_slide` | 800ms | 1.5s |

## Measurement protocol

Per scenario, at least 5 runs on a real device, report p50 and p90
(never a single average), cold and warm separately, home and details
separately, Wi-Fi and mobile data noted. Simulator numbers are logic
evidence, not performance evidence. Device behaviour is only
"verified" after the owner's phone confirmation.

## Home hero overlap (current state)

Metadata (S0) is serial before extraction can start, because the
trailer id comes from metadata. First overlap slice: in Instant mode
the extraction watch-config (S1) warms concurrently with the metadata
fetch (`TrailerPlaybackResolver.warmExtraction`), and extraction
joins that warm-up instead of fetching a second page. Watch for
`event=watch_config ... warm=true outcome=no_key` in device logs: if
the warm page stops carrying the config keys, warm-up is wasted work
and should be removed. Extraction itself still starts after
metadata; overlapping it with player mount is the separate
current-slide prefetch work.
