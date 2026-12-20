# DV-01 Implementation Prompt — Event Delivery and JNI Contract Hardening

You are a senior Android engineer (Kotlin, Jetpack Compose, JNI/C) working on **Drishti VNC** in `D:\github\drishti-vnc`.

## Baseline

- Branch `main`, HEAD `3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2` (`fix: process death, rotation and lifecycle edge cases`).
- Read first, in this order:
  1. `docs/engineering/README.md`
  2. `docs/engineering/DV00_EXECUTIVE_SUMMARY.md`
  3. `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md` (phase DV-01, checkpoints CP-0 and CP-1)
  4. `docs/engineering/DV00_RISK_REGISTER.md` (risks referenced below)
  5. `docs/engineering/DV00_SESSION_RELIABILITY.md` and `DV00_NATIVE_JNI_REVIEW.md` (event channel, error codes, callbacks)
  6. `docs/engineering/evidence/build-results.md` and `DV00_ENVIRONMENT_REPORT.md`

## Goal

Execute **Checkpoint CP-0 and CP-1** of phase **DV-01** from `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md`:

1. Produce the first *verified* run of the existing suite on a provisioned environment and record real results; make repository hygiene and CI enforcement match the baseline findings.
2. Harden event delivery so terminal session events can never be dropped, and make the Kotlin↔C error-kind and callback contract explicit and tested.

Do **not** start later phases in this run: no broker stale-answer or SSH retry-cap work (DV-02), no secret-handling, `FLAG_SECURE` or clipboard changes (DV-03), no ViewModel/C refactoring (DV-04), no accessibility or UI redesign (DV-07), no new features.

## Environment constraint (important)

The DV-00 host (Windows, no WSL2, Android SDK with only `platforms;android-37.0`, no NDK/CMake, `dl.google.com` unreachable) **cannot** run Gradle configuration. Needed to verify:

- JDK 17, Linux/WSL2 (or GitHub Actions `ubuntu-24.04`), Android SDK `platforms;android-37.1`, `ndk;29.0.14206865`, `cmake;3.22.1`.

If you run on the same blocked host: complete all code/doc changes that can be reviewed statically, run everything that is possible (e.g., `git diff` checks), and clearly list what remains unverified with the exact commands to run. Use a command-scoped `git -c safe.directory=D:/github/drishti-vnc ...`; never change global git config. Never install tools globally without asking.

## Tasks

### CP-0 — Verification unblock and repository hygiene

| # | Task | Risk | Files (expected) | Acceptance |
|---|---|---|---|---|
| 1 | Run and record the verification set: `./gradlew :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug` (plus `:app:assembleRelease` if time allows). Save results under `docs/engineering/evidence/` (new `DV01-build-results.md`). | DV-RISK-024, DV-RISK-011 | docs only | Real command output with pass/fail counts and APK/lint artefacts referenced; any failures analysed, not hidden |
| 2 | Add a Gradle preflight check with actionable messages for missing SDK platform `android-37.1`, NDK `29.0.14206865`, CMake `3.22.1`; add `scripts/` bootstrap or document the exact SDK packages. | DV-RISK-014 | `build.gradle.kts` or `scripts/` | On a host lacking the prerequisites, a task prints the exact missing items and install command |
| 3 | CI: add a lint job (`lintDebug` for `:app`, optionally detekt/ktlint); pin GitHub Actions to full commit SHAs; add Gradle dependency verification (`--write-verification-metadata`) if feasible without breaking builds. | DV-RISK-010 | `.github/workflows/native.yml`, `gradle/` | Workflow YAML valid; lint step fails on a synthetic violation (locally confirmed if possible) |
| 4 | Update `README.md` status/feature/limitation text to match the code (VeNCrypt/TOFU, SSH, Tink secrets, biometric, real limitations). | DV-RISK-012 | `README.md` | No "phase 2 unencrypted only" contradiction; matches `docs/engineering/DV00_FEATURE_MATRIX.md` |

### CP-1 — Event delivery and JNI contract hardening

| # | Task | Risk | Files (expected) | Acceptance |
|---|---|---|---|---|
| 5 | `VncSession`: ensure terminal events (`Error`, `Disconnected`, `SecurityChanged`, clipboard/prompt-relevant events) can never be dropped when many `FramebufferUpdated` events arrive. Keep frame notifications conflatable/droppable. Do not change the public `VncEvent` shape. | DV-RISK-001 | `vnc-core/.../VncSession.kt` | New unit test: >64 `FramebufferUpdated` followed by `Error`/`Disconnected` → terminal event always reaches collector (testable channel/flow or JVM test of the event routing) |
| 6 | Error-kind contract: make `DVNC_ERR_*` in `native/src/vnc_jni.c` and `VncErrorKind` in Kotlin single-sourced (shared generated constant or documented mapping), or add a JVM unit test asserting every Kotlin ordinal equals its `DVNC_ERR_*` value parsed from the C source. | DV-RISK-008 | `vnc-core/src/test/...`, optionally `native/src/vnc_jni.c` / generated constants | Test fails if either side changes alone |
| 7 | JNI callback contract check: assert that every upcall method name / `GetMethodID` used in `native/src/vnc_jni.c` resolves to a method on `NativeCallbacks` (reflection-based JVM test or a checked script). | — (JNI contract hardening) | `vnc-core/src/test/...` or `native/smoke/` | Renaming or removing a `NativeCallbacks` method, or drifting a name in `vnc_jni.c`, fails the check |

## Constraints

- Keep changes minimal and focused; use existing conventions (Kotlin official style, Compose Material 3, existing error-kind handling).
- Do not add new third-party dependencies unless strictly required and approved.
- Do not weaken, delete or skip existing tests. New behaviour gets new tests (JVM where possible).
- Do not edit `.mlai/` state or `docs/engineering/` DV-00 reports except adding the new DV-01 evidence file and updating risk statuses through the agreed process.
- After code changes: run the full JVM unit suite, `assembleDebug`, `lintDebug`; report real results. If blocked, say so plainly and list exact commands.
- Report each risk ID closed/not closed with file:line evidence.

## Definition of done for DV-01

1. A recorded, real verification run exists (or a precise blocked statement with exact missing prerequisites and commands).
2. DV-RISK-001 and DV-RISK-008 closed with tests; DV-RISK-010, 012, 014 addressed as scoped above; DV-RISK-011 advanced by the first real suite result; DV-RISK-024 either closed by a real run or still explicitly BLOCKED with cause.
3. `git status` shows only intended changes; no scratch files left behind.
4. Final report lists: what changed, tests/checks run with real results, risks closed, what remains open, and the next checkpoint recommendation: CP-2 (phase DV-02 — prompt answer identity and SSH passphrase attempt cap, DV-RISK-025 and DV-RISK-022).
