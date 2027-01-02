# Profile Avatar + Quick Switcher Contract (Expert GG, round49)

Head `5f868de` per task. Staging sirf, unwired, compile UNVERIFIED.
Shipped: `ProfileAvatarImage.kt` 362L + `QuickProfileSwitcherDialog.kt`
569L = 931L (FZ census slice #5). Destinations absent in local
`shared/src/commonMain/.../ui/profile/` (sirf DetroitPinDialog,
PinComponents, PinComponentsCommon, ProfileGlassComponents hain) aur
kisi staging lane me ye basename/symbol nahi mile.

## Binding (integrator, ek saath push)

1. `ProfileAvatarImage.kt` + `QuickProfileSwitcherDialog.kt` +
   dono tests, unwired (zero behaviour change; ProfileSlotAssembly /
   shell / entry / DI untouched).
2. `AvatarWithThinRing` is file me hai (shipped
   ProfileGlassComponents:557, landed extraction me sirf
   ProfileAvatarImage ke intezaar me held tha). Chaaho to merge par
   ProfileGlassComponents.kt me relocate kar do; duplicate mat rakho.
3. `QuickProfileHairlineDivider` private wrapper hai — HairlineDivider
   extraction land ho to hatao.

## Caller seams (identity/opaque ids only, repository NAHI)

| Shipped read/write | Seam |
|---|---|
| CustomAvatarRepository file + asset path + default1 fallback | `resolveModel: (AvatarImageRequest) -> Any?` |
| Entitlements + gifted thumbnail/sprite (HELD) | caller `externalUnlocked` verdict + `externalContent` slot |
| ProfileRepository.profiles/activeProfileId | `profiles: List<QuickProfileItem>` + `activeProfileId` |
| unlockProfile + selectProfile | `onSelectProfile(opaqueId)` — caller unlock-then-select order rakhe, SELECT aur unlock-success dono par |
| DetroitProfileUnlockDialog (PIN verify, secret side) | `unlockContent(item, onDismiss, onUnlocked)` slot; null ho to `onRequestUnlock(id)`, switcher khula rehta hai |
| Pixel banner catalog/backdrop (HELD) | pre-resolved `bannerTitle` + `hasAccentBackdrop` + `bannerBackdrop` slot |
| Manage navigation | `onManageProfilesClick` (shipped order: dismiss, phir manage) |

`QuickProfileItem` projection me pin/pinHash/cosmetic-key hai hi nahi;
`UserProfile` is seam ko cross nahi karta. Avatar request me profile
id/name/credential nahi, sirf opaque avatar id + kind hai.

## Semantics pinned (derivations + tests)

- Avatar: blank -> placeholder (default preset NAHI); gift: locked ->
  default1 preset, unlocked -> opaque external slot; custom:/uri/
  absolute passthrough; preset normalize (unknown -> default1);
  render order blank > external > model > placeholder; model error ->
  placeholder (shipped onError).
- Switcher: active tap dismiss-only (locked ho tab bhi); inactive
  locked -> unlock; inactive unlocked -> select+dismiss; subtitle
  banner > Kids profile > type; ring accent sirf opaque `gift:`
  prefix; lock/Active badges independent; dialog motion shipped
  formulas (scrim/scale/translation, reduce-motion pin, scrim clamp).

## Strings verify (shared composeResources values/strings.xml)

Shipped literals verbatim rakhe; naye key NAHI banaye (disjoint lane,
strings.xml destination maujood hai). Audit: exact-copy key sirf 2 —
`onboarding_profile_kids_title`="Kids profile",
`onboarding_profile_active`="Active" — dono onboarding-scoped hain,
isliye bind NAHI kiye (coupling se bacha; landed profile files bhi
literal use karte hain). Baaki ke shared key NAHI hain: "Profile
Avatar", "Avatar option, selected/not selected", "Selected",
"Who's watching?", "Choose a profile", "Close" (sirf
`recommender_close` scoped), "PIN", "Manage Profiles". i18n follow-up:
profile-scoped keys bana kar bind karo.

## Deltas / held

- GiftedAvatarThumbnail + AnimatedPixelAvatarImage (~190L shipped)
  port NAHI hue — held cosmetics/vault/catalog caller slot ke peeche
  rahe. Preset avatar assets shared composeResources me nahi hain
  (sirf avatar_golden_sovereign), isliye preset model bhi seam hai.
- BackHandler -> PlatformBackHandler; GlassStyle -> com.tavro.core;
  coil LocalContext -> LocalPlatformContext (AppAsyncImage precedent).
- Held respected: gifts, stream models, entry install/DI, secret
  side (PIN verify), draft_* untouched. Name: sascio.
