# DV-07 CP-17 — Android V2.1-R2 Design Adoption (Implementation Prompt)

Prepared 2026-12-22 after CP-10 host qualification and V2.1-R2 browser
validation (225/225 checks). **Not implemented yet; not started.**

## Checkpoint numbering

The roadmap allocates CP-0 … CP-16 globally, with CP-15 and CP-16 assigned to
DV-11 (release pipeline/signing and release hardening). Those responsibilities
are preserved. The next free number is **CP-17**, a DV-07 continuation
checkpoint for adopting the browser-validated V2.1-R2 design into production
Compose UI. Subphases A–I below are independently shippable slices of CP-17
(they may be split into further checkpoints only by updating the roadmap).

## 1. Entry criteria

- CP-10 committed and host qualified (355/355 JVM, 16/16 native, lint 0/9/2,
  both APKs signed and 16 KB aligned).
- V2.1-R2 design baseline accepted: `docs/design/dv07-cp10/mockups-v2.1.html`,
  `validate-v2.1.html`, evidence JSON, `V2_1_R2_ACCEPTANCE_REPORT.md`,
  `ANDROID_DESIGN_SYSTEM.md`, `ANDROID_COMPONENT_MAPPING.md`.
- DV-10 device acceptance is **not** required to start subphases A–F (host
  tests + Compose previews/screenshots), but CP-17 exit requires subphase I
  device qualification when a device is available; otherwise CP-17 exits
  "host qualified — device acceptance pending" like CP-9/CP-10.
- No change to protocol, session lifecycle, security decisions.

## 2. Global constraints (every subphase)

Preserve: VNC session lifecycle and teardown ordering (CP-2/CP-7),
`FLAG_SECURE` / `ScreenPrivacy` / `SecureFlagOwners` ownership (DV-03),
transport consent and certificate verification (DV-03), clipboard consent and
policy (DV-03), prompt secret lifetime (DV-03), hardware keyboard/mouse and
immersive mode routing (CP-8), gesture handling in `RemoteSurfaceView`, error
copy and retry behaviour, string resources and ≥48 dp targets (CP-9).

Visual source of truth is the approved design system (`ANDROID_DESIGN_SYSTEM.md`)
and mapping (`ANDROID_COMPONENT_MAPPING.md`); no new visual direction.
CSS px are not copied literally: use dp for targets/spacing, sp for text,
window-width classes / composable constraints (not viewport width alone),
system insets.

Prototype-only features — favourites, list/grid switching, search filtering,
sort/filter controls, recent/"last connected" metadata — are **not** part of
pure visual adoption. They require product approval and, where persisted,
Room schema changes (current schema v3 in `data/schemas/`), exported schema,
migration test and explicit approval before implementation. They are listed in
each subphase as "requires approval" and must be skipped unless separately
authorised.

## Subphase A — Material 3 design system and reusable components

- Files/components: `ui/DrishtiTokens.kt`, `ui/DrishtiTheme.kt`, new shared
  components under `ui/components/` (or `ui/` per existing convention):
  `DrishtiCard`, `DrishtiIconButton` (≥48 dp, no flex shrink),
  `DrishtiSwitch` (≥48 dp touch area, track centred), `DrishtiBadge`,
  `DrishtiSectionHeader`.
- Requirements: add missing semantic tokens from the approved palette
  (primary/secondary containers, surface-2/3, muted, divider, status container
  tints) to `DrishtiAppColors.Light/Dark` and both `ColorScheme`s; keep
  `LightColorScheme`/`DarkColorScheme`; components use tokens only (no literal
  colour/sp values in composables); focus-visible/disabled states; motion
  ≤ 400 ms transform/opacity with reduced-motion fallback.
- Preserve: all existing CP-9 colours/contrast ≥ 4.5:1 text, ≥ 3:1 focus;
  session fixed dark palette (`SessionColors.kt`) unchanged.
- Tests: extend `DrishtiTokensTest` (contrast for every new text pair in both
  themes; token completeness), `SessionUiContractTest` (no one-off colours);
  Compose UI test (instrumented) for 48 dp targets on new components.
- Visual acceptance: components match V2.1-R2 token swatches in light/dark;
  48 dp targets; no orphaned one-off colours.
- Rollback: revert subphase commit; components are additive.
- Exit: host verification PASS; new contrast tests green; no lint increase.

## Subphase B — Connection dashboard and profile cards

- Files/components: `ui/ConnectionListScreen.kt` + new
  `ui/ConnectionCard.kt`; existing `ProfileRepository`/`ProfileEditorScreen`
  navigation unchanged.
- Requirements: card layout per `ANDROID_DESIGN_SYSTEM.md` §6 — compact
  thumbnail 56–64 dp (larger when width allows), `weight(1f)` +
  `widthIn(min = 0.dp)` text column, 2-line name, wrapping hostname with
  tabular numerals, readable status/security badges, favourite slot kept
  unclipped (star shown only when favourites are approved), 48 dp action
  buttons; `BoxWithConstraints` below ~300 dp stacks metadata into full-width
  rows; keep 720 dp content cap and centring from CP-10; loading/empty/error
  states preserved (empty state with add-profile action).
- Preserve: profile CRUD, delete confirmation, sort/recent query behaviour in
  `ProfileRepository`, existing test tags.
- Approval-gated (do NOT implement in this subphase): favourites, grid/list
  switch, search filter UI, recent history. Implementing favourites or
  aggregation requires **Room schema change + migration test**.
- Tests: JVM layout-policy tests (container width → card variant); contract
  test for `weight(1f)`/no ellipsis on hostname; Compose UI tests for long
  synthetic profiles ("Production Design Workstation 01",
  "workstation.department.example.net:5901") at 320/360 dp, 1.3×/1.5×/2.0×
  font scale.
- Visual acceptance: matches V2.1-R2 dashboard mockup (without
  prototype-only controls), no overflow at 320 dp, 48 dp targets.
- Rollback: restore previous `ConnectionListScreen.kt`; data layer untouched.
- Exit: host PASS; instrumented tests compiled; no schema change.

## Subphase C — Profile editor modernization

- Files/components: `ui/ProfileEditorScreen.kt` (+ shared form components from A).
- Requirements: grouped cards with section headers, tokenised fields, inline
  validation that keeps user input, error text live region, 48 dp controls,
  scrollable content surviving 2.0× font scale; existing persistence and
  SSH/secret handling untouched.
- Preserve: validation rules, secret non-retention (DV-03), navigation and
  save/delete semantics.
- Tests: existing `ProfileEditorScreen` tests stay green; add contract tests
  for token usage and 48 dp controls; instrumented font-scale test compiled.
- Visual acceptance: matches V2.1-R2 profile editor mockup; no clipping at
  320 dp and 2.0× font.
- Rollback: revert subphase commit; persistence untouched.
- Exit: host PASS.

## Subphase D — Live session and floating toolbar

- Files/components: `ui/SessionToolbar.kt`, `ui/SessionScreen.kt`,
  `ui/SessionPlatform.kt`.
- Requirements: container-aware toolbar sizing using the composable's own
  constraints (`BoxWithConstraints` inside the remote bottom container) with
  the documented contract: full 6 controls when ≥ 315 dp-equivalent content
  width is available (measure intrinsic widths in dp in a unit-tested policy
  helper, not a hardcoded guess), compact 5 controls + More overflow when
  full does not fit (target compact threshold derived from actual widths,
  ≈ 258 dp equivalent), wrapped fallback below that; buttons never shrink
  below 48 dp; fullscreen toggle moves into overflow in compact while exit
  stays reachable; shared bottom `Column` keeps active modifiers above the
  toolbar.
- Preserve: every existing toolbar action (Keys, Extra, Scroll, Fit,
  Fullscreen, Disconnect), disconnect confirmation dialog, hardware key/mouse
  routing (CP-8), immersive mode callback, Back handling, hardware keyboard
  coexistence, `RemoteSurfaceView` ownership and lifecycle.
- Tests: JVM toolbar-policy geometry tests sweeping container widths 230–360
  dp (visible count, variant, intrinsic width, no shrink, fullscreen
  reachable) mirroring the browser sweep; contract test that controls use
  `SessionControl`/≥48 dp; instrumented semantics test compiled.
- Visual acceptance: matches V2.1-R2 floating toolbar in full/compact/wrapped
  states at 320/360/411/600 dp and landscape; modifiers never overlap.
- Rollback: revert toolbar commit; existing six-control row remains.
- Exit: host PASS; geometry tests green.

## Subphase E — Extended keyboard and modifiers

- Files/components: `ui/SessionToolbar.kt` (`ExtraKeysRow`, `ScrollStrip`),
  new `ui/ExtendedKeyboard.kt` if splitting.
- Requirements: keys ≥ 48 × 48 dp with approved spacing, row-local horizontal
  scroll only, no key compression; selected modifier state using
  `activeModifier`/`onActiveModifier`; visible focus indicators; sticky
  modifier release semantics unchanged; keyboard show/hide keeps modifiers
  and toolbar in the shared bottom layout.
- Preserve: key codes/events delivered to the session, meta-state forwarding,
  repeat handling, release on focus loss, no-op without session (DV-06).
- Tests: JVM policy tests (key sizing, row scroll containment); contract tests;
  instrumented modifier selected-state semantics test compiled.
- Visual acceptance: matches V2.1-R2 keyboard mockup; no page-level scroll;
  selected state clear in both themes (session palette).
- Rollback: revert subphase commit.
- Exit: host PASS.

## Subphase F — Authentication and certificate dialogs

- Files/components: `ui/SessionDialogs.kt` (`CertificatePrompt`,
  `SecretPrompt`, `PasswordPrompt`).
- Requirements: certificate change shows the new fingerprint in full (4 ×
  8-byte groups, monospace, wrapping, no ellipsis/truncation), distinct new
  emphasis, previously trusted fingerprint as a neutral labelled block without
  strikethrough, Cancel prominent and always visible; content scrollable at
  2.0× font; exact accessibility descriptions preserve full fingerprint
  values; auth dialogs consistent with the design system; secure field
  non-saveable, buffer zeroing unchanged.
- Preserve: certificate decision policy (`CertificateDecisionPolicy`),
  transport consent, secret lifetime (DV-03), prompt identity/coalescing.
- Tests: JVM contract tests for full fingerprint rendering (no `maxLines`/
  `ellipsis` on fingerprint text), 4-group formatting helper unit tests
  (repeated bytes accepted, malformed rejected — mirror validator fixtures);
  contract tests for neutral previous-fingerprint block; instrumented dialog
  semantics test compiled.
- Visual acceptance: matches V2.1-R2 certificate/auth mockups in light/dark;
  full 32-byte value visible at 320 dp; Cancel reachable.
- Rollback: revert subphase commit; decision policy untouched.
- Exit: host PASS.

## Subphase G — Landscape, tablet and adaptive layouts

- Files/components: `ui/AdaptiveLayout.kt`, `ui/ConnectionListScreen.kt`,
  `ui/SessionScreen.kt`, MainActivity/navigation host if needed.
- Requirements: apply approved window-width classes (compact < 600, medium
  600–839, expanded ≥ 840 dp) using available window size and insets; add
  expanded two-pane layout for the connection list/detail (approved 840 dp
  Android mapping of the 760 px prototype container query); landscape session
  uses scrollable single-row toolbar; rotation/split-screen reclassifies
  without losing session state; system bars/cutouts respected.
- Preserve: session state across configuration changes, `FLAG_SECURE`
  ownership, input routing, immersive mode restore.
- Tests: extend `AdaptiveLayoutTest` (boundaries 599/600, 839/840, rotation
  and split-screen width cases); contract tests for two-pane gating;
  instrumented rotation/split-screen tests compiled.
- Visual acceptance: matches V2.1-R2 landscape/tablet mockups; no squeeze of
  expanded layouts into compact widths.
- Rollback: revert subphase commit; single-pane layouts remain.
- Exit: host PASS; device items listed for subphase I.

## Subphase H — Accessibility, performance and regression testing

- Requirements: verify every new component exposes role/label/state and
  ≥ 48 dp target; TalkBack raw text and 1.3×/1.5×/2.0× font reflow; contrast
  ≥ 4.5:1 (text) and ≥ 3:1 (focus/icons); motion 120–400 ms, transform/opacity
  only, reduced-motion honoured; no Android lint increase; no JVM test
  regressions; instrumented accessibility/visual suite complete.
- Preserve: entire existing test suite (355 JVM, 16 native) and CP-9
  instrumented tests.
- Exit: `bash scripts/verify-host.sh --fresh` PASS; full instrumented suite
  compiled; accessibility matrix updated.

## Subphase I — Device qualification and visual comparison

- Requirements: on an authorised Android device/emulator (`verify-device.sh`),
  run instrumentation (incl. CP-9 4 tests and CP-17 suites), TalkBack, font
  scales 1.3/1.5/2.0, widths 320/360/375/390/411/600/840/1280 dp where feasible,
  rotation and split-screen, light and dark; capture screenshots and compare
  against V2.1-R2 mockups; record in `DV07_CP17_DEVICE_ACCEPTANCE.md`.
- Exit: device report signed off; DV-RISK-009 closed only after this.

## 3. Verification commands

```bash
git diff --check
bash -n scripts/verify-host.sh
bash scripts/verify-host.sh --fresh
bash scripts/verify-device.sh --preflight
```

No push, no dependency upgrades, no commit without operator approval.
