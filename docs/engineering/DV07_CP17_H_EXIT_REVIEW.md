# DV-07 CP-17H: accessibility, performance and regression

Date: 2026-12-24.

## Audit

`AccessibilityAuditInstrumentedTest` shows the dashboard, editor, About,
session controls, prompts and a live session. It fails on a tappable item
without a name, role or 48 dp, and on text that is cut off or split inside a
word. Sizes: 320 dp at text x1.0, 1.3, 1.5 and 2.0 (dashboard also 411 and
900 dp); the live session at x2.0 only. Menus and dialogs follow the system
text size, so the class was also run with the emulator set to 2.0.

## Found and fixed

- Search field had no name for a screen reader.
- Connection cards and menu items had no role.
- Large text: connection names were cut off or split; they now get the full
  card width and up to four lines.
- Large text: certificate fingerprints could wrap inside a byte.
- Large text: editor section summaries were cut off, and "Back" in About was
  split. About now has the same kind of back button as the editor.

Two dashboard tests that described the old large-text card were updated.

## Contrast and motion

- Contrast: existing token tests pass (text 4.5:1, focus 3:1), light and dark.
- Motion: the only custom animation is a 180/120 ms fade of the list, below
  the 400 ms limit. Reduced motion was not tested.

## Rotation

A new test covers rotation in fullscreen with Ctrl held: fullscreen stays, and
the server receives the key release.

## Performance

`PerfInstrumentedTest` on `emulator-5554`, 1920x1080 slideshow, 30 s per
encoding, alternating the build before the redesign (`e49b972`) and this one:

| Build | Tight fps | Tight median | ZRLE fps | ZRLE median |
|---|---|---|---|---|
| before, run 1 | 4.73 | 55 ms | 2.10 | 47 ms |
| now, run 1 | 6.93 | 33 ms | 2.13 | 33 ms |
| before, run 2 | 6.37 | 48 ms | 2.06 | 57 ms |
| now, run 2 | 5.30 | 48 ms | 2.00 | 44 ms |

No slowdown is visible, but runs of the same build differ by up to a third, so
a small change would not show. Start times were too noisy to compare.

## Verification

- `scripts/verify-host.sh --fresh`: PASS (427 tests), lint 0 errors, 9
  warnings, 3 hints. Debug APK SHA-256 `dc1b943f...cce9c4f9`.
- `emulator-5554`, that APK: AccessibilityAudit 5/5, Rotation 3/3,
  ConnectionDashboard 16/16, ProfileEditor 9/9, SessionToolbar 5/5,
  SessionPrompt 3/3, ScreenPrivacy 6/6, Gesture 1/1, SessionAccessibility 4/4,
  Input 7/7, ConnectionFlow 1/1, CertificateFlow 1/1.
- Redmi Note 9S (Android 12), the same APK: installed as an update and started
  without a crash; asked whether the app looks right with large text, the
  operator reported "Works well". Informal check, no per-step record; TalkBack
  was offered as optional and no result was given.

## Not verified (for CP-17I)

- TalkBack itself: the audit checks what the app reports, not how it sounds.
- Speed on a physical phone; reduced motion; the 14-test live run.
- With system text at 2.0 the extra keys scroll sideways, so PgUp starts off
  screen; a SessionToolbar test that expects it on screen fails at that setting.
