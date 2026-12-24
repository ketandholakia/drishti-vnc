# DV-07 CP-17E: keyboard and mouse controls

Date: 2026-12-24. Reference for behaviour ideas: AVNC (GPL-3.0-or-later,
commit `1e209d6`). No AVNC code was copied. The gesture changes go beyond the
original CP-17E scope and were approved by the operator ("Build both").

## Mouse

| Gesture | Touchpad mode (default) | Touch mode |
|---|---|---|
| Tap | Left click at the pointer | Left click under the finger |
| Double tap | Double click (was: click, then zoom) | Double click |
| Two-finger tap | Right click | Right click |
| Long press | Hold left button, then drag | Right click |
| Tap, then drag | Drag with left button | Drag with left button |
| One-finger drag | Move pointer | Pan when zoomed, scroll at fit |
| Two-finger drag / pinch | Pan or scroll / zoom | Same |

- Pointer position keeps fractions, so slow movement is not lost when zoomed in.
- The tap tolerance is Android's touch slop instead of a fixed 12 px.
- In touchpad mode the zoomed view follows the pointer.
- The pointer starts in the middle of the desktop, not in the top-left corner.
- The mode is chosen in the More menu and remembered for all sessions in the
  app's private `session_input` preferences. No Room schema change.
- Double tap no longer zooms; pinch and the toolbar button do.

## Extra keys

- Two rows, arrows in an inverted T; new Shift and Insert keys. The first
  seven columns fit a 360 dp phone; the rest scroll, with a faded edge.
- Tap a modifier to hold it for one key; long press locks it (shown by "•").
- Tab, arrows, Page Up/Down and Delete repeat while held.
- Held Shift capitalizes letters typed on the phone keyboard.
- Arrow keys are now announced as "Left arrow", not "Scroll left".
- Held modifiers are forgotten when the connection changes.

## Verification

- `scripts/verify-host.sh`: PASS (421 tests), lint 0 errors, 9 warnings, 2 hints.
- `emulator-5554`: SessionToolbar 5/5, Gesture 1/1, Input 7/7, ConnectionFlow
  1/1, ClipboardOutgoing 1/1, ScreenPrivacy 6/6.
- TigerVNC key log: Ctrl+Left, repeated Right without a modifier, Shift+Z, each
  with its release.

- Redmi Note 9S (Android 12), debug APK SHA-256 `4bb4b8cd...cda1d8`: installed as
  an update and started without a crash; the operator reported "Works well".
  Informal check, no per-gesture record.

## Not verified

- TalkBack and an external mouse were not tried.
- The 14-test live external run was not repeated for this build.
