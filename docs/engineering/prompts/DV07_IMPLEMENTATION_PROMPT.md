# DV-07 CP-9 — Implementation Prompt (UI Modernization: Accessible Session Controls and String Resources)

Prepared as part of the DV-10 preparation run (2026-12-21). **Not implemented
yet.** Derived from `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md` (DV-07 row
and requirement R4), `docs/engineering/DV00_INPUT_REVIEW.md` UI notes,
`docs/engineering/DV00_RISK_REGISTER.md` (DV-RISK-009) and the current
`app/src/main/java/com/vittix/drishtivnc/ui/` sources.

## 1. Accepted baseline (entry criteria)

- Branch `main`; CP-8 committed after a green `bash scripts/verify-host.sh --fresh`
  (321 JVM tests, 16 native, lint 0/9/2, both APKs signed and 16 KB aligned).
- DV-03 (security/privacy) and DV-04/05/06 input, framebuffer and teardown
  behaviour preserved unchanged.
- Device acceptance (DV-10) is **not** required to start CP-9: all CP-9
  automated tests are Compose semantics JVM/unit tests plus compiled
  instrumented tests. Device accessibility qualification (TalkBack, 200 % font
  scale, landscape/tablet/foldable) is run under DV-10 after CP-9/CP-10 and is
  tracked separately. CP-10 exit and DV-RISK-009 closure require it.

## 2. CP-9 scope (exact, from the roadmap)

1. **Shared accessible control component** — one composable under `app/.../ui/`
   used by the session toolbar and extra-key controls with:
   - minimum 48 dp touch target (44 dp is Android minimum but the roadmap and
     WCAG ask ≥48 dp);
   - `Role.Button` semantics and a non-empty `contentDescription` for icon-only
     buttons;
   - visible focus/hover/pressed/disabled states and `testTag` for tests.
2. **Readable labels** — raise the 11 sp labels (toolbar captions, extra-key
   labels, status text) to a readable size on a small type scale; no text
   below 12 sp, body ≥14 sp; tabular numerals where numeric.
3. **String resources** — move all user-visible session strings from
   `SessionScreen.kt` (and related session composables) into
   `app/src/main/res/values/strings.xml`; no hardcoded user-facing literals;
   formatting through string resources with arguments. Keep existing error
   title/message copy from `SessionPresentation`/policy helpers unchanged in
   meaning.
4. **Error live region** — connection/session errors announced to accessibility
   services (`liveRegion = LiveRegionMode.Polite` or `Assertive` for blocking
   errors), without changing the error content or retry behaviour.
5. **Theme tokens** — replace hardcoded colours in session UI with the app's
   existing theme tokens / Material 3 `MaterialTheme.colorScheme`; check text
   contrast ≥ 4.5:1 (normal text) and 3:1 (large text/icons) in light and dark
   themes. No one-off hex colours in composables after CP-9.

## 3. Explicit exclusions

- No new features, no protocol changes, no input-handling changes (DV-06),
  no prompt-secret lifetime changes (DV-03).
- No `SessionScreen` structural decomposition into multiple files or adaptive
  landscape/tablet layouts — that is **CP-10**.
- No dependency upgrades.
- No change to `FLAG_SECURE` ownership, `SecureFlagOwners`, or immersive-mode
  controller behaviour.

## 4. Affected files (expected)

- `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`
- new `app/src/main/java/com/vittix/drishtivnc/ui/SessionControls.kt` (or
  similar shared accessible control)
- `app/src/main/res/values/strings.xml`
- new unit/semantics tests under `app/src/test/...` (Robolectric/Compose UI
  test if the project already has the dependency; otherwise semantics logic
  extracted into pure helpers and tested as JVM unit tests, as CP-5 did)
- new instrumented tests under `app/src/androidTest/...` (compiled only on the
  host; executed in DV-10)
- `scripts/verify-host.sh` expected app test count (only if count changes)
- CP-9 implementation report, test matrix and evidence docs under
  `docs/engineering/`

## 5. Repository-specific technical debt to address

Audit before editing (`grep` for `sp`, `Color(`, `dp`, `IconButton`,
`clickable` in `app/src/main/java/com/vittix/drishtivnc/ui/`):
- raw `IconButton`/`clickable` without minimum-size modifiers;
- literal `sp` values including the 11 sp labels;
- hardcoded `Color(0x...)` literals in session composables;
- hardcoded English strings in `SessionScreen.kt` and session overlays;
- icon-only controls without `contentDescription` or `Role.Button`.

Record the audit (file:line before/after) in the CP-9 report.

## 6. Automated acceptance

- New JVM/semantics tests assert for every toolbar and extra-key control:
  `Role.Button`, non-empty `contentDescription`, ≥48 dp touch bounds.
- String-resource tests: no user-facing literals remain in `SessionScreen.kt`
  (lint/hardcoded-text check or source scan test).
- Contrast check for theme token pairs used by session text/icons (≥4.5:1).
- Existing suites stay green: 321 JVM tests, 16 native, lint 0 errors;
  `ConnectionFlowUiTest` still compiles; no existing test weakened or removed.
- New instrumented Compose semantics tests compile into the instrumentation
  APK and are executed in DV-10 (group `smoke`/`rendering` or new group added
  to `scripts/verify-device.sh`).

## 7. Documentation and exit criteria

- CP-9 implementation report, test matrix, evidence (JVM totals, lint, APK
  hashes/alignment) and updated risk register row for DV-RISK-009 (stays open
  until device accessibility evidence in DV-10; may move to host-mitigated
  after CP-9).
- Exit: all CP-9 automated checks pass on `verify-host.sh --fresh`, diff check
  clean, no CP-10 scope leaked in; device accessibility walkthrough scheduled
  in DV-10 (`DV10_MANUAL_TEST_CHECKLIST.md`).

## 8. CP-10 preview (do not start in CP-9)

Split `SessionScreen` into focused composables and add responsive layouts for
landscape, tablet and foldable (window size classes, two-pane profile list +
session where width allows); exit requires DV-10 device accessibility evidence
and DV-RISK-009 closure.

## 9. What can start before DV-10 device acceptance

- All CP-9 host work (component, strings, tokens, semantics/unit tests,
  compiled instrumentation tests).
- CP-10 layout code and host tests.
- DV-10 tooling/documentation (already prepared).

## 10. What requires DV-10 device acceptance

- TalkBack walkthrough, 200 % font scale, landscape/tablet/foldable layouts,
  contrast spot check on a real display, and any risk closure for DV-RISK-009.
