# DV-07 CP-17D - Live Session Toolbar - Exit Review

Date: 2026-12-24. Branch `dv07-cp17d-session-toolbar`, based on `e49b972`.
Status: **host qualified, emulator checked; physical-device acceptance pending.**

## Delivered

- One floating icon toolbar in the shared bottom stack, replacing two rows of
  text buttons at the top.
- `SessionToolbarPolicy`: the variant is chosen from the container's real width
  in pixels. Controls move into the "More" menu and never shrink below 48 dp.

| Container width | Direct controls | Added to the menu |
|---|---|---|
| >= 365 dp | Keyboard, Extra keys, Scroll, Zoom, Fullscreen, More, Disconnect | - |
| 315-364 dp | as above without Scroll | Scroll |
| 258-314 dp | as above without Scroll, Fullscreen | Scroll, Fullscreen |
| < 258 dp | same five, wrapped | Scroll, Fullscreen |

- Ctrl+Alt+Del and Send clipboard are always in the menu.
- Fullscreen always shows an exit button at the top right.
- Held Ctrl/Alt/Super stay visible above the toolbar when the extra-keys row is
  closed; tapping one releases it.
- The menu keeps the on-screen keyboard open; Back closes the menu, not the session.
- Phone landscape: the typing field sits beside the toolbar, and the optional
  rows scroll if height runs out.

## Deviations from the plan

- "More" is present at every width: Ctrl+Alt+Del and Send clipboard exist in the
  app but not in the plan's six-control list. This adds the 365 dp variant.
- The prototype draws Fit and Fullscreen with the same symbol; Fit has its own.
- "Mouse mode" and "View only" from the prototype do not exist in the app and
  were not added.
- The design documents list a disconnect confirmation as implemented. The app
  has none, before or after this change; Disconnect acts at once.

## Verification

See the results recorded below. The session screen is `FLAG_SECURE`, so
pictures were taken of the toolbar alone; positions inside a real session were
checked from layout bounds (portrait, landscape, keyboard, menu, fullscreen).

- `verify-host.sh` PASS: 407 tests, lint 0 errors / 9 warnings / 2 hints (unchanged).
- Emulator (API 37), final build: `SessionToolbarInstrumentedTest` 4/4,
  `ScreenPrivacyInstrumentedTest` and `InputInstrumentedTest` 13/13,
  `GestureInstrumentedTest`, `ConnectionFlowUiTest` and
  `ClipboardOutgoingInstrumentedTest` pass.
- Debug APK SHA-256 `d94147e6...2bed47c`.

## Open

- Physical device: appearance, TalkBack, font scale 1.3-2.0, one-handed reach.
- The 14-test external qualification must be repeated for this build.
  `ClipboardOutgoingInstrumentedTest` now opens the menu first.
- A bottom toolbar can cover the remote taskbar in landscape.
