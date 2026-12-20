# Drishti VNC — DV-00 Engineering Baseline

This directory holds the DV-00 engineering audit of Drishti VNC at HEAD `3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2` (branch `main`, 2026-12-16, clean working tree).

**What DV-00 did:** reviewed the repository, build configuration, CI, every first-party source file, and the Android/native toolchain; ran every verification command the host allowed; wrote this baseline documentation.
**What DV-00 did not do:** change any production code, build file, test or CI workflow; install tools; or claim a runtime result it could not observe.

> **Verification status on this host:** Gradle project configuration is **BLOCKED** (Android SDK `platforms;android-37.1`, NDK `29.0.14206865`, CMake `3.22.1` missing; `dl.google.com` unreachable; WSL2 not installed). No build, unit test, lint or device test ran during DV-00. Everything not run is labelled **BLOCKED**, **UNVERIFIED** or **NOT RUN** — see `evidence/build-results.md`.

## Evidence classification

| Class | Meaning |
|---|---|
| **CONFIRMED** / VERIFIED (static) | Directly observed in source or tool output, quoted with file and line |
| **OBSERVED** | Directly observed at runtime/tool level during DV-00 (environment, git) |
| **INFERRED** / PARTIALLY VERIFIED | Follows from static evidence plus reasoning; not exercised |
| **REQUIRES RUNTIME VERIFICATION** | Needs an emulator/device to settle |
| **BLOCKED** | Could not be executed because the environment lacks a prerequisite |
| **UNVERIFIED** / NOT RUN | Not checked in this audit |

## Document map

| Document | Scope |
|---|---|
| [DV00_EXECUTIVE_SUMMARY.md](DV00_EXECUTIVE_SUMMARY.md) | One-page assessment, health scorecard, top risks |
| [DV00_REPOSITORY_BASELINE.md](DV00_REPOSITORY_BASELINE.md) | Repository, modules, source inventory, docs, CI, release |
| [DV00_ENVIRONMENT_REPORT.md](DV00_ENVIRONMENT_REPORT.md) | Host/toolchain facts, requirements, compatibility matrix |
| [DV00_BUILD_VERIFICATION.md](DV00_BUILD_VERIFICATION.md) | Every build/test/lint attempt and its result |
| [DV00_ARCHITECTURE_REVIEW.md](DV00_ARCHITECTURE_REVIEW.md) | Module boundaries, data flow, layering, dependency direction |
| [DV00_SESSION_RELIABILITY.md](DV00_SESSION_RELIABILITY.md) | Connection lifecycle, scenarios, events, state transition table |
| [DV00_NATIVE_JNI_REVIEW.md](DV00_NATIVE_JNI_REVIEW.md) | C/JNI bridge, threads, memory, callbacks, error codes |
| [DV00_SECURITY_REVIEW.md](DV00_SECURITY_REVIEW.md) | Trust model, credentials, clipboard, TLS, SSH, logging |
| [DV00_PERFORMANCE_BASELINE.md](DV00_PERFORMANCE_BASELINE.md) | Pixel path, copies, invalidation, frame pacing, bottlenecks |
| [DV00_INPUT_REVIEW.md](DV00_INPUT_REVIEW.md) | Touch, touchpad, mouse, keyboard, modifiers, gestures |
| [DV00_UI_UX_AUDIT.md](DV00_UI_UX_AUDIT.md) | Screens, states, accessibility, layout, edge cases |
| [DV00_FEATURE_MATRIX.md](DV00_FEATURE_MATRIX.md) | Implemented / partial / absent features with evidence |
| [DV00_SERVER_COMPATIBILITY.md](DV00_SERVER_COMPATIBILITY.md) | RFB security/encoding support and per-server status |
| [DV00_TEST_COVERAGE.md](DV00_TEST_COVERAGE.md) | Test inventory, coverage map, gaps, CI test jobs |
| [DV00_REFACTORING_PLAN.md](DV00_REFACTORING_PLAN.md) | Large-file review and staged refactoring plan |
| [DV00_RISK_REGISTER.md](DV00_RISK_REGISTER.md) | Centralised DV-RISK-001 … DV-RISK-025 register |
| [DV00_DEVELOPMENT_ROADMAP.md](DV00_DEVELOPMENT_ROADMAP.md) | Dependency-aware implementation roadmap and checkpoints |
| [DV00_EXIT_REVIEW.md](DV00_EXIT_REVIEW.md) | DV-00 exit checklist (sections A–O) |
| [prompts/DV01_IMPLEMENTATION_PROMPT.md](prompts/DV01_IMPLEMENTATION_PROMPT.md) | Self-contained prompt for the next checkpoint (DV-01) |

## Supporting data

| Path | Contents |
|---|---|
| `inventory/modules.csv` | Module purpose, interfaces, dependencies, LOC |
| `inventory/dependencies.csv` | Direct Gradle + native dependencies, versions, pinning, licences |
| `inventory/features.csv` | Feature matrix with status and verification class |
| `inventory/tests.csv` | Every test file, case count, area, execution status |
| `inventory/risks.csv` | Machine-readable copy of the risk register |
| `inventory/compatibility.csv` | Server/VNC compatibility classifications |
| `evidence/environment.md` | Host facts and compatibility matrix |
| `evidence/build-results.md` | Build attempt log with verbatim key output |
| `evidence/test-results.md` | Test discovery and execution status |
| `evidence/lint-results.md` | Automated lint status + manual static sweep |
| `evidence/verification-commands.md` | Ordered list of every command run |

## How to reproduce the baseline

```bash
# Baseline (command-scoped safe.directory only)
git -c safe.directory=D:/github/drishti-vnc status --short
git -c safe.directory=D:/github/drishti-vnc log -1 --format='%H %ci %s'

# Verification (needs Linux/WSL2 + SDK platforms;android-37.1, ndk;29.0.14206865, cmake;3.22.1, JDK 17)
./gradlew :app:assembleDebug :app:assembleRelease \
          :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
          :data:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug
bash scripts/check-16kb.sh
```

## Next step

[prompts/DV01_IMPLEMENTATION_PROMPT.md](prompts/DV01_IMPLEMENTATION_PROMPT.md) scopes the first implementation phase (verification unblock + event-delivery and JNI contract hardening) and references the risks it closes.
