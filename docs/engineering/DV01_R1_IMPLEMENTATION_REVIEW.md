# DV-01-R1 Implementation Review

**Repository:** `D:\github\drishti-vnc`
**Branch:** `main`
**HEAD:** `c479caa` (`docs: establish DV-00 engineering baseline, risk register and roadmap`)
**Review date:** 2026-12-20
**Scope:** Independent review and in-scope remediation of uncommitted DV-01 CP-0 and CP-1 changes. Historical DV-00 reports and `evidence/DV01-build-results.md` are preserved unchanged.

## 1. Initial Working Tree (Task 1)

Captured before any DV-01-R1 edits:

```text
 M .github/workflows/native.yml
 M README.md
 M vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt
?? docs/engineering/evidence/DV01-build-results.md
?? scripts/android-preflight.sh
?? vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionContractsTest.kt
```

- `git diff --stat`: `3 files changed, 93 insertions(+), 36 deletions(-)`
- `git diff --check`: exit `0` (LF→CRLF advisory warnings only)
- `AGENTS.md`: not present in repository root.

## 2. Scope Verification

| Change | Belongs to approved CP-0 / CP-1? | Notes |
|---|---|---|
| `.github/workflows/native.yml` (dedicated `lint` job, SHA-pinned actions, preflight step) | Yes (CP-0 tasks 2 & 3) | `lint` job initially lacked Gradle cache step (remediated in DV-01-R1). Dependency verification metadata remains deferred until resolution succeeds. |
| `scripts/android-preflight.sh` | Yes (CP-0 task 2) | Prompt allows `build.gradle.kts` or `scripts/`. Script initially did not distinguish incomplete vs missing SDK installs or missing `cmdline-tools` (remediated in DV-01-R1). Not yet wired into a Gradle task. |
| `README.md` | Yes (CP-0 task 4) | Removed stale "phase 2 unencrypted only" claim. Three remaining stale CI/pinning lines were updated in DV-01-R1. |
| `vnc-core/.../VncSession.kt` (`SessionEvents`) | Yes (CP-1 task 5) | `VncEvent` public shape unchanged. Initial `Channel.UNLIMITED` + loose `AtomicBoolean` had unbounded control/clipboard growth and a failed-send flag gap (remediated in DV-01-R1). |
| `vnc-core/src/test/.../SessionContractsTest.kt` | Yes (CP-1 tasks 5, 6, 7) | Expanded in DV-01-R1 with uniqueness, unknown-code fallback, `SecurityPolicy`, `VncSecurityState`, and `NativeVnc` export parity; `SessionEventsTest.kt` added for DV01-E01..E24. |
| `docs/engineering/evidence/DV01-build-results.md` | Yes (CP-0 task 1) | Preserved untouched as historical record. |

No DV-02 changes (prompt answer identity, SSH passphrase attempt cap), no dependency version changes, no `compileSdk`/`targetSdk` downgrades, no UI/rendering/security-policy edits were found.

## 3. CP-0 Traceability Matrix

| Requirement | Implementation | Evidence | Test | Status |
|---|---|---|---|---|
| Task 1: Run Gradle verification set & record real results (`DV-RISK-024`, `DV-RISK-011`) | `docs/engineering/evidence/DV01-build-results.md`, `DV01-R1-build-results.md` | `gradlew.bat tasks --offline --no-daemon --console=plain` failed in 9 s with `[CXX1101]` on incomplete NDK `29.0.14206865` | None produced by Gradle | **BLOCKED** |
| Task 2: Preflight check with actionable missing-package messages (`DV-RISK-014`) | `scripts/android-preflight.sh` (remediated to distinguish incomplete vs missing + missing `cmdline-tools`) | Ran with unset `ANDROID_HOME` (exit 1) and SDK path (exit 1, names `ndk;29.0.14206865` incomplete + `platforms;android-37.1`, `cmake;3.22.1`, `cmdline-tools;latest`) | `bash -n`, live execution on Windows Git Bash | **PARTIAL** (script verified; not wired as a Gradle task) |
| Task 3a: CI lint job (`:app:lintDebug`) (`DV-RISK-010`) | `.github/workflows/native.yml:7-48` (`lint` job + added `actions/cache` step) | Parsed cleanly via `snakeyaml-engine-kmp-jvm-3.0.1` (`lint: 8 steps`) | Synthetic lint failure test **not run** (Gradle blocked) | **PARTIAL** |
| Task 3b: Pin all GitHub Actions to full commit SHAs (`DV-RISK-010`) | `.github/workflows/native.yml` | All 5 tags verified via `git ls-remote` (including peeled `android-emulator-runner` tag `a421e43855164a8197daf9d8d40fe71c6996bb0d`) | Upstream tag resolution check | **PASS** (GitHub Actions execution unverified) |
| Task 3c: Gradle dependency verification (`DV-RISK-010`) | Not created (`gradle/verification-metadata.xml` absent) | Deferred until dependencies can be resolved on a provisioned host | Not run | **BLOCKED** |
| Task 4: Update `README.md` to match code and `DV00_FEATURE_MATRIX.md` (`DV-RISK-012`) | `README.md` (initial edits + DV-01-R1 sync of SHA-pin/lint/cache notes) | Cross-checked against `DV00_FEATURE_MATRIX.md` and `native.yml` | Manual doc consistency review | **PASS** |

## 4. CP-1 Traceability Matrix

| Requirement | Implementation | Evidence | Test | Status |
|---|---|---|---|---|
| Task 5: Non-dropping terminal events under frame bursts; frames conflatable; `VncEvent` shape unchanged (`DV-RISK-001`) | `VncSession.kt` (`SessionEvents` rewritten in DV-01-R1 as single-lock bounded mailbox with `wake` signal channel) | `DV01_R1_EVENT_DELIVERY_REPORT.md` | `SessionContractsTest.frameBurstsCannotEvictControls` + `SessionEventsTest` (20 tests), 20× repeat passed (standalone JVM); Gradle test blocked | **PARTIAL** (code & supplemental JVM tests pass; Gradle unit suite blocked) |
| Task 6: Error-kind contract between `native/src/vnc_jni.c` and `VncErrorKind` (`DV-RISK-008`) | `SessionContractsTest.nativeErrorsMatchKotlinOrdinals`, `unknownNativeErrorFallsBackToUnknown`, `nativeSecurityConstantsMatchKotlin` | `DV01_R1_JNI_CONTRACT_REPORT.md` | All 3 pass in standalone JVM (20× repeat); Gradle test blocked | **PARTIAL** (supplemental JVM passes; Gradle unit suite blocked) |
| Task 7: JNI callback & native export contract check | `SessionContractsTest.nativeCallbacksMatchJvmDescriptors`, `nativeVncMethodsHaveMatchingJniExports` | `DV01_R1_JNI_CONTRACT_REPORT.md` | Both pass in standalone JVM (20× repeat); Gradle test blocked | **PARTIAL** (supplemental JVM passes; Gradle unit suite blocked) |

## 5. Confirmed Defects and Remediations

1. **Unbounded queue growth in `SessionEvents` (`VncSession.kt`)** — `Channel.UNLIMITED` allowed unbounded accumulation of `ServerCutText` (up to 1 MiB each in `vnc_jni.c:68`), `DesktopResized`, and repeated `Error` events if the collector stalled. **Fixed:** replaced with single-lock `ArrayDeque` bounded to at most 23 pending events (details in `DV01_R1_EVENT_DELIVERY_REPORT.md`).
2. **Loose `framePending` / `trySend` gap (`VncSession.kt`)** — `framePending.compareAndSet(false, true)` ran outside `queue.trySend(event)` and ignored the returned `ChannelResult`, leaving `framePending` stuck `true` on concurrent close/failure. **Fixed:** `framePending` is mutated atomically under the same lock as queue insertion/removal.
3. **Post-resize frame coalescing nuance (`VncSession.kt`)** — a pending pre-resize `FramebufferUpdated` suppressed the first post-resize frame notification. **Fixed:** `DesktopResized` resets `framePending` so a post-resize frame queues after the resize, while replacing an already-pending resize drops obsolete queued resize/frame entries to stay bounded.
4. **Missing contract test assertions (`SessionContractsTest.kt`)** — added explicit `DVNC_ERR_*` reference/uniqueness checks, `VncErrorKind.fromOrdinal` valid/invalid fallback test, `DVNC_SECURITY_*` and `DVNC_SEC_STATE_*` parity checks, and `NativeVnc` native export parity check.
5. **Preflight gap (`scripts/android-preflight.sh`)** — did not distinguish incomplete installations (`ndk/29.0.14206865` missing `source.properties`) from missing packages, and printed `sdkmanager` path without noting missing `cmdline-tools;latest`. **Fixed** with `cygpath` handling for Windows Git Bash and explicit incomplete/missing diagnostics; LF line endings verified (`CR=0`).
6. **CI `lint` job cache omission (`.github/workflows/native.yml`)** — `lint` job omitted the SHA-pinned `actions/cache` step used by `android` and `emulator`. **Fixed.**
7. **Stale CI descriptions in `README.md`** — updated lines describing `actions/cache` tagging, SHA pinning, and the added `lint`/preflight steps.

## 6. Out-of-Scope Observations (Deferred)

- `SessionViewModel.releaseSession` (`SessionViewModel.kt:927-935`) calls `makeThumbnailPng()` before `session.close()` (**DV-RISK-006 / 017**, deferred to DV-05 / CP-7).
- `VncSession.onDesktopResized` does not cap server-advertised dimensions before allocating `Bitmap` (**DV-RISK-005**, deferred to DV-05 / CP-7).
- `PasswordBroker` / `PromptBroker` stale answer after timeout (**DV-RISK-025**) and SSH passphrase `while (true)` loop (**DV-RISK-022**) are deferred to DV-02 / CP-2.
- `scripts/android-preflight.sh` is a shell script rather than a Gradle task; adding a Gradle preflight task can be considered once Gradle configuration is unblocked, or accepted as-is by the project owner.
