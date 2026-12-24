# DV-07 CP-17I — Device qualification and visual comparison

Date: 2026-12-24. Debug APK SHA-256 `ba61f21e…aa5e5a39`.

Status: **accepted by the operator, 2026-12-24.** Qualified on the emulator,
tried informally on a phone; the items marked "accepted untested" were not
checked. DV-RISK-009 is mitigated, not closed: TalkBack is one of its required
checks.

Replaces the pending checklist of 2026-12-22.

## Targets

- `emulator-5554`, Android API 37, 1080x2400 (411 x 914 dp); also run with its
  display set to 2560x1600 at density 320 (1280 x 800 dp), then reset.
- Redmi Note 9S (Android 12): this build was installed as an update. Asked to
  try the start, dark mode and the unencrypted question, the operator reported
  "Works well". Informal check, no per-step record.

## Found and fixed

| Problem | Fix |
|---|---|
| Dark mode: editor Close icon black on black, light strips behind the system bars, About not dark | Screen background and content color set in `MainActivity` |
| Light flash before the first frame in dark mode | Window background follows the theme (not separately tested) |
| Tablet: editor as wide as the window, its 720 dp limit had no effect | Modifier order |
| Right-to-left: card and back arrows pointed the wrong way, arrow keys swapped sides | Mirrored icons; keys keep their order |
| "Unencrypted connection" highlighted Continue while calling Cancel the safe choice | Cancel is the main button, as in the approved certificate prompt |
| Port hint in five lines, "Optional" twice, title style | Texts and style corrected |

`DarkThemeInstrumentedTest` fails without the fix and passes with it. Tests for
the editor width and the key order were added.

## Checklist

| Item | Result |
|---|---|
| Instrumentation (15 classes) | Pass, see below |
| Widths 320 to 1280 dp | Pass, dashboard, by scaling density |
| Tablet 1280 x 800 dp | Pass for editor, dark theme, toolbar, gestures. Dashboard 12/16: four tests place a phone-sized box in the window and do not apply there; the two-pane test passes |
| Font scales 1.3, 1.5, 2.0 | Pass (CP-17H audit) |
| Light and dark | Pass |
| Rotation | Pass |
| Split screen | Window resized during a live session (411x438, 267x914, 975x610 dp), same connection kept. Real split screen: **Accepted untested** by the operator, 2026-12-24 |
| Right-to-left | List, editor and session inspected; fixes above; key order tested, mirrored icons not pictured again |
| TalkBack | **Accepted untested** by the operator, 2026-12-24. The emulator gave no usable output |
| Reduced motion | **Accepted untested** by the operator, 2026-12-24 |
| Real tablet or foldable | **Accepted untested** by the operator, 2026-12-24 |
| Real session thumbnail in the list | **Accepted untested** by the operator, 2026-12-24 |
| 14-test live run (`scripts/live-external-qualification.sh`) | Pass, 14/14, see below |

## Comparison with `mockups-v2.1.html`

Pictures: `evidence/cp17-i/` (synthetic data).

| Section | Result |
|---|---|
| 1 Dashboard | Matches in structure, colors and type. Not built, by decision: favourites, filter, grid view, online status |
| 2 Editor | Grouped cards as designed. No "Save & connect" and no "View only": the app has neither function |
| 3, 4 Session and toolbar | Floating toolbar, overflow menu and held keys as designed. Extra: extra-keys button. No resolution chip |
| 5 Extra keys | Two rows instead of the full panel (CP-17E, after operator feedback) |
| 6 Password | As designed, with a "Save" checkbox off by default |
| 7 Certificate | As designed. No copy buttons and no "new"/"not current" tags; labels say which is which |
| 8 Landscape and tablet | Two panes as designed; add button at the lower end of the list; stored facts instead of live status |

## Verification

- `scripts/verify-host.sh`: PASS (427 tests), lint 0 errors, 9 warnings, 3 hints.
- `emulator-5554`, 70 tests: ConnectionFlow 1, CertificateFlow 1, ProfileEditor
  10, SessionToolbar 6, DarkTheme 1, AccessibilityAudit 5, Rotation 3,
  ConnectionDashboard 16, SessionPrompt 3, ScreenPrivacy 6, Gesture 1,
  SessionAccessibility 4, Input 7, RoomMigration 3, DatabaseMigration 3.
- Start took 10 to 28 s on the emulator, which was overloaded at the time
  (load 12). Not timed on the phone, which was locked during the attempt.

## Live run

`build/device-verification/dv10-external-20261224T095054Z` (not in git), run by
the operator on this APK and `emulator-5554`: 14 passed, 0 failed, 0 skipped,
13/13 host checks, clean-up PASS. Afterwards no fixture accounts, ports,
processes, reverse mappings or pushed key were left.

Speed in that run was low (Tight 2.8 fps, ZRLE 1.3) while other steps were slow
too. Repeated on the same installed APK with the emulator less busy: Tight 5.1,
ZRLE 2.0, within the range of the before/after comparison in CP-17H.
