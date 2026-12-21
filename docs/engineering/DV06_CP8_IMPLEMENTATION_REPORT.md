# DV-06 CP-8 — Implementation Report (Touch, Mouse and Keyboard Improvements)

Date: 2026-12-21 · Branch: `main` · Baseline HEAD: `a034cdf5d2fca9f6fa32c8739344b57a2ed87db3`

## Objective

Close DV-RISK-018: add hardware keyboard forwarding, external mouse hover /
wheel / right and middle button support, and an immersive fullscreen toggle
without altering the existing finger/touchpad path, security/privacy behaviour
or any CP-0..CP-7 public contract.

## Production changes

### `app/src/main/java/com/vittix/drishtivnc/input/HardwareKeyInput.kt` (new)

- `InputSink` / `PointerSink` minimal testable sinks over the active session.
- `HardwareKeyMapper`: Android key code → X11 keysym for letters, digits,
  punctuation, Space, Tab, Enter, Backspace, Delete, Esc, arrows, Home/End,
  PgUp/PgDn, Insert, F1–F12, keypad, Caps/Num Lock and modifier keys; unmapped
  codes return 0. `modifierKeysyms(metaState)` maps Shift/Ctrl/Alt/Meta in a
  fixed order.
- `HardwareKeyDispatcher`: forwards key down/up with meta-state modifier sync,
  key repeat (release + press), releases held keys/modifiers on focus loss,
  session change and detach, and ignores events (returns false) when no session
  is active.

### `app/src/main/java/com/vittix/drishtivnc/input/ExternalMouseInput.kt` (new)

- `MouseInputMapper`: Android `BUTTON_PRIMARY/SECONDARY/TERTIARY` → RFB buttons
  1/3/2; `AXIS_VSCROLL`/`AXIS_HSCROLL` → RFB buttons 4/5 and 6/7.
- `ExternalMouseController`: relative hover movement scaled by viewport scale
  and clamped to desktop bounds, button-state mirroring, discrete wheel notches
  with fractional accumulation, unchanged events send nothing.

### `app/src/main/java/com/vittix/drishtivnc/ui/RemoteSurfaceView.kt`

- Becomes focusable (`isFocusable`, `isFocusableInTouchMode`), requests focus on
  attach and on touch/button down; releases held keys and resets mouse state on
  detach and session change.
- Overrides `onKeyDown`/`onKeyUp` to dispatch hardware keys only while a session
  exists; overrides `onGenericMotionEvent` for `ACTION_HOVER_MOVE` and
  `ACTION_SCROLL`; routes `SOURCE_MOUSE` touch events to the external-mouse
  controller so right/middle button presses do not enter the touchpad path.
- Keeps desktop size and viewport scale in sync with the mouse controller.
- Touch path for finger events is unchanged.

### `app/src/main/java/com/vittix/drishtivnc/ui/ImmersiveMode.kt` (new)

- `ImmersiveModeController` uses `WindowInsetsControllerCompat` with
  `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` to hide/show system bars. It does not
  touch `FLAG_SECURE` or screen-privacy ownership.

### `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`

- Adds an `immersiveButton` (`Full` / `Exit full`) to the session toolbar.
- Restores system bars when immersive is switched off, when the session leaves
  the running state, and when the screen is disposed.

## Compatibility

- No changes to `vnc-core`, `session`, `data`, native code, JNI ordinals,
  `VncErrorKind`, framebuffer limits, teardown ordering or persistence.
- Public API of `VncSession`/`SessionViewModel` unchanged.

## Tests

- New JVM: `app/src/test/java/com/vittix/drishtivnc/input/HardwareInputTest.kt` (22 tests).
- New instrumented: `app/src/androidTest/java/com/vittix/drishtivnc/InputInstrumentedTest.kt` (7 tests, compiled; device pending).
- `scripts/verify-host.sh` expected app count updated 30 → 52.

## Host verification

`bash scripts/verify-host.sh --fresh` exit 0, `VERIFY-HOST: PASS`:
320/320 JVM tests (vnc-core 98, session 148, data 22, app 52), both native C
suites pass (8 + 8), lint 0 errors / 9 warnings / 2 hints, both APKs assembled,
signed and 16 KB ELF aligned. See `evidence/DV06-CP8-*.md`.

## Remaining

Device/hardware acceptance (`DV06_CP8_DEVICE_ACCEPTANCE.md`) pending: no
Android device attached.
