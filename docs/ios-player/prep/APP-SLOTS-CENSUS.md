# TavroAppShell slots feed census (expert DN, round29, sascio)

Head bcbdc78 (PR #40 kmp/shared-integration, draft), plain-reading.
Compile UNVERIFIED. Entry install NOT bound anywhere below; every
feed is caller-resolved and unwired until the gated shell swap.

## Slot readiness (landed commonMain at head)

| Slot | Screen-level assembly landed? | Feeders landed | Blocker to a safe feed |
|---|---|---|---|
| profile | YES: SettingsRootAssembly + SettingsPageAssembly (18 destinations, caller page slots) | all settings pages, OpenSettingsRow, profile glass/PIN components | none for assembly; identity header + Account/TvCompanion stay caller slots |
| library | NO | DownloadsLedgerTab (1236L), PlaylistsTab (352L), LibraryModels (3 sections), library components | Saved section tab not landed (models only); selection/storage/haze state + ~10 callbacks need a caller-state contract first |
| search | NO | SearchComponents rows (1246L: recent/trending/best-match/compact/skeleton), SearchFilters/Groups/Ranking pure logic | no query-field/results screen assembly; query + recent/trending state contract undefined |
| home | NO | ContentRow, TavroStickyHeaderBar, HomeCatalogLocalizer/Dedupe, hero/trailer pieces | no home screen assembly; rows keyed on CatalogRow (held-adjacent model lane), hero/trailer + catalog state undefined |
| discover | NO | recommender models only | no UI assembly at all |
| overlay | n/a | PlayerScreenHostAssembly etc. (player lane) | caller composes; not this lane |

## This round: profile (safest large assembly)

`ProfileSlotAssembly` + `profileShellSlot(...)` feeder for
`TavroAppShellSlots.profile`: settings root/page dispatch with an
internal back stack (cross-navigation back returns to the previous
page), route resolution, placeholder-coverage audit helpers, and an
optional caller-labelled licences footer row that flips the shell's
hoisted `showLicences`. Caller still owns isKids, identity header,
page-slot overrides for real state, and root-back exit. Unbound
Account/TvCompanion (identity) and Gifts (unlanded, held) render the
landed honest placeholder; nothing is bound for them here.

## Suggested next slot order (each its own round, disjoint)

1. library: caller-state contract + section assembly over the two
   landed tabs, Saved as honest placeholder until its tab lands.
2. search: query/results assembly over landed rows + pure ranking/
   filter/group logic, state caller-resolved.
3. home: only after the catalog-row model lane is cleared; header +
   ContentRow assembly with hero as a caller slot.
4. discover: last; no UI landed yet.

Held throughout: GiftModels, StreamModels, entry install, DI S6a,
secret migration, draft_* never bound. Name: sascio only.
