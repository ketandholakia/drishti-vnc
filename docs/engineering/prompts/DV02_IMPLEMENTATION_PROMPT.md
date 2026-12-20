# DV-02 Implementation Prompt — Session Lifecycle and Resource Management (CP-2)

You are a senior Android/Kotlin engineer working on **Drishti VNC** in a Linux/WSL2 environment.

## 1. Project Context

- Repository: current working directory (`git rev-parse --show-toplevel`), branch `main`.
- Platform: Android (minSdk 26, target/compile SDK 37, Kotlin + Compose, coroutines).
- DV-01 (CP-0, CP-1, R1, R2, R3) is conditionally accepted (host qualified, device qualification pending): bounded/ordered `SessionEvents`, JNI error-kind contract tests, Linux/WSL2 native build qualified (OpenSSL 3.5.5, libjpeg-turbo 3.1.3, LibVNCClient 0.9.15, NDK 29.0.14206865), Android lint 0 errors, 107 JVM tests passing, debug APK verified and instrumentation APK compiled. See `DV01_R3_FINAL_VERIFICATION.md`.

## 2. Required Reading Before Any Change

1. `docs/engineering/DV00_ARCHITECTURE_REVIEW.md`
2. `docs/engineering/DV00_SESSION_RELIABILITY.md`
3. `docs/engineering/DV00_RISK_REGISTER.md` — specifically **DV-RISK-022** and **DV-RISK-025**
4. `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md` — section **DV-02 / CP-2**
5. `docs/engineering/DV01_R3_FINAL_VERIFICATION.md`, `DV01_R2_EXIT_REVIEW.md` and `DV01_R2_BUILD_QUALIFICATION.md`
6. `session/src/main/java/com/vittix/drishtivnc/session/PasswordBroker.kt`, `PromptBroker.kt`, `SessionViewModel.kt` (SSH passphrase loop near lines 270–290)
7. Existing broker tests under `session/src/test/...`

## 3. Environment Bootstrap (Linux/WSL2)

Run before any work and record the actual output:

```bash
git rev-parse --show-toplevel
git status --short
git log --oneline -1
bash scripts/android-preflight.sh
java -version
adb devices -l
```

If the preflight fails, stop and report the missing component.

## 4. Objective and Scope

**Objective:** Eliminate stale prompt answers after a timeout and unbounded SSH key-passphrase retry loops; pin broker semantics with deterministic JVM tests.

**In scope:**
- `PasswordBroker` and `PromptBroker`: clear pending state on timeout, ignore `supply()` when there is no live waiter, or tag answers with a monotonic request id.
- SSH key-passphrase prompt loop in `SessionViewModel`: cap at 3 attempts, then fail with a clear message.
- JVM unit tests for both brokers and the SSH retry cap (with a fake tunnel).
- KDoc for the broker contract.

**Out of scope:** secret UI handling and clipboard/FLAG_SECURE (DV-03); ViewModel split (DV-04); auto-reconnect/history (DV-09); framebuffer bounds (DV-05); any new feature.

## 5. Required Verification

- Baseline before edits: `scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest`
- After edits: the same full suite; at least 10 repeated focused runs of the changed session tests (`--rerun`).
- `scripts/run-gradle.sh --no-daemon :app:assembleDebug` and inspect the APK (`aapt`, `apksigner verify`, `unzip -l`, `scripts/check-16kb.sh`).
- `scripts/run-gradle.sh --no-daemon :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug` — 0 errors required.
- Instrumented/on-device checks only if `adb devices -l` shows an authorized device; otherwise mark **BLOCKED** and supply a manual checklist.

## 6. Required Deliverables

- `docs/engineering/DV02_IMPLEMENTATION_REPORT.md`
- `docs/engineering/DV02_EXIT_REVIEW.md`
- `docs/engineering/evidence/DV02-build-results.md`, `DV02-test-results.md`, `DV02-lint-results.md`, `DV02-apk-verification.md`
- Updated `docs/engineering/DV00_RISK_REGISTER.md` and `docs/engineering/inventory/risks.csv` (close DV-RISK-022 and DV-RISK-025 only when passing evidence exists)
- Updated `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md`
- `docs/engineering/prompts/DV03_IMPLEMENTATION_PROMPT.md`

## 7. Constraints

- Do not commit, push, merge, reset, clean or delete unrelated work unless explicitly asked.
- Do not weaken or delete existing tests; no scratch tests counted as Gradle tests.
- Preserve existing public broker API signatures used by callers.
- Report only commands actually run, with real exit status and counts.
