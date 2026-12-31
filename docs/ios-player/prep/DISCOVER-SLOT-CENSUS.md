# Discover slot census + contract (expert DZ, round31, sascio)

Head 93772d2 (PR #40 kmp/shared-integration, draft), board + DN
report plain-read; local tree plain-read only (no fetch/checkout/
build). Compile UNVERIFIED. Unwired until the gated shell swap;
entry install NOT bound.

## Census: Discover = recommender

| Surface | Landed commonMain? | Note |
|---|---|---|
| NavTab.DISCOVER, route `recommender`, pill tab, route normalisation | YES | NavigationCommon |
| `nav_discover` + `recommender_*` strings | YES | composeResources; only nav accessor used in shared code so far |
| OrganicNoise (pure noise/fBm) | YES | sole file under shared ui/recommender |
| Key presence boolean + model label | YES | IntegrationsSettingsModels (presence-only) |
| RecommenderScreen 2711L / glass primitives / organic background / botanical atlas | NO | app only; Android/Coil/Palette/haptics |
| RecommenderViewModel 486L, Gemini models/repository/client | NO | app only; AndroidViewModel |
| GeminiKeyVault / key setup sheet 700L | NO, secret-adjacent | never bind key material; presence boolean only |
| SeedPickerSheet 402L, filters/mood models | NO | app only |
| TavroAppShellSlots.discover | YES (DK, Big27) | null = honest placeholder today |

DN census correction: "recommender models only" overstates it --
no recommender model is landed; only OrganicNoise + strings/nav.

## Staged assembly

`DiscoverSlotAssembly` + `discoverShellSlot(...)` feeder: shipped
stage/visual-pane/back/hanging-count semantics as pure helpers,
caller slots for background/composer/canopy/error/header/footer
and key-setup/seed-picker/filters modals, landed EmptyState for
unbound panes. Caller owns stage/fetch/picks/modal state and all
callbacks; no pick/seed/mood/key model invented or bound.

## Caller remainder at gated swap (own rounds, disjoint)

1. Mood/filter/seed/pick models common port (labelRes -> caller
   labels; MediaItem already landed in shared core model).
2. Composer + canopy surfaces over OrganicNoise (background port
   is the 1801L organic-motion lane, separate).
3. Repository/client + key presence wiring behind caller seam;
   secret migration stays held, key never crosses into UI state.

Held throughout: GiftModels, StreamModels, entry install, DI S6a,
secret migration, draft_* never bound. Name: sascio only.
