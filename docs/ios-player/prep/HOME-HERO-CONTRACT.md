# Home Hero Contract (expert EV round36, sascio)

Head 41855d1, PR #40 draft. Staged unwired; compile UNVERIFIED.
Feeder: `homeShellSlot(heroSlot = homeHeroSlot(...))` into the landed
DY HomeSlotAssembly; shell/entry construction stays caller-side.

| Seam | Landed piece | Caller resolves |
|---|---|---|
| Hero trailer | `AmbientBackdropPlayer` (-> `HeroTrailerPlayer`) | `HomeHeroEntry(key, sources, posterSlot, overlaySlot)`, `factory`, folded `canPlay`, `isMuted`, `delaySeconds`, playback callbacks; no factory/sources = poster only |
| Continue-watching | `ContinueWatchingCard` + `SectionHeader` | `HomeContinueEntry(key, historyItem, downloadItem, onPlay, onCardClick, cardModifier)` list + title; items opaque, no field read here |
| Top-10 | `SectionHeader` only (TopTenRow/rememberPosterTint :app-only) | `HomeTop10Entry(key, cardSlot(rank))` list + title; rank positional 1..10, cap + caller-key dedupe in assembly |
| Keys | DY `homeDedupeByCallerKey` | every key caller-resolved; assembly derives no identity |

Order: hero -> continue-watching -> top-10 inside the hero slot;
callers wanting the :app top-10 position (after first catalog rows)
compose `HomeTop10Assembly` separately. Empty sections render
nothing, headers included.

Caller-owned remainder at swap: hero selection/rotation, trailer
resolution/extraction + 720p cap, lifecycle/connectivity/power/
scroll-focus fold into `canPlay`, poster/metadata/action composition,
continue/top-10 data + card sizing/design, titles/localization,
entry install. Held untouched: GiftModels, StreamModels, entry
install, DI S6a, secret, draft_*.
