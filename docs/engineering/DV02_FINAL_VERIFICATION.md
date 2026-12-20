# DV-02 Final Verification

**Date:** 2026-12-20
**Branch / base:** `main`, base commit `f385def9431f9745dc6d2c798fbee66f184d004c`
**Scope:** DV-02 CP-2 final host verification, reusable verification script, and local checkpoint commit.

## Verification command

```bash
bash scripts/verify-host.sh --fresh
```

Exit code: `0` (final line `VERIFY-HOST: PASS`).

`scripts/verify-host.sh` resolves the repository root with `git rev-parse --show-toplevel`, runs
`scripts/android-preflight.sh`, the four Gradle JVM test suites (`--rerun-tasks` with `--fresh`),
Android lint for all four modules, `:app:assembleDebug` and `:app:assembleDebugAndroidTest`,
parses the JUnit XML for accurate per-module totals, reports APK sizes and SHA-256 checksums,
verifies APK signatures with `apksigner`, checks 16 KB ELF alignment, and exits nonzero on any
mandatory failure. Gradle runs with `--max-workers=2`.

## JVM test results

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 52 | 0 | 0 | 0 |
| session | 58 | 0 | 0 | 0 |
| data | 19 | 0 | 0 | 0 |
| app | 15 | 0 | 0 | 0 |
| **Total** | **144** | **0** | **0** | **0** |

The 52 `vnc-core` tests include the six tests restored from `896c6f2` during DV-01 reconciliation
(`f385def`); the committed baseline therefore preserves them.

## Repeated focused session runs

- Historical DV-02 evidence: 10/10 focused `:session:testDebugUnitTest --rerun` runs exit 0
  (580 executions, 0 failures/errors), retained because source did not change afterwards.
- Additional 10 runs executed for this verification on the final source: 10/10 exit 0,
  58 tests per run, 580 executions, 0 failures/errors/skipped.

## Android lint

| Module | Errors | Warnings | Hints |
|---|---|---|---|
| Combined (`app`, `vnc-core`, `data`, `session`) | 0 | 9 | 2 |

Previous warning-only findings are unchanged; there are zero errors.

## APK verification

| Artifact | Size (bytes) | SHA-256 | Signature | 16 KB ELF alignment |
|---|---|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 49,255,376 | `9ee6e5262e1305e574d263ff86e1733cc00302fb22db37a7a549b38276583761` | verified (v2) | OK |
| `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | 1,336,947 | `a5afd59ec6da92c400c39ecd5aabbc234b578a5e1e5968826a3d00241067a4a4` | verified (v2) | n/a (no native libs) |

### Previously inconclusive checks resolved

1. **JUnit XML totals**: the earlier ad-hoc parsing command was recorded as inconclusive because
   its result was masked by command composition. `scripts/verify-host.sh` now deletes stale XML
   under `--fresh`, parses the XML after the test task, and exits nonzero on missing XML or on any
   failure/error. The parsed result on the final tree is 144/144.
2. **APK alignment and signature**: `apksigner verify` and `scripts/check-16kb.sh` now run as
   explicit steps inside `scripts/verify-host.sh` and were executed with exit code 0; the results
   are recorded above.

## Risk register consistency

- `DV-RISK-022` (SSH key passphrase prompt loop) and `DV-RISK-025` (late prompt answer after
  timeout): **Closed** in `DV00_RISK_REGISTER.md` and `inventory/risks.csv`.
- `inventory/risks.csv` parses as 14 columns per row for all 25 data rows.
- DV-03 scope remains the next planned checkpoint (CP-3, CP-4).

## Remaining device qualification requirements

Host qualification is complete; on-device/manual checks remain **BLOCKED** because no device or
emulator is attached (`adb devices -l` is empty). A device-backed run must verify:

1. A timed-out VNC password or certificate prompt answer is never submitted automatically to the
   next prompt.
2. Three incorrect SSH key passphrase attempts fail with the exhaustion message and no fourth prompt.
3. Cancelling the SSH key passphrase prompt ends the connection with the cancellation message.
4. Rotating the screen while a prompt is waiting keeps the prompt identity/kind correct and a
   response still resolves it.
5. Instrumented Android tests (`:app:connectedDebugAndroidTest`) run on a connected device.

## Local checkpoint commit

The reviewed DV-02 production, test, verification-script, and documentation changes are committed
locally on `main` after this verification; nothing was pushed.
