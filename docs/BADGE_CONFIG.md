# Badge Configuration — schema, path, import mechanism

> **Owner JSON status: NOT FOUND.** Swept PR #22 body/comments, issue #137 +
> `#issuecomment-7653989699`, all releases, `workspace/`, and `artifacts/` — no
> owner-authored `badge_config.json` exists yet. This file documents the mechanism and the
> **starter** config; when the owner supplies their JSON it drops in at the path below and
> replaces the starter wholesale.

## 1. Exact path

```
/data/data/com.tavro.app/files/badge_config.json
```

`context.filesDir` + `BadgeConfigRepository.OVERRIDE_FILE_NAME` (`badge_config.json`),
`BadgeConfigRepository.kt`. Owner-side drop (app stopped):

```
adb shell run-as com.tavro.app sh -c 'cat > files/badge_config.json' < badge_config.json
```

## 2. Import mechanism (startup order)

1. `BadgeConfigRepository.get(context)` — the **only** production entry (called from
   `PlayerSheets.kt` :765 when the stream badge strip renders).
2. First `get()` per process: read `filesDir/badge_config.json` if present and non-blank.
3. **Valid JSON** → `BadgeMatcher.parse` → returned config caches in-process.
   Wholesale replacement — starter badges are **not** merged.
4. **Missing / blank / malformed / zero-surviving-badges** → `BadgeMatcher.defaultConfig()`
   starter. Parse never throws: it salvages partial badge arrays, drops entries with blank
   `id`/`label`, and dedups by id (first wins).
5. Later `get()` calls return the cached result — **the file is read once per process**.
   Re-import without a restart: `BadgeConfigRepository.reload(context)` re-reads (no UI trigger
   exists yet). `prime(configOrNull)` is the test seam (null resets the cache).

## 3. Schema

```json
{
  "version": 1,
  "badges": [
    {
      "id": "4k",
      "label": "4K",
      "category": "resolution",
      "priority": 200,
      "patterns": ["4k"],
      "regex": [],
      "minResolutionHeight": 2160
    }
  ]
}
```

| Field | Type | Required | Semantics |
|---|---|---|---|
| `version` | int | no (default 1) | schema version; not yet branched on |
| `badges` | array | no (default `[]`) | ordered list; an empty surviving list → starter fallback |
| `badges[].id` | string | yes (blank → entry dropped) | stable identity; dedup key, first wins |
| `badges[].label` | string | yes (blank → entry dropped) | pill text |
| `badges[].category` | string | no (`"other"`) | grouping hint (`resolution`/`hdr`/`audio`/`other`) |
| `badges[].priority` | int | no (100) | higher wins within dedup; display sorted priority-desc |
| `badges[].patterns` | string[] | no | case-insensitive substrings tested against the evidence haystack |
| `badges[].regex` | string[] | no | case-insensitive regex over the haystack; an invalid regex simply never matches |
| `badges[].minResolutionHeight` | int | no | if set, the badge requires a **known** decoded height ≥ value |

## 4. Evidence gate (how a badge matches a stream)

`BadgeMatcher.match(stream, config, resolutionHeight)` (`QualityBadges.kt` :158):

1. **Haystack** (`buildHaystack` :191) = space-joined, lower-cased: `serverName`,
   `resolutionLabel`, `quality`, `hdrType`, `codec`, `audioFormat`, `audioBadge`,
   `streamTypeBadge`, `sourceType`, `description`, `language` plus technical tags — each token
   wrapped in spaces so `4k` can never match inside `14k`.
2. **Pattern hit** = substring, or regex (per-pattern; invalid regex = no hit).
3. **`minResolutionHeight` gate**: unknown height (`null`/`≤ 0`) **fails** the gate — e.g. a
   "4K"-tagged stream with no decoded dimensions does not show the `4k` pill (conservative:
   no false resolution claims).
4. Survivors sort by `priority` desc, then list order; dedup by `id`.
5. Consumer `StreamSourceBadgeGroup` (`PlayerSheets.kt` :755-791) takes `.take(6)` and drops
   ids already shown as legacy quality pills.

## 5. Starter config (current default — `QualityBadges.defaultConfig()` :114, 14 badges)

| id | category | priority | min height |
|---|---|---|---|
| `4k` | resolution | 200 | 2160 |
| `1440p` | resolution | 190 | 1440 |
| `1080p` | resolution | 180 | 1080 |
| `720p` | resolution | 170 | 720 |
| `dolby_vision` | hdr | 150 | — |
| `hdr10_plus` | hdr | 140 | — |
| `hdr10` | hdr | 130 | — |
| `hdr` | hdr | 120 | — |
| `dolby_atmos` | audio | 110 | — |
| `dts_hd_ma` | audio | 100 | — |
| `truehd` | audio | 95 | — |
| `surround_71` | audio | 90 | — |
| `surround_51` | audio | 85 | — |
| `dtsx` | audio | 80 | — |

Starter is **not** the owner's JSON: supplying a file replaces it entirely.

## 6. Test coverage

- `BadgeMatcherTest` (core, 11 funs): parse salvage, matching, evidence gating.
- `BadgeConfigRepositoryTest` (app/Robolectric, new, 6 funs): absent → starter; valid →
  wholesale replace; malformed → starter; blank → starter; `reload()` after a file drop;
  `prime()` seam.

## 7. Status / follow-ups

- [ ] Owner `badge_config.json` received → drop at §1 path, restart app, verify pills;
      replace §5 with the owner's badge list.
- [ ] Optional (not requested): a Settings row calling `reload()` so re-import does not need
      a process restart.
