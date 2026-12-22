# DV-07 CP-10 — Exit Review

Date: 2026-12-22 · Branch: `main` · Baseline HEAD: `4469d88` (DV-07 CP-9)

## Decision

**HOST QUALIFIED — VISUAL AND DEVICE ACCEPTANCE PENDING.**

Entry gate: the approved DV-07 plan (`docs/engineering/prompts/DV07_IMPLEMENTATION_PROMPT.md`
§9) permits host-side CP-10 implementation before DV-10 device acceptance, so
production changes are authorised and not provisional; device acceptance is
still not claimed.

## Baseline comparison

| Gate | CP-9 | CP-10 |
|---|---|---|
| JVM tests | 342 (app 74) | 355 (app 87: +13) |
| Native C suites | 16/16 | 16/16 |
| Android lint | 0 errors / 9 warnings / 2 hints | 0 errors / 9 warnings / 2 hints (after fixing new `ConfigurationScreenWidthHeight` finding) |
| Debug APK | signed, 16 KB aligned | signed, 16 KB aligned |
| Instrumentation APK | signed, 16 KB aligned | signed, 16 KB aligned |
| Device preflight | BLOCKED | BLOCKED (no device) |

## Delivered

- `DrishtiTokens.kt`: semantic light/dark app colour tokens, spacing and radius
  scales; wired into `DrishtiTheme` colour schemes and `LocalDrishtiAppColors`.
- `AdaptiveLayout.kt`: window width class (compact/medium/expanded), content
  max width, session gutter; uses `LocalWindowInfo.containerSize` with
  configuration fallback. Applied to `ConnectionListScreen` (centred, 720 dp cap).
- `SessionScreen.kt` split into `SessionToolbar.kt`, `SessionDialogs.kt`,
  `SessionPlatform.kt` by pure code motion (1,619 → 945 lines in the route).
- Contract tests extended to the split session source set; +13 JVM tests
  (`DrishtiTokensTest` 4, `AdaptiveLayoutTest` 9 including 320/360/375/390/411/
  600/840/1280 dp and 599/600, 839/840 boundaries).
- Docs: entry review, design system, adaptive layouts, component architecture,
  screen specifications, accessibility matrix, test matrix, device acceptance,
  exit review, evidence.
- Mockups: `docs/design/dv07-cp10/mockups.html` (10 screens + token swatches,
  light/dark toggle, synthetic data; not runtime UI) and the refined
  `docs/design/dv07-cp10/mockups-v2.1.html` with `validate-v2.1.html`.
- V2.1-R2 browser validation (operator-executed, `browserChecksExecuted=true`):
  225/225 checks passed across 9 viewports × light/dark themes, 22 toolbar
  boundary widths, a 131-width geometry sweep and tablet 759/760/761 px.
  Evidence: `docs/design/dv07-cp10/evidence/drishti-v2.1-r2-validation.json`
  (SHA-256 `711ba84e12f992e5ada89173f5fc07a98b3cfccd8067e89ba72082ebb37607d5`).
  Acceptance report, design system and component mapping:
  `V2_1_R2_ACCEPTANCE_REPORT.md`, `ANDROID_DESIGN_SYSTEM.md`,
  `ANDROID_COMPONENT_MAPPING.md` under `docs/design/dv07-cp10/`.
- Final host verification on the committed tree: `bash scripts/verify-host.sh
  --fresh` → `VERIFY-HOST: PASS` (exit 0): 355/355 JVM tests (vnc-core 98,
  session 148, data 22, app 87), 16/16 native, lint 0 errors / 9 warnings /
  2 hints, debug and instrumentation APKs signed and 16 KB aligned.

## Open

- DV-10 device acceptance: TalkBack, font scales 1.3/1.5/2.0, widths
  320–1280 dp, rotation, split-screen, fullscreen restore, 4 CP-9 instrumented
  tests. `verify-device.sh --preflight` is BLOCKED (no authorised device).
- Manual aesthetic approval of the V2.1-R2 prototype by the operator is
  separate from the automated browser qualification.
- Remaining Android adoption (full V2.1-R2 visual translation, connection
  cards, profile editor, toolbar overflow, keyboard redesign, two-pane expanded
  layout, dialog styling) is planned in
  `docs/engineering/prompts/DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md`
  (CP-17, not started).
- Prototype-only features (favourites, grid/list switch, search filtering,
  recent metadata) are not authorised; favourites/recent require Room schema
  changes.
- No push was made. Local commits separate Android CP-10 implementation from
  the design baseline evidence (see handover).
