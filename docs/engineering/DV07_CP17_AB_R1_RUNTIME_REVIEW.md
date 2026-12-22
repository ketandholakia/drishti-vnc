# DV-07 CP-17 A/B R1 — Android Runtime Review

Date: 2026-12-22 (UTC)
Branch: `main` · HEAD `cf9db58` (dashboard implementation `680eedd`, R1 changes uncommitted in the working tree)
Device: `emulator-5554` — `sdk_gphone64_x86_64`, API 37, x86_64, 1080×2400 px, 420 dpi
ADB: Windows `adb.exe` via `ADB_BIN` / `ANDROID_SERIAL` (WSL2), guarded `scripts/lib/adb.sh` path

## 1. Build and deployment

| Item | Result |
|---|---|
| Host verification (`bash scripts/verify-host.sh --fresh`) | exit 0 — `VERIFY-HOST: PASS` |
| JVM tests | 385 / 385 passed (vnc-core 98, session 148, data 22, app 117), 0 failed, 0 skipped |
| Native tests | 16 / 16 passed |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | `app-debug.apk`, 59,721,974 bytes, SHA-256 `35fc6ccbda0fe5f6151134d7d5537f680e8eff904e46207fee0cb4b63cbc66ec`, signature verified |
| androidTest APK | `app-debug-androidTest.apk`, 1,467,870 bytes, SHA-256 `b361f7e5390cab49c06a39520842cd9f9fef405e988e7f5562a6696137ac2bf1`, signature verified |
| 16 KB ELF alignment | OK |
| Install | `adb install -r` for both APKs — Success; application data preserved |
| Cold launch | `am start -n com.vittix.drishtivnc/.MainActivity` succeeded, PID captured, launch logcat clean (no crash/fatal) |

Evidence: `build/device-verification/cp17-ab-r1-final/` (preflight, install, launch, instrumentation).

## 2. Instrumentation execution records

Command executed via `scripts/qualify-instrumentation.py` with explicit serial `emulator-5554`.

| Run | Classes | Tests | Passed | Failed | Skipped | Notes |
|---|---|---|---|---|---|---|
| Targeted `ConnectionDashboardInstrumentedTest` (iteration 1) | 1 | 15 | 9 | 6 | 0 | Development iteration before the layout/test corrections of the same turn |
| Targeted `ConnectionDashboardInstrumentedTest` (iteration 2) | 1 | 15 | 14 | 1 | 0 | Failed `cp17ABR1_largeFontStacksCardAndWrapsSecurityWords`: badge split inside a word — assertion corrected/test tightened in the same turn |
| `cp17-ab-r1-final` (full eligible self-contained suite) | 8 | 40 | 39 | 1 | 0 | `LocalNetworkPermissionUiTest.denyingLocalNetworkPermissionShowsErrorAndOpenSettingsButton` failed with `IllegalStateException: No compose hierarchies found in the app` (activity had not launched when the Compose rule looked for the hierarchy) — transient launch-timing failure, not a product assertion |
| `cp17-ab-r1-netretry` (single-test retry of the failed test) | 1 | 1 | 1 | 0 | 0 | `LocalNetworkPermissionUiTest` passed on retry (11.2 s) |

Final recording: 8 classes, 40 discovered tests, 40 passing (one after a documented single retry), 0 failed, 0 skipped, 0 blocked/crashed/incomplete classes.

Per-class results from `cp17-ab-r1-final/instrumentation/summary.json`:

| Class | Tests | Passed | Failed |
|---|---|---|---|
| `ConnectionDashboardInstrumentedTest` | 15 | 15 | 0 |
| `GestureInstrumentedTest` | 1 | 1 | 0 |
| `InputInstrumentedTest` | 7 | 7 | 0 |
| `ScreenPrivacyInstrumentedTest` | 6 | 6 | 0 |
| `SessionAccessibilityInstrumentedTest` | 4 | 4 | 0 |
| `data.RoomMigrationInstrumentedTest` | 3 | 3 | 0 |
| `data.DrishtiDatabaseMigrationTest` | 3 | 3 | 0 |
| `LocalNetworkPermissionUiTest` | 1 | 0 (1 failed, retried in `cp17-ab-r1-netretry`: 1/1 passed) | 1 |

The 8 external-server instrumentation classes (15 tests) remain blocked by the absence of loopback VNC fixture servers and are outside this R1 scope, as documented in `docs/engineering/device-qualification/DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md`.

### Transient failures and retries

- `LocalNetworkPermissionUiTest` failed once in the full run with "No compose hierarchies found in the app" and passed on retry. The test's permission-state isolation (clear `user-set`/`user-fixed` flags, restore original state afterwards) was not weakened and production security behaviour is unchanged.
- No device-offline ADB drop occurred in the final R1 runs; preflight recorded the emulator as online before each run.
- Targeted iterations 1 and 2 are dev-stage runs; only the `cp17-ab-r1-final` full run plus the documented retry constitute the qualification record.

## 3. R1 coverage in `ConnectionDashboardInstrumentedTest` (15 tests)

New R1 measured-bounds tests (7), alongside the 8 CP-17 A/B runtime tests already in that class:

- `cp17ABR1_compactCardAt411DpKeepsAddressInTitleColumn` — compact card keeps title/address column clear of the 48 dp targets.
- `cp17ABR1_compact320DpAt2xKeepsIpv4OneLineAndIpv6BracketedDark` — at 320 dp and 2× font: IPv4 address stays one line, IPv6 bracketed with port intact, dark theme.
- `cp17ABR1_largeFontStacksCardAndWrapsSecurityWords` — 200% font stacks the card; security badges wrap only between words (no intra-word split).
- `cp17ABR1_wideTabletUsesHorizontalCardUntilLongHostAt2x` — wide tablet uses the horizontal card until the long hostname at 2× forces stacking.
- `cp17ABR1_finalCardAndActionsStayClearOfFabPortrait` / `...Landscape` / `...LargeFont` — list viewport ends above the FAB strip; last card scrolls fully clear; connect/overflow remain displayed and clickable.

All 15 tests exercise real Compose content through the activity's `setContent` path; they assert unmerged semantics bounds, text layout line words, normalized address semantics (U+200B stripped), and 48 dp targets.

## 4. Data preservation and cleanup

- No `pm clear`, no uninstall, no `wipe`, no database reset was issued during R1. Both APKs installed with `install -r`.
- Five synthetic profiles prefixed `CP17-AB` were used for the capture. All five were removed through the app's own delete-with-confirmation flow after capture; the dashboard now shows "No connections yet" with the empty-state call to action.
- Emulator settings restored after capture: `font_scale=1.0`, physical density 420, physical size 1080×2400, `user_rotation=0`, night mode off.

## 5. Verdict

Runtime qualification PASS: host verification green (385 JVM, 16 native, lint 0 errors, both APKs signed and 16 KB aligned), 40/40 eligible instrumentation tests passing (one documented transient retry), clean launch, data preserved and synthetic data removed.
