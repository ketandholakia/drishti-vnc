# DV-07 CP-17C — Emulator Qualification Evidence

Date: 2026-12-23 (UTC)
Device: Windows AVD `emulator-5554`, API 37, Android 17, x86_64, 1080x2400,
420 dpi, boot completed
ADB: `/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe`
Tooling: `scripts/qualify-emulator.sh` (guarded install `-r`, explicit serial,
preflight, launch check) and `scripts/qualify-instrumentation.py`

## 1. Final host verification

`git diff --check` and `bash -n scripts/verify-host.sh` exited 0.
`bash scripts/verify-host.sh --fresh` exited 0 (`VERIFY-HOST: PASS`).

- JVM: vnc-core 98, session 148, data 22, app 132 = **400 tests**, 0
  failures/errors/skipped (JUnit XML independently verified).
- Native: `vnc_unit_tests` 8 + `vnc_framebuffer_tests` 8 = **16 PASS**
  (independently verified).
- Lint: 0 errors, 9 warnings, 2 hints — back to pre-CP-17C baseline after
  removing three unused CP-17C strings. Remaining: `InlinedApi` at
  `SessionScreen.kt:510`, 6 version/dependency notices,
  `MissingApplicationIcon`, and 2 `AutoboxingStateCreation` hints in
  `MainActivity.kt`.
- APKs signed and 16 KB aligned:

| APK | Size | SHA-256 |
|---|---:|---|
| `app-debug.apk` | 59,721,974 B | `ca4051b3ae080e5f3900977d97f3c4fdd9100b6bf3a10d229cfaa107301926ba` |
| `app-debug-androidTest.apk` | 1,479,706 B | `3461c47833a0721e9a9f02c11eeb275fc3f533f2f019aec4795ade1b38167018` |

Log: `build/device-verification/cp17c-final-r1-20261223/verify-host-final-r2.log`.

## 2. Final full self-contained emulator suite

Installed final APKs with guarded `install -r`; on-device package hashes
matched host exactly (app `ca4051b3…26ba`, androidTest `3461c478…7018`).
Preflight passed; app launched cleanly (`pid=7277`, no fatal/JNI markers).

Result: **49 tests, 49 passed, 0 failed, 0 skipped** across 9 classes.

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

Evidence: `build/device-verification/cp17c-final-r1-20261223/final-full.log`,
`final-full/instrumentation/summary.json`, and per-class raw logs under
`final-full/instrumentation/`.

## 3. LocalNetworkPermissionUiTest — original failures and retries

1. Original CP-17C full run failed with `IllegalStateException: No compose
   hierarchies found` during the post-dialog transition; a `hasNode()` guard
   fixed that exception without changing assertions.
2. First five-run attempt after the guard (`local-network-repeats.log`):
   - r1 PASS — 4.683 s
   - r2 FAIL — `ComposeTimeoutException: Condition still not satisfied after
     15000 ms` at test line 86 (post-deny error-state wait); total test
     20.144 s
   - r3 PASS — 5.325 s
   - r4 PASS — 4.060 s
   - r5 PASS — 5.311 s
   Result: **4/5 passed, 1 failed**. The permission assertion after the timed
   out wait never ran on r2; permission was restored afterwards.
3. Root-cause analysis: the failure was the post-deny transition, not a wrong
   assertion. API 37 exposes the permission dialog's accessibility node
   before its window accepts touch input; UiAutomator reported the click while
   `InputDispatcher` dropped it against `ActivityRecordInputSink`
   (`NO_INPUT_CHANNEL`), leaving the dialog open. Repeat logs show normal
   `GrantPermissionsViewModel` click/result handling when the click lands.
4. Fix: `denyPermissionDialog()` retries the Deny tap only while the dialog
   remains visible and confirms the dialog closed. No timeout was increased
   and assertions were unchanged.
5. Retry verification after fix (`local-network-repeats-postfix.log`):
   **5/5 passed** (4.959, 5.238, 5.444, 5.560, 5.053 s).
6. Final-APK consecutive verification (`final-local-repeats.log`):
   **5/5 passed** (4.422, 4.147, 4.534, 4.366, 4.125 s). Each run reported
   `permission_state_restored=true`.

## 4. Data preservation and security

- No `pm clear`, uninstall, wipe or profile deletion; `install -r` only.
- App database/WAL preserved across full run and repeats:
  - `drishti.db`: 4096 B, mtime 2026-12-22 12:27 (unchanged)
  - `drishti.db-wal`: 173072 B, mtime 2026-12-22 14:03 (unchanged)
  - `drishti.db-shm`: touched by app activity only
- `ACCESS_LOCAL_NETWORK` original state
  `granted=true, flags=[USER_SENSITIVE_WHEN_GRANTED|USER_SENSITIVE_WHEN_DENIED]`
  restored after every full/repeat run.
- Animation scales unchanged: window 1.0, transition 1.0, animator null.
- `ScreenPrivacyInstrumentedTest` 6/6 passed; FLAG_SECURE preserved; no
  protected-screen screenshots taken.
- Emulator left running.

Snapshots: `build/device-verification/cp17c-final-r1-20261223/`
(`device-package-before.txt`, `device-package-final.txt`,
`app-data-before.txt`, `app-data-after-full.txt`, `app-data-after-final.txt`).

## 5. Earlier attempts (superseded)

Earlier 2026-12-22 partial evidence (initial editor test-harness failures,
dashboard Compose-idle timing failure, degraded-AVD timeout reports, and old
APK hashes) is superseded by the final host/emulator records above. The
original LocalNetwork failures are retained separately in §3 and in
`local-network-repeats.log`.
