# DV-07 CP-17C — Profile Editor Modernization Implementation Report

Date: 2026-12-23 (UTC)
Baseline: `main` at `bb886361a6b0acf0500b6da9aba8e18de6b528c2`
Scope: Android profile editor redesign under the V2.1-R2 design baseline.

## 1. Entry gates

- CP-17 A/B and R1 host-qualified; dashboard 40/40 emulator instrumentation
  passed on `emulator-5554` before CP-17C began.
- Approved V2.1-R2 HTML baseline unchanged (225/225 browser validation from
  CP-10-R3); CP-17C did not modify `docs/design/dv07-cp10/mockups*.html`.
- Existing profile editor, models, repository, validation, credential and SSH
  handling were read before redesign; existing Room schema untouched.
- Design approval gate: CP-17C implements the already approved V2.1-R2 design;
  no new design artifact was introduced. Device acceptance remains a separate
  gate (see §8).

## 2. Files changed

Main source:

- `app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorScreen.kt` — six
  V2.1 section cards, sticky action bar, inline errors with first-error focus,
  adaptive Host/Port and SSH Host/Port rows, duplicate-save guard with
  rotation-safe in-flight state, snapshotted credential flags and host-key
  pin, single-update staged SSH key replacement with rollback, explicit
  credential removal, restored supporting copy and accessibility state
  descriptions.
- `app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorSections.kt` — new
  shared editor primitives: section card, labelled text field, switch row
  (`Role.Switch`, 48 dp), radio group (`selectableGroup`, `Role.RadioButton`),
  expandable section state descriptions.
- `app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorPresentation.kt` —
  pure non-secret draft model, defaults, field mapping, adaptive host/port
  decision, error-to-field mapping and credential-state helpers.
- `app/src/main/java/com/vittix/drishtivnc/ui/DrishtiIcons.kt` — four section
  icons.
- `app/src/main/res/values/strings.xml` — profile editor section, helper,
  credential-state, accessibility and error strings; three unused strings
  removed to keep lint at the pre-existing baseline.

Tests:

- `app/src/test/java/com/vittix/drishtivnc/ui/ProfileEditorPresentationTest.kt`
  — 15 JVM tests covering defaults, field mapping, credential references,
  SSH expansion/validation, adaptive row, error focus mapping, source
  contracts (including staged replacement key and rollback) and design-token
  use.
- `app/src/androidTest/java/com/vittix/drishtivnc/ProfileEditorInstrumentedTest.kt`
  — 9 self-contained Compose instrumentation tests (new/defaults/validation,
  save, existing profile credential preservation, invalid port, IPv6 host,
  SSH expand/require username/save, save action, compact 320 dp + 2.0 font
  scale + dark theme action bounds).
- `app/src/androidTest/java/com/vittix/drishtivnc/LocalNetworkPermissionUiTest.kt`
  — API 37 permission denial synchronization fix: retry Deny while the system
  dialog remains visible and verify dialog dismissal; assertions and timeouts
  unchanged.

Tooling:

- `scripts/qualify-instrumentation.py` — added
  `ProfileEditorInstrumentedTest` to the self-contained class list.
- `scripts/verify-host.sh` — expected app JVM test count updated from 108 to
  132 to match the current CP-17C suite.

## 3. Functional preservation

See `DV07_CP17_C_FUNCTIONALITY_MATRIX.md`. Every existing field, default,
validation rule, credential reference rule and persistence path is retained;
no existing functionality was removed. Explicit password replacement/removal,
SSH key import/removal and host-key pin clearing continue to work, with
stronger failure handling for encrypted key storage.

## 4. Host verification

Command: `git diff --check; bash -n scripts/verify-host.sh; bash scripts/verify-host.sh --fresh`

Result: **PASS / exit 0** (`VERIFY-HOST: PASS`), log
`build/device-verification/cp17c-final-r1-20261223/verify-host-final-r2.log`.

- JVM tests: 400 total, 0 failures/errors/skips — vnc-core 98, session 148,
  data 22, app 132 (baseline app 108; +15 JVM in
  `ProfileEditorPresentationTest`, plus other app tests added since the
  CP-17 A/B baseline).
- Native C tests: `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS`
  (16 tests total, independently confirmed).
- Android lint: 0 errors, 9 warnings, 2 hints. This matches the pre-CP-17C
  baseline; the intermediate CP-17C increase to 12 warnings came from three
  unused string resources, which were removed rather than suppressed. The
  remaining warnings are pre-existing: `InlinedApi` (`SessionScreen.kt:510`),
  6 version/dependency notices, `MissingApplicationIcon`, plus 2
  `AutoboxingStateCreation` hints in `MainActivity.kt`.
- Debug APK: size 59,721,974 bytes, SHA-256
  `ca4051b3ae080e5f3900977d97f3c4fdd9100b6bf3a10d229cfaa107301926ba`,
  signature verified, 16 KB alignment verified.
- androidTest APK: size 1,479,706 bytes, SHA-256
  `3461c47833a0721e9a9f02c11eeb275fc3f533f2f019aec4795ade1b38167018`,
  signature verified, 16 KB alignment verified.

## 5. Emulator instrumentation

Environment: Windows AVD `emulator-5554`, API 37 (Android 17), x86_64,
1080x2400, 420 dpi, boot completed. Only Windows ADB was used:
`/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe`.
The final APKs were installed with guarded `install -r`; on-device SHA-256
matched host for both packages.

Final self-contained suite (`scripts/qualify-emulator.sh --skip-build`):
**49/49 passed, 0 failed, 0 skipped** across 9 classes:

| Class | Tests | Result |
|---|---:|---|
| `ConnectionDashboardInstrumentedTest` | 15 | PASS |
| `ProfileEditorInstrumentedTest` | 9 | PASS |
| `GestureInstrumentedTest` | 1 | PASS |
| `InputInstrumentedTest` | 7 | PASS |
| `ScreenPrivacyInstrumentedTest` | 6 | PASS |
| `SessionAccessibilityInstrumentedTest` | 4 | PASS |
| `RoomMigrationInstrumentedTest` | 3 | PASS |
| `DrishtiDatabaseMigrationTest` | 3 | PASS |
| `LocalNetworkPermissionUiTest` | 1 | PASS |

Evidence: `build/device-verification/cp17c-final-r1-20261223/final-full.log`
and `final-full/instrumentation/summary.json`.

### LocalNetwork permission stability — original failures and retries

- Earlier pre-final CP-17C attempts failed with `No compose hierarchies found`
  during the post-dialog transition; a `hasNode()` guard was added while
  keeping all assertions.
- The first five-run attempt after that guard was **4/5 passed**: r1 PASS
  (4.683 s), r2 FAIL (`ComposeTimeoutException: Condition still not satisfied
  after 15000 ms`, test line 86, total 20.144 s), r3 PASS (5.325 s), r4 PASS
  (4.060 s), r5 PASS (5.311 s). This original failure is retained separately
  in `local-network-repeats.log`.
- Root cause: API 37 exposes the permission dialog's accessibility node before
  its window accepts input; the tap is dropped against
  `ActivityRecordInputSink` (`NO_INPUT_CHANNEL`), leaving the dialog open.
  The fix retries the Deny tap only while the dialog is still visible and
  confirms dismissal, without increasing the 15 s app-state timeout.
- Retry verification: **5/5 passed** after the fix
  (`local-network-repeats-postfix.log`), and **5/5 passed again on the final
  APK** (`final-local-repeats.log`, durations 4.422, 4.147, 4.534, 4.366,
  4.125 s). `ACCESS_LOCAL_NETWORK` was restored to its original
  `granted=true` state with original flags after every run.

### Data and security preservation

- No `pm clear`, uninstall, wipe or profile deletion; `install -r` only.
- App database/WAL sizes and mtimes were preserved (`drishti.db` 4096 B
  mtime 2026-12-22 12:27, `drishti.db-wal` 173072 B mtime 2026-12-22 14:03);
  `drishti.db-shm` was touched by app activity only.
- Animation scales remained `window=1.0`, `transition=1.0`,
  `animator=null`.
- `ScreenPrivacyInstrumentedTest` 6/6 passed; FLAG_SECURE preserved; no
  protected-screen screenshots taken.
- Emulator left running.

## 6. Security

See `DV07_CP17_C_SECURITY_REVIEW.md`. Protected editor remains FLAG_SECURE;
no WebView; secrets excluded from saved state; existing credential and key
lifetime rules retained and hardened against failed profile writes.

## 7. Visual review

See `DV07_CP17_C_VISUAL_REVIEW.md`. No protected-editor screenshots were
captured; runtime layout/semantics evidence is documented and the human
protected-screen checklist remains pending.

## 8. Open items

- Physical-device acceptance (TalkBack, rotation during in-flight save,
  biometrics) is pending hardware availability.
- Human visual sign-off on the protected-screen checklist is pending.
- External-server instrumentation classes remain blocked per
  `device-qualification/DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md`.
- Local checkpoint commit created; not pushed.
