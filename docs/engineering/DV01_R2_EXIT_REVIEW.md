# DV-01-R2 Exit Review

**Date:** 2026-12-20
**Repository:** `/home/ketan/src/drishti-vnc` (WSL2 path from Windows: `\\wsl.localhost\DevWSL\home\ketan\src\drishti-vnc`)
**Branch / base:** `main`, base commit `896c6f2`; DV-01-R2 changes are uncommitted in the working tree (no commit or push was authorised)
**Decision:** **ACCEPTED WITH CONDITIONS — DV-01 CP-1 QUALIFIED ON LINUX/WSL2; ON-DEVICE VERIFICATION BLOCKED**

## 1. Exit Criteria Checklist

| # | Criterion | Result | Evidence |
|---:|---|---|---|
| 1 | Repository resolved via `git rev-parse`; expected branch and commit recorded | **PASS** (`896c6f2`, `main`) | `evidence/DV01-R2-build-results.md` §1 |
| 2 | Linux/WSL2 environment qualified; preflight passes | **PASS** | `DV01_R2_ENVIRONMENT_REPORT.md`, `evidence/DV01-R2-environment.md` |
| 3 | Native build configuration reviewed (OpenSSL, libjpeg-turbo, LibVNCClient, zlib, JNI, NDK/CMake) | **PASS** | `DV01_R2_BUILD_QUALIFICATION.md` §2; `evidence/DV01-R2-native-build.md` |
| 4 | Native build passes on Linux for all configured ABIs | **PASS** (arm64-v8a, armeabi-v7a, x86_64) | `evidence/DV01-R2-native-build.md` |
| 5 | Existing and new JVM regression tests pass | **PASS** 107/107 (baseline 101/101) | `evidence/DV01-R2-test-results.md` §1 |
| 6 | Repeated focused regression stable | **PASS** 20/20 runs, 640 executions | `evidence/DV01-R2-test-results.md` §2 |
| 7 | Event delivery contract (bounded, ordered, terminal-safe, concurrency) verified | **PASS** | `DV01_R2_EVENT_REVIEW.md`, `SessionEventsTest` (26 tests) |
| 8 | JNI error-kind and callback descriptor contract verified | **PASS** | `SessionContractsTest` (6 tests) |
| 9 | Debug APK assembled and verified (package, ABIs, 16 KB alignment, signature, SHA-256) | **PASS** | `evidence/DV01-R2-apk-verification.md` |
| 10 | Android lint passes and failures propagate | **PASS** (0 errors; 9 warnings, 2 hints; injected error aborts build) | `evidence/DV01-R2-lint-results.md` |
| 11 | CI workflow consistent with local procedure | **PASS with one gap** (`assembleDebugAndroidTest` not run locally) | `evidence/DV01-R2-lint-results.md` §4 |
| 12 | Instrumented/emulator tests | **BLOCKED** (no device attached) | `evidence/DV01-R2-build-results.md` §3 |
| 13 | Risk register and roadmap updated | **PASS** (7 register entries and CSV rows updated) | `DV00_RISK_REGISTER.md`, `inventory/risks.csv`, `DV00_DEVELOPMENT_ROADMAP.md` |
| 14 | Next-phase prompt prepared | **PASS** | `prompts/DV02_IMPLEMENTATION_PROMPT.md` |
| 15 | No commit, push, reset, clean or unrelated feature work | **PASS** | Working tree changes listed in `DV01_R2_IMPLEMENTATION_REPORT.md` §1 |

## 2. Superseded / Corrected Claims from DV-01-R1

| R1 claim | R2 finding |
|---|---|
| Android build could not be executed on the Windows host | Superseded — Linux/WSL2 host builds native (3 ABIs), JVM tests, lint and debug APK |
| 46/46 vnc-core tests as the whole suite count | Superseded — full Gradle suite is 107/107 across four modules (vnc-core 52) |
| `SessionEvents` retained only the first 16 errors, which could drop a later terminal error | Corrected — slot 16 now always holds the newest error while slots 1–15 keep the earliest root cause; pins added by `errorSaturationPreservesRootCauseAndLatestError` |

## 3. Risks Updated

| Risk | Previous | Current |
|---|---|---|
| DV-RISK-001 | Open | Closed |
| DV-RISK-008 | Open | Closed |
| DV-RISK-010 | Open | Partially Mitigated (dependency verification still open) |
| DV-RISK-011 | Open | Partially Mitigated (ViewModel orchestration tests in DV-04) |
| DV-RISK-012 | Open | Closed |
| DV-RISK-014 | Open | Partially Mitigated (Gradle preflight task still open) |
| DV-RISK-024 | Open | Closed |

## 4. Conditions and Open Work

1. **On-device / instrumented verification:** BLOCKED until an authorized device or emulator is attached. Run the manual smoke checklist in §5, then `scripts/run-emulator-tests.sh` on a 16 KB-page emulator.
2. **CI execution:** the workflow has not been executed on GitHub Actions because no push was authorised; workflow structure matches the local procedure.
3. **`assembleDebugAndroidTest`:** not run in R2 (only `:app:assembleDebug`).
4. **Dependency verification:** `gradle/verification-metadata.xml` not yet enabled (DV-RISK-010).
5. **Commit:** DV-01-R2 changes remain uncommitted for the owner to review and commit.

## 5. Manual On-Device Smoke Checklist (BLOCKED — no device)

Use `app/build/outputs/apk/debug/app-debug.apk` (`SHA-256 ac24939527e86d523b97477c1f30dcda192aa7d90caa2154a309a131f16f0507`):

- [ ] **Application launch:** install with `adb install -r app-debug.apk`; app opens to the connection list without crash.
- [ ] **Connection list rendering:** saved profiles render with correct title/host/port; add/edit/delete works; empty state shown on fresh install.
- [ ] **Connect to plain VNC (No auth):** first frame renders within a few seconds; frame updates continue when server content changes.
- [ ] **Connect with VncAuth password:** correct password connects; wrong password shows a clear error and returns to an actionable state.
- [ ] **Connect with VeNCrypt/TLS:** certificate prompt shown for self-signed server; trust persists; reject path shows error without hang.
- [ ] **Disconnect and reconnect:** clean disconnect via toolbar; reconnect to same profile succeeds; no stale error or frozen Connecting state.
- [ ] **Input:** tap, drag, two-finger scroll, pinch zoom, hardware/soft keyboard text and special keys reach the remote session.
- [ ] **Clipboard:** copy from remote shows in local clipboard (with consent); paste sends local text to remote.
- [ ] **Orientation / lifecycle:** rotate during an active session keeps the session or reconnects predictably; background/foreground does not leak native threads.
- [ ] **Error paths:** connection refused, DNS failure and TLS failure produce terminal errors (never stuck in Connecting), including during a rapid resize burst.
- [ ] **SSH tunnel (if configured):** key and password authentication both work; locked-key prompt appears and is bounded.
- [ ] **16 KB device check:** on an emulator with `getconf PAGESIZE` = 16384, install and connect successfully.

Record pass/fail with device model, Android version, server software and APK SHA-256 for each line.
