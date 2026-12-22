# DV-10 — Failure Analysis

Date: 2026-12-22 (UTC)

## 1. `GestureInstrumentedTest` timeout waiting for `sessionToolbar`

- First observed: `dv10-final` run (`ComposeTimeoutException: Condition still
  not satisfied after 30000 ms`).
- Cause: the test connected to the loopback unencrypted RFB server without
  answering the CP-4 unencrypted-transport consent prompt (`transportConsentContinue`),
  so the session never reached Running and the toolbar never appeared.
- Fix (test only): wait for `transportConsentContinue`, click it, advance the
  manual clock, then wait for `sessionToolbar`.
- Verified: standalone rerun PASS; included in the final 33/33 run.

## 2. `LocalNetworkPermissionUiTest`: "system permission dialog did not show a Deny button"

- First observed: `dv10-final2` full run, then standalone retry.
- Cause: the qualification runner restored `ACCESS_LOCAL_NETWORK` with
  `pm grant`, which adds `USER_FIXED`; a later `pm revoke` retained the flag and
  the system suppressed the permission dialog. The first pass had succeeded
  before the flag was set.
- Fix (test harness only): `scripts/qualify-instrumentation.py` now runs
  `pm clear-permission-flags <pkg> <perm> user-set user-fixed` before revoking
  and after restoring the grant.
- Verified: standalone rerun PASS; included in the final 33/33 run.

## 3. `SessionAccessibilityInstrumentedTest` (exit 255) and `RoomMigrationInstrumentedTest` (exit 1, 0 tests)

- First observed: `dv10-final` run.
- Cause: transient Windows ADB connection loss; `adb.exe` reported
  `device offline` mid-run while the emulator remained booted.
- Immediate standalone reruns: both PASS (4/4 and 3/3). Included in final
  33/33 run with exit 0.

## 4. Emulator process exited after `dv10-final3`

- The AVD process was no longer present after the suite completed.
- The same AVD was restarted; `sys.boot_completed=1` was reached, the app APK
  was reinstalled and launch/screenshot work completed.
- No app-side crash marker accompanied the exit; cause of the emulator process
  exit is not conclusively established (outside the app process).

## Application defects

No new application-source defect was found in the final run. The
`SessionControl.kt` disabled-state fix from the earlier DV-10 work remains in
the working tree and is covered by the verified host and emulator suites.
