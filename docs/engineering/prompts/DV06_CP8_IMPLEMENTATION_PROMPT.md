# DV-06 CP-8 Implementation Prompt — Touch, Mouse and Keyboard Improvements

You are a senior Android/Kotlin engineer working on **Drishti VNC**.

## Accepted baseline

- Branch: `main`
- Baseline: accepted DV-05 CP-7 checkpoint commit (the commit that adds this prompt; see
  `git log -1`), working tree clean.
- Host verification: 298/298 JVM tests (vnc-core 98, session 148, data 22, app 30),
  16/16 native C tests (8 `vnc_unit_tests` + 8 `vnc_framebuffer_tests`), lint 0 errors /
  9 warnings / 2 hints, debug and instrumentation APKs built, signed and aligned.
- Device acceptance and performance measurements for CP-3..CP-7 remain pending (no
  Android target attached); do not claim them.
- Approved roadmap scope: `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md` § DV-06 (CP-8),
  risk `DV-RISK-018`.

## Objective

Close `DV-RISK-018` (input gaps: no hardware keyboard, mouse wheel/hover, middle click or
immersive fullscreen) at host qualification level. Support external hardware keyboards and
mice fully and add an immersive fullscreen toggle. Touch behaviour stays unchanged.

## In scope (CP-8)

- Forward hardware key events (`onKeyDown`/`onKeyUp`) from the remote surface view to the
  VNC key event path with modifier/meta state (Shift, Ctrl, Alt, Meta; repeat and key-up).
- Map `onGenericMotionEvent` for mouse hover movement, vertical/horizontal scroll wheel and
  right/middle button press/release.
- Add an immersive fullscreen toggle backed by `WindowInsetsController` with a stable
  restore path and no change to FLAG_SECURE ownership from CP-3.
- Pure mapping helpers (e.g. key code -> X11 keysym, motion axes/buttons -> VNC pointer
  buttons and wheel) that are unit-testable without a device.
- Regression tests: JVM unit tests for mapping helpers and state machines; instrumentation
  tests for key/motion dispatch and immersive toggle (compiled and executed only when an
  Android target is attached).
- Documentation: update the input section of `docs/engineering/DV00_INPUT_REVIEW.md`
  follow-up, feature matrix, test matrix, implementation report, exit review, risk
  register, `inventory/risks.csv` and roadmap status.

## Explicit exclusions

- Touchpad gesture redesign, trackpad palm rejection or gesture customisation.
- Accessibility semantics, TalkBack labels and string resources (DV-07).
- Physical-device acceptance (DV-10); device qualification stays explicitly pending.
- Material 3 redesign, new dependencies or replacing the existing rendering/input stack.
- No changes to native framebuffer/teardown code from CP-7 unless a concrete defect is
  proven and documented.

## Affected modules and files

- `app/src/main/java/com/vittix/drishtivnc/ui/RemoteSurfaceView.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`
- `app/src/main/java/com/vittix/drishtivnc/input/KeySyms.kt` (mapping helpers; package may
  follow existing app layout)
- JVM tests under `app/src/test/java/...` (append to existing test files where they fit)
- `app/src/androidTest/java/com/vittix/drishtivnc/InputInstrumentedTest.kt`

Preserve all CP-0..CP-7 public contracts, `VncErrorKind`/JNI error ordinals, secret
hygiene, clipboard policy and session teardown ordering.

## Technical approach

- Forward hardware key events with Android meta state -> X11 keysym and down/up events;
  never send key input before a session is connected; ignore events when no session exists.
- Map generic motion axes (AXIS_X/AXIS_Y for hover, AXIS_VSCROLL/AXIS_HSCROLL for wheel)
  and button state (BUTTON_SECONDARY, BUTTON_TERTIARY) to the existing native pointer/button
  path; do not alter the touch path.
- Immersive toggle uses `WindowInsetsControllerCompat`/`WindowInsetsController` with
  `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`; restore system bars on exit and keep existing
  secure-flag ownership intact.
- Keep per-event allocations out of the dispatch hot path.

## Risks

- `DV-RISK-018` only. Any new risk discovered must be added to the register and CSV, not
  silently fixed outside scope.

## Required regression tests

1. JVM: key code + meta state mapping (letters, digits, punctuation, Enter, Backspace, Tab,
   Esc, arrows, Delete, F-keys, Ctrl/Alt/Shift/Meta combinations, key repeat/up).
2. JVM: motion axis/button mapping (hover move, vertical/horizontal wheel, right/middle
   click press and release, event with no buttons ignored).
3. JVM: event dispatch is a no-op without an active session and preserves existing touch
   mapping.
4. Instrumented (when a device is attached): key and motion events reach the native
   session path; immersive toggle enters/exits and restores system bars; FLAG_SECURE stays
   owned exactly as in CP-3.
5. Existing JVM suite stays green (expect 298 baseline + new tests; update the expected
   count in `scripts/verify-host.sh` only if the script pins per-module totals).

## Verification and acceptance

Run host verification on the final tree (only one run at a time; the lock exits 75 if
another run holds it):

```bash
bash scripts/verify-host.sh --fresh
```

Record real output, exit code, per-module JUnit totals, lint, native suites, APK sizes,
SHA-256, signatures and alignment under `docs/engineering/evidence/DV06-CP8-*.md`.
Run focused repeated runs for the new concurrency/dispatch tests without overlapping
Gradle builds.

## Entry criteria

- DV-05 CP-7 accepted on host; working tree clean at the baseline commit.
- `DV-RISK-018` read in `DV00_RISK_REGISTER.md` and `inventory/risks.csv`.

## Exit criteria

- CP-8 production code, unit tests and instrumentation tests (compiled) complete.
- `verify-host.sh --fresh` passes with real exit code and evidence recorded.
- `DV-RISK-018` host-mitigated with explicit hardware/device acceptance still pending.
- Device acceptance checklist and performance/input notes recorded as pending, not
  fabricated.
- Local CP-8 checkpoint commit created only when explicitly authorized; do not push.

## Estimated effort

M — 3 to 5 dev-days (roadmap).
