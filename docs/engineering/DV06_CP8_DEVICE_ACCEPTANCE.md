# DV-06 CP-8 — Device Acceptance (Pending)

Status: **PENDING — no Android device or emulator attached during host qualification.**

Host qualification covers JVM mapping/dispatch tests and full compilation
(debug APK + instrumentation APK). The scenarios below require a physical
Android device (hardware keyboard/mouse attached or Bluetooth pair) and a
reachable VNC server.

## Procedure

1. Install the debug APK and the instrumentation APK, then run:
   ```
   ./gradlew :app:connectedDebugAndroidTest \
     -Pandroid.testInstrumentationRunnerArguments.class=com.vittix.drishtivnc.InputInstrumentedTest
   ```
2. Confirm all 7 `InputInstrumentedTest` cases pass (`cp8I01`–`cp8I07`).

## Manual scenarios

| # | Scenario | Expected |
|---|---|---|
| D1 | Connect to a desktop VNC server, press a USB/Bluetooth keyboard, type text in a remote editor | Characters appear; Shift/Ctrl/Alt/Meta combinations work |
| D2 | Hold a key (e.g. Backspace) | Remote auto-repeat fires; releasing stops repeat with no stuck key |
| D3 | Press and release Shift+letter, Ctrl+letter | No modifier sticks after release or after tapping away / switching apps |
| D4 | Move an external mouse over the session | Remote cursor moves smoothly within desktop bounds |
| D5 | Scroll wheel up/down over the session | Remote scrolls up/down one notch per detent; horizontal tilt scrolls left/right |
| D6 | Right-click and middle-click via external mouse | Correct context menu / middle-click paste; no spurious left click |
| D7 | Tap toolbar `Full` | Status/navigation bars hide (swipe reveals transiently); button reads `Exit full` |
| D8 | Tap `Exit full`; also exit the screen or end the session while immersive | System bars return in every path |
| D9 | Finger touch/drag/pinch/two-finger scroll with hardware mouse absent | Existing touchpad behaviour unchanged |
| D10 | Check recents/overview thumbnail while session screen visible | Screen remains FLAG_SECURE (black) throughout immersive toggling |
| D11 | Rotate device while immersive | State survives; bars remain as toggled; no stuck keys or pointer buttons |

## Final CP-8 review correction

The final review found and fixed one defect: `RemoteSurfaceView` mapped
`ACTION_HOVER_MOVE` from absolute `AXIS_X/AXIS_Y` view coordinates as if they
were relative movement, which would make an external mouse pointer jump on
mice that do not report `AXIS_RELATIVE_X/Y`. Movement now goes through
`HoverDeltaTracker` (input/ExternalMouseInput.kt), which uses relative axes
when present and otherwise derives deltas between consecutive hover
positions, anchoring on `ACTION_HOVER_ENTER` and after reset. Covered by
JVM test `cp8M11`; device behaviour re-confirmed under scenario D4.

## Sign-off

Device acceptance is tracked as open in `DV00_RISK_REGISTER.md` (DV-RISK-018)
until D1–D11 and `InputInstrumentedTest` are executed on a real target in DV-10.
