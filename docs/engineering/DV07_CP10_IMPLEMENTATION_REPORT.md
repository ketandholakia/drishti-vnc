# DV-07 CP-10 — Implementation Report

Date: 2026-12-22 · Branch: `main` · Baseline HEAD: `4469d88` (DV-07 CP-9)

## Summary

CP-10 delivers the foundational design system and adaptive layout layer for
the session and connection-list UI, and splits the monolithic
`SessionScreen.kt` into cohesive files by pure code motion. It is **host
qualified**; Android device acceptance (DV-10) is pending.

## Changes

| File | Change |
|---|---|
| `ui/DrishtiTokens.kt` (new) | Semantic light/dark app colour tokens, `DrishtiSpacing` (4–32 dp), `DrishtiRadius` (8/12/16/20 dp), `LocalDrishtiAppColors` |
| `ui/DrishtiTheme.kt` | `LightColorScheme`/`DarkColorScheme` built from app tokens; provides `LocalDrishtiAppColors`; `DrishtiTypography` unchanged |
| `ui/AdaptiveLayout.kt` (new) | `WindowWidthClass` (COMPACT < 600, MEDIUM 600–839, EXPANDED ≥ 840 dp), 720 dp readable content cap, session gutters; `rememberWindowWidthDp` from `LocalWindowInfo.containerSize` with configuration fallback |
| `ui/ConnectionListScreen.kt` | Centres the list and caps width to the adaptive content max (720 dp) |
| `ui/SessionScreen.kt` → `SessionToolbar.kt`, `SessionDialogs.kt`, `SessionPlatform.kt` | Pure code motion (1,619 → 945 lines in the route); toolbar, scroll strip, prompts, certificate dialog, platform helpers moved unchanged |
| `app/src/test/.../DrishtiTokensTest.kt` (new, 4 tests) | Token contrast: all text pairs ≥ 4.5:1, focus ≥ 3:1 |
| `app/src/test/.../AdaptiveLayoutTest.kt` (new, 9 tests) | Classifier and content width across 320/360/375/390/411/600/840/1280 dp and 599/600, 839/840 boundaries |
| `SessionPromptStateContractTest.kt`, `SessionUiContractTest.kt` | Contract source scan extended to the split session UI files (same assertions) |
| `scripts/verify-host.sh` | Expected app JVM tests 74 → 87 |
| `docs/engineering/DV07_CP10_*.md` | Entry review, design system, adaptive layouts, component architecture, screen specifications, accessibility matrix, test matrix, device acceptance, exit review |

## Behaviour preserved

- Session lifecycle, teardown ordering, framebuffer limits, clipboard policy,
  `FLAG_SECURE`/`ScreenPrivacy` ownership, certificate verification, transport
  consent, prompt secret lifetime, hardware keyboard/mouse and immersive-mode
  routing: untouched (no changes to those files).
- No new features, no protocol changes, no persistence/schema changes.

## Verification

`bash scripts/verify-host.sh --fresh` → `VERIFY-HOST: PASS` (exit 0):
355/355 JVM tests (vnc-core 98, session 148, data 22, app 87 = +13 CP-10),
16/16 native C tests (2 suites PASS), lint 0 errors / 9 warnings / 2 hints,
debug and instrumentation APKs signed and 16 KB aligned
(`evidence/DV07-CP10-verification.md`).

## Design baseline

The V2.1 prototype (`docs/design/dv07-cp10/mockups-v2.1.html`) was validated
by the operator in a real browser: 225/225 checks passed
(`V2_1_R2_ACCEPTANCE_REPORT.md`, `ANDROID_DESIGN_SYSTEM.md`,
`ANDROID_COMPONENT_MAPPING.md`). Full adoption into Compose UI is planned in
`prompts/DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md` (subphases A–I).

## Deferred / pending

- DV-10 device acceptance: TalkBack, font scales 1.3/1.5/2.0, widths
  320–1280 dp, rotation, split-screen, fullscreen restore, CP-9 instrumented
  tests.
- Android adoption of the V2.1-R2 visual refinements (connection cards, toolbar
  overflow, keyboard/modifier polish, two-pane expanded layout, certificate
  dialog styling) — CP-17.
- Prototype-only features (favourites, grid/list switch, search filtering,
  recent metadata) — not authorised; favourites/recent require Room schema
  change.
