# DV-06 CP-8 — Test Matrix (Touch, Mouse and Keyboard Improvements)

Date: 2026-12-21 · Baseline commit: `a034cdf5d2fca9f6fa32c8739344b57a2ed87db3`

## Requirement → test mapping

| CP-8 requirement | Test(s) | Type | Status |
|---|---|---|---|
| Hardware key code → X11 keysym (letters, digits, punctuation, navigation, F1–F12, keypad, modifiers, unmapped = 0) | `HardwareInputTest.cp8K01`–`cp8K03` | JVM | Executed, pass |
| Meta state → modifier keysyms (Shift, Ctrl, Alt, Meta) | `HardwareInputTest.cp8K04`–`cp8K05` | JVM | Executed, pass |
| Dispatch is a no-op without an active session | `HardwareInputTest.cp8K06` | JVM | Executed, pass |
| Key down/up forwarding | `HardwareInputTest.cp8K07` | JVM | Executed, pass |
| Modifier down/up around key, stale modifier release | `HardwareInputTest.cp8K08`–`cp8K09` | JVM | Executed, pass |
| Key repeat sends release + press | `HardwareInputTest.cp8K10` | JVM | Executed, pass |
| Release held keys/modifiers on focus loss, session change, detach | `HardwareInputTest.cp8K11`–`cp8K12` | JVM | Executed, pass |
| Mouse button mapping (left/right/middle → RFB 1/3/2) | `HardwareInputTest.cp8M01`, `cp8M05` | JVM | Executed, pass |
| Wheel axis → RFB buttons 4/5 and 6/7, fractional accumulation | `HardwareInputTest.cp8M02`, `cp8M08`–`cp8M10` | JVM | Executed, pass |
| Hover relative movement scaled and clamped to desktop | `HardwareInputTest.cp8M03`–`cp8M04` | JVM | Executed, pass |
| Hover delta source (relative axes or absolute-position delta, anchor/reset) | `HardwareInputTest.cp8M11` | JVM | Executed, pass |
| Unchanged event sends nothing; no session is a no-op | `HardwareInputTest.cp8M06`–`cp8M07` | JVM | Executed, pass |
| Android constant parity (`KeyEvent`/`MotionEvent` values vs mapper constants) | `InputInstrumentedTest.cp8I01`–`cp8I02` | Instrumented | Compiled only (no device) |
| Raw `KeyEvent` dispatch with Shift meta state + release | `InputInstrumentedTest.cp8I03` | Instrumented | Compiled only (no device) |
| Dispatch no-op without session | `InputInstrumentedTest.cp8I04` | Instrumented | Compiled only (no device) |
| Real mouse/wheel forwarding to sink | `InputInstrumentedTest.cp8I05` | Instrumented | Compiled only (no device) |
| Immersive enter hides system bars; exit restores | `InputInstrumentedTest.cp8I06` | Instrumented | Compiled only (no device) |
| `FLAG_SECURE` ownership intact across immersive toggle | `InputInstrumentedTest.cp8I07` | Instrumented | Compiled only (no device) |
| Existing touch path unchanged | `TouchpadControllerTest` (15 existing) | JVM | Executed, pass |
| Existing screen privacy unchanged | `SecureFlagOwnersTest`, `ScreenPrivacyInstrumentedTest` | JVM / Instrumented | JVM pass; instrumented pending device |

## New JVM tests

`app/src/test/java/com/vittix/drishtivnc/input/HardwareInputTest.kt` — 23 tests
(12 hardware key, 10 mouse/controller, 1 hover-delta tracker).

## New instrumented tests

`app/src/androidTest/java/com/vittix/drishtivnc/InputInstrumentedTest.kt` — 7 tests.
Compiled into the instrumentation APK; execution requires an Android device
(see `DV06_CP8_DEVICE_ACCEPTANCE.md`).

## Regression guarantees

- No existing test was edited or removed.
- `scripts/verify-host.sh` expected app JVM count updated from 30 to 53 (+23,
  final-review `cp8M11` included).
- Touchpad, clipboard, framebuffer, teardown, secret-hygiene and transport tests are unchanged.
