# DV-07 CP-17G: landscape, tablet and rotation

Date: 2026-12-24.

## Bugs fixed

- Rotating during a session returned to the connection list while the
  connection stayed open unseen: the saved screen was restored before the
  profiles were loaded. `MainActivity` now waits for them.
- Rotating while editing an existing profile dropped unsaved changes, for the
  same reason.
- Fullscreen is applied again to the recreated window.
- A held or locked modifier is released when the session screen goes away, so
  no key stays down on the remote desktop after rotation.

`RotationInstrumentedTest` failed 2/2 on the previous app build and passes 2/2.

## Layouts

- Two-pane dashboard from 840 dp width when at least 480 dp height is available
  after system bars. A card selects; the detail pane connects, edits and
  deletes. The arrow on a card still connects in one step.
- Phones on their side keep one list, where a tap connects. Title and search
  share a row, and the add button stands beside the list when there is room.
- Profile editor in short windows: Save and Delete move to the title row, so a
  field stays visible above the on-screen keyboard. Close replaces Cancel.
- Connection sheets are at most 560 dp wide; About uses the readable width.
- The one-row landscape session toolbar was already done in CP-17D.

## Differences from the plan and mockup

- The 480 dp height condition for two panes is an addition.
- The detail pane shows stored facts only. The mockup's online status, client
  count and framebuffer size are not known before connecting.

## Verification

- `scripts/verify-host.sh`: PASS (427 tests), lint 0 errors, 9 warnings, 3
  hints (one new hint).
- `emulator-5554`: Rotation 2/2, ConnectionDashboard 16/16, ProfileEditor 9/9,
  SessionToolbar 5/5, SessionPrompt 3/3, ScreenPrivacy 6/6, Gesture 1/1,
  SessionAccessibility 4/4, ConnectionFlow 1/1, CertificateFlow 1/1.
- Pictures inspected: phone landscape, two-pane light and dark.
- Redmi Note 9S (Android 12), debug APK SHA-256 `c808b498...3ed885`: installed as
  an update and started without a crash; the operator was asked to try rotation
  and reported "Works well". Informal check, no per-step record.

## Not verified (for CP-17I)

- A real tablet, foldable or split screen; two panes were tested by scaling the
  density on the phone emulator.
- Rotation while fullscreen or with a modifier held has no automated test.
- TalkBack; the 14-test live run was not repeated.
